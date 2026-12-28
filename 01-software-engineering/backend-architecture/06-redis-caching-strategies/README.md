---
id: ARCH-06
title: "Redis & caching strategies"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-05]
related_lessons: [ARCH-03, ARCH-07, ARCH-09, DIST-04, DIST-11, PAT-11, PAT-12, PAT-13]
related_existing: [01-software-engineering/system-design/caching-layered-strategy.md]
last_updated: 2026-12-24
---

# ARCH-06 · Redis & caching strategies

> **TL;DR** — Cache là bản sao được phép sai trong một thời gian có giới hạn. Việc của bạn là chọn giới hạn đó.
> - **Mặc định nên dùng: cache-aside.** Đọc: cache → miss → DB → ghi cache kèm TTL. Ghi: update DB → commit → **xóa** cache.
> - **Thứ tự ghi:** xóa cache *trước* khi update DB sai rất dễ (lab: 540–618/1.000 vòng tranh chấp cực đoan); update DB rồi xóa ít sai hơn (136–253) nhưng **không bằng 0**; ghi có so sánh version: 0.
> - **TTL là lưới an toàn** cho mọi lần invalidation trượt. Key không TTL nghĩa là sai mãi.
> - **Redis nhanh** vì dữ liệu trong RAM, lệnh rất ngắn, một thread không cần lock. Cũng vì một thread, một lệnh O(N) chặn mọi client.
> - **Redis phải được phép chết:** timeout ngắn, lỗi coi như miss, và biết DB chịu được bao nhiêu khi không có cache.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-05](../05-error-model-versioning/README.md) |
| **Đã có trong repo** | [caching-layered-strategy.md](../../system-design/caching-layered-strategy.md) — link tới, không viết lại |

**Phạm vi bắt buộc**
- Redis data structures, single-thread model
- cache-aside, read-through, write-through, write-behind
- TTL
- invalidation
- consistency giữa cache và DB

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Update DB rồi xóa cache hay xóa cache rồi update DB? → §3.5, §3.6, lab `ConsistencyRaceTest`, `RaceStress`
- Redis single-thread mà vẫn nhanh vì sao? → §3.1, lab `RedisModelLab`

**Ý tưởng lab / demo**
- Cache-aside cho API đọc nhiều, đo hit-rate và latency

**Tài liệu gốc gợi ý**
- Spring Framework Reference
- Release It!
- Microsoft REST API Guidelines
- Resilience4j docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3–4 buổi)

| Buổi | Thời gian | Đọc | Làm | Biết mình đã xong khi |
| :---: | :---: | :--- | :--- | :--- |
| 1 | 60' | §1, §2, §3.1, §3.2 | E1; vẽ lại sơ đồ §2 không nhìn tài liệu | giải thích được vì sao một `KEYS *` làm *mọi* client chậm |
| 2 | 60' | §3.3, §3.4 | E3, E4 | tính được tải DB khi hit-rate tụt từ 96% xuống 90% |
| 3 | 60–90' | §3.5, §3.6, §4 | E2 trên giấy, rồi đọc `ConsistencyRaceTest` | tự vẽ được khe hở của "update DB rồi xóa cache" |
| 4 | cuối tuần | §5–§8 | [lab/](./lab/README.md) (E5), E6 hoặc E7, E8, E9 | trả lời 5 câu ở §9 trong 5 phút |

**Hướng tiếp cận:** với mỗi chiến lược, luôn hỏi đủ ba câu theo đúng thứ tự: (1) *ai* ghi vào cache, *lúc nào*? (2) nếu hai người làm việc đó cùng lúc, hoặc một người chết giữa chừng, thì cache giữ gì? (3) giá trị sai đó sống *bao lâu*? Thuộc tên bốn chiến lược mà không trả lời được câu 2 và 3 thì chưa dùng được.

---

## 1. Vấn đề: tại sao phải biết cái này?

API xem sản phẩm nhận 8.000 req/s. Mỗi lần đọc phải gộp 1.000 dòng review, tốn khoảng 3 ms DB; PostgreSQL chỉ chịu được khoảng 3.000 lần đọc như vậy mỗi giây. Đội thêm Redis, hit-rate lên 96%, DB còn 320 đọc/s. Mọi người vui vẻ, cho tới khi:

1. **Khách mua với giá cũ.** Admin đổi giá, trang quản trị hiện giá mới, trang bán hàng vẫn hiện giá cũ suốt nhiều giờ. Không có log lỗi nào.
2. **Redis treo 30 giây, cả API sập theo.** Client Redis dùng timeout mặc định 60 giây, thread xử lý request đứng chờ cache, dù DB vẫn khỏe.
3. **Một người gõ `KEYS session:*` trên production.** Mọi API dùng chung Redis đó khựng lại cùng lúc.

Ba sự cố ứng với ba thứ phải hiểu: **consistency giữa hai kho dữ liệu**, **cache là phần phụ trợ được phép chết**, và **mô hình single-thread của Redis**.

