---
id: CONC-03
title: "CAS, Atomic* & LongAdder"
domain: 01-software-engineering/concurrency
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [CONC-02]
related_lessons: [CONC-01, CONC-02, CONC-04]
related_existing: []
last_updated: 2026-11-28
---

# CONC-03 · CAS, Atomic* & LongAdder

> ✍️ **Đã soạn (`draft`)** — tuân thủ [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) và [lesson-template](../../../docs/templates/lesson-template.md). Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Concurrency |
| **Tiên quyết** | [CONC-02](../02-volatile-synchronized/README.md) |

**Phạm vi bắt buộc**
- compare-and-swap ở mức CPU
- ABA problem
- AtomicReference
- LongAdder vs AtomicLong dưới contention
- lock-free

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao LongAdder nhanh hơn AtomicLong khi nhiều thread?
- ABA problem là gì?

**Ý tưởng lab / demo**
- JMH: AtomicLong vs LongAdder với 1/8/32 thread

**Tài liệu gốc gợi ý**
- Java Concurrency in Practice
- JSR-133 FAQ
- JEP 444 Virtual Threads
- Doug Lea's concurrency papers

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Trong [CONC-02](../02-volatile-synchronized/README.md), bạn đã thấy `synchronized` đảm bảo `Atomicity` cho `count++`, nhưng phải trả giá bằng **lock contention** — khi 32 thread cùng tăng một biến đếm metric hay cập nhật trạng thái cấu hình, thread đến sau có thể bị park/unpark ở OS kernel, kéo theo context switch tốn hàng microsecond.

Ngược lại, nhóm `java.util.concurrent.atomic.*` (`AtomicLong`, `AtomicReference`, `LongAdder`) dùng chỉ thị **Compare-And-Swap (CAS)** ở mức CPU để cập nhật không cần lock (**lock-free**). Nhưng dùng mù quáng vẫn tạo ra 3 sự cố thực tế trên production:

1. **Dùng `AtomicLong` làm counter tổng lượt request ở service tải cao:** Tưởng "không lock là nhanh", thực tế `AtomicLong` giữ duy nhất 1 biến `value` trên **1 cache line 64-byte**. Ở `8` đến `32` thread, mọi core CPU bắn thông điệp vô hiệu hóa cache (*MESI cache-line ping-pong*) qua lại khiến throughput tụt hơn **2.5x** so với 1 thread (`197.17` $\to$ `79.14 ops/us` trong JMH lab bài này), trong khi `LongAdder` đạt **`889.77 ops/us`**!
2. **Đặt side-effect (gọi DB / cộng tiền / ghi log) vào bên trong lambda của `AtomicReference.updateAndGet(...)`:** Khi hai thread va chạm CAS, thread thua cuộc **chạy lại lambda từ đầu** (`15` lần gọi lambda cho `8` lần cập nhật thành công trong lab), làm logic nghiệp vụ bị thực thi trùng lặp!
3. **Dùng lock-free object pool / linked node mà bỏ qua bài toán ABA:** Thread 1 đọc `head = A`, tạm dừng; Thread 2 lấy `A`, lấy `B`, rồi trả chính `A` về đầu danh sách; Thread 1 tỉnh dậy thực hiện `CAS(A -> B)` thấy `head` vẫn là `A` nên cho phép ghi đè, vô tình "hồi sinh" phần tử `B` đã bị xóa!

---

## 2. Mô hình tư duy (mental model)

Hãy phân biệt **Bi quan (Pessimistic Locking)** của `synchronized` và **Lạc quan (Optimistic CAS / Striped Striping)**:

- **`synchronized` (Bi quan):** Giả định mọi thread sẽ đụng nhau $\to$ khóa cửa phòng trước khi làm việc, người khác đứng ngoài hành lang đợi (block/park).
- **`AtomicLong` (CAS đơn điểm — Optimistic):** Không khóa cửa, nhưng đặt một **tờ giấy kẹp ghi số cũ `expected`** trên đúng một cái bàn duy nhất. Ai vào tính xong ra đối chiếu: số trên bàn còn đúng `expected` thì ghi đè `next`; sai thì vứt bản nháp tính lại (CAS retry). Khi 32 người cùng xúm quanh **1 cái bàn**, 31 người phải gạch xóa và tranh nhau quyền sở hữu cache line của cái bàn đó!
- **`LongAdder` (Phân tán theo ô — Striped `Cell[]`):** Khi chỉ 1 người làm việc, chỉ cần 1 cái bàn chính `base`. Nhưng ngay khi phát hiện đụng độ CAS lần đầu, `LongAdder` tách ra **nhiều cái bàn nhỏ (`Cell[]`, mỗi `Cell` được `@Contended` đệm cache line riêng)**; mỗi thread băm sang một `Cell` riêng để cộng mà không giẫm chân ai. Khi cần xem tổng (`sum()`), chỉ việc đi cộng `base + tất cả các Cell`.

