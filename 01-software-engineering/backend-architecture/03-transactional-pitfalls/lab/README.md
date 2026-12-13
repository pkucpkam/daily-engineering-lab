# ARCH-03 · Lab — Bộ test chứng minh từng cạm bẫy @Transactional

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* (1) self-invocation để lại dữ liệu sau exception; (2) checked exception làm transaction **commit**; (3) `REQUIRES_NEW` sống sót khi ngoài rollback, và bắt lỗi của method `REQUIRED` bên trong dẫn tới `UnexpectedRollbackException`; (4) `readOnly` không chặn ghi trên H2; (5) gọi HTTP trong transaction với pool 2 connection: **2/8** request thành công, tách ra ngoài: **8/8**.
> **Thời lượng:** ~60 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Dùng Spring Boot 3.5.4 (auto-config DataSource Hikari, `JdbcTemplate`, `JdbcTransactionManager`, proxy CGLIB) với H2 in-memory — không cần Docker. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml
├── src/main/java/lab/architecture/tx/
│   ├── TxLabApp.java              # @SpringBootConfiguration + @EnableAutoConfiguration + TxConfig
│   ├── TxConfig.java              # khai báo bean lab
│   ├── OrderRepository.java       # JdbcTemplate: bảng orders, audit
│   ├── OrderService.java          # cạm bẫy 1 (self-invocation), 2 (checked exception)
│   ├── AuditService.java          # REQUIRED / REQUIRES_NEW / REQUIRED + throw
│   ├── CheckoutService.java       # cạm bẫy 3a, 3b (propagation)
│   ├── ReportService.java         # cạm bẫy 4 (readOnly)
│   ├── PaymentService.java        # cạm bẫy 5: HTTP trong vs ngoài transaction
│   ├── PartnerClient.java         # "HTTP" giả lập bằng park(latency)
│   └── TxLabRunner.java           # đo pool cạn: 8 request, pool 2, timeout 250ms
├── src/test/java/lab/architecture/tx/
│   ├── TransactionalPitfallsTest.java   # 6 test
│   └── HttpInsideTransactionTest.java   # 1 test
└── solutions/lab/architecture/tx/solutions/
    ├── PendingStateSolutionTest.java    # E6
    └── AfterCommitSolutionTest.java     # E7
```

## 2. Chạy

```bash
mvn -B verify                                          # 9 test (~15 giây)
mvn -B -q -DskipTests verify exec:java                 # đối tác 300ms
mvn -B -q exec:java -Dlab.partnerLatencyMs=100         # đối tác 100ms
```

PowerShell: `mvn -B -q exec:java "-Dlab.partnerLatencyMs=100"`.

## 3. Các bước thí nghiệm

### Bước 1 — Self-invocation và checked exception
- Đọc `OrderService`. **Dự đoán** số dòng `orders` còn lại sau `placeOrderViaThis`, `saveThenFail`, `saveThenDeclined`, `saveThenDeclinedRollback`.
- `mvn -B test -Dtest=TransactionalPitfallsTest` — đọc `pitfall1`, `pitfall2`.

### Bước 2 — Propagation
- Đọc `CheckoutService` + `AuditService`. **Dự đoán** cho `checkoutAndFail`: dòng audit nào còn? Cho `checkoutSwallowingInnerFailure`: exception gì, đơn còn không?
- Đọc `pitfall3a`, `pitfall3b`. Làm E5.3 để thấy `conn0`/`conn1` trong log.

### Bước 3 — readOnly
- **Dự đoán:** ghi trong `@Transactional(readOnly = true)` có thành công không? Đọc `pitfall4` và ghi chú về PostgreSQL.

### Bước 4 — HTTP trong transaction
- **Tính bằng tay trước** (bài E5): pool 2, timeout 250ms, 8 request đồng thời, đối tác 300 / 200 / 100ms → bao nhiêu thành công khi HTTP ở trong transaction?
- Chạy `exec:java` với ba giá trị.

## 4. Kết quả của bạn

| Đối tác | Trong transaction (ok/lỗi) | Ngoài transaction (ok/lỗi, thời gian) |
| ---: | :--- | :--- |
| 300ms | | |
| 200ms | | |
| 100ms | | |

> Số tham khảo của người soạn (JDK 21.0.10, Spring Boot 3.5.4, Windows 11):
>
> ```text
> mvn -B verify → Tests run: 9, Failures: 0
>
> == Pool 2 connection, connectionTimeout 250ms, đối tác 300ms, 8 request đồng thời
> gọi HTTP TRONG transaction   ok=2  lỗi=6  thời gian= 336ms
> gọi HTTP NGOÀI transaction   ok=8  lỗi=0  thời gian= 309ms
> (200ms)  TRONG ok=4 lỗi=4 (454ms) · NGOÀI ok=8 lỗi=0 (220ms)
> (100ms)  TRONG ok=6 lỗi=2 (339ms) · NGOÀI ok=8 lỗi=0 (105ms)
> ```

## 5. Giải thích kết quả

- **Self-invocation:** `placeOrderViaThis` không có transaction; `this.saveThenFail` không qua proxy → `INSERT` chạy auto-commit → còn 1 dòng dù exception.
- **Checked exception:** `PaymentDeclinedException` không phải `RuntimeException` → interceptor **commit**. `rollbackFor = Exception.class` đổi hành vi.
- **3a:** `auditRequiresNew` tạm dừng transaction ngoài, lấy connection thứ hai, commit riêng → sống sót. `auditRequired` tham gia transaction ngoài → mất cùng.
- **3b:** exception đi qua proxy của `auditAndFail` → transaction chung bị đánh dấu rollback-only. `checkoutSwallowingInnerFailure` nuốt lỗi và return → commit bị từ chối → `UnexpectedRollbackException`, đơn cũng mất.
- **readOnly:** cờ được đặt (`isCurrentTransactionReadOnly() = true`) nhưng H2 bỏ qua `Connection.setReadOnly(true)`. Trên PostgreSQL cùng code sẽ lỗi.
- **HTTP trong transaction:** mỗi transaction giữ connection ≈ thời gian đối tác. 2 connection phục vụ theo "lượt"; lượt k chờ ≈ k × latency; vượt 250ms → `SQLTransientConnectionException`. Tách HTTP ra ngoài: mỗi transaction chỉ giữ connection vài ms → 8 request xong trong ≈ 1 × latency.

## 6. Biến thể để tự khám phá

- Đổi `spring.datasource.hikari.maximum-pool-size` trong `TxLabRunner.start()` thành 8: kết quả "trong transaction" thế nào? Rồi 32 request với pool 8?
- Thêm `spring.datasource.hikari.leak-detection-threshold=200` (Hikari có ngưỡng tối thiểu 2000ms cho leak detection — thử 2000 với đối tác 2500ms): log cảnh báo nói gì, stack trace trỏ vào đâu?
- Đổi `PartnerClient` để ném exception sau 100ms trong `payInsideTransaction`: dòng `PENDING` có còn không? So với `payOutsideTransaction`.

## 7. Dọn dẹp

```bash
mvn -q clean
```
