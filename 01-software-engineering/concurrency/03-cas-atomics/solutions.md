# CONC-03 · Đáp án — CAS, Atomic* & LongAdder

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
`LongAdder` **KHÔNG đảm bảo tính nguyên tử (atomicity) giữa lệnh `increment()` và lệnh `sum()`, cũng không tuyến tính hóa (linearizable)!**

Hai lỗi nghiêm trọng xảy ra ngay lập tức:
1. **Trùng số hóa đơn (*Duplicate IDs*):** Thread A gọi `increment()`, giá trị tổng lên `100`. Chưa kịp gọi `sum()`, Thread B cũng gọi `increment()` lên `101`. Sau đó cả Thread A và Thread B cùng gọi `invoiceSeq.sum()` $\implies$ **cả hai đều nhận được số `101`**!
2. **Đọc tổng không nhất quán giữa chừng (*Inconsistent Snapshot*):** `sum()` duyệt tuần tự `base` rồi từng `Cell[i]`. Trong lúc nó đang đi qua mảng, Thread khác vừa cộng vào `Cell[0]` (đã cộng rồi, bị bỏ sót) hoặc cộng vào `Cell[3]` (sắp cộng, bị tính sớm).

**Quy tắc:** Sinh mã tuần tự / sequence ID bắt buộc dùng **`AtomicLong.incrementAndGet()`** (`1` lệnh tăng và trả giá trị nguyên tử)! `LongAdder` chỉ dùng cho metric/counter thống kê.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án (đối chiếu với JMH đo thật `197.17` vs `112.55` ở 1 thread; `79.14` vs `889.77` ở 32 threads):**
1. **Ở 1 thread (`AtomicLong` thắng `1.75x`):**
   - `AtomicLong.incrementAndGet()` biên dịch thẳng thành một lệnh đơn gọn nhẹ (`LOCK XADD` hoặc CAS trên đúng biến `value`), không rẽ nhánh kiểm tra mảng `cells` hay tính `ThreadLocalRandom` probe.
   - `LongAdder` vẫn phải kiểm tra nhánh `cells != null` và chi phí điều phối của lớp `Striped64`, nên có overhead nhẹ hơn ở 1 thread duy nhất.
2. **Ở 8–32 threads (`LongAdder` thắng `~10–11.2x`):**
   - `AtomicLong` ép tất cả 32 thread giành quyền sở hữu **1 cache line 64-byte duy nhất**, tạo bão thông điệp RFO (*Read For Ownership*) trong giao thức MESI giữa L1/L2 cache các core CPU $\to$ tốc độ tụt thảm hại từ `197` xuống `79 ops/us`.
   - `LongAdder` phát hiện contention và trải đều thread sang nhiều đối tượng **`Cell`** được đánh dấu **`@Contended`** (đệm cache line chống *False Sharing*). Mỗi core chỉ ghi vào cache line L1 riêng của nó không va chạm ai, đạt **`889.77 ops/us`**.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Lỗi:** Nếu 2 thread cùng gọi `updateAndGet`, cả hai đọc cùng `prev`, cùng gọi `voucherService.issueWelcomeGift("U123")` **TRƯỚC** khi thực hiện `compareAndSet`. Thread 1 CAS thành công; Thread 2 CAS thất bại $\to$ vòng lặp `updateAndGet` chạy lại lambda thêm lần nữa $\to$ **phát hành tới 2–3 voucher trùng cho cùng 1 user!**