---

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: tờ giấy nhớ trên bàn.** Hồ sơ gốc nằm trong tủ ở phòng lưu trữ (DB); đi lấy mất công. Bạn chép con số hay dùng ra giấy nhớ (cache). Lần sau nhìn giấy là xong. Nhưng khi ai đó sửa hồ sơ gốc, giấy nhớ **không tự đổi**. Bạn chỉ có ba cách: vứt tờ giấy (invalidate), viết lại nó (update), hoặc quy định giấy quá 1 phút thì bỏ (TTL).

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant A as App
    participant R as Redis
    participant D as PostgreSQL
    Note over C,D: ĐỌC (cache-aside)
    C->>A: GET /products/1
    A->>R: GET product:v1:1
    alt hit
        R-->>A: JSON
    else miss
        R-->>A: nil
        A->>D: SELECT …
        D-->>A: row
        A->>R: SET product:v1:1 … PX 60000
    end
    A-->>C: 200
    Note over C,D: GHI
    C->>A: PUT /products/1/price
    A->>D: UPDATE …#59; COMMIT
    A->>R: DEL product:v1:1
    A-->>C: 204
```

**Chỗ ẩn dụ không còn đúng:** trên bàn chỉ có một mình bạn. Trong hệ thống thật có hàng trăm thread đọc và ghi *cùng một tờ giấy*, và giữa bước 5 (đọc DB) với bước 7 (ghi cache) của một reader, người khác có thể đã sửa hồ sơ **và** vứt giấy xong. Reader đó sau đấy chép lên giấy một con số đã lỗi thời. Toàn bộ §3.5 nói về khe này.

---

## 3. Cơ chế bên trong

### 3.1 Redis single-thread mà vẫn nhanh vì sao?

> Trả lời câu hỏi sâu số 2.

Nói chính xác: Redis **thực thi lệnh** trên một thread. Tiến trình Redis vẫn có thread khác: giải phóng bộ nhớ lớn ở nền (`UNLINK`, từ 4.0), `fsync` cho AOF, và I/O thread để đọc/ghi socket (từ 6.0, tắt theo mặc định). Nhưng tại một thời điểm chỉ có một lệnh chạm vào dữ liệu.

```mermaid
flowchart LR
    C1[client 1] --> E
    C2[client 2] --> E
    C3["… 10.000 client"] --> E
    E["epoll: socket nào<br/>có dữ liệu?"] --> Q["đọc + parse<br/>lệnh"]
    Q --> X["thực thi từng lệnh<br/>trên cấu trúc in-memory"]
    X --> W["ghi reply<br/>ra socket"]
    W --> E
```

Vì sao một thread là đủ:

1. **Việc cần làm rất nhỏ.** `GET` là một lần tra hash table trong RAM, cỡ micro giây hoặc ít hơn. CPU hiếm khi là nút cổ chai; mạng và bộ nhớ mới là giới hạn (Redis FAQ nói đúng điều này).
2. **Không chờ I/O.** Một thread phục vụ hàng nghìn kết nối nhờ I/O multiplexing: hỏi kernel "socket nào có dữ liệu" rồi chỉ xử lý những socket đó. Cơ chế này đã học ở [LNX-07](../../../02-devops-and-cloud/linux-networking/07-epoll-io-multiplexing/README.md).
3. **Không có chi phí tranh chấp.** Không lock, không context switch giữa các thread cùng sửa dữ liệu, cấu trúc dữ liệu được viết đơn giản hơn.
4. **Cấu trúc dữ liệu tối ưu cho bộ nhớ** (§3.2).

Hệ quả bạn phải nhớ khi viết code:

| Hệ quả | Nghĩa là |
| :--- | :--- |
| Mỗi lệnh là **nguyên tử** | 50 thread `INCR` tổng 10.000 lần luôn ra 10.000. Nhưng `GET` rồi `SET` là **hai** lệnh, người khác chen vào giữa được → mất cập nhật |
| Lua script chạy **nguyên khối** | Gom "đọc, so sánh, ghi" vào một script là có compare-and-set. Đổi lại script dài chặn mọi người |
| Một lệnh O(N) **chặn mọi client** | `KEYS *`, `HGETALL` trên hash triệu phần tử, `DEL` một key khổng lồ. Thay bằng `SCAN`, `HSCAN`, `UNLINK` |
| Chi phí chính là **round-trip** | Gửi 100 lệnh lần lượt tốn 100 lần đi về. Pipeline hoặc `MGET` gom lại còn 1 |

Phép tính cho dòng cuối: nếu round-trip là 0,5 ms và lệnh chạy 2 µs, một client gọi tuần tự chỉ đạt gần 2.000 lệnh/s, trong đó Redis rảnh hơn 99% thời gian. "Redis chậm" thường là "bạn đi về quá nhiều lần".

**Pipeline khác transaction:** pipeline chỉ gom gói tin, lệnh của client khác vẫn có thể xen giữa. `MULTI/EXEC` bảo đảm không ai xen, nhưng **không rollback**: một lệnh lỗi lúc chạy thì các lệnh còn lại vẫn thực hiện.

**Giới hạn:** một thread nghĩa là một instance không tận dụng được nhiều core cho việc chạy lệnh. Muốn hơn nữa thì thêm replica để đọc (chấp nhận trễ replication) hoặc Redis Cluster chia key theo 16.384 hash slot. Một key duy nhất vẫn nằm trên một node, đó là vấn đề *hot key* của [ARCH-07](../07-cache-stampede-hot-key/README.md).

### 3.2 Chọn cấu trúc dữ liệu

| Kiểu | Dùng cho | Lệnh chính | Độ phức tạp | Bẫy |
| :--- | :--- | :--- | :--- | :--- |
| **String** | JSON của một entity, bộ đếm, cờ | `GET` `SET` `INCR` `MGET` | O(1) | sửa một trường phải ghi lại cả JSON |
| **Hash** | object cần đọc/sửa từng trường; gom bộ đếm | `HGET` `HSET` `HINCRBY` | O(1) mỗi trường | TTL mặc định theo **cả key** (TTL từng field chỉ có từ Redis 7.4) |
| **List** | hàng đợi đơn giản, N mục gần nhất | `LPUSH` `LTRIM` `BRPOP` | O(1) hai đầu | truy cập giữa list là O(N) |
| **Set** | tập duy nhất, kiểm tra thuộc tập | `SADD` `SISMEMBER` | O(1) | `SMEMBERS` trên set lớn |
| **Sorted set** | bảng xếp hạng, rate limiter cửa sổ trượt | `ZADD` `ZRANGE` | O(log N) | nhiều bộ nhớ hơn set |
| **Stream** | log sự kiện có consumer group | `XADD` `XREADGROUP` | O(1) khi thêm | phải tự `XTRIM` |
| **HyperLogLog** | đếm gần đúng số phần tử khác nhau | `PFADD` `PFCOUNT` | O(1) | sai số chuẩn 0,81%, tối đa 12 KB mỗi key |

**Một kiểu, nhiều cách lưu.** Hash nhỏ được lưu dạng `listpack`: một mảng byte liền nhau, tìm bằng cách quét tuần tự. Nghe chậm, nhưng với vài chục phần tử thì quét vùng nhớ liền nhau rất rẻ và tốn ít RAM hơn nhiều. Vượt ngưỡng cấu hình (`hash-max-listpack-entries`, `hash-max-listpack-value`) thì Redis chuyển sang `hashtable`. Bạn xem được bằng `OBJECT ENCODING key`, và xem ngưỡng bằng `CONFIG GET hash-max-listpack-*`.

**JSON trong String hay Hash?** Đọc cả object, ghi theo kiểu "xóa rồi nạp lại" → String JSON (lab dùng cách này). Cần tăng/sửa từng trường độc lập → Hash.

### 3.3 Bốn chiến lược: ai nói chuyện với DB, lúc nào?

```mermaid
flowchart TB
    subgraph CA["Cache-aside"]
      A1[App] -->|1 GET| K1[(Cache)]
      A1 -->|2 miss: SELECT| D1[(DB)]
      A1 -->|3 SET| K1
    end
    subgraph RT["Read-through"]
      A2[App] -->|GET| K2[Cache + loader]
      K2 -->|miss: loader gọi| D2[(DB)]
    end
    subgraph WT["Write-through"]
      A3[App] -->|ghi| K3[Lớp cache]
      K3 -->|ghi đồng bộ| D3[(DB)]
    end
    subgraph WB["Write-behind"]
      A4[App] -->|"ghi, trả lời ngay"| K4[(Cache)]
      K4 -.->|"gom lô, đẩy sau"| D4[(DB)]
    end
