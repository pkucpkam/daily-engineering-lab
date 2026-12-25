---
id: ARCH-07
title: "Cache stampede, hot key, penetration, avalanche"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# ARCH-07 · Cache stampede, hot key, penetration, avalanche

> **TL;DR** — Bốn sự cố khác nhau nhưng cùng một hậu quả: request đi xuyên qua cache và dồn vào DB.
> - **Stampede:** một key nóng hết hạn, hàng nghìn request cùng miss và cùng nạp lại. Chữa: single-flight, làm mới sớm.
> - **Avalanche:** rất nhiều key hết hạn cùng lúc, hoặc Redis chết. Chữa: TTL jitter, giới hạn tải xuống DB.
> - **Penetration:** hỏi dữ liệu không tồn tại, cache không bao giờ có gì để trả. Chữa: cache kết quả rỗng, Bloom filter, validate id.
> - **Hot key:** một key nhận quá nhiều request so với sức của một node Redis. Chữa: cache trong tiến trình, nhân bản key.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-06](../06-redis-caching-strategies/README.md) |

**Phạm vi bắt buộc**
- thundering herd
- mutex/single-flight
- probabilistic early expiration
- hot key
- cache penetration (bloom filter, cache null)
- avalanche (TTL jitter)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- 1 key hết hạn đúng lúc 5.000 req/s thì sao? → §3.1, §3.2
- Bloom filter chống penetration thế nào? → §3.4

