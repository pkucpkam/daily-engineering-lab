# CONC-03 · Bài tập — CAS, Atomic* & LongAdder

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc CAS ở mức CPU, Lock-free vs Wait-free, `LongAdder`, ABA & `AtomicReference` | 5 | 25' |
| 🟡 L2 — Apply | Chạy JMH 1/8/32 thread, tái hiện ABA trên Treiber stack & cài CAS Snapshot Cache | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Rate-Limiter CAS tính trùng thưởng & API Metric Counter nghẽn CPU 32-core | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao không thể dùng `LongAdder` thay `AtomicLong` để sinh số thứ tự hóa đơn?
Một dev mới đọc benchmark thấy `LongAdder` nhanh gấp 11 lần `AtomicLong` ở 32 thread nên đề xuất thay `AtomicLong invoiceSeq` bằng `LongAdder`:
```java
long nextInvoiceNo() {
    invoiceSeq.increment();
    return invoiceSeq.sum();
}
```
Chỉ ra **lỗi nghiêm trọng** trong đoạn code trên (hai request hoàn toàn có thể nhận trùng số hóa đơn hoặc bị nhảy cóc!).

---

### E2. Tại sao ở `1` thread `AtomicLong` lại nhanh hơn `LongAdder`, nhưng ở `32` thread `LongAdder` lại thắng áp đảo?
Dựa vào cấu trúc `Striped64` (`base`, `Cell[]`, `@Contended`, `ThreadLocalRandom` probe) và giao thức cache MESI/RFO ở CPU, giải thích đồng thời cả **hai chiều**: vì sao `1` thread `AtomicLong` thắng và vì sao `32` thread `LongAdder` thắng gấp `~11x`.

---

### E3. Bắt bug side-effect trong vòng lặp CAS `getAndUpdate`
Đoạn code dưới đây dùng để nâng hạng thành viên VIP bằng CAS:
```java
AtomicReference<MemberState> stateRef = ...;

MemberState promoteToVip(String userId) {
    return stateRef.updateAndGet(prev -> {
        voucherService.issueWelcomeGift(userId); // (1)
        return new MemberState(prev.tier() + 1, true);
    });
}
```
Phân tích điều gì xảy ra nếu 2 request cùng lúc gọi `promoteToVip("U123")`, và sửa lại cho đúng.

---

### E4. Khi nào ABA problem thực sự xuất hiện trong JVM (dù Java có Garbage Collector)?
Nhiều lập trình viên nói: *"Java có GC nên địa chỉ vùng nhớ không bị cấp phát lại tức thì giống `malloc/free` của C, vậy nên Java miễn nhiễm với ABA"*. Câu nói này **Đúng một phần nhưng Sai chết người ở trường hợp nào**? Nêu ít nhất **2 tình huống** ABA xảy ra ngay trên Java thuần.

---

### E5. Đọc hiểu sự khác nhau giữa `AtomicStampedReference` và `AtomicMarkableReference`
Khi thiết kế một lock-free queue/list cần gắn cờ "đã bị xóa logic" lên node trước khi tháo con trỏ vật lý, bạn nên chọn `AtomicStampedReference` hay `AtomicMarkableReference`? Và khi nào buộc phải dùng `AtomicStampedReference`?

---

## 🟡 L2 — Apply

### E6. Thực nghiệm JMH `AtomicLong` vs `LongAdder` vs `synchronized` ở 1 / 8 / 32 thread
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem `CounterJmhBenchmark.java` và `CasLabRunner.java` trong `./lab/`, chạy `mvn -o -B exec:java`. Quan sát cả giá trị **Throughput (`ops/us`)** lẫn **số retry** trong `CasSpinCounter` của phần `[1]`.

</details>

1. Trước khi chạy lab, ghi dự đoán của bạn vào `my-notes.md` cho tỷ lệ nhanh/chậm giữa `AtomicLong`, `LongAdder`, `synchronized` tại **1 thread** và **32 thread**.
2. Chạy `mvn -o -B exec:java`, đối chiếu với dự đoán của bạn.
3. Giải thích vì sao tỷ lệ retry ở `CasSpinCounter` (8 threads x 50,000 = `400,000` lần cộng) lại vọt lên tới **hơn `600,000` lượt CAS thất bại** (~1.5 retry mỗi lần tăng thành công).

---

### E7. Tái hiện & vá lỗi ABA trên Treiber Stack tái sử dụng Node
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `CasCounterAndStackDemo.java` xem hàm `runAbaComparison()`. Để ý chuỗi sự kiện: `naiveA` được `pop`, rồi `naiveB` bị `pop`, rồi chính instance `naiveA` được `push` lại mà quên trường hợp Thread 1 vẫn đang giữ cặp `(oldHead=naiveA, newHead=naiveB)`.

</details>