```

**Cache-aside** — ứng dụng tự điều phối. Chỉ dữ liệu được đọc mới vào cache; Redis chết thì app vẫn đọc được DB. Đổi lại lần đọc đầu luôn miss, và consistency là việc của bạn. Đây là mặc định nên chọn cho API đọc nhiều.

**Read-through** — ứng dụng chỉ nói chuyện với cache, cache tự gọi loader khi miss. `LoadingCache` của Caffeine là ví dụ trong tiến trình. `@Cacheable` của Spring *nhìn từ phía người gọi* giống read-through, nhưng bên dưới là một proxy làm đúng ba bước cache-aside. Redis tự nó không biết đọc PostgreSQL. Lợi: logic nằm một chỗ, dễ gom nhiều request cùng miss thành một lần nạp.

**Write-through** — mỗi lần ghi cập nhật cả DB và cache trước khi trả lời. Đọc sau ghi thường hit. Giá: ghi chậm thêm một bước, và ghi cả dữ liệu không ai đọc. Điểm dễ hiểu lầm: "đồng bộ" **không** có nghĩa là "nguyên tử". DB và Redis không chung transaction, nên ghi được một bên rồi chết vẫn xảy ra.

**Write-behind** — ghi vào cache, trả lời ngay, gom lô đẩy xuống DB sau. Trong lab, 1.000 lượt xem trên 5 sản phẩm thành **5** câu `UPDATE`. Hai cái giá, cả hai đều có test:
- Cache mất trước khi flush → dữ liệu **mất thật** (`redisLossBeforeFlushLosesViews`).
- DB đã commit nhưng tiến trình chết trước khi đánh dấu xong → lô chạy lại, **cộng hai lần** (`crashBetweenDatabaseCommitAndAcknowledgeCountsTwice`). Bài E7 sửa lỗi này.

Vì vậy write-behind hợp với lượt xem, "online lần cuối", số liệu thống kê. Không dùng cho tiền, đơn hàng, tồn kho.

| | Độ trễ đọc lần đầu | Độ trễ ghi | Tải ghi DB | Mất dữ liệu khi cache chết | Độ phức tạp |
| :--- | :--- | :--- | :--- | :--- | :--- |
| Cache-aside | miss: cache + DB | DB + xóa | như cũ | không | thấp |
| Read-through | như trên | tùy cách ghi | như cũ | không | thấp (có sẵn thư viện) |
| Write-through | thường hit | DB + cache | như cũ | không | vừa |
| Write-behind | thường hit | chỉ cache | giảm mạnh nhờ gom lô | **có** | cao |

### 3.4 TTL: hạn dùng và lưới an toàn

TTL làm hai việc khác nhau: giải phóng bộ nhớ, và **đặt giới hạn trên cho thời gian dữ liệu sai**. Việc thứ hai quan trọng hơn: mọi cơ chế invalidation đều có thể trượt, TTL là thứ duy nhất chắc chắn xảy ra.

**Redis xóa key hết hạn thế nào?** Hai cách cùng lúc. *Lười:* khi có lệnh chạm vào key, Redis kiểm tra hạn và xóa nếu đã quá. *Chủ động:* nhiều lần mỗi giây, Redis lấy mẫu một số key có TTL và xóa những key đã hết hạn, lặp tiếp nếu tỉ lệ hết hạn trong mẫu còn cao. Nên key hết hạn không bao giờ được trả cho client, nhưng bộ nhớ có thể chưa được trả lại ngay.

**Chọn TTL bao nhiêu?** Bắt đầu từ câu hỏi nghiệp vụ "dữ liệu này sai tối đa bao lâu thì chấp nhận được?", rồi mới kiểm tra hit-rate. Với một key được đọc đều `λ` lần/giây (đến ngẫu nhiên) và TTL `T` giây, cứ một lần miss thì có khoảng `λT` lần hit theo sau:

```text
hit-rate ≈ λT / (1 + λT)