```mermaid
flowchart TB
    subgraph "AtomicLong: 1 Cache Line chung -> Contention nặng"
        AL_T1["Thread 1..32"] -->|"LOCK CMPXCHG trên 1 địa chỉ"| AL_VAL["value (1 cache line 64B)<br/>CAS fail & retry liên tục"]
    end

    subgraph "LongAdder (Striped64): Tách Cell khi có Contention"
        LA_T1["Thread nhóm 1"] -->|"Không đụng hoặc hash probe 1"| C0["Cell[0] (@Contended 64B riêng)"]
        LA_T2["Thread nhóm 2"] -->|"Hash probe 2"| C1["Cell[1] (@Contended 64B riêng)"]
        LA_READ["Reader gọi sum()"] -->|"Cộng base + Cell[0..N]"| LA_SUM["Tổng xấp xỉ tại thời điểm đọc"]
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Compare-And-Swap (CAS) ở mức CPU

CAS là một phép toán nguyên tử có 3 tham số: **địa chỉ ô nhớ (`V`)**, **giá trị kỳ vọng (`expected / A`)**, và **giá trị mới (`newValue / B`)**. CPU thực hiện trọn vẹn toàn bộ quy trình dưới dạng **1 lệnh phần cứng không thể chia cắt**:

1. Đọc giá trị hiện tại tại địa chỉ `V`.
2. Nếu giá trị hiện tại `== A`, ghi `B` vào `V` và trả về thành công (`true`).
3. Nếu khác `A` (đã có core khác sửa trước), **không ghi gì cả** và trả về thất bại (`false` + trả về giá trị hiện tại để caller thử lại).

Dưới tầng phần cứng:
- **Trên x86-64:** JVM phát sinh chỉ thị **`LOCK CMPXCHG`** (Lock Compare and Exchange). Tiền tố `LOCK` khóa quyền sở hữu cache line (thông qua giao thức cache coherency **MESI** bằng thông điệp **RFO — Read For Ownership**, không khóa toàn bộ bus RAM trên CPU hiện đại) và đồng thời hoạt động như một **Full Memory Barrier** (tương đương rào cản của `volatile write + read`).
- **Trên ARM64:** Dùng cặp **LL/SC** (*Load-Linked / Store-Conditional*: `LDAXR`/`STLXR`) hoặc bộ chỉ thị **LSE** (`CASAL`, `LDADDAL` từ ARMv8.1+).

Trong Java, các class `AtomicInteger`, `AtomicLong`, `AtomicBoolean`, `AtomicReference` (và `VarHandle` từ Java 9+) ủy quyền trực tiếp xuống **JVM Intrinsic** (`Unsafe.compareAndSet*` / `jdk.internal.misc.Unsafe`), được JIT C2 biên dịch thẳng thành một lệnh `LOCK CMPXCHG` thay vì lời gọi JNI.

### 3.2 Lock-Free nghĩa là gì? So với Wait-Free & Blocking

Một thuật toán **Lock-Free** (như CAS spin-loop hay Treiber Stack) **KHÔNG đảm bảo mọi thread đều đi tiếp ngay tức thì**, mà cam kết chuẩn xác như sau:
- **Blocking (`synchronized`):** Nếu Thread 1 đang giữ lock mà bị OS deschedule hoặc treo I/O, **toàn bộ** thread khác chờ lock đó đều đứng im.
- **Lock-Free:** Không dùng lock; ngay cả khi Thread 1 chết cứng giữa chừng hoặc bị dừng, **ít nhất 1 thread khác trong hệ thống vẫn tiến triển được** qua mỗi số bước hữu hạn. Tuy nhiên, một thread kém may mắn vẫn có thể **CAS fail liên tục** (bị *starvation* cục bộ ở tầng vòng lặp xoay) khi contention cực cao.
- **Wait-Free (mạnh hơn Lock-Free):** Mọi thread đều chắc chắn hoàn thành thao tác của mình sau một số bước **hữu hạn cố định**, bất kể thread khác chạy nhanh hay chậm (ví dụ `get()` của `AtomicLong`, hoặc thao tác `getAndAdd` ở CPU có lệnh fetch-and-add phần cứng `LOCK XADD` mà **không cần vòng lặp thử lại**).

> 💡 **Chi tiết quan trọng từ Java 8:** `AtomicLong.incrementAndGet()` / `getAndAdd()` trên x86 có thể được JVM Intrinsic biên dịch thành **`LOCK XADD`** (Wait-Free, 1 lần ăn ngay!) thay vì vòng lặp `CMPXCHG`, nhưng vẫn **bắt buộc phải giành quyền sở hữu duy nhất 1 cache line (`RFO`)** giữa mọi core CPU, nên vẫn bị tắc nghẽn nghiêm trọng khi nhiều thread cùng ghi!

### 3.3 `AtomicReference` và bất biến snapshot

`AtomicReference<V>` cho phép hoán đổi nguyên tử con trỏ tới một object tham chiếu `V` thông qua `compareAndSet(expectedRef, newRef)` hoặc từ Java 8 là `updateAndGet(UnaryOperator<V>)` / `accumulateAndGet(x, BinaryOperator<V>)`.

Quy tắc sống còn khi dùng `AtomicReference`:
1. **Object `V` phải bất biến (*immutable*):** Nếu `V` là `record RateTableSnapshot(...)` hay unmodifiable object, reader gọi `.get()` luôn thấy một bản chụp nhất quán 100%, không cần bất kỳ lock nào.
2. **Hàm truyền vào `updateAndGet(prev -> ...)` PHẢI thuần khiết (pure, không side-effect):** Vì `updateAndGet` bên trong thực chất là vòng lặp `do { prev = get(); next = fn.apply(prev); } while (!compareAndSet(prev, next));`. Khi va chạm CAS, `fn` bị gọi lại nhiều lần! Trong [AtomicReferenceCacheAndCasRetry.java](./lab/solutions/AtomicReferenceCacheAndCasRetry.java), `8` thread cùng chạy `addGatewaySafely` đã gọi lambda tới **`15` lần** (`7` lần thử lại do đụng CAS).

### 3.4 Trả lời câu hỏi sâu #1: Vì sao `LongAdder` nhanh hơn `AtomicLong` khi nhiều thread?

`LongAdder` kế thừa từ lớp nội bộ `Striped64` của Doug Lea. Thay vì ép mọi thread cạnh tranh trên một ô nhớ `volatile long value` duy nhất, `Striped64` vận hành theo kiến trúc **Dynamic Cell Striping**:

1. **Khi không có contention (1 thread):** Mọi lệnh `add(x)` thử CAS thẳng lên trường `volatile long base`. Nếu thành công, **không hề chạm tới mảng `cells`** — tiết kiệm RAM và thời gian cấp phát. *(Tuy nhiên vẫn tốn thêm vài câu lệnh rẽ nhánh kiểm tra `cells == null` so với `AtomicLong` gọi thẳng `LOCK XADD`, giải thích vì sao ở **1 thread** trên lab, `AtomicLong` đạt **`197.17 ops/us`**, nhanh hơn `LongAdder` **`112.55 ops/us`**!)*
2. **Khi bắt đầu xảy ra CAS fail trên `base`:** `LongAdder` khởi tạo lười mảng `Cell[]` (kích thước lũy thừa của 2, tối đa tăng dần đến sát số CPU core). Mỗi đối tượng `Striped64.Cell` được gắn annotation **`@jdk.internal.vm.annotation.Contended`** để JVM tự động chèn **cache-line padding** (đệm thêm ~128 bytes xung quanh biến `value` của `Cell`), ngăn hiện tượng **False Sharing** giữa hai phần tử liền kề `cells[0]` và `cells[1]`.
3. **Phân tuyến theo `ThreadLocalRandom` probe:** Mỗi thread mang một số probe ngẫu nhiên và chỉ đụng vào đúng `cells[probe & (n - 1)]`. Nếu 2 thread vẫn đụng cùng 1 `Cell`, một thread sẽ gọi *rehash probe* để nhảy sang `Cell` khác hoặc nới rộng gấp đôi mảng `cells` (nếu chưa chạm trần CPU).
4. **Đọc tổng (`sum()`):** Duyệt `base` cộng dồn với tất cả `Cell.value`. Đây là thao tác đọc **không khóa**, trả về tổng *eventually consistent* (chính xác nếu không còn thread nào đang ghi song song, hoặc có thể thiếu vài lượt ghi đang diễn ra giữa chừng).

Kết quả đo JMH thực tế chứng minh sự bứt phá này: từ **`79.14 ops/us`** (`AtomicLong` @ 32 threads) vọt lên **`889.77 ops/us`** (`LongAdder` @ 32 threads) — **nhanh gấp `11.2x`**!

### 3.5 Trả lời câu hỏi sâu #2: ABA Problem là gì và sửa thế nào?

**Định nghĩa:** Trong thuật toán CAS chỉ so sánh **giá trị (hoặc địa chỉ con trỏ)** tại hai thời điểm $t_1$ và $t_3$, **ABA problem** xảy ra theo đúng kịch bản 3 bước sau:

1. Tại $t_1$, **Thread 1** đọc ô nhớ thấy giá trị **`A`** (ví dụ con trỏ đầu Treiber Stack là `Node A`, biết `A.next == B`) rồi bị OS tạm dừng ngay trước lệnh CAS.
2. Trong khoảng $t_2$, **Thread 2** thay đổi ô nhớ từ **`A` $\to$ `B`** (pop `A`, rồi pop luôn `B`), sau đó đưa giá trị **`A` quay trở lại** (`pushNode(reusedNodeA)` từ object pool — lúc này `reusedNodeA.next == null`, cấu trúc danh sách thực tế chỉ còn `[A]`, không còn `B`!).
3. Tại $t_3$, **Thread 1** tỉnh dậy và thực hiện `CAS(expected=A, newValue=B)`. CPU kiểm tra thấy giá trị hiện tại **vẫn đang là `A`**, kết luận *"chưa có ai đổi gì cả"* nên cho **CAS thành công** và gán `head = B`! Hậu quả: phần tử `B` đã bị xóa từ lâu bỗng dưng **bị hồi sinh**, hoặc trong C/C++ trỏ thẳng vào vùng nhớ đã `free()`!

*(Xem tận mắt kịch bản này tái hiện 100% trong `CasCounterAndStackDemo.runAbaComparison()`: Naive CAS để sót `[B]` sau khi `B` đã bị pop!)*

**Tại sao Java ít gặp ABA khi `new` node mới nhưng vẫn chết khi dùng pool hoặc số nguyên?**
- Nếu mỗi lần push đều cấp phát `new Node(...)` và không tái sử dụng instance cũ, bộ thu gom rác (GC) giữ cho địa chỉ tham chiếu là duy nhất suốt vòng đời Thread 1 đang nắm giữ node đó $\to$ tham chiếu không thể quay lại đúng object `A`.
- Ngược lại, **ABA bùng phát ngay** nếu bạn dùng **Object Pool** tái sử dụng node, **Ring Buffer** dùng chỉ số `index`, biến đếm phiên bản quay vòng, hoặc bộ nhớ off-heap/`Unsafe`.

**Cách triệt tiêu ABA triệt để — Version Tagging (`AtomicStampedReference` & `AtomicMarkableReference`):**
- **`AtomicStampedReference<V>`:** Đóng gói cặp **`(V reference, int stamp)`**. Mỗi lần sửa đổi phải tăng `stamp = expectedStamp + 1`. Khi Thread 1 tỉnh dậy gọi `compareAndSet(A, B, stamp=1, newStamp=2)`, dù `reference` vẫn là `A`, **`stamp` hiện tại đã là `4 != 1`** nên CAS **thất bại an toàn** và thử lại! (Trong lab: Stamped CAS phát hiện stamp lệch, retry 1 lần và trả về stack rỗng `[]` chuẩn xác).
- **`AtomicMarkableReference<V>`:** Đóng gói **`(V reference, boolean mark)`** — biến thể nhẹ hơn khi chỉ cần 1 bit đánh dấu *"node này đã bị đánh dấu xóa logic chưa"* (rất phổ biến trong Lock-Free LinkedList kiểu Harris).

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/com/lab/conc/](./lab/src/main/java/com/lab/conc/):

```java
// ❌ NGUY HIỂM: Side-effect trong updateAndGet có thể chạy nhiều lần nếu CAS đụng độ!
atomicSnapshot.updateAndGet(prev -> {
    auditRepo.save("Changed " + prev); // BUG: Có thể ghi 2-3 bản ghi audit trùng khi 2 thread cùng gọi!
    return prev.withVersion(prev.version() + 1);
});

