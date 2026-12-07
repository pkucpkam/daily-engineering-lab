# INC-05 · Lab — Thread pool starvation

> `quote-service`: controller chạy trên pool `quote-worker` (8 thread, đã prestart), fan-out 3 lời gọi downstream 50ms. Thêm thí nghiệm `commonPool` bị chiếm bởi lời gọi chặn. Java 21 thuần, không cần DB.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh
├── src/main/java/lab/incident/starvation/QuoteApp.java          # buildQuote (v6.0) / buildQuoteBulkhead (sửa), commonPool()
└── src/test/java/lab/incident/starvation/StarvationIncidentTest.java   # 4 test
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --threadDump=target/thread-dump.txt"
mvn -o -B -q exec:java "-Dexec.args=--mode=fixed"
```

## Số tham khảo của người soạn

`i5-11400H (12 logical CPU) / Windows 11 / JDK 21.0.10`, 2026-12-07 — `Tests run: 4, Failures: 0`.

| Đồng thời | buggy ok/timeout/p99 | fixed ok/timeout/p99 |
| ---: | :--- | :--- |
| 1 | 1/0/53ms | 1/0/57ms |
| 4 | 4/0/184ms | 4/0/60ms |
| 8 | **0/8** | 8/0/59ms |
| 16 | **0/16** | 16/0/123ms |

commonPool (parallelism 11): `parallelStream` 63ms bình thường → **322ms** khi 11 lời gọi chặn 2s nằm trong `runAsync()` mặc định → 61ms khi chúng chạy trên executor riêng.

> 💡 Lần đầu viết lab, pool tạo thread **dần dần** khi có task (`newFixedThreadPool` không prestart) nên task con chiếm được thread mới và 8 request đồng thời vẫn chạy được (620ms). Server chạy lâu luôn có đủ thread → lab gọi `prestartAllCoreThreads()` để tái hiện đúng trạng thái đó. Bài học: test "khởi động lạnh" có thể che lỗi starvation.

## Biến thể

- Pool 8, thêm `.orTimeout(300, MILLISECONDS)` vào 3 future con trong `buildQuote` — kết quả ở mức 8 đồng thời?
- Đổi `quotePool` sang `Executors.newVirtualThreadPerTaskExecutor()` — còn kẹt không?
- Fan-out 3 với pool 8: viết công thức ngưỡng kẹt hoàn toàn và ngưỡng bắt đầu chậm.