**Ý tưởng lab / demo**
- Tái hiện stampede bằng k6, sửa bằng single-flight + jitter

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

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | tính được số query trùng khi biết QPS và thời gian nạp |
| 2 (60') | §3.3–§3.5 | E3, E4 | nói được sự cố nào chữa bằng thuốc nào, và thuốc nào *không* có tác dụng |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8 | tự viết lại `SingleFlight` không nhìn tài liệu |

**Hướng tiếp cận:** khi DB bị dồn tải, hỏi ba câu để phân loại: *bao nhiêu key khác nhau* đang miss? Chúng *có tồn tại* trong DB không? Điểm nghẽn là *DB hay Redis*? Ba câu trả lời chỉ ra đúng một trong bốn sự cố.

## 1. Vấn đề: tại sao phải biết cái này?

Trang chủ đọc key `home:banner`, 5.000 req/s, TTL 60 giây. Nạp lại key mất 200 ms vì câu query nặng. Hit-rate đo được là 99,9%, dashboard xanh. Nhưng mỗi phút một lần, DB vọt lên 100% CPU trong vài giây, và một ngày đẹp trời nó không hồi lại nữa.

Phép tính giải thích: trong 200 ms đang nạp lại, có `5.000 × 0,2 = 1.000` request đến, tất cả đều thấy cache trống và **tất cả đều chạy câu query nặng đó**. DB nhận 1.000 bản sao của cùng một câu. Càng tải thì query càng chậm, cửa sổ càng dài, số bản sao càng nhiều. Đó là vòng phản hồi dương, và là lý do hệ thống không tự hồi.

Hit-rate trung bình che mất chuyện này vì nó tính trên cả phút.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ: quán cà phê hết sữa.** Một khách gọi latte, nhân viên thấy hết sữa và chạy đi mua. Trong lúc đó 50 khách nữa cũng gọi latte. Quán dở: 50 nhân viên cùng chạy đi mua sữa. Quán tốt: một người đi, những người khác *chờ* (single-flight). Quán tốt hơn: thấy sữa sắp hết thì một người đi mua trước (làm mới sớm), khách không phải chờ.

```mermaid
flowchart TB
    A{"DB bị dồn tải.<br/>Bao nhiêu key đang miss?"}
    A -->|Một, rất nóng| S["STAMPEDE<br/>single-flight, làm mới sớm"]
    A -->|Rất nhiều cùng lúc| V["AVALANCHE<br/>TTL jitter, giới hạn tải DB"]
    A -->|Nhiều, và không có trong DB| P["PENETRATION<br/>cache rỗng, Bloom, validate"]
    A -->|Không miss, nhưng một node Redis quá tải| H["HOT KEY<br/>cache cục bộ, nhân bản key"]
```

**Chỗ ẩn dụ không còn đúng:** nhân viên đi mua sữa có thể *không bao giờ quay lại* (tiến trình chết khi đang giữ quyền nạp). Hệ thống phải có hạn chờ và người thay thế.

## 3. Cơ chế bên trong

### 3.1 Một key hết hạn đúng lúc 5.000 req/s thì sao?

```mermaid
sequenceDiagram
    participant R1 as Request 1
    participant R2 as Request 2…1000
    participant K as Redis
    participant D as DB
    Note over K: t=0: key hết hạn
    R1->>K: GET → miss
    R1->>D: query 200 ms
    R2->>K: GET → miss (key vẫn trống)
    R2->>D: 999 query giống hệt
    D-->>R1: kết quả
    R1->>K: SET
    Note over D: vẫn phải chạy nốt 999 query thừa
```

Số query trùng ≈ `QPS của key × thời gian nạp lại`. Hai cách giảm: làm cửa sổ ngắn lại (query nhanh hơn), hoặc bảo đảm chỉ một người nạp. Lưu ý connection pool: nếu pool có 20 connection thì chỉ 20 query chạy cùng lúc, 980 request còn lại xếp hàng chờ *connection*. DB có thể sống, nhưng thread của app cạn và **mọi API khác dùng chung pool cũng chết theo**.

### 3.2 Bốn cách chống stampede

**(a) Single-flight trong một tiến trình.** Người đầu tiên miss đăng ký "tôi đang nạp key này", người sau thấy thì chờ kết quả của người đó. Với `N` instance thì DB nhận tối đa `N` query thay vì hàng nghìn. Thường thế là đủ: 10 instance → 10 query. Caffeine `LoadingCache` và `@Cacheable(sync = true)` làm việc này trong từng tiến trình.

**(b) Khóa phân tán.** Dùng `SET lock:key token NX PX 5000`, chỉ người thắng mới nạp. Đúng một query cho cả cụm, đổi lại phải trả lời: người thua làm gì? Ba lựa chọn: chờ rồi đọc lại cache, trả bản cũ, hoặc trả lỗi. Khóa phải có hạn (người giữ chết thì sao) và khi mở khóa phải kiểm tra đúng token của mình (kẻo xóa khóa của người khác). Khóa hết hạn sớm chỉ gây thêm một query, không sai dữ liệu, nên ở đây khóa đơn giản là chấp nhận được. Trường hợp cần khóa để *đúng* thì khác hẳn: [DIST-14](../../distributed-systems/14-distributed-lock-fencing/README.md).

**(c) Hạn mềm và hạn cứng (stale-while-revalidate).** Lưu kèm `softExpireAt` trong value, còn TTL Redis dài hơn. Quá hạn mềm: **trả ngay bản cũ**, đồng thời một người nạp lại ở nền. Không ai phải chờ. Giá: chấp nhận dữ liệu cũ thêm một chút.

**(d) Hết hạn sớm theo xác suất (XFetch).** Không cần khóa. Mỗi lần đọc, request tự tung xúc xắc xem có nên nạp sớm không:

```text
nạp lại nếu:  now − delta × beta × ln(random(0,1)) ≥ expiry
```

`delta` là thời gian nạp lần trước, `beta` thường bằng 1. Vì `ln` của số trong (0,1) là số âm, vế trái là "bây giờ cộng thêm một khoảng ngẫu nhiên". Càng gần hạn, và nạp càng lâu, thì xác suất càng cao. Với key nóng, gần như chắc chắn có ai đó nạp xong *trước* khi key hết hạn. Với key nguội, có thể không ai đọc kịp, nhưng key nguội thì không gây stampede.

| Cách | Số query mỗi lần hết hạn | Người dùng phải chờ? | Độ phức tạp |
| :--- | :--- | :--- | :--- |
| không làm gì | QPS × thời gian nạp | có, tất cả | — |
| single-flight | ≤ số instance | có, một lần nạp | thấp |
| khóa phân tán | 1 | tùy cách xử lý người thua | vừa |
| hạn mềm + nền | 1 mỗi instance (hoặc 1 nếu kèm khóa) | không | vừa |
| XFetch | thường 1–vài | không | thấp, khó giải thích cho người sau |

### 3.3 Avalanche: cả rừng cùng đổ

Job lúc 02:00 nạp sẵn 100.000 key, tất cả TTL 1 giờ. 03:00 cả 100.000 key cùng biến mất. Single-flight **không cứu được**, vì đây là 100.000 key *khác nhau*, mỗi key một lần nạp hợp lệ.

Chữa bằng cách rải thời điểm hết hạn: `ttl = base + random(0, base × 0,2)`. Với base 1 giờ, 100.000 lần nạp trải trong 12 phút, tức khoảng 140 lần/giây thay vì dồn vào một giây.

Dạng nặng hơn là Redis mất hẳn (restart không có dữ liệu, `FLUSHALL`). Jitter vô dụng. Khi đó cần **giới hạn số request được xuống DB** (bulkhead, [ARCH-09](../09-circuit-breaker-bulkhead/README.md)), phần vượt quá trả bản dự phòng hoặc 503. Thà phục vụ được 30% còn hơn 0%.

### 3.4 Penetration và Bloom filter

`GET /products/99999999` không có trong DB. Cache-aside không lưu gì, nên lần sau lại hỏi DB. Một script quét id ngẫu nhiên là đủ biến cache thành vô dụng.

**Lớp 1: validate.** Id sai định dạng hoặc ngoài khoảng → 400, không chạm gì cả. Rẻ nhất.

**Lớp 2: cache kết quả rỗng.** Lưu một dấu hiệu "không có" với TTL ngắn (30–60 giây). Hai lưu ý: khi tạo mới bản ghi phải xóa dấu đó, và kẻ tấn công dùng id *luôn khác nhau* sẽ làm đầy Redis bằng các dấu rỗng.

**Lớp 3: Bloom filter.** Cấu trúc trả lời "phần tử này có thể có, hay chắc chắn không có?" với rất ít bộ nhớ.

Cách hoạt động: một mảng `m` bit ban đầu toàn 0, và `k` hàm băm. Thêm phần tử: băm ra `k` vị trí, bật các bit đó thành 1. Kiểm tra: băm ra `k` vị trí, **có bit nào bằng 0 thì chắc chắn chưa từng thêm** (nếu đã thêm thì bit đó phải là 1). Tất cả bằng 1 thì *có thể* đã thêm, cũng có thể các bit đó do phần tử khác bật.

```text
Số bit mỗi phần tử:  m/n = −ln(p) / (ln 2)²      p = tỉ lệ báo nhầm
Số hàm băm tối ưu:   k = (m/n) × ln 2

p = 1%:  m/n ≈ 9,6 bit,  k ≈ 7
10 triệu sản phẩm → 96 triệu bit ≈ 12 MB
```

Áp vào penetration: nạp mọi id hợp lệ vào filter. Request hỏi id lạ → 99% bị chặn ngay, 1% lọt xuống DB, và như vậy không sao. Báo nhầm chỉ gây thêm một query, *không bao giờ* từ chối id hợp lệ.

Giới hạn: Bloom filter chuẩn **không xóa được** phần tử (tắt một bit có thể làm hỏng phần tử khác), và id mới tạo phải được thêm vào filter **trước** khi khách có thể đọc nó, nếu không sẽ bị trả 404 oan. Phải dựng lại định kỳ.

### 3.5 Hot key: cache không miss mà vẫn chết

Redis Cluster chia key theo slot, nên thêm node giúp khi tải trải đều. Nhưng một key nằm trên đúng một node. Key của người nổi tiếng nhận 200.000 req/s thì node đó nghẽn, các node khác rảnh.

- **Cache trong tiến trình** với TTL 1–2 giây ở trước Redis. 20 instance, TTL 1 giây → Redis chỉ nhận khoảng 20 req/s cho key đó. Hiệu quả nhất.
- **Nhân bản key:** ghi `key:0` tới `key:9`, đọc ngẫu nhiên một bản. Tải chia 10, đổi lại ghi/xóa phải làm 10 lần.
- **Đọc từ replica:** chấp nhận trễ.

**Phát hiện:** `redis-cli --hotkeys` (cần policy LFU), hoặc đếm ở phía app bằng cách lấy mẫu 1% request. Value lớn làm hot key tệ hơn: 200 KB × 5.000 req/s ≈ 1 GB/s băng thông.

## 4. Code minh họa

### 4.1 Sai
```java
Product p = cache.get(id);
if (p == null) {
    p = repository.find(id);                  // ❌ 1.000 thread cùng tới đây
    cache.put(id, p, Duration.ofHours(1));    // ❌ TTL cố định; p == null thì lần sau hỏi lại DB
}
```

### 4.2 Đúng: single-flight
```java
public final class SingleFlight<K, V> {
    private final ConcurrentHashMap<K, CompletableFuture<V>> inFlight = new ConcurrentHashMap<>();

    public V load(K key, Supplier<V> loader) {
        CompletableFuture<V> mine = new CompletableFuture<>();
        CompletableFuture<V> existing = inFlight.putIfAbsent(key, mine); // nguyên tử: đúng một người thắng
        if (existing != null) {
            return existing.join();       // người sau chờ kết quả của người đầu
        }
        try {
            V value = loader.get();
            mine.complete(value);
            return value;
        } catch (RuntimeException e) {
            mine.completeExceptionally(e); // không báo lỗi thì người chờ treo mãi
            throw e;
        } finally {
            inFlight.remove(key, mine);    // gỡ SAU khi có kết quả; quên dòng này = kết quả đóng băng mãi
        }
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Người sau chờ, không tự nạp | trang chủ chậm 200 ms một lần tốt hơn cả site sập | DB nhận 1 query thay vì 1.000 |
| Lỗi truyền cho mọi người chờ | mọi người nhận lỗi ngay thay vì xoay vòng | tránh treo thread |
| Loader ghi cache *trước* khi gỡ khỏi map | — | request đến ngay sau đó phải thấy cache đã đầy |

Trong loader, hãy **đọc lại cache một lần** trước khi query. Một request có thể đã miss trước khi người khác nạp xong, rồi mới tới `putIfAbsent` sau khi map đã được gỡ.

### 4.3 TTL jitter và cache rỗng
```java
Duration jittered(Duration base) {
    long extra = ThreadLocalRandom.current().nextLong(base.toMillis() / 5 + 1); // rải trong 0–20%
    return base.plusMillis(extra);
}
```

### 4.4 Legacy corner (Java 7)
- Không có `CompletableFuture`: dùng `FutureTask` với `ConcurrentHashMap.putIfAbsent`, đúng mẫu *Memoizer* trong *Java Concurrency in Practice*.
- Guava `CacheBuilder.build(CacheLoader)` đã có sẵn single-flight cho mỗi key; `refreshAfterWrite` cho hiệu ứng hạn mềm.
- Trên JBoss chạy 4 node thì "tối đa 4 query mỗi lần hết hạn" gần như luôn chấp nhận được. Đừng dựng khóa phân tán khi chưa cần.

## 5. Quan sát & đo đạc

| Dấu hiệu | Gợi ý sự cố |
| :--- | :--- |
| DB vọt đều đặn, chu kỳ đúng bằng một TTL | stampede hoặc avalanche |
| `pg_stat_activity` có hàng chục dòng **cùng một câu, cùng tham số** | stampede |
| Cùng một câu, tham số khác nhau, vọt một lần | avalanche |
| Query trả 0 dòng tăng mạnh; tỉ lệ 404 tăng | penetration |
| DB bình thường, một node Redis 100% CPU | hot key hoặc lệnh O(N) |

```sql
SELECT left(query, 80) AS q, count(*) FROM pg_stat_activity
WHERE state = 'active' GROUP BY 1 ORDER BY 2 DESC;
```
Ở phía app, đo ba thứ: số lần nạp theo loại key, số request *đang chờ* single-flight, và thời gian nạp.

## 6. Trade-offs & khi nào KHÔNG dùng

| Kỹ thuật | Được | Mất | Dùng khi |
| :--- | :--- | :--- | :--- |
| Single-flight cục bộ | đơn giản, không phụ thuộc gì | mỗi instance một query | mặc định |
| Khóa phân tán | đúng một query | thêm vòng gọi Redis, xử lý khóa mồ côi | nạp cực đắt (vài giây) và nhiều instance |
| Hạn mềm | không ai chờ | dữ liệu cũ lâu hơn | trang chủ, danh sách, cấu hình |
| Bloom filter | chặn id lạ rất rẻ | phải đồng bộ filter với DB | không gian id lớn và có người quét |

**Không cần gì cả** khi `QPS của key × thời gian nạp < 2`: key được đọc 10 lần/giây và nạp mất 5 ms thì trung bình 0,05 request trùng.

## 7. Cạm bẫy production
1. **Single-flight không có hạn chờ** — loader treo, mọi thread chờ cùng treo → đặt timeout cho lần nạp và cho người chờ.
2. **Khóa không có TTL** — tiến trình chết khi giữ khóa, key không bao giờ được nạp lại → luôn `NX PX`.
3. **Cache lỗi tạm thời như "không tồn tại"** — DB timeout một lần, cả nghìn khách thấy 404 trong 60 giây → chỉ cache rỗng khi DB *trả lời* là không có.
4. **Job warm-up đặt TTL giống nhau** — tạo ra avalanche đúng giờ → jitter ở lớp cache, không để từng nơi tự nhớ.
5. **Xóa key nóng khi có ghi** — mỗi lần admin sửa giá là một stampede → single-flight, hoặc ghi thẳng bản mới có version ([ARCH-06 §3.5](../06-redis-caching-strategies/README.md)).
6. **Deploy đồng loạt** — cache cục bộ của mọi instance cùng trống → rolling deploy.

## 8. Liên hệ thực tế công việc
- Lấy 5 key được đọc nhiều nhất, tính `QPS × thời gian nạp`. Key nào ra hơn 10?
- Tìm mọi nơi đặt TTL là hằng số trong job chạy theo giờ.
- Thử gọi API với một id không tồn tại 10 lần, đếm số query xuống DB.

## 9. Self-check — Explain-back
1. Key 5.000 req/s, nạp mất 200 ms: chuyện gì xảy ra lúc hết hạn, với con số? Vì sao nó có thể không tự hồi?
2. Vì sao single-flight chữa được stampede mà không chữa được avalanche?
3. Giải thích Bloom filter cho đồng nghiệp: vì sao "không có" là chắc chắn còn "có" thì không?
4. Hạn mềm khác TTL thường ở đâu? Người dùng được gì, mất gì?
5. Redis Cluster 10 node, một key nóng. Vì sao thêm node không giúp? Làm gì?

## 10. Cheatsheet 1 trang
- Query trùng ≈ QPS × thời gian nạp.
- Stampede → single-flight / hạn mềm / XFetch. Avalanche → jitter + bulkhead. Penetration → validate + cache rỗng + Bloom. Hot key → cache cục bộ TTL 1 giây.
- XFetch: `now − delta·β·ln(rand) ≥ expiry`.
- Bloom: 1% nhầm ≈ 9,6 bit/phần tử, 7 hàm băm; không xóa được; không báo thiếu.
- Khóa nạp: `SET k token NX PX`, mở bằng Lua so token.

## 11. Tài liệu tham khảo
- Vattani, Chierichetti, Lowenstein — *Optimal Probabilistic Cache Stampede Prevention* (VLDB 2015): công thức XFetch.
- Nishtala et al. — [Scaling Memcache at Facebook](https://www.usenix.org/conference/nsdi13/technical-sessions/presentation/nishtala): lease chống thundering herd.
- [Redis — Distributed locks](https://redis.io/docs/latest/develop/use/patterns/distributed-locks/): mẫu `SET NX PX` và mở khóa bằng token.
- [Caffeine wiki — Refresh](https://github.com/ben-manes/caffeine/wiki/Refresh).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
