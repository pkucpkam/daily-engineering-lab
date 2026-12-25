# ARCH-06 · Đáp án — Redis & caching strategies

> ⚠️ **Chỉ mở sau khi đã tự làm** [exercises.md](./exercises.md). Mỗi đáp án nằm trong `<details>`.

---

## Level 1

### E1. Chọn cấu trúc dữ liệu
<details><summary>Xem đáp án</summary>

| # | Kiểu | Lệnh | Vì cách truy cập | Rủi ro |
| :---: | :--- | :--- | :--- | :--- |
| 1 | String | `SET k json PX 60000`, `GET k` | luôn đọc/ghi cả object | JSON to thì tốn mạng cả khi chỉ cần tên |
| 2 | Hash | `HINCRBY views:pending 42 1` | gom mọi bộ đếm vào một key để `RENAME` nguyên lô | `HGETALL` 100.000 field là lệnh O(N) chặn server → chia thành nhiều hash hoặc `HSCAN` |
| 3 | Sorted set | `ZINCRBY sales:2026-12-24 1 sku`, `ZREVRANGE … 0 9` | cần thứ tự theo điểm luôn sẵn sàng | phải đặt TTL cho key theo ngày |
| 4 | Set | `SADD post:9:likes u1`, `SISMEMBER` | hỏi "có thuộc tập không" | bài viral có hàng triệu phần tử: đừng gọi `SMEMBERS` |
| 5 | HyperLogLog | `PFADD uv:2026-12-24 u1`, `PFCOUNT` | chỉ cần số đếm gần đúng, sai số chuẩn 0,81% trong ≤ 12 KB | không hỏi được "user X có vào không" |
| 6 | List | `LPUSH`, `LTRIM k 0 19` | chỉ thêm đầu, giữ độ dài cố định | xem lại sản phẩm cũ bị trùng → `LREM` trước, hoặc sorted set với điểm là thời gian |

**Sai phổ biến:** câu 5 dùng Set. Đúng về logic, nhưng 50 triệu phần tử tốn hàng GB thay vì 12 KB. Câu 3 dùng List rồi tự sắp xếp: mỗi lần đọc phải sắp lại toàn bộ.
</details>

### E2. Vẽ các khe hở
<details><summary>Xem đáp án</summary>

**1. Xóa → update → commit: có lỗi, dễ xảy ra.**

| Writer | Reader | Cache | DB |
| :--- | :--- | :---: | :---: |
| DEL | | trống | 100 |
| | GET miss, SELECT → 100 | trống | 100 |
| | SET 100 | 100 | 100 |
| UPDATE, COMMIT | | **100** | **200** |

**2. Update → commit → xóa, key đang có, một writer: gần như không xảy ra.** Reader GET sẽ *hit* nên không bao giờ SET. Muốn có lỗi thì key phải biến mất trong lúc đó (hết hạn đúng lúc, bị evict, hoặc một writer *thứ hai* xóa), tức là quay về trường hợp 3. Trong khoảng giữa commit và DEL, reader thấy 100, nhưng sai lệch này tự hết ngay sau DEL.

**3. Key đang trống: có lỗi, cần reader chậm.**

| Writer | Reader | Cache | DB |
| :--- | :--- | :---: | :---: |
| | GET miss, SELECT → 100 | trống | 100 |
| UPDATE, COMMIT | *(đang dừng)* | trống | 200 |
| DEL | *(đang dừng)* | trống | 200 |
| | SET 100 | **100** | **200** |

**4. Xóa trong transaction: có lỗi, dễ như (1).** Sau DEL và trước COMMIT, reader ở connection khác chỉ thấy bản đã commit là 100 và nạp lại nó. Code *trông* như "update rồi xóa", nhưng thứ tự có ý nghĩa là thứ tự so với **commit**.

**5. Ghi có version: không xảy ra** chừng nào bản mới còn trong cache. Reader mang version 1 tới muộn, thấy version 2, bị từ chối. Ngoại lệ: bản mới đã hết hạn hoặc bị evict trước khi reader ghi.

**Thời gian sai:** (1), (3), (4) kéo dài tới hết TTL hoặc tới lần ghi kế tiếp của key đó. Không có TTL thì có thể là mãi mãi.
</details>