2. **Cách sửa:** Lambda truyền vào `updateAndGet` phải hoàn toàn thuần khiết (chỉ tính `MemberState` mới, kiểm tra cờ đã nâng hạng chưa). Dùng `getAndUpdate` hoặc `AtomicBoolean` để đảm bảo chỉ **duy nhất 1 thread chuyển trạng thái từ `false -> true`**, rồi **bên ngoài CAS** mới gọi side-effect:
```java
MemberState before = stateRef.getAndUpdate(prev ->
        prev.isVip() ? prev : new MemberState(prev.tier() + 1, true));
if (!before.isVip()) {
    voucherService.issueWelcomeGift(userId); // Chỉ duy nhất 1 thread thắng chuyển cờ mới phát quà!
}
```
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
GC chỉ giúp địa chỉ object `new Node()` **không bị tái sử dụng khi vẫn còn Thread khác đang cầm tham chiếu tới node đó**. Nhưng Java **KHÔNG miễn nhiễm với ABA** trong các trường hợp thực tế sau:
1. **Object Pool / Node Recycling (Treiber Stack, Lock-Free Queue dùng pool tránh áp lực GC):** Node vừa bị pop được đưa về pool rồi push lại đầu danh sách $\to$ địa chỉ tham chiếu giống hệt nhau (`oldHead == A`) dù `A.next` đã bị sửa đổi hoặc nút giữa `B` đã biến mất! (Đã tái hiện trực tiếp trong `CasCounterAndStackDemo`!)
2. **Giá trị nguyên thủy (`AtomicInteger` / `AtomicLong`):** Các biến trạng thái có miền giá trị nhỏ quay vòng (`state: IDLE(0) -> BUSY(1) -> IDLE(0)`), hoặc chỉ số index trong **Ring Buffer** quay hết vòng mảng (`idx = 0 -> 1 -> ... -> 0`). Thread ngủ quên dậy thấy `state == IDLE` hay `idx == 0` tưởng là chu kỳ cũ dù thực chất hệ thống đã xoay cả vòng mới!
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Khi chỉ cần **đánh dấu xóa logic 1-bit** (*logical deletion* trên lock-free linked list trước khi tháo pointer vật lý): dùng **`AtomicMarkableReference<Node>`** (`(Node ref, boolean mark)`). Nó chỉ cần đúng `1` bit cờ `deleted` để ngăn thread khác chèn thêm node mới vào sau một node đang sắp bị cắt khỏi danh sách.
- Khi cần chống **ABA nhiều chu kỳ** (object được lấy ra rồi nhét lại vào cấu trúc nhiều lần): buộc phải dùng **`AtomicStampedReference<V>`** với **`int stamp` tăng đơn điệu (`stamp + 1`)** mỗi lần thay đổi, vì 1 bit `true/false` bản thân nó cũng có thể bị lật qua lật lại (`false -> true -> false`) tạo ra ABA lại nếu tái sử dụng node nhiều lần!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Đáp án:**
- Tại **1 thread:** `AtomicLong` (`197.17 ops/us`) > `LongAdder` (`112.55 ops/us`) > `synchronized` (`54.11 ops/us`).
- Tại **8 threads:** `LongAdder` (`779.66 ops/us`) > `AtomicLong` (`79.57 ops/us`) > `synchronized` (`44.61 ops/us`).
- Tại **32 threads:** `LongAdder` (`889.77 ops/us`) > `AtomicLong` (`79.14 ops/us`) > `synchronized` (`47.47 ops/us`).
- **Vì sao có `610,360` retry ở `CasSpinCounter` (8 threads x 50,000 = `400,000` thành công):** Khi cả 8 core cùng đọc chung một `value = k` ở thời điểm $t$, cả 8 core đều chuẩn bị `next = k + 1` và đồng loạt bắn CAS; **duy nhất 1 core thắng**, còn **7 core kia thất bại** và phải quay lại đọc giá trị mới để lặp tiếp! Tổng số lần thất bại vì thế dễ dàng vượt quá tổng số lần thành công (`~1.5x` trở lên ở 8 thread).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Timeline hỏng của `NaiveTreiberStack`:**
   - Ban đầu stack là `top -> [A] -> [B] -> null`.
   - `T1` bắt đầu `pop()`: đọc `oldHead = A`, đọc `newHead = A.next = B`, rồi dừng ngay trước lệnh `head.compareAndSet(A, B)`.
   - `T2` chạy hoàn chỉnh: `pop()` lấy `A` $\to$ `pop()` lấy `B` (lúc này stack rỗng!) $\to$ `push(A)` trả lại chính object `A` (gán `A.next = null`). Stack thực tế chỉ còn `[A]`.
   - `T1` tỉnh dậy chạy `head.compareAndSet(A, B)`: JVM kiểm tra `head == A` (ĐÚNG địa chỉ!) $\implies$ ghi `head = B`! **Kết quả:** `T1` trả về `A` cho caller (tạm ổn), nhưng `head` của stack lúc này lại trỏ về **`[B]` — phần tử đáng lẽ đã bị `T2` pop và xử lý xong rồi**!
