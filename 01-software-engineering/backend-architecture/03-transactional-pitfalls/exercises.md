# ARCH-03 · Bài tập — @Transactional: proxy & cạm bẫy

> Làm theo thứ tự. **Đừng mở [`solutions.md`](./solutions.md) trước khi tự làm xong.**
> Mỗi bài ghi rõ: Mục tiêu · Đầu vào · Yêu cầu · Tiêu chí đạt.

---

## Level 1 — Hiểu khái niệm

### E1. Có transaction không?
- **Mục tiêu:** nhận diện mọi trường hợp `@Transactional` không được áp.
- **Đầu vào:** trong một bean Spring Boot 3:
  ```java
  @Service
  public class InvoiceService {
      public void a() { this.b(); }
      @Transactional public void b() { ... }
      @Transactional private void c() { ... }
      @Transactional public final void d() { ... }
      @Transactional protected void e() { ... }
      @PostConstruct void init() { b(); }
      @Transactional public void f() { CompletableFuture.runAsync(() -> repo.save(x)); }
  }
  ```
- **Yêu cầu:** với mỗi trường hợp — controller gọi `a()`; một bean khác gọi `c()` (qua reflection-free cách hợp lệ nào đó, nếu có), `d()`, `e()`; Spring gọi `init()`; controller gọi `f()` — `repo.save` có chạy trong transaction không? Vì sao?
- **Tiêu chí đạt:** đúng cả 6 trường hợp, mỗi cái một lý do.

### E2. Commit hay rollback?
- **Mục tiêu:** thuộc rollback rules.
- **Đầu vào:** method `@Transactional` insert một dòng rồi:
  1. ném `IllegalArgumentException`
  2. ném `IOException`
  3. ném `IOException`, có `rollbackFor = Exception.class`
  4. ném `OutOfMemoryError`
  5. bắt `DataIntegrityViolationException` bên trong và return bình thường
  6. ném `BusinessRuleException extends RuntimeException`, có `noRollbackFor = BusinessRuleException.class`
- **Yêu cầu:** commit hay rollback, cho từng trường hợp.
- **Tiêu chí đạt:** 6/6.

### E3. Propagation
- **Mục tiêu:** dự đoán dữ liệu còn lại.
- **Đầu vào:** `outer()` (`REQUIRED`) insert A, gọi `inner()` ở **bean khác**, rồi ném `RuntimeException`. `inner()` insert B.
- **Yêu cầu:** A và B còn không, khi `inner` là: `REQUIRED`; `REQUIRES_NEW`; `NESTED`; `NOT_SUPPORTED`; `MANDATORY`. Thêm: nếu `inner` (REQUIRED) ném exception và `outer` bắt nó rồi return bình thường thì sao?
- **Tiêu chí đạt:** đúng cả 6, giải thích `UnexpectedRollbackException`.

### E4. Tính connection bằng Little
- **Mục tiêu:** định lượng hậu quả của HTTP trong transaction.
- **Đầu vào:** 120 req/s; mỗi request: SQL 6ms, gọi đối tác p50 = 250ms, p99 = 2s; pool 20.
- **Yêu cầu:** (a) số connection bận trung bình khi HTTP **ngoài** transaction; (b) khi **trong** transaction (dùng p50); (c) điều gì xảy ra khi đối tác chậm lên p50 = 2s; (d) với `REQUIRES_NEW` thêm một audit 3ms mỗi request (HTTP ngoài), cần bao nhiêu connection *đồng thời* tối thiểu để tránh pool deadlock khi có 20 request song song?
- **Tiêu chí đạt:** số đúng; (c) nêu ảnh hưởng lên các API khác dùng chung pool.

---

## Level 2 — Áp dụng

### E5. Chạy lab và dự đoán
- **Mục tiêu:** kiểm chứng từng cạm bẫy.
- **Đầu vào:** [lab/](./lab/README.md).
- **Yêu cầu:**
  1. Trước khi chạy `TransactionalPitfallsTest`, ghi dự đoán cho từng assert (bao nhiêu dòng còn lại).
  2. Chạy `TxLabRunner` với đối tác 300ms. **Trước khi chạy** với `-Dlab.partnerLatencyMs=100` và `=200`, tính bằng tay số request thành công khi HTTP trong transaction (pool 2, timeout 250ms, 8 request).
  3. Khởi động app bằng `SpringApplicationBuilder` (như `TxLabRunner.start()`, vì `ApplicationContextRunner` không cấu hình logging) với thêm property `logging.level.org.springframework.jdbc.support.JdbcTransactionManager=DEBUG`, gọi `CheckoutService.checkoutAndFail`. Chỉ ra dòng `Suspending current transaction, creating new transaction` và hai connection khác nhau (`conn0`, `conn1`).