λ = 0,5 đọc/s:  T = 60 s → 30/31 = 96,8%     T = 10 s → 5/6 = 83,3%
λ = 0,01 đọc/s: T = 60 s → 0,6/1,6 = 37,5%   ← key nguội: cache gần như vô ích
```

Hai kết luận: tăng TTL có lợi ích giảm dần, và **phân phối truy cập** (ít key nóng hay đều nhau) quyết định hit-rate nhiều hơn dung lượng cache.

**Nhìn hit-rate từ phía DB.** Tải DB tỉ lệ với *miss-rate*. Hit từ 99% xuống 98% nghe như không có gì, nhưng tải DB **tăng gấp đôi**. Luôn alert theo miss-rate hoặc số đọc DB, không theo hit-rate.

**TTL khác eviction.** TTL là hạn do bạn đặt. Eviction là Redis tự đuổi key khi chạm `maxmemory`, theo `maxmemory-policy`. Mặc định của Redis là `noeviction`: đầy thì **lệnh ghi báo lỗi OOM**. Redis dùng làm cache nên đặt `allkeys-lru` hoặc `allkeys-lfu` (cả hai là gần đúng, dựa trên lấy mẫu). Hệ quả: đừng để cache chung instance với dữ liệu không được phép mất như lock, hàng đợi, hash chờ flush của write-behind.

**Bẫy nhỏ hay gặp:** `SET key value` không kèm TTL sẽ **xóa luôn TTL cũ**, key trở thành bất tử (test `plainSetDropsExistingTtl`). Dùng `SET … PX`, hoặc `KEEPTTL` khi muốn giữ.

### 3.5 Update DB rồi xóa cache, hay xóa cache rồi update DB?

> Trả lời câu hỏi sâu số 1. **Update DB, commit, rồi xóa cache. Kèm TTL.** Phần dưới giải thích vì sao, và vì sao nó *vẫn* chưa hoàn hảo.

**Phương án A — xóa cache rồi update DB: sai dễ dàng.**

```mermaid
sequenceDiagram
    participant W as Writer
    participant R as Reader
    participant K as Cache
    participant D as DB
    W->>K: DEL
    R->>K: GET → miss
    R->>D: SELECT → giá CŨ
    R->>K: SET giá CŨ
    W->>D: UPDATE giá MỚI, COMMIT
    Note over K,D: cache = CŨ, DB = MỚI, tới hết TTL
```

Khe hở là **toàn bộ thời gian ghi DB**, và chính writer vừa tạo ra cú miss để reader rơi vào. Key càng nóng càng chắc chắn dính.

**Phương án B — update DB rồi xóa cache: sai, nhưng cần nhiều điều kiện hơn.**

```mermaid
sequenceDiagram
    participant W as Writer
    participant R as Reader
    participant K as Cache
    participant D as DB
    Note over K: key đang trống (vừa hết hạn / vừa bị xóa)
    R->>K: GET → miss
    R->>D: SELECT → giá CŨ
    Note over R: chậm lại (GC pause, mạng…)
    W->>D: UPDATE giá MỚI, COMMIT
    W->>K: DEL (không có gì để xóa)
    R->>K: SET giá CŨ
    Note over K,D: cache = CŨ, DB = MỚI, tới hết TTL