2. **Cách `StampedTreiberStack` chặn đứng:** `T1` đọc cặp `(A, stamp=1)`. Sau 3 thao tác của `T2`, `head` mang giá trị `(A, stamp=4)`. Lệnh `compareAndSet(A, B, 1, 2)` của `T1` thấy `4 != 1` $\to$ thất bại an toàn, lặp lại đọc `(A, stamp=4)` với `next = null`, CAS thành công đưa stack về rỗng `[]`!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Đáp án:**
Xem mã nguồn chuẩn trong [lab/solutions/AtomicReferenceCacheAndCasRetry.java](./lab/solutions/AtomicReferenceCacheAndCasRetry.java).
Điểm chốt của bài:
- `RateTableSnapshot` sao chép danh sách bằng `List.copyOf(...)` để bất biến 100%.
- `snapshot()` chỉ đọc `currentTable.get()` (volatile read, **0 lock**).
- `addGatewaySafely` dùng `currentTable.updateAndGet(...)` tính toán snapshot mới từ `prev` mà không đột biến list cũ; thử nghiệm cho thấy `8` worker hoàn thành đủ 8 gateway (`version=9`) với `15` lượt gọi lambda (chứng minh các thread va chạm tự retry không bị mất cập nhật).
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Đáp án:**

**1. Nguyên nhân & sửa Triệu chứng A (Metric `AtomicLong` ở 32 threads):**
- **Nguyên nhân:** Toàn bộ 32 worker thread thực hiện lệnh ghi nguyên tử vào chung `4` cache line của 4 biến `AtomicLong`, tạo ra tắc nghẽn RFO / cache-line invalidation ở CPU cores.
- **Sửa trên JDK 17:** Chuyển sang **`LongAdder`** (từ JDK 8+, hoặc Micrometer `Counter` vốn bên dưới dùng `LongAdder` / `Striped64`) cho tổng số request và tổng latency.
- **Nếu module vẫn ở Java 7:** Dùng `org.jsr166e.LongAdder` (hoặc tạo `AtomicLongArray` cỡ `64` phần tử với bước nhảy padding mỗi thread chỉ ghi vào slot `(threadId * 8) & 63` để tách mỗi biến nằm trên 1 cache line 64B riêng).

**2. Lỗi của Triệu chứng B & cách viết đúng `tryReserveBudget`:**
- **Chứng minh kịch bản lỗi:** Ngân sách còn `50k`. Thread A trừ `40k` $\to$ còn `10k`. Thread B (mua `40k`) gọi `addAndGet(-40k)` $\to$ ngân sách tụt thành **`-30k`**. Ngay trước khi Thread B kịp cộng hoàn lại `+40k`, Thread D (chỉ mua `10k`!) nhảy vào `addAndGet(-10k)` $\to$ thấy **`-40k < 0`** nên bị **từ chối oan** dù ngân sách thực tế vẫn đang còn nguyên `10k`! Tệ hơn, nếu có thread hiển thị số dư cho user, user sẽ thấy số tiền **âm**!
- **Code CAS loop chuẩn (không bao giờ làm ngân sách âm, không từ chối oan, audit chỉ chạy 1 lần duy nhất sau khi CAS thắng):**
```java
public boolean tryReserveBudget(String txId, long amount) {
    if (amount <= 0) {
        throw new IllegalArgumentException("amount must be > 0");
    }
    while (true) {
        long current = remainingBudget.get();
        if (current < amount) {
            return false; // Không đủ tiền -> từ chối ngay, KHÔNG trừ tạm!
        }
        long next = current - amount;
        if (remainingBudget.compareAndSet(current, next)) {
            // Side-effect CHỈ thực hiện bên ngoài sau khi CAS đã thắng duy nhất 1 lần!
            auditLog.recordDeduction(txId, amount);
            return true;
        }
        // CAS fail (có thread khác vừa trừ trước) -> quay lại đọc current mới và thử lại
    }
}
```
</details>