- **Tiêu chí đạt:** dự đoán 100ms và 200ms đúng (giải thích bằng các "lượt" 2 connection).

### E6. Tái cấu trúc luồng thanh toán
- **Mục tiêu:** sửa đúng cạm bẫy HTTP-trong-transaction.
- **Đầu vào:** `PaymentService.payInsideTransaction` trong lab.
- **Yêu cầu:** viết `payWithPendingState(id)`: transaction 1 ghi `PENDING`; gọi đối tác ngoài transaction; transaction 2 ghi `PAID` hoặc `FAILED`. Thêm test: (a) 8 request đồng thời đều thành công với pool 2; (b) khi đối tác ném exception, đơn ở trạng thái `FAILED` (không mất, không kẹt `PENDING`). Câu hỏi: nếu process chết **giữa** bước 2 và 3, đơn ở trạng thái nào và ai xử lý?
- **Tiêu chí đạt:** test xanh; trả lời có cơ chế đối soát.

### E7. Email chỉ sau commit
- **Mục tiêu:** dùng `@TransactionalEventListener`.
- **Đầu vào:** method `place()` lưu đơn rồi gửi email xác nhận; đôi khi exception xảy ra sau khi gửi email.
- **Yêu cầu:** chuyển việc gửi email sang listener `AFTER_COMMIT`. Viết test: đơn thành công → 1 email; đơn rollback → 0 email. Nếu listener `AFTER_COMMIT` cần ghi DB thì sao (gợi ý: transaction đã commit; cần `REQUIRES_NEW`)?
- **Tiêu chí đạt:** test xanh; trả lời phần ghi DB trong listener.

---

## Level 3 — Tình huống thực tế

### E8. "Toàn hệ thống timeout lúc 20:00"
- **Mục tiêu:** điều tra sự cố pool cạn do transaction dài.
- **Đầu vào:**
  - 20:00 mỗi tối chạy chiến dịch gửi voucher. Từ 20:01: mọi API (kể cả `/health/readiness`) timeout 30s, lỗi `HikariPool-1 - Connection is not available, request timed out after 30000ms`.
  - Metric: `hikaricp_connections_active = 10` (= max), `pending` 300+; CPU app 8%, CPU PostgreSQL 5%.
  - `pg_stat_activity`: 10 session `idle in transaction`, `xact_start` cách đây 25–40 giây, query cuối: `UPDATE customer SET voucher_sent = true WHERE id = $1`.
  - Code:
    ```java
    @Transactional
    public void sendVoucher(long customerId) {
        Customer c = repo.findById(customerId).orElseThrow();
        c.setVoucherSent(true);
        repo.save(c);
        smsGateway.send(c.getPhone(), voucherText(c));   // HTTP, timeout 30s; nhà mạng đang chậm
    }
    ```
    Job gọi `sendVoucher` cho 50.000 khách bằng thread pool 32 thread.
- **Yêu cầu:**
  1. Giải thích chuỗi nhân quả từ "nhà mạng chậm" tới "`/health/readiness` timeout". Dùng Little.
  2. Vì sao `pg_stat_activity` cho thấy `idle in transaction` mà không phải `active`?
  3. Ngoài pool cạn, còn hậu quả dữ liệu nào? (gợi ý: SMS thành công nhưng transaction rollback, và ngược lại)
  4. Thiết kế lại: cách gửi, bảo đảm không gửi trùng, tách tài nguyên để job không giết API.
- **Tiêu chí đạt:** chuỗi nhân quả có số; thiết kế có transaction ngắn/outbox, idempotency, bulkhead (pool riêng hoặc giới hạn concurrency của job).

---

## 🏆 Challenge (tùy chọn)

- Thêm vào lab một test tái hiện **pool deadlock do `REQUIRES_NEW`**: pool 2, 2 thread đồng thời gọi một method `REQUIRED` giữ connection rồi gọi `auditRequiresNew` (bean khác). Dùng `CountDownLatch` để cả hai cùng giữ connection trước khi gọi bên trong. Chứng minh cả hai timeout. Sửa bằng pool 4 hoặc bỏ `REQUIRES_NEW`.
- Chạy `TransactionalPitfallsTest.pitfall4` với PostgreSQL thật (Testcontainers, [CQ-08](../../code-quality/08-testcontainers/README.md)) và chứng minh `cannot execute INSERT in a read-only transaction`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
