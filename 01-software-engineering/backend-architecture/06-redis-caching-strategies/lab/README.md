# ARCH-06 · Lab — Cache-aside, race giữa cache và DB, write-behind

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* cache giảm bao nhiêu tải DB, bốn kịch bản làm cache giữ dữ liệu cũ, và API sống sót khi Redis treo.
> **Thời lượng:** 2–3 giờ, chia nhiều buổi được · **Cấp:** L2
>
> **Trạng thái kiểm chứng:** `mvn verify` (21 test), `HitRateBenchmark` và `RaceStress` đã chạy thật; số tham khảo ở mục 4.
> ⚠️ `RedisModelLab` và API ở bước 1 (`spring-boot:run` + `curl`) **mới compile, chưa chạy thử**. Gặp lỗi thì dùng quy trình ở mục 6.

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `mvn -v` (xem dòng *Java version*, không chỉ `java -version`) |
| Maven | 3.9+ | `mvn -v` |
| Docker | 24+, đang chạy | `docker info` |

## 1. Cấu trúc và thứ tự nên đọc

```text
lab/
├── docker-compose.yml               # Redis 7.4 (256 MB, allkeys-lru) + PostgreSQL 16
├── pom.xml
├── src/main/java/lab/architecture/caching/
│   ├── Product.java                 # ① có version
│   ├── ProductRepository.java       # ② nguồn sự thật, đếm số lần đọc
│   ├── ProductCache.java            # ③ ★ nơi duy nhất chạm Redis: TTL, bắt lỗi, putIfNewer (Lua)
│   ├── ProductService.java          # ④ ★ cache-aside, xóa sau commit
│   ├── WriteStrategy.java           # ⑤ ★ bốn cách phối hợp ghi
│   ├── ViewCounter.java             # ⑥ write-behind (có bug chủ đích cho E7)
│   ├── CacheStats, PriceChanged, ProductController, DataSeeder, LabContext, CachingLabApplication
│   ├── HitRateBenchmark.java        # đo hit-rate, latency
│   ├── RaceStress.java              # đếm số lần cache kết thúc với dữ liệu cũ
│   └── RedisModelLab.java           # round-trip, INCR, KEYS chặn mọi client
├── src/test/java/…                  # CacheAsideTest, ConsistencyRaceTest, WriteBehindTest, SpringCacheDefaultsTest
└── solutions/…                      # ❌ đừng mở trước: lời giải E6, E7
```

## 2. Chạy

```bash
mvn -B verify                    # test tự dựng container riêng, không cần compose

docker compose up -d --wait      # cho các bước dưới
mvn -q spring-boot:run           # API ở http://localhost:8080
mvn -q compile exec:java         # HitRateBenchmark (~1 phút)
mvn -q compile exec:java "-Dexec.mainClass=lab.architecture.caching.RaceStress"      # ~2 phút
mvn -q compile exec:java "-Dexec.mainClass=lab.architecture.caching.RedisModelLab"
```

Lần chạy đầu nạp 1 triệu dòng review nên chậm hơn. `RedisModelLab` **xóa sạch** Redis của lab.

## 3. Các bước thí nghiệm

### Bước 1 — Nhìn cache-aside bằng mắt
```bash
curl localhost:8080/products/1        # miss
curl localhost:8080/products/1        # hit
curl localhost:8080/cache-stats
docker compose exec redis redis-cli GET product:v1:1
docker compose exec redis redis-cli TTL product:v1:1
curl -X PUT localhost:8080/products/1/price -H "Content-Type: application/json" -d "{\"price\": 5000}"
docker compose exec redis redis-cli EXISTS product:v1:1
```
- **Dự đoán:** sau hai lần đọc, `dbReads` là mấy? Sau PUT, `EXISTS` trả gì?
- Trong Windows PowerShell 5.1, `curl` là bí danh của lệnh khác: gõ `curl.exe`, hoặc dùng Git Bash.

### Bước 2 — Hit-rate và latency
- **Dự đoán** cột trống ở mục 4, đặc biệt TTL 1 giây: 50%, 80% hay hơn 90%? Rồi chạy `HitRateBenchmark`.
- So p50 và p99 giữa TTL 60s và TTL 1s. Cái nào đổi nhiều? Vì sao?

### Bước 3 — Bốn kịch bản sai
- Đọc `ConsistencyRaceTest` như đọc kịch bản: mỗi dòng ghi rõ R (reader) hay W (writer). Tự vẽ sơ đồ trước khi xem §3.5.
- **Dự đoán** thứ tự từ tệ nhất tới tốt nhất của bốn chiến lược, rồi chạy `RaceStress`.

### Bước 4 — Single-thread
- **Dự đoán:** 50 thread cùng "GET, cộng 1, SET" tổng 10.000 lần ra bao nhiêu? PING của client khác mất bao lâu khi có người chạy `KEYS` trên 1 triệu key?
- Chạy `RedisModelLab`, sau đó `docker compose exec redis redis-cli SLOWLOG GET 3`.

### Bước 5 — Redis treo
- Bật API, chạy `docker compose pause redis`, gọi `curl -w "%{time_total}\n" localhost:8080/products/2` vài lần, rồi `docker compose unpause redis`.
- **Dự đoán** thời gian phản hồi trước khi chạy. Vì sao nó gần với *hai* lần timeout?

## 4. Kết quả của bạn