// ✅ ĐÚNG: Chỉ tính toán thuần túy trả về immutable record; log sau khi CAS thành công!
RateTableSnapshot updated = atomicSnapshot.updateAndGet(
        prev -> new RateTableSnapshot(prev.version() + 1, prev.baseFeeBps(), newList));
auditRepo.save("Committed version " + updated.version());
```

```java
// ✅ Phòng chống ABA trên Pooled Stack bằng AtomicStampedReference
int[] stampHolder = new int[1];
Node<T> oldHead = head.get(stampHolder);
int seenStamp = stampHolder[0];
// ... đọc oldHead.next ...
boolean ok = head.compareAndSet(oldHead, newHead, seenStamp, seenStamp + 1);
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên hệ thống **Java 7 / JBoss AS 7.1.1**:
1. **`LongAdder` CHƯA TỒN TẠI trong JDK 7** (chỉ chính thức có từ **Java 8** — JEP 155 / JSR-166e)! Nếu chạy thống kê counter tần suất cao trên JBoss AS 7.1.1 bị nghẽn `AtomicLong`, bạn có 2 lựa chọn thực tế:
   - Dùng `org.jsr166e.LongAdder` (backport chuẩn từ thư viện Guava / Netty / Jackson đã đi kèm nhiều stack Java 7).
   - Hoặc tự tạo **Sharded Padded Counter** bằng mảng `AtomicLongArray` với bước nhảy index cách nhau `8` phần tử `long` (`8 * 8 = 64 bytes`) để tránh False Sharing, gán từng thread vào slot bằng `Thread.currentThread().getId() & mask`.