```

Cần đủ ba điều: key đang trống, reader đọc DB trước commit, **và** reader ghi cache sau lệnh xóa. Khi key đang có trong cache, reader hit và không ghi gì, nên không có race. B cũng có khoảng ngắn giữa commit và `DEL` mà reader thấy giá cũ, nhưng khoảng đó tự hết.

**Phương án C — update DB rồi ghi đè cache.** Hai writer có thể ghi DB theo thứ tự W1, W2 nhưng ghi cache theo thứ tự W2, W1 → cache giữ giá của W1. Ngoài ra còn tính và ghi những giá trị có thể không ai đọc. Xóa thì *lũy đẳng*: xóa hai lần theo thứ tự nào cũng ra kết quả "trống".

**Phương án D — ghi có điều kiện theo version.** Mỗi lần ghi DB tăng `version`. Cả reader lẫn writer chỉ được ghi cache nếu version của mình **mới hơn** bản đang có, so sánh và ghi trong một Lua script. Bản cũ tới muộn bị từ chối.

**Số đo từ `RaceStress`** (1.000 vòng; mỗi vòng 2 writer và 4 reader lao vào *cùng một key* trong 5 ms, đếm số vòng mà cache kết thúc với bản cũ hơn DB):

| Chiến lược | Cache có sẵn key | Cache trống |
| :--- | ---: | ---: |
| A. xóa cache → update DB | **540** | **618** |
| B. update DB → xóa cache | 136 | 253 |
| C. update DB → ghi cache | 3 | 8 |
| D. ghi có version | **0** | **0** |

Đọc bảng này cho đúng:
- Đây là kịch bản **cố tình cực đoan**. Tỉ lệ 13–25% của B không phải tỉ lệ ngoài đời; ở production một key hiếm khi bị ghi hai lần và đọc bốn lần trong 5 ms. Con số có nghĩa ở phép *so sánh*: A tệ hơn B 2,5–4 lần.
- Dòng "có sẵn key" của B không phải 0 vì có **hai** writer: writer thứ nhất xóa key, tạo ra miss, rồi reader rơi vào khe của writer thứ hai.
- C trông tốt hơn B, sao không khuyên dùng C? Trong bài đo này, writer của C phải đọc lại DB mất 3 ms, đúng bằng reader, nên lần ghi của nó gần như luôn đến sau và *đè lên* bản cũ. Đó là may mắn về thời gian, không phải bảo đảm: vẫn có 3 và 8 vòng sai. Nếu bạn muốn ghi cache khi ghi DB, hãy dùng D.

**Chọn thế nào trong thực tế:**

| Tình huống | Cách làm |
| :--- | :--- |
| Dữ liệu chịu được sai trong vài chục giây (đa số) | B + TTL ngắn |
| Có cột version/`updated_at` đáng tin, sai lâu là vấn đề | D + TTL |
| Không có version | **Lease**: reader miss xin token, writer xóa cả token, reader chỉ ghi được khi token còn (Facebook, *Scaling Memcache*; bài E6) |
| Nhiều nơi ghi DB, kể cả script SQL | Xóa cache từ log thay đổi của DB (CDC) hoặc [Outbox](../../distributed-systems/11-outbox-pattern/README.md) |
| Không được sai (số dư khi trừ tiền, tồn kho khi đặt) | **Không đọc cache** để ra quyết định; đọc DB trong transaction |

Bạn sẽ gặp mẹo *delayed double delete* (xóa, update DB, chờ 500 ms, xóa lại). Nó thu hẹp khe chứ không đóng khe: 500 ms là con số đoán, reader chậm hơn thế vẫn lọt.

### 3.6 Ba khe hở nữa mà sơ đồ thường bỏ qua

**1. Xóa trước khi commit.** Đặt lệnh xóa bên trong `@Transactional` là quay về phương án A: reader ở connection khác chưa thấy dữ liệu chưa commit ([DB-08](../../database/08-mvcc/README.md)), đọc giá cũ rồi nạp lại. Test `deleteInsideTransaction_readerRefillsBeforeCommit` dựng đúng kịch bản. Sửa: xóa ở `AFTER_COMMIT` như đã học ở [ARCH-03](../03-transactional-pitfalls/README.md). Với Spring Cache, `RedisCacheManager` mặc định xóa ngay; phải bật `.transactionAware()` để hoãn tới sau commit.

**2. Lệnh xóa thất bại.** DB đã commit, Redis timeout, tiến trình chết đúng lúc đó… Không thể rollback DB nữa. Các mức xử lý, từ rẻ tới đắt: TTL ngắn → thử lại vài lần → ghi "cần xóa key X" vào outbox cùng transaction → CDC.

**3. Đọc từ replica.** Sau khi xóa, reader miss và đọc DB **replica** đang trễ 200 ms → nạp lại giá cũ dù thứ tự ghi/xóa hoàn toàn đúng. Sửa: khi nạp cache thì đọc primary, hoặc dùng version ([DIST-04](../../distributed-systems/04-replication-lag/README.md)).

**Kết luận về consistency.** Cache-aside cho bạn *eventual consistency có giới hạn trên bằng TTL*. Không có thứ tự lệnh nào biến DB và Redis thành một hệ nguyên tử. Kỹ năng ở đây không phải là tìm thứ tự hoàn hảo, mà là nói được: "dữ liệu này có thể sai, trong điều kiện X, tối đa T giây, và nghiệp vụ chấp nhận điều đó".

### 3.7 Khi Redis chết hoặc treo

*Chết* thì dễ: kết nối bị từ chối ngay. *Treo* mới nguy hiểm: kết nối còn, không ai trả lời, thread của bạn đứng chờ. Timeout lệnh mặc định của Lettuce là **60 giây**. Với 200 thread Tomcat và 1.000 req/s, thread cạn sau 0,2 giây.

Hai việc bắt buộc:
- `spring.data.redis.timeout` ngắn. Lab đặt 200 ms và bắt mọi lỗi Redis ngay trong `ProductCache`.
- Hiểu cái giá còn lại. Lab đóng băng Redis: request vẫn trả về dữ liệu đúng nhưng mất **552 ms**, vì chờ timeout ở lệnh `GET`, đọc DB, rồi chờ timeout lần nữa ở `SET`. Mọi request đều trả giá đó cho tới khi có thứ gì ngắt hẳn việc gọi Redis: circuit breaker, [ARCH-09](../09-circuit-breaker-bulkhead/README.md).

Và câu hỏi về năng lực: **không có cache, DB có chịu nổi không?** Nếu DB chỉ gánh được 3.000 đọc/s mà tổng tải là 8.000, "fallback về DB" sẽ kéo sập DB. Khi đó phải giới hạn số request được đi xuống DB và chấp nhận từ chối phần còn lại.

---

## 4. Code minh họa

### 4.1 Sai

```java
@Transactional
public void changePrice(long id, long price) {
    redis.delete("product:" + id);              // ❌ xóa trước: reader nạp lại giá cũ
    repository.updatePrice(id, price);
}                                               //    commit xảy ra SAU khi hàm trả về