| Kịch bản | Dự đoán hit-rate | Đọc/s | p50 | p99 | Hit-rate | Đọc DB/s |
| :--- | :---: | ---: | ---: | ---: | ---: | ---: |
| không cache | — | | | | — | |
| TTL 60 s | | | | | | |
| TTL 1 s | | | | | | |
| TTL 100 ms | | | | | | |
| TTL 60 s, 1% ghi | | | | | | |
| TTL 60 s, 20% ghi | | | | | | |

| Chiến lược ghi | Dự đoán hạng | Cũ (có sẵn key) | Cũ (key trống) |
| :--- | :---: | ---: | ---: |
| xóa cache → update DB | | | |
| update DB → xóa cache | | | |
| update DB → ghi cache | | | |
| ghi có version | | | |

<details><summary>Số tham khảo của người soạn (mở sau khi đã có số của mình)</summary>

Máy: i5-11400H 6 core/12 thread, 16 GB, Windows 11, JDK 21.0.10, Docker 29.4, Redis 7.4.12, PostgreSQL 16.13; chạy một lần, client và server cùng máy.

```text
mvn -B verify → Tests run: 21, Failures: 0
read while Redis frozen: 552 ms

scenario                          req/s    p50 ms    p99 ms  hit-rate  DB read/s
no cache                           3213      3.21     22.03      0.0%       3213
cache-aside, TTL 60s              21423      0.69      1.47    100.0%          5
cache-aside, TTL 1s               16412      0.76      4.56     94.7%        870
cache-aside, TTL 100ms             7277      0.98      6.89     66.1%       2469
TTL 60s, 1% write                 18040      0.74      4.10     97.7%        407
TTL 60s, 20% write                 4659      1.11      9.09     74.2%       1204

strategy (1000 rounds)          stale, warm cache  stale, cold cache
UPDATE_DB_THEN_SET_CACHE                        3                  8
DELETE_CACHE_THEN_UPDATE_DB                   540                618
UPDATE_DB_THEN_DELETE_CACHE                   136                253
VERSIONED_SET                                   0                  0
```

`RedisModelLab`: chưa chạy nên không có số tham khảo. Số của bạn là số đầu tiên.
</details>

## 5. Giải thích kết quả

- **Không cache, p50 khoảng 3 ms:** câu aggregate đọc 1.000 dòng review nằm rải trên 1.000 page (`EXPLAIN (ANALYZE, BUFFERS)` cho thấy `Heap Blocks: exact=1000`). Tất cả đã nằm trong RAM của PostgreSQL mà vẫn tốn chừng đó.
- **p50 khi hit là 0,7 ms** dù Redis chạy lệnh chỉ mất micro giây: phần lớn là đường mạng qua lớp ảo hóa của Docker và 16 thread tranh CPU.
- **20% ghi:** mỗi lần ghi xóa một key, Zipf khiến key nóng bị xóa nhiều nhất, và chính nó là key hay được đọc nhất.
- **RaceStress:** cách đọc bảng, và vì sao "update DB → ghi cache" trông tốt hơn thực chất, ở [README §3.5](../README.md#35-update-db-rồi-xóa-cache-hay-xóa-cache-rồi-update-db).

## 6. Khi gặp lỗi — quy trình tự gỡ

1. Đọc dòng `Caused by:` **cuối cùng**, không phải dòng đầu.
2. Viết một câu giả thuyết. Tìm *một* lệnh có thể bác bỏ nó.
3. Mỗi lần chỉ đổi một thứ.
4. Quá 20 phút mới mở bảng dưới.

<details><summary>Các lỗi dễ gặp và hướng kiểm tra</summary>

| Triệu chứng | Kiểm tra | Nguyên nhân thường gặp |
| :--- | :--- | :--- |
| `release version 21 not supported` | `mvn -v` | `JAVA_HOME` trỏ JDK cũ, dù `java -version` đúng |
| `Could not find a valid Docker environment` | `docker info` | Docker Desktop chưa chạy; hoặc Testcontainers quá cũ so với Docker |
| `Connection to localhost:5432 refused` | `docker compose ps` | chưa `compose up`, hoặc container chưa healthy |
| `password authentication failed for user "lab"` | `netstat -ano \| findstr 5432` | có PostgreSQL khác trên máy đang giữ port 5432 |
| `Bind for 0.0.0.0:6379 failed` | `docker ps` | Redis khác đang chạy; đổi port ở compose **và** `application.properties` |
| Chạy được nhưng `errors` trong `/cache-stats` tăng | log WARN của `ProductCache` | Redis chưa chạy: API vẫn trả lời, đúng thiết kế |
| Unknown lifecycle phase `.mainClass=…` | — | PowerShell tách tham số `-D`; bọc cả tham số trong dấu ngoặc kép |
| Tiếng Việt thành `?` | `chcp` | `chcp 65001` |

</details>

## 7. Biến thể để tự khám phá

- Bỏ TTL trong `ProductCache.put`: test nào đỏ? Sự cố nào ở E9 trở nên có thể?
- Đổi `AFTER_COMMIT` thành `BEFORE_COMMIT`: test hiện có còn xanh không? Nếu còn, viết test bắt được lỗi này.
- Giảm `maxmemory` xuống `2mb`, đổi policy thành `noeviction`, gọi nhiều sản phẩm khác nhau: xem log và `/cache-stats`.
- Đổi phân phối Zipf thành đều nhau trong `nextId`: hit-rate với TTL 1 giây thay đổi thế nào? Đối chiếu công thức §3.4.

## 8. Dọn dẹp

```bash
docker compose down -v
mvn -q clean
```