---

## Đáp án Self-check (`README.md`)

### SC1
<details><summary>Xem đáp án</summary>

CAS nhận 3 đối số `(V, expected, newValue)`: đọc `V`, nếu `== expected` thì ghi `newValue` và trả `true`, ngược lại không ghi và trả `false`. Toàn bộ diễn ra trong **1 lệnh phần cứng không chia cắt**: **`LOCK CMPXCHG`** trên x86-64 (hoặc LL/SC / LSE trên ARM64). Tiền tố `LOCK` giành quyền sở hữu độc quyền cache line qua giao thức **MESI** (*Read For Ownership - RFO*) đồng thời ép đặt Full Memory Barrier.
</details>

---

### SC2
<details><summary>Xem đáp án</summary>

- **Blocking:** Thread đến sau có thể bị OS park/chặn đứng khi người giữ lock dừng/chậm (`synchronized`, `ReentrantLock`).
- **Lock-Free:** Không dùng lock; luôn có **ít nhất 1 thread tiến lên được** ở mỗi thời điểm, nhưng từng thread riêng lẻ có thể phải spin retry (`AtomicReference.updateAndGet`, `NaiveTreiberStack`).
- **Wait-Free:** Mọi thread đều hoàn thành sau số bước hữu hạn cố định, **không bao giờ bị starve** (`AtomicLong.get()`, `AtomicLong.incrementAndGet()` biên dịch sang `LOCK XADD` trên x86).
</details>

---

### SC3
<details><summary>Xem đáp án</summary>

`LongAdder` kế thừa `Striped64`: khi không có va chạm, ghi thẳng vào `base`; khi xảy ra đụng độ CAS, lười tạo mảng `Cell[]` (mỗi `Cell` gắn `@Contended` chống False Sharing trên cache line) và băm mỗi thread vào `Cell` riêng bằng `ThreadLocalRandom` probe. Ở **8–32 threads**, ghi trên nhiều cache line riêng giúp loại bỏ cache-line ping-pong nên nhanh hơn **`~10–11.2x`** (`889.77 vs 79.14 ops/us`). Ở **1 thread**, `AtomicLong` thắng (`197.17 vs 112.55 ops/us`) vì không tốn chi phí rẽ nhánh kiểm tra `cells` và probe.
</details>

---

### SC4
<details><summary>Xem đáp án</summary>

**ABA problem:** Thread 1 đọc `A`, ngủ; Thread 2 đổi `A -> B -> A`; Thread 1 dậy chạy `CAS(A, C)` thấy giá trị vẫn là `A` nên ghi đè thành công dù trạng thái/cấu trúc bên dưới đã đổi qua một chu kỳ khác. Trên Java xuất hiện khi dùng **Object Pool** (như `NaiveTreiberStack` hồi sinh node `[B]`), **Ring Buffer index**, hoặc biến đếm quay vòng. Khắc phục bằng **`AtomicStampedReference`** cặp `(ref, int stamp)` tăng monotonic mỗi lần sửa đổi.
</details>

---

### SC5
<details><summary>Xem đáp án</summary>

Vì bên trong `updateAndGet` là một vòng lặp `do { ... } while (!compareAndSet(...))`. Khi nhiều thread cùng gọi, những thread CAS thất bại sẽ **chạy lại toàn bộ thân hàm lambda từ đầu** (`15` lần gọi lambda cho `8` cập nhật thành công trong lab). Nếu lambda chứa I/O (lưu DB, bắn message, cộng tiền bên ngoài), hành động đó sẽ bị lặp lại sai quy tắc nghiệp vụ.
</details>