### E3. Chọn chiến lược theo nghiệp vụ
<details><summary>Xem đáp án</summary>

| # | Chọn | TTL | Lý do |
| :---: | :--- | :--- | :--- |
| 1 | chỉ TTL (có thể ngay trong tiến trình) | 1–24 giờ | vài năm mới đổi, sai vài giờ không ai thiệt |
| 2 | cache-aside + xóa sau commit | 30–60 giây | đọc rất nhiều; hiện sai ngắn hạn chấp nhận được vì (3) sẽ kiểm tra lại |
| 3 | **không cache**, đọc DB trong transaction đặt hàng | — | con số này thành tiền thật; nếu khác giá đã hiển thị thì báo khách xác nhận |
| 4 | write-behind | flush vài giây | ghi rất dày, mất vài giây số liệu không sao |
| 5 | **không cache** | — | quyết định trừ tiền dựa trên số cũ → âm ví |
| 6 | chỉ TTL | ≤ 5 phút, nên ngắn hơn (30–60 giây) | không có tín hiệu thay đổi nên không có gì để xóa. Độ cũ tệ nhất = chu kỳ của đối tác + TTL |
| 7 | cache-aside + xóa sau commit, hoặc write-through có version | 5–10 phút | user cần thấy bản mới của chính mình; đường nạp phải đọc **primary**, không đọc replica |

**Vì sao (2) và (3) khác nhau?** Cùng một con số nhưng khác *hậu quả khi sai*. Hiển thị sai thì sửa được ở bước sau; tính tiền sai thì không còn bước sau. Mức consistency thuộc về **thao tác**, không thuộc về dữ liệu.

**Sai phổ biến:** (5) chọn "cache TTL 1 giây cho chắc". Một giây đủ cho hai lệnh rút tiền.
</details>

### E4. Tính trước khi bật
<details><summary>Xem đáp án</summary>

Công thức: `tải DB = QPS × (1 − h)`; `độ trễ TB = t_redis + (1 − h) × t_db` (đường miss tốn cả hai; bỏ qua lệnh SET).

1. `8.000 × 0,04 = 320 đọc/s`; `0,7 + 0,04 × 3,2 = 0,828 ms`.
2. `8.000 × 0,10 = 800` → **gấp 2,5 lần**. Độ trễ TB `0,7 + 0,32 = 1,02 ms`, chỉ tăng khoảng **23%**. Tải DB tăng 150% mà độ trễ trung bình chỉ nhích 0,2 ms: alert theo độ trễ trung bình sẽ im lặng trong lúc DB tiến dần tới giới hạn. Theo dõi miss-rate, số đọc DB và p99.
3. `1 − 3.000/8.000 = 62,5%`. Dưới mức đó DB quá tải; thực tế phải chừa biên vì gần bão hòa thì hàng đợi tăng rất nhanh ([PERF-03](../../performance/03-littles-law-queueing/README.md)).
4. `λT = 10` → `10/11 ≈ 90,9%`. Muốn 95%: `λT = 0,95/0,05 = 19` → `T = 9,5 giây`.
5. Hit-rate về 0: 8.000 đọc/s dồn vào DB chịu được 3.000. Query chậm lại, connection pool cạn, request timeout, client retry làm tải còn cao hơn. Key nóng còn bị nhiều request nạp cùng lúc ([ARCH-07](../07-cache-stampede-hot-key/README.md)).
</details>

---

## Level 2

### E5. Đọc code, dự đoán, rồi chạy lab
<details><summary>Xem đáp án</summary>