1. Đọc kỹ `NaiveTreiberStack` và vẽ sơ đồ timeline `T1` vs `T2` giải thích vì sao `naive.snapshotValues()` sau khi `pop()` 1 lần nữa đáng lẽ phải rỗng `[]` nhưng lại cho kết quả `[B]`.
2. Tự cài đặt thêm phương thức `AtomicStampedReference.attemptStamp(...)` hoặc thay đổi thứ tự `push` 3 node `C -> B -> A` để tự kiểm chứng bằng unit test rằng `StampedTreiberStack` không bao giờ mất node `C` hay hồi sinh `B`.

---

### E8. Cài đặt Immutable Configuration Registry bằng `AtomicReference` (không lock đọc)
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [AtomicReferenceCacheAndCasRetry.java](./lab/solutions/AtomicReferenceCacheAndCasRetry.java). Đảm bảo object snapshot là Java `record` có `List.copyOf(...)` trong compact constructor để người đọc nhận được view bất biến.

</details>

Viết class `AtomicReferenceCacheAndCasRetry` quản lý bảng danh sách payment gateway (`version`, `baseFeeBps`, `activeGateways`) sao cho:
1. Reader đọc cấu hình `snapshot()` **100% wait-free** không cần bất kỳ `synchronized` hay lock nào.
2. Cho phép `8` thread đồng thời gọi `addGatewaySafely(gateway)` mà **không bao giờ bị mất gateway** do ghi đè (*lost update*).
3. Đếm tổng số lần lambda trong `updateAndGet` bị gọi lại do CAS retry và chứng minh `snapshot().activeGateways()` cuối cùng chứa đủ toàn bộ gateway đã thêm.

---

## 🔴 L3 — Deep

### E9. Ticket Production: API đếm metric nghẽn CPU & vòng lặp trừ ngân sách khuyến mãi bị lỗi âm tiền
Bạn nhận được 2 sự cố cùng một sáng trên hệ thống thanh toán (chạy **JDK 17** trên server 16 vCPU, 1 phần module legacy vẫn dùng mẫu tương thích **Java 7**):

**Triệu chứng A (Service Gateway — 32 worker threads):**
Sau khi thêm bộ đếm tổng request và độ trễ bằng 4 biến `AtomicLong`, **CPU system/kernel + L1/L2 cache miss tăng vọt**, p99 latency của endpoint đơn giản tăng thêm `4 ms` mỗi lần tải đạt 15k RPS. Trong Java Flight Recorder thấy điểm nóng nằm ngay lệnh ghi `AtomicLong.addAndGet`.

**Triệu chứng B (Promotion Service — Wallet Coupon):**
Code hiện tại dùng CAS spin-loop để trừ ngân sách chiến dịch `AtomicLong remainingBudget` nhưng lại kèm thêm lời gọi `notifyPartnerWebhook(txId)` hoặc làm sai thao tác kiểm tra:
```java
// Code lỗi hiện tại:
long after = remainingBudget.addAndGet(-amount);
if (after < 0) {
    remainingBudget.addAndGet(amount); // "hoàn lại nếu âm"
    throw new BudgetExceededException();
}
auditLog.recordDeduction(txId, amount);
```
Thi thoảng khi 10 khách hàng thanh toán cùng tích tắc lúc ngân sách còn `50.000đ` (mỗi người mua `40.000đ`):
- Khách A trừ trước $\to$ `10.000đ`.
- Khách B trừ tiếp $\to$ `-30.000đ` $\to$ đang định cộng hoàn `40.000đ` lại thì...
- Khách C cũng nhảy vào đọc lúc đó còn `10.000đ` hoặc `-30.000đ` và **báo lỗi sai cho khách D đáng lẽ mua được gói `10.000đ`**!

**Yêu cầu:**
1. Giải thích nguyên nhân gốc rễ phần cứng của **Triệu chứng A** và đề xuất phương án sửa (kèm giải pháp tương đương nếu module đó còn chạy ở **Java 7**).
2. Chứng minh bằng ví dụ xen kẽ 3 thread (*race condition*) vì sao kiểu *"cộng/trừ trước rồi hoàn lại sau"* của **Triệu chứng B** là sai lầm, và viết lại hàm `tryReserveBudget(long amount)` **chính xác 100% không bao giờ để ngân sách âm hoặc từ chối oan**.
3. Ghi rõ khi nào cần ghi `auditLog` để tránh bắn trùng khi CAS retry.

<details><summary>💡 Hint</summary>

- **Triệu chứng A:** Cache line ping-pong trên single `AtomicLong` $\to$ chuyển toàn bộ metric đếm tổng sang **`LongAdder`** (hoặc sharded padded array trên Java 7). Chú ý nếu cần đếm số đang xử lý đồng thời (tăng + giảm) hay latency max thì xử lý ra sao.
- **Triệu chứng B:** Không bao giờ dùng `addAndGet(-amount)` rồi rollback! Phải dùng **CAS loop kiểm tra trước điều kiện `current < amount`**: đọc `current`, nếu `< amount` trả `false` ngay; nếu đủ thì `compareAndSet(current, current - amount)`.

</details>