2. **`AtomicReference.updateAndGet(...)` cũng chưa có ở Java 7:** Phải viết tường minh vòng lặp CAS kinh điển:
   ```java
   ConfigSnapshot prev, next;
   do {
       prev = currentConfig.get();
       next = prev.withNewEntry(key, value);
   } while (!currentConfig.compareAndSet(prev, next));
   ```

---

## 5. Quan sát & đo đạc

Chạy lab và JMH microbenchmark thực tế trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B exec:java
```

Kết quả đo đạc thực tế:
1. **Unit Tests (`CasLabTest`):** **3/3 tests pass** (`0.140 s`).
2. **CAS Spin Counter (`8 threads x 50,000`):** Kết quả chính xác tuyệt đối **`400,000`** trong **`38 ms`**, phát sinh **`610,360` lượt CAS retry** do tranh chấp trên 1 `AtomicLong`.
3. **Treiber Stack ABA Demo (`CasCounterAndStackDemo`):**
   - `Naive CAS remaining nodes after ABA`: **`[B]`** *(BUG: node `B` đã bị pop sạch bởi Thread 2 vẫn bị Thread 1 kéo quay lại làm đỉnh stack!)*.
   - `Stamped CAS remaining nodes after ABA`: **`[]`** *(`AtomicStampedReference` phát hiện stamp lệch, thực hiện `CAS retries=1`, giữ nguyên trạng thái rỗng chuẩn xác)*.
4. **JMH Microbenchmark (`ops/us`, cao hơn là nhanh hơn — Warmup 2x400ms, Measure 3x500ms, Fork 1):**

| Số Thread | `AtomicLong` (`ops/us`) | `LongAdder` (`ops/us`) | `synchronized` (`ops/us`) | Ghi chú quan sát |
| :---: | :---: | :---: | :---: | :--- |
| **1 thread** | **`197.17` (±24.20)** | `112.55` (±29.33) | `54.11` (±14.70) | Không contention: `AtomicLong` nhanh hơn `LongAdder` ~1.75x! |
| **8 threads** | `79.57` (±12.36) | **`779.66` (±477.59)** | `44.61` (±3.41) | `LongAdder` nhanh hơn `AtomicLong` **~9.8x**; `AtomicLong` rớt mạnh do RFO cache ping-pong |
| **32 threads** | `79.14` (±8.62) | **`889.77` (±729.03)** | `47.47` (±4.23) | `LongAdder` nhanh hơn `AtomicLong` **~11.2x**; giữ tuyến tính theo số core CPU |

5. **Pure CAS Lambda (`AtomicReferenceCacheAndCasRetry.java`):** `8` worker thêm 8 gateway đồng thời tạo snapshot cuối `version=9`, với **`15` lần gọi lambda** cho 8 lượt cập nhật thành công (`7` lần thử lại).

*(Hướng dẫn chạy lại chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Công cụ | Thế mạnh | Điểm yếu / Chi phí | Khi nào **KHÔNG** dùng |
| :--- | :--- | :--- | :--- |
| **`AtomicLong` / `AtomicInteger`** | Chính xác tức thì (`linearizable`), ít RAM (1 object nhỏ), nhanh nhất ở **1–2 thread** | Sụp throughput dưới contention cao (`>4` thread cùng ghi 1 biến) | Biến đếm metric toàn cục (`requests_total`, `errors_total`) có hàng chục thread ghi cùng lúc |
| **`LongAdder` / `LongAccumulator`** | Mở rộng gần như tuyến tính ở 8–32+ thread (**nhanh gấp ~10x**) nhờ tách `Cell[]` | Tốn RAM hơn (`Cell[]` @Contended); **`sum()` KHÔNG phải snapshot nguyên tử tuyệt đối** khi đang có write song song | Cần sinh **ID tăng dần duy nhất (`sequenceId`)**, hoặc check ngưỡng ngân sách chính xác từng đơn vị (`balance >= amount`) |
| **`AtomicReference<V>`** | Hoán đổi nguyên tử nhiều trường cùng lúc qua object bất biến `V`, không lock cho reader | Khó bảo trì nếu nhiều thread cạnh tranh ghi lớn; mỗi lần retry cấp phát object mới tốn GC | Tác vụ cập nhật nhiều cấu trúc dữ liệu liên đới hoặc logic dài có I/O (dùng lock gọn hơn) |
| **`AtomicStampedReference`** | Triệt tiêu hoàn toàn ABA bằng cặp `(ref, stamp)` | Mỗi lần CAS phải cấp phát mảng `int[1]` nếu không giữ cẩn thận; code phức tạp | Danh sách/object luôn `new` mới mỗi thao tác (GC đã ngăn ABA tự nhiên) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Chạy side-effect bên trong `updateAndGet` / `accumulateAndGet`** — *Triệu chứng:* Một API cộng điểm thưởng hoặc bắn event Kafka đôi khi bắn **2–3 event giống hệt nhau** dưới tải cao. *Nguyên nhân:* CAS fail khiến `AtomicReference.updateAndGet(prev -> { sendKafka(prev); return next; })` tự động gọi lại lambda ở các vòng retry! *Cách tránh:* Lambda truyền vào `updateAndGet` chỉ được phép biến đổi dữ liệu thuần túy (*pure function*); mọi side-effect chỉ thực hiện **sau** khi `updateAndGet` đã trả về giá trị chốt hạ thành công.
2. **Dùng `LongAdder` để sinh mã giao dịch tuần tự hoặc check giới hạn chính xác (rate limit cứng)** — *Triệu chứng:* Hai request cùng lúc đọc `long id = adder.sum()` nhận trùng một số ID, hoặc check `sum() < quota` bị lọt vượt ngưỡng! *Nguyên nhân:* `LongAdder` hy sinh tính nguyên tử giữa thao tác `increment()` và đọc `sum()` để lấy tốc độ; `sum()` cộng tuần tự từng `Cell` trong khi thread khác vẫn đang cộng vào `Cell` vừa quét qua. *Cách tránh:* `LongAdder` chỉ dùng cho **metrics / telemetry / thống kê**; mọi **sequence ID / quota check-and-deduct** bắt buộc dùng `AtomicLong.incrementAndGet()` / `compareAndSet`.
3. **Nhầm `AtomicReference<MutableList>` là thread-safe toàn phần** — *Triệu chứng:* Khai báo `AtomicReference<Map<String, Config>> ref` rồi gọi `ref.get().put(k, v)` làm vỡ cấu trúc `HashMap` hoặc mất dữ liệu! *Nguyên nhân:* `AtomicReference` chỉ bảo vệ **phép gán lại chính con trỏ `ref`** (`set`/`compareAndSet`), **không** khóa dữ liệu bên trong object mutable mà `ref` đang trỏ tới! *Cách tránh:* Đối tượng đặt trong `AtomicReference` phải **bất biến (`record` / `List.copyOf` / `Map.copyOf`)**; mỗi lần sửa phải tạo bản sao mới và CAS con trỏ sang bản sao đó.

---

## 8. Liên hệ thực tế công việc

Áp dụng trực tiếp vào codebase **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra các filter thống kê throughput, số lỗi HTTP hoặc cache hit counter dùng chung qua các EJB / Servlet: nếu đang dùng `synchronized long` (chậm ~`44-47 ops/us`) hoặc `AtomicLong` bị contention cao trên server nhiều core, hãy cân nhắc sharded counter (hoặc `jsr166e.LongAdder` nếu đã có trong classpath) — nhưng giữ nguyên `AtomicLong` cho các biến đếm dưới tải thấp hoặc dùng làm sequence ID.
2. Rà soát các cache cấu hình hoặc bảng routing được thay thế định kỳ bằng `AtomicReference`: đảm bảo object bên trong được bọc bất biến (`Collections.unmodifiableMap`) trước khi gọi `ref.set(...)` hoặc vòng lặp `compareAndSet`, tuyệt đối không sửa trực tiếp vào collection lấy từ `ref.get()`.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Lệnh **CAS** ở tầng CPU hoạt động gồm những bước nào? Trên kiến trúc **x86-64**, nó tương ứng với chỉ thị nào và tương tác ra sao với cache coherency (**MESI / RFO**)?
2. Phân biệt chính xác **Blocking**, **Lock-Free**, và **Wait-Free**; cho ví dụ mỗi loại trong gói `java.util.concurrent.atomic`.
3. Giải thích cơ chế `Striped64` bên trong **`LongAdder`** và lý do **vì sao `LongAdder` nhanh gấp ~10x `AtomicLong` ở 8–32 thread**, nhưng lại **chậm hơn `AtomicLong` ở 1 thread**?
4. **ABA problem** là gì? Khi nào code Java thật sự bị ABA và cách giải quyết bằng `AtomicStampedReference`?
5. Tại sao hàm lambda truyền vào `AtomicReference.updateAndGet(...)` tuyệt đối không được chứa side-effect (gọi DB, ghi file, bắn queue)?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **CAS (CPU)** | So sánh `mem == expected -> write new` thành 1 lệnh nguyên tử (`LOCK CMPXCHG` trên x86), đóng vai trò Full Memory Barrier |
| **Lock-Free vs Wait-Free** | Lock-Free: ít nhất 1 thread tiến lên (có thể spin retry); Wait-Free: mọi thread xong trong số bước hữu hạn (`LOCK XADD`) |
| **`AtomicLong` vs `LongAdder`** | 1–2 thread: `AtomicLong` nhanh hơn (`197 vs 112 ops/us`); 8–32 thread: `LongAdder` tách `Cell[]` + `@Contended` nhanh gấp **~10–11x** (`889 vs 79 ops/us`) |
| **Giới hạn `LongAdder`** | Không tuyến tính hóa khi đọc (`sum()` không dùng để sinh ID hay kiểm soát tồn kho/quota cứng) |
| **ABA Problem** | `A -> B -> A` đánh lừa CAS tưởng chưa thay đổi; hay gặp ở **object pool / ring buffer**; sửa bằng **`AtomicStampedReference`** `(ref, stamp)` |
| **`AtomicReference<V>`** | `V` **phải bất biến**; lambda trong `updateAndGet` **phải pure** (không side-effect vì sẽ chạy lại khi CAS retry!) |

---

## 11. Tài liệu tham khảo

- Brian Goetz et al., *Java Concurrency in Practice* — Chapter 15 (*Atomic Variables and Nonblocking Synchronization*).
- Doug Lea, [*`LongAdder` / `Striped64` Javadoc & JSR-166 Design Notes*](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/atomic/LongAdder.html).
- Aleksey Shipilëv, [*Nanotrusting the Nanotime / Java Memory Model & Atomics Benchmarks*](https://shipilev.net/).
- Maurice Herlihy & Nir Shavit, *The Art of Multiprocessor Programming* — Chapter 3 & 10 (*Lock-free Stacks & Elimination*).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [CONC-04 · Thread Pool Internals](../04-thread-pool-internals/README.md)