1. Exception dừng trong `ProductCache`: mỗi hàm bắt `DataAccessException`, đếm `errors`, ghi WARN; `get` trả `Optional.empty()` nên service coi như miss. Transaction rollback thì `evictAfterCommit` **không chạy**, và đúng là không cần: DB không đổi nên cache không sai.
2. So với số tham khảo ở [lab README §4](./lab/README.md#4-kết-quả-của-bạn).
3. Với timeout 2 giây: `frozenRedisMakesReadsSlowerButNotFailing` đỏ. Đường miss chờ hai lần (GET và SET), khoảng 4 giây, vượt trần 2 giây mà test cho phép. Các test khác không đổi vì Redis vẫn trả lời nhanh.

**Bài học:** timeout không phải con số trang trí. Nó nhân với *số lần gọi* trên một request.
</details>

### E6. Lease
<details><summary>Xem đáp án</summary>

**Hướng giải.** Vấn đề của phương án B là reader ghi mà không biết đã có ai sửa dữ liệu kể từ lúc nó đọc. Token là cách ghi lại "chưa ai sửa":

1. R miss → `SET key:lease token PX 10000`, rồi đọc DB.
2. W commit → `DEL key key:lease`. Token biến mất.
3. R ghi: Lua kiểm tra `GET key:lease == token`. Không khớp → bỏ, không ghi.

Code đầy đủ: [`LeaseCacheSolutionTest`](./lab/solutions/lab/architecture/caching/solutions/LeaseCacheSolutionTest.java).

**Các quyết định và lý do:**
- *TTL cho token:* reader chết giữa chừng thì token phải tự mất. TTL nên dài hơn lần đọc DB chậm nhất; ngắn quá thì reader chậm hợp lệ bị từ chối (chỉ tốn thêm một miss, không sai dữ liệu).
- *Xin token TRƯỚC khi đọc DB.* Xin sau thì lần ghi nằm giữa "đọc DB" và "xin token" không bị phát hiện.
- *Token mới nhất thắng:* đơn giản. Hai reader cùng lúc thì reader đầu không ghi được, vô hại.
- *Lua* vì "so token" và "SET" phải liền nhau.

**Nếu `invalidate` thất bại?** Lease không cứu được: cả value cũ lẫn token đều còn. Lease vá *race*, không vá *lỗi mạng*. Vẫn cần TTL, và retry hoặc outbox nếu nghiệp vụ đòi hỏi.

**Sai phổ biến:** dùng `SETNX` làm mutex rồi quên trường hợp writer chen vào. Mutex giữa các reader chống nhiều người cùng nạp; nó không nói gì về writer.
</details>

### E7. Write-behind không cộng hai lần
<details><summary>Xem đáp án</summary>

**1. Ba thời điểm chết:**

| Chết ở đâu | Hậu quả với `ViewCounter` |
| :--- | :--- |
| sau `RENAME`, trước khi DB commit | không sao: lô còn ở `views:flushing`, lần sau đẩy tiếp |
| **sau DB commit, trước `DEL`** | **cộng đôi**: lần sau thấy lô cũ, đẩy lại |
| sau `DEL` | không sao, đã xong |

**2. Đổi thứ tự** thành "DEL rồi ghi DB": chết ở giữa thì lô **mất hẳn**. Bạn chỉ đổi "ít nhất một lần" thành "nhiều nhất một lần". Không có thứ tự nào cho "đúng một lần" khi hai hệ không chung transaction.

**3. Lời giải:** chấp nhận gửi lại, nhưng làm cho việc áp dụng **lũy đẳng**. Gắn `batchId` vào lô ngay lúc `RENAME` (trong cùng Lua script). Trong một transaction DB:

```sql
INSERT INTO view_flush(batch_id) VALUES (?) ON CONFLICT DO NOTHING;  -- 0 dòng → lô đã áp dụng, bỏ qua
UPDATE product SET views = views + ? WHERE id = ?;                   -- gửi theo batch
```

Hai câu cùng commit hoặc cùng rollback, nên "đã nhớ batch id" luôn đồng nghĩa "đã cộng". Code: [`IdempotentFlushSolutionTest`](./lab/solutions/lab/architecture/caching/solutions/IdempotentFlushSolutionTest.java).

**4. Lượt xem đến trong lúc flush** rơi vào `pending` mới vì hash cũ đã được đổi tên.

**Vẫn còn thiếu:** Redis mất dữ liệu trước khi flush thì vẫn mất. Bật AOF giảm rủi ro chứ không xóa. Bảng `view_flush` cần dọn định kỳ. Đây cũng là ý tưởng của idempotent consumer ở [DIST-10](../../distributed-systems/10-delivery-semantics/README.md).

**Sai phổ biến:** sinh `batchId` lúc *áp dụng* thay vì lúc *lấy lô*. Lần chạy lại sinh id mới, DB không nhận ra lô cũ.
</details>

### E8. Review code Spring Cache
<details><summary>Xem đáp án</summary>

| # | Vấn đề | Triệu chứng | Sửa |
| :---: | :--- | :--- | :--- |
| 1 | **Key thiếu tenant.** `find` lấy tenant từ context, nhưng key chỉ có `id` | nếu id trùng nhau giữa hai công ty, công ty B thấy khách hàng của công ty A; nếu id là duy nhất toàn hệ thống thì vẫn lọt kiểm tra tenant khi hit. **Lộ dữ liệu** | `@Cacheable(key = "T(…).currentTenant() + ':' + #id")`, tốt hơn: truyền `tenantId` làm tham số; `@CacheEvict` phải dùng cùng key |
| 2 | **Self-invocation:** `importAll` gọi `this::update` | import xong web vẫn hiện dữ liệu cũ; `@Transactional` cũng không chạy | chuyển `importAll` sang bean khác, hoặc gọi qua proxy |
| 3 | **Không TTL:** `RedisCacheManager.create` dùng cấu hình mặc định | mọi lần xóa trượt đều sai mãi; bộ nhớ chỉ tăng | `entryTtl(…)` |
| 4 | **Xóa có thể chạy trước commit.** Hai advice cùng thứ tự ưu tiên mặc định; không nên dựa vào may rủi | thỉnh thoảng còn dữ liệu cũ sau khi sửa | `.transactionAware()`, hoặc sự kiện `AFTER_COMMIT` |
| 5 | **Serializer JDK mặc định** | `Customer` không `Serializable` → lỗi ngay; có thì deploy đổi class làm hỏng cache cũ | serializer JSON + version trong tên cache |
| 6 | **Redis lỗi → API lỗi** | Redis chết thì không xem được khách hàng dù DB khỏe | `CacheErrorHandler` ghi log và coi như miss; timeout ngắn |
| 7 | **PII nằm trong Redis** | dữ liệu cá nhân ở một kho ít được bảo vệ hơn DB | chỉ cache trường cần thiết; bật AUTH/TLS; TTL ngắn |

**Vì sao 1 đứng đầu:** các lỗi còn lại cho dữ liệu *cũ*; lỗi 1 cho dữ liệu *của người khác*.
</details>

---

## Level 3

### E9. Giá cũ không chịu biến mất
<details><summary>Xem đáp án</summary>

**1. Giả thuyết và dữ kiện**

| Giả thuyết | Dữ kiện | Kết luận |
| :--- | :--- | :--- |
| Lệnh xóa cache bị lỗi/timeout | không có WARN từ lớp cache; sai **toàn bộ** 9.214 key chứ không lẻ tẻ | bác bỏ |
| Race reader/writer (§3.5) | race chỉ trúng một phần nhỏ key; ở đây là 100% key có trong cache | bác bỏ |
| Nạp từ replica trễ | lag 40 ms; sự cố kéo dài 6 giờ; cache giữ version 7 từ trước 02:00 | bác bỏ |
| Redis đầy / `noeviction` làm hỏng lệnh ghi | 3,1/4 GB, `evicted_keys` 0, không có lỗi OOM ở app | bác bỏ (nhưng 78% là đáng theo dõi) |
| **Đường ghi không đi qua service nên không ai xóa cache** | cron chạy SQL thẳng; đúng ngành hàng 12; sửa qua trang quản trị thì khỏi | **đúng** |

**2. Root cause.** *Làm cache sai:* `price-sync` cập nhật 15.000 dòng bằng SQL, không phát `PriceChanged`, không ai gọi `evict`. *Làm nó sai mãi:* `TTL = -1`. Có TTL 60 giây thì sự cố đã tự hết lúc 02:01 và không ai gọi CSKH.

"Sửa tay rồi lưu" chữa được vì đường đó đi qua service: ghi DB, commit, xóa key. 5.786 sản phẩm còn lại không sai vì chúng không có trong cache.

**3. Khắc phục trong 15 phút**
1. Lấy 15.000 id của ngành 12 từ DB.
2. `UNLINK product:v1:<id>` theo lô 100–500 key, nghỉ ngắn giữa các lô, theo dõi số đọc DB.
3. Kiểm tra mẫu 20 sản phẩm: version trong cache = version trong DB.

Tải: 9.214 key bị xóa sinh ra khoảng 9.214 lần nạp lại. Rải trong 60 giây là khoảng 154 đọc/s thêm vào 320 đang có, còn xa giới hạn 3.000 (key nóng có thể bị nạp trùng vài lần). `FLUSHALL` đưa hit-rate về 0: tới 8.000 đọc/s dồn vào DB chịu được 3.000 → biến lỗi hiển thị giá thành sập toàn hệ thống. Nó còn xóa mọi thứ khác trong Redis.

Song song: báo bộ phận nghiệp vụ về đơn đặt từ 02:00 tới lúc sửa. Bước thanh toán có đọc giá từ DB không? Nếu tính tiền theo cache thì đây là sự cố tài chính, không chỉ hiển thị.

**4. Phòng ngừa**

| Việc | Chặn được phần nào |
| :--- | :--- |
| TTL bắt buộc ở lớp cache; kiểm tra định kỳ key có TTL -1 | biến "sai mãi" thành "sai tối đa T giây", cho **mọi** nguyên nhân |
| Cron đi qua service, hoặc tự xóa key theo lô sau commit | nguyên nhân của lần này |
| Xóa cache từ CDC/log thay đổi DB | mọi đường ghi, kể cả SQL tay sau này |
| Job so mẫu: lấy ngẫu nhiên N key, so version với DB, alert khi lệch | phát hiện trong vài phút thay vì 6 giờ |
| Danh sách "ai được ghi bảng product" trong tài liệu, kiểm khi review | người viết cron sau biết mình phải làm gì |

**Sai phổ biến:** dừng ở "cron quên xóa cache" và chỉ sửa cron. Lần sau sẽ là một script khác. TTL là biện pháp duy nhất ở trên không cần biết trước nguyên nhân.
</details>

---

## Challenge — gợi ý
<details><summary>Xem</summary>

Tái sử dụng cấu trúc `ProductCache` (một lớp duy nhất chạm Redis). Test "Redis dừng": dùng Testcontainers và `pauseContainerCmd` như `CacheAsideTest`. Khi báo cáo số đo, ghi cả p99 và số đọc DB, không chỉ throughput; nêu tỉ lệ đọc/ghi và phân phối key, vì thiếu chúng thì hit-rate không có ý nghĩa.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Dữ liệu trong RAM nên mỗi lệnh rất ngắn; I/O multiplexing để một thread lo nhiều socket; không lock, không context switch. Thành vấn đề khi một lệnh dài (`KEYS`, key khổng lồ, Lua dài) vì mọi client phải chờ, và khi một core không đủ → cluster/replica.
2. A: reader nạp lại bản cũ trong lúc writer chưa ghi xong DB; writer tự tạo ra cú miss. B: cần key đang trống, reader đọc trước commit và ghi sau DEL. B khó hơn vì khi key còn, reader hit và không ghi; đồng thời đọc DB + ghi cache của reader phải dài hơn cả commit + DEL của writer.
3. Cache-aside: app ghi DB, cache chết không mất gì. Read-through: như vậy, loader nằm trong lớp cache. Write-through: lớp cache ghi DB đồng bộ, không mất. Write-behind: tiến trình nền ghi DB, mất phần chưa flush. Hợp: lượt xem. Không hợp: số dư, đơn hàng.
4. TTL là hạn dùng bạn đặt cho từng key; eviction là Redis đuổi key khi hết bộ nhớ theo policy. Vẫn cần TTL vì lệnh xóa có thể lỗi, có race, và có đường ghi không đi qua app.
5. Thread chờ tới 60 giây mỗi lệnh → cạn thread → API sập dù DB khỏe. Sửa: timeout ngắn, bắt lỗi coi như miss, circuit breaker. Giá còn lại: mỗi request vẫn chờ timeout (lab: 552 ms vì chờ hai lần) cho tới khi breaker mở, và DB phải gánh toàn bộ tải đọc.
</details>