public Product find(long id) {
    String cached = redis.opsForValue().get("product:" + id);   // ❌ Redis lỗi → API lỗi 500
    if (cached != null) return fromJson(cached);
    Product p = repository.find(id).orElseThrow();
    redis.opsForValue().set("product:" + id, toJson(p));        // ❌ không TTL: sai là sai mãi
    return p;
}
```

### 4.2 Đúng (rút gọn từ lab)

```java
public Optional<Product> find(long id) {
    Optional<Product> cached = cache.get(id);        // lỗi Redis đã bị nuốt + đếm bên trong → coi như miss
    if (cached.isPresent()) return cached;
    Optional<Product> loaded = repository.find(id);
    loaded.ifPresent(cache::put);                    // luôn kèm TTL
    return loaded;
}

@Transactional
public boolean changePrice(long id, long newPrice) {
    boolean updated = repository.updatePrice(id, newPrice);
    if (updated) events.publishEvent(new PriceChanged(id));
    return updated;
}

@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
void evictAfterCommit(PriceChanged event) { cache.evict(event.productId()); }
```

| Dòng code | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Lỗi Redis coi như miss | Khách vẫn xem được hàng khi cache hỏng | Cache không phải nguồn sự thật |
| `AFTER_COMMIT` | Khách không bị giữ ở giá cũ sau khi admin đổi | Trước commit, connection khác chỉ thấy bản cũ |
| TTL trên mọi key | Giá sai có hạn chót | Lưới an toàn cho mọi lần invalidation trượt |
| Key có `v1` | Deploy không làm khách gặp lỗi | JSON cấu trúc cũ không bị đọc bằng class mới |

Ghi có version, trái tim của phương án D:

```lua
local current = redis.call('GET', KEYS[1])
if current and cjson.decode(current).version >= tonumber(ARGV[2]) then
    return 0                                   -- đã có bản bằng hoặc mới hơn: từ chối
end
redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
return 1
```

Phải là Lua: nếu app tự `GET`, so sánh, rồi `SET`, người khác sẽ chen vào giữa. Giới hạn của D: nếu bản mới bị evict hoặc hết hạn trước khi reader chậm ghi, bản cũ lại lọt vào. Vì vậy vẫn cần TTL.

### 4.3 Spring Cache: tiện, nhưng phải đổi mặc định

```java
@Bean
RedisCacheManager cacheManager(RedisConnectionFactory cf) {
    return RedisCacheManager.builder(cf)
            .cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                    .entryTtl(Duration.ofSeconds(60)))   // mặc định: KHÔNG có TTL
            .transactionAware()                          // mặc định: evict chạy ngay, trước commit
            .build();
}
```

`@Cacheable` chạy qua proxy, nên **gọi nội bộ `this.find()` không qua cache** ([ARCH-02](../02-bean-lifecycle-proxies/README.md)), và `@CacheEvict` gọi nội bộ thì không xóa gì. Value mặc định được serialize kiểu JDK: class phải `Serializable`, đổi class dễ làm hỏng dữ liệu cũ → cấu hình serializer JSON. Khi Redis lỗi, mặc định exception văng ra cho người gọi; muốn coi như miss thì đăng ký `CacheErrorHandler`.

### 4.4 Legacy corner (Java 7 / JBoss)

- Lettuce hiện nay cần Java 8+. Với Java 7, lựa chọn thực tế là **Jedis 2.x**: mỗi `Jedis` không thread-safe, phải lấy từ `JedisPool` và trả lại trong `finally`; luôn đặt timeout trong constructor của pool.
- Nếu không được dựng Redis: cache trong tiến trình bằng Guava (`CacheBuilder.expireAfterWrite`), bản còn hỗ trợ Java 7. Cách nó hoạt động đã đọc ở [READ-03](../../../00-foundations/code-reading/03-guava-cache-walkthrough/README.md). Chạy nhiều node thì mỗi node có bản riêng và **xóa ở node này không xóa ở node kia**, nên TTL phải ngắn.
- Không có `@TransactionalEventListener`. Với JTA, đăng ký `Synchronization` qua `TransactionSynchronizationRegistry` và xóa cache trong `afterCompletion(STATUS_COMMITTED)`. Với JDBC thuần, gọi xóa ngay sau dòng `connection.commit()`.
- Hệ cũ thường có procedure, job, hoặc người chạy SQL tay sửa thẳng bảng. App không biết để xóa cache → TTL là cơ chế chính, không phải phụ.

---

## 5. Quan sát & đo đạc

**Số đo từ `HitRateBenchmark`** (16 thread, 1.000 sản phẩm, truy cập kiểu Zipf; i5-11400H 6 core, 16 GB, Windows 11, Redis 7.4 + PostgreSQL 16 trong Docker, tất cả trên cùng một máy):

| Kịch bản | Đọc/s | p50 | p99 | Hit-rate | Đọc DB/s |
| :--- | ---: | ---: | ---: | ---: | ---: |
| không cache | 3.213 | 3,21 ms | 22,03 ms | — | 3.213 |
| cache-aside, TTL 60 s | 21.423 | 0,69 ms | 1,47 ms | 100,0% | 5 |
| TTL 1 s | 16.412 | 0,76 ms | 4,56 ms | 94,7% | 870 |
| TTL 100 ms | 7.277 | 0,98 ms | 6,89 ms | 66,1% | 2.469 |
| TTL 60 s, 1% ghi | 18.040 | 0,74 ms | 4,10 ms | 97,7% | 407 |
| TTL 60 s, 20% ghi | 4.659 | 1,11 ms | 9,09 ms | 74,2% | 1.204 |

Điều đáng rút ra:
- **p50 và p99 kể hai câu chuyện.** Hit-rate giảm từ 100% xuống 94,7%: p50 gần như đứng yên, p99 tăng gấp 3. Trên 1% request là miss thì p99 chính là độ trễ của *đường miss*.
- **TTL 1 giây đã giữ được 94,7%.** Với key nóng, TTL rất ngắn vẫn cứu DB. Đừng vội đặt TTL 1 giờ.
- **20% ghi làm cache gần như mất tác dụng**: 4.659 so với 3.213. Cache dành cho dữ liệu đọc nhiều ghi ít. (Cột đọc/s không tính lệnh ghi, và mỗi lệnh ghi cũng chiếm thời gian của thread.)
- 100% ở dòng hai là do đã làm nóng trước và đo 5 giây, ngắn hơn TTL. Production không có con số đó.

**Lệnh cần thuộc khi điều tra:**

| Muốn biết | Lệnh | Đọc thế nào |
| :--- | :--- | :--- |
| Hit-rate toàn instance | `INFO stats` | `keyspace_hits / (keyspace_hits + keyspace_misses)` |
| Có đang đuổi key không | `INFO stats` → `evicted_keys` | tăng liên tục = thiếu bộ nhớ |
| Key này còn hạn không | `TTL key` | `-1` = không có TTL (đáng ngờ), `-2` = không tồn tại |
| Lệnh nào chậm | `SLOWLOG GET 10` | thời gian *thực thi*, không gồm mạng và chờ |
| Độ trễ nhìn từ client | `redis-cli --latency` | cao mà SLOWLOG trống → mạng hoặc máy |
| Key nào to | `redis-cli --bigkeys` | dùng `SCAN`, an toàn hơn `KEYS` |
| Bộ nhớ | `INFO memory` | `used_memory` so với `maxmemory` |

⚠️ `MONITOR` in mọi lệnh và làm giảm throughput rõ rệt; chỉ bật vài giây khi thật cần.

**Metric nên có ở ứng dụng:** hit / miss / error theo *từng loại* cache (hit-rate gộp che mất loại đang hỏng), độ trễ gọi Redis, số đọc DB trên đường miss.

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Cache trong tiến trình (Caffeine) | nhanh nhất, không qua mạng | mỗi node một bản, khó xóa đồng loạt | dữ liệu nhỏ, gần như tĩnh |
| Redis | dùng chung mọi node, sống qua deploy | thêm một hệ phải vận hành, tốn round-trip | nhiều node, dữ liệu lớn |
| Hai tầng (Caffeine + Redis) | giảm tải cho key nóng | hai lớp có thể cùng sai | key cực nóng, chịu được vài giây cũ |
| Xóa khi ghi | đơn giản, lũy đẳng | lần đọc sau miss | mặc định |
| Ghi có version | đóng race | cần cột version + Lua | sai lâu gây thiệt hại |
| Chỉ dùng TTL, không xóa | cực đơn giản | luôn cũ tới T giây | dữ liệu tham khảo, nơi ghi không kiểm soát được |

**Chưa nên thêm cache khi:** query chậm vì thiếu index (sửa index trước, [DB-06](../../database/06-explain-analyze-planner/README.md)); tỉ lệ ghi cao; mỗi request một key khác nhau; dữ liệu dùng để ra quyết định cần chính xác. Bức tranh nhiều lớp (trình duyệt, CDN, server) đã có ở [caching-layered-strategy.md](../../system-design/caching-layered-strategy.md).

**Quy trình 6 bước khi được giao "thêm cache cho API này":**
1. Đo trước: query nào chậm, bao nhiêu req/s, tỉ lệ đọc/ghi.
2. Thử sửa gốc: index, bỏ N+1, giảm cột.
3. Hỏi nghiệp vụ: "sai tối đa bao lâu?" → đó là trần của TTL.
4. Liệt kê **mọi** nơi ghi vào dữ liệu này, kể cả job và script → chọn cách invalidation.
5. Quyết định khi Redis chết: DB chịu nổi không, giới hạn thế nào.
6. Đặt metric hit/miss/error rồi mới bật.

---

## 7. Cạm bẫy production

1. **Key không có TTL** — dữ liệu sai sống mãi, bộ nhớ chỉ tăng → TTL bắt buộc ở lớp truy cập cache; quét `TTL` = `-1` định kỳ. Nhớ `RedisCacheManager` mặc định không có TTL.
2. **Xóa cache trong transaction** — thỉnh thoảng còn giá cũ, không tái hiện được ở máy dev → `AFTER_COMMIT` hoặc `.transactionAware()`.
3. **Có đường ghi không đi qua service** — batch SQL, công cụ admin khác, procedure → liệt kê mọi writer; CDC hoặc TTL ngắn.
4. **Timeout mặc định 60 giây** — Redis treo kéo sập API → timeout vài trăm ms, bắt lỗi, circuit breaker.
5. **`KEYS`, `FLUSHALL`, key khổng lồ** — mọi client khựng cùng lúc → `SCAN`, `UNLINK`; chặn lệnh nguy hiểm bằng ACL.
6. **`noeviction` + cache đầy** — mọi lệnh ghi lỗi OOM, hit-rate tụt dần → đặt `maxmemory-policy`, alert theo bộ nhớ.
7. **Deploy đổi class, cache còn JSON cũ** — lỗi deserialize hàng loạt → version trong key, coi lỗi parse là miss.
8. **Key thiếu chiều** — quên `tenantId`, ngôn ngữ, quyền trong key → người này thấy dữ liệu người kia. Đây là lỗi **bảo mật**, không chỉ là lỗi cache.
9. **Cache chung Redis với lock/hàng đợi** — eviction đuổi mất lock → tách instance.

---

## 8. Liên hệ thực tế công việc

- Tìm một `Map` static dùng làm cache trong codebase: có giới hạn kích thước không? Có hạn dùng không? Hai node có thấy cùng dữ liệu không?
- Chọn một bảng danh mục hay được đọc. Liệt kê mọi nơi `UPDATE` bảng đó (code, job, procedure, script tay). Danh sách này quyết định bạn được dùng chiến lược nào.
- Với một cache đang có, trả lời: "sai tối đa bao lâu, và ai đã đồng ý?". Nếu không ai biết, đó là việc cần làm tuần này.
- Kiểm tra timeout của mọi client gọi ra ngoài, không chỉ Redis. Còn giá trị mặc định là còn rủi ro.

---

## 9. Self-check — Explain-back

1. Redis chạy lệnh trên một thread mà vẫn phục vụ được rất nhiều client. Vì sao? Và khi nào chính điều đó trở thành vấn đề?
2. Vẽ khe hở của "xóa cache rồi update DB" và của "update DB rồi xóa cache". Vì sao khe thứ hai khó xảy ra hơn?
3. So sánh bốn chiến lược theo hai câu: ai ghi DB, và mất gì khi cache chết. Cho một ví dụ dữ liệu hợp với write-behind, một ví dụ không.
4. TTL và eviction khác nhau thế nào? Vì sao vẫn cần TTL khi đã xóa cache đúng cách?
5. Redis treo nhưng không đóng kết nối. Chuyện gì xảy ra với API ở cấu hình mặc định? Bạn sửa những gì, và cái giá còn lại là gì?

---

## 10. Cheatsheet 1 trang

- **Đọc:** GET → miss → SELECT → `SET … PX ttl`. **Ghi:** UPDATE → COMMIT → DEL. Mọi key có TTL.
- **Vì sao xóa, không ghi đè:** xóa lũy đẳng; ghi đè phụ thuộc thứ tự. Muốn ghi đè → so version trong Lua.
- **Khe còn lại của B:** key trống + reader đọc trước commit + ghi sau DEL. Vá bằng version hoặc lease; giới hạn bằng TTL.
- **Single-thread:** lệnh nguyên tử; `GET`+`SET` thì không; O(N) chặn mọi người; round-trip mới đắt → pipeline/`MGET`.
- **Chiến lược:** cache-aside (mặc định) · read-through (gom logic nạp) · write-through (đọc ngay sau ghi) · write-behind (gộp ghi, **có thể mất**).
- **Số học:** hit ≈ λT/(1+λT) · tải DB ∝ miss-rate · 99% → 98% = gấp đôi tải DB.
- **Redis cho cache:** `maxmemory` + `allkeys-lru`/`lfu`; tách khỏi lock/queue.
- **Redis chết:** timeout ngắn, lỗi = miss, circuit breaker, biết DB chịu được bao nhiêu.
- **Spring Cache:** đặt `entryTtl`, `transactionAware()`, serializer JSON, `CacheErrorHandler`; nhớ self-invocation.

---

## 11. Tài liệu tham khảo

- Redis docs — [FAQ (single-thread, CPU không phải nút cổ chai)](https://redis.io/docs/latest/develop/get-started/faq/), [Data types](https://redis.io/docs/latest/develop/data-types/), [Pipelining](https://redis.io/docs/latest/develop/use/pipelining/), [EXPIRE (xóa lười và chủ động)](https://redis.io/docs/latest/commands/expire/), [Key eviction](https://redis.io/docs/latest/develop/reference/eviction/), [Scripting with Lua](https://redis.io/docs/latest/develop/interact/programmability/eval-intro/) — cho §3.1, §3.2, §3.4.
- Nishtala et al. — [Scaling Memcache at Facebook](https://www.usenix.org/conference/nsdi13/technical-sessions/presentation/nishtala) (NSDI 2013), mục *Leases* — §3.5 và E6.
- Microsoft — [Cache-Aside pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/cache-aside) — thứ tự cập nhật kho dữ liệu trước rồi mới xóa cache.
- Spring — [Cache abstraction](https://docs.spring.io/spring-framework/reference/integration/cache.html), [Spring Data Redis: Redis Cache](https://docs.spring.io/spring-data/redis/reference/redis/redis-cache.html) — §4.3.
- Michael Nygard — *Release It!* (2nd ed.), phần stability patterns — §3.7.
- Trong repo: thẻ ôn nhanh [PAT-11 Cache-Aside](../../patterns/cache-aside.md), [PAT-12 Write-Through](../../patterns/write-through-cache.md), [PAT-13 Write-Behind](../../patterns/write-behind-cache.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
