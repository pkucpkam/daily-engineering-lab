# DSA-07 · Đáp án — Sorting & Binary search thực dụng

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **`Collections.sort()`** dùng **TimSort** (lai Merge Sort + Binary Insertion Sort trên *natural runs*). **`Arrays.sort(int[])`** dùng **Dual-Pivot Quicksort** (Yaroslavskiy).
2. **Vì sao `Collections.sort` phải stable còn `Arrays.sort(int[])` thì không:**
   - Object có nhiều thuộc tính: 2 phần tử bằng nhau theo khóa sort hiện tại (`priority`) vẫn khác nhau ở trường khác (`createdAt`, `id`) nên **stability** giữ nguyên thứ tự trước đó của chúng (rất cần cho multi-key sort và UI bảng dữ liệu).
   - Kiểu nguyên thủy `int` (`5` và `5`) hoàn toàn đồng nhất không có trường phụ nên stability vô nghĩa; đổi lại Dual-Pivot Quicksort chạy **in-place** không tốn mảng phụ $O(n/2)$ và tận dụng cực tốt CPU L1 cache.
3. **Vì sao TimSort thắng trên dữ liệu gần sắp xếp (`1 ms` vs `5 ms` trên `300k` phần tử):** TimSort phát hiện ra các đoạn đã tăng sẵn (*natural runs*) ngay ở lượt quét đầu tiên chỉ với $O(n)$ phép so sánh, gần như không phải chia trộn nhiều; trong khi Dual-Pivot Quicksort vẫn phải phân hoạch đệ quy $O(n \log n)$.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án — 3 lỗi nghiêm trọng trong đoạn code:**
1. **`if (sorted[mid] == target) return mid;` sai yêu cầu tìm vị trí ĐẦU TIÊN (`lower_bound`):** Nếu mảng là `[10, 20, 20, 20, 35]` và `target = 20`, hàm trả về `mid = 2` ngay lập tức thay vì tiếp tục co biên phải `hi = mid` để tìm về `index = 1`!
2. **`lo = mid;` gây vòng lặp vô tận (Infinite Loop):** Khi `lo = 2, hi = 3` và `sorted[2] < target`, `mid = (2 + 3) / 2 = 2`. Lệnh `lo = mid` giữ nguyên `lo = 2` mãi mãi không bao giờ thoát vòng `while`! Phải là `lo = mid + 1;`.
3. **`(lo + hi) / 2` có nguy cơ tràn số nguyên dương (`Integer Overflow`):** Khi `lo + hi > Integer.MAX_VALUE`, tổng bị tràn thành số âm $\implies$ `sorted[mid]` văng `ArrayIndexOutOfBoundsException`! Phải viết **`(lo + hi) >>> 1`** (hoặc `lo + (hi - lo) / 2`).
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Số file run ở Pha 1:** `50 GB / 250 MB` $\approx$ **`200` chunk files** (tính tròn `50 * 1024 / 250 ≈ 205` files).
2. **Cấu trúc & RAM ở Pha 2:**
   - Dùng **Min-Heap (`PriorityQueue<ChunkCursor>` kích thước `205`)** giữ phần tử đầu tiên của mỗi chunk file.
   - Nếu mỗi `BufferedReader` dùng `2 MB` buffer $\implies 205 \times 2\text{ MB} = \mathbf{410\text{ MB}}$ RAM cho input buffers (cộng ~`32 MB` output buffer và `205` object trong heap vẫn thoải mái dưới giới hạn `-Xmx1500m`!).
3. **Nếu đặt chunk quá nhỏ (`5 MB` $\implies$ `10.000` chunk files):**
   - Vượt quá giới hạn số file mở đồng thời của hệ điều hành (`ulimit -n` mặc định thường là `1024` trên nhiều cấu hình Linux!) $\implies$ văng `IOException: Too many open files`!
   - Ngay cả khi tăng `ulimit`, mở `10.000` buffer `1 MB` tốn `10 GB` RAM (vượt ngưỡng `2 GB`!) và gây random disk seek liên tục giữa 10.000 file làm giảm mạnh băng thông I/O. Giải pháp khi số chunk quá lớn là **Multi-Pass Merge** (trộn từng lô `64–128` file một).
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án — SAI:**
`Collections.binarySearch(linkedList, key)` **KHÔNG** chạy trong $O(\log n)$ mà tụt xuống **$O(n)$** (thậm chí tệ hơn tìm kiếm tuần tự đơn giản vì hằng số lặp lại)!
- **Cơ chế bên trong OpenJDK (`Collections.java`):** Hàm `binarySearch` kiểm tra `if (list instanceof RandomAccess || list.size() < BINARYSEARCH_THRESHOLD)` (ngưỡng mặc định `5000`). Nếu là `LinkedList` (không `RandomAccess`) với `> 5000` phần tử, nó gọi `iteratorBinarySearch` — mỗi lần dịch `mid` lại phải bước con trỏ `ListIterator` qua từng node $n/2, n/4, n/8 \dots$ bước! Tổng số bước nhảy node là $n/2 + n/4 + \dots = \mathbf{O(n)}$!
- Binary search thực sự $O(\log n)$ đòi hỏi cấu trúc hỗ trợ truy cập ngẫu nhiên $O(1)$ (`ArrayList` hoặc mảng nguyên thủy).
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
- **Với `orders.sort(Comparator.comparing(Order::priority))` (TimSort — Stable):** Thứ tự giữa `#1(10:00, HIGH)` và `#3(10:02, HIGH)` **KHÔNG bị đảo lộn** — `#1` luôn đứng trước `#3`, và `#2(10:01, LOW)` luôn đứng trước `#4(10:03, LOW)`. Kết quả chính xác là: `[#1, #3, #2, #4]`.
- **Với Quicksort tự viết (Unstable):** Do cơ chế hoán đổi phần tử vượt qua pivot từ hai đầu mảng, `#3` hoàn toàn có thể bị đổi lên đứng trước `#1` (`[#3, #1, ...]`), làm sai thứ tự thời gian ban đầu của các đơn hàng cùng độ ưu tiên!
</details>

---

### E6
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Chạy trong `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```
Kết quả thực tế trên máy soạn (Windows 11 · Intel i5-11400H · JDK 21.0.10):
- `3/3` tests pass (`0.334 s`).
- `Random 300k`: Dual-Pivot Quicksort (`int[]`) = **`75 ms`** vs TimSort (`Integer[]`) = **`261 ms`**.
- `Nearly-sorted 300k`: Dual-Pivot Quicksort (`int[]`) = **`5 ms`** vs TimSort (`Integer[]`) = **`1 ms`**.
- `External K-Way Merge Sort` (`300.000` dòng, `maxInMemory = 25.000`): tạo `12` chunks, trộn qua Min-Heap size `12` mất **`289 ms`**, `verifiedSorted = true`.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem cách tái hiện exception TimSort tại [lab/solutions/TimSortContractPitfallSolution.java](./lab/solutions/TimSortContractPitfallSolution.java).
Output khi chạy `java lab/solutions/TimSortContractPitfallSolution.java`:
`Caught TimSort contract error: Comparison method violates its general contract!`

**Comparator 3 tầng chuẩn không bao giờ null / vi phạm contract:**
```java
Comparator<Invoice> invoiceComparator = Comparator
        .comparingInt((Invoice inv) -> "URGENT".equals(inv.status()) ? 0 : 1)
        .thenComparing(Invoice::amount, Comparator.nullsLast(Comparator.reverseOrder()))
        .thenComparingLong(Invoice::id);
```
*(Nếu làm trên Java 7 không có `Comparator.comparing`, tách rõ 3 bước `int cmp = ...; if (cmp != 0) return cmp;` dùng `Long.compare` / `BigDecimal.compareTo` và kiểm tra null ở cả 2 vế nhất quán.)*
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải — Streaming Deduplication trong Pha 2 (`mergeSortedChunks`):**
```java
boolean hasWritten = false;
long lastWritten = 0;

while (!minHeap.isEmpty()) {
    ChunkCursor smallest = minHeap.poll();
    if (!hasWritten || smallest.currentValue != lastWritten) {
        writer.write(Long.toString(smallest.currentValue));
        writer.newLine();
        lastWritten = smallest.currentValue;
        hasWritten = true;
    }
    String nextLine = smallest.reader.readLine();
    if (nextLine != null) {
        smallest.currentValue = Long.parseLong(nextLine);
        minHeap.offer(smallest);
    }
}
```
- **Chứng minh đúng:** Do tất cả chunk đã sắp xếp tăng dần và Min-Heap luôn lấy giá trị nhỏ nhất toàn cục ở mỗi bước, toàn bộ các phần tử bằng nhau chắc chắn chui ra khỏi Min-Heap **liên tiếp nhau**. Chỉ cần giữ đúng 1 biến `lastWritten` ($O(1)$ RAM) là lọc sạch mọi bản sao dù file dài `50 GB` hay `500 GB`!
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Sự cố A — TimSort Contract Exception khi nâng lên Java 7:**
- **Hai lỗi trong `(int) (b.getScore() - a.getScore())`:**
  1. `b.getScore() - a.getScore()` là phép trừ 2 số `long` có thể **tràn `long`** nếu một số rất âm và một số rất dương.
  2. Nguy hiểm hơn: ép kiểu `(int)` cắt bỏ 32 bit cao! Ví dụ `scoreB = 3_000_000_000L`, `scoreA = 0L`: hiệu là `3 tỷ > Integer.MAX_VALUE`, ép sang `int` biến thành **`-1.294.967.296` (âm!)** khiến `compare(A, B)` nói `B < A` trong khi thực tế `B > A` (thậm chí hiệu bằng $2^{32} = 4.294.967.296$ sẽ bị ép thành **`0`** báo hai số bằng nhau!).
- **Tại sao Java 6 chạy êm mà Java 7 nổ?** MergeSort cũ trên Java 6 không kiểm tra tính nhất quán của comparator; **TimSort (Java 7+)** tại `mergeHi`/`mergeLo` kiểm tra chặt bất biến chỉ số — ngay khi gặp mâu thuẫn bắc cầu trên mảng $\ge 32$ phần tử nó ném `IllegalArgumentException: Comparison method violates its general contract`.
- **Sửa chuẩn Java 7:**
  ```java
  Collections.sort(items, new Comparator<Claim>() {
      @Override public int compare(Claim a, Claim b) {
          return Long.compare(b.getScore(), a.getScore()); // JDK 7+ built-in, không bao giờ overflow!
      }
  });
  ```
  *(Không dựa vào `-Djava.util.Arrays.useLegacyMergeSort=true` vì đó chỉ là cờ che giấu bug dữ liệu bị sắp sai thứ tự ngầm!)*

**2. Sự cố B — External K-Way Merge Sort + Streaming Deduplication cho `40 GB` (và `400 GB`) trên RAM `2 GB` (`-Xmx1400m`):**
- **Pha 1 (Run Generation):**
  - Đọc tuần tự file `40 GB` theo từng chunk **~`200 MB` dữ liệu text thô** (hoặc ~`1.500.000` dòng mỗi chunk — dùng mảng/buffer gọn gàng để đỉnh heap khi sort chỉ ~`500–600 MB`, an toàn tuyệt đối dưới `-Xmx1400m` và chừa RAM cho OS page cache!).
  - Sort chunk trong RAM (và có thể lọc trùng nội bộ chunk ngay trước khi ghi!) $\implies$ ghi ra **`~200` file chunk tạm** đã sắp xếp.
- **Pha 2 (K-Way Merge + Deduplication):**
  - Mở `200` `BufferedReader` với buffer **`1–2 MB`/file** $\implies$ tổng I/O input buffer chỉ **`200–400 MB`** + `16 MB` output buffer + `PriorityQueue` `200` cursors (`< 1 MB`) $\implies$ tổng RAM cực kỳ an toàn trong `1.4 GB` heap!
  - Trộn bằng Min-Heap ($O(N \log K)$, với $\log_2 200 \approx 8$ phép so sánh/dòng) kết hợp biến `lastTxId` lọc trùng với **$O(1)$ RAM**!
- **Khi file tăng lên `400 GB` (`~2.000` chunks):** Không mở `2.000` file cùng lúc (tránh chạm `ulimit -n` và tràn I/O buffer) mà dùng **2-Pass Merge**: Pass 1 trộn mỗi nhóm `64–100` chunks thành `~20–32` super-chunks, Pass 2 trộn `~20–32` super-chunks thành file đích cuối cùng (kèm lọc trùng ở cả hai pass để giảm I/O!).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **`Collections.sort()` (JDK 7+):** Dùng **TimSort**. Cơ chế: quét tìm các chuỗi tăng/giảm tự nhiên (*natural runs*), nối dài run ngắn bằng Binary Insertion Sort tới độ dài `minRun`, rồi trộn cân bằng trên stack theo bất biến Fibonacci (`mergeCollapse`), dùng chế độ nhảy cóc **galloping** khi một run thắng liên tiếp.
2. **TimSort (Object) vs Dual-Pivot Quicksort (primitive):** Object có nhiều field phụ nên cần **stability** giữ thứ tự tương đối khi sort nhiều tiêu chí, và chi phí so sánh `Comparator` đắt nên tận dụng tốt tính thích nghi $O(n)$ của TimSort; primitive (`int`, `long`) không có danh tính riêng nên không cần stability, Dual-Pivot Quicksort chạy **in-place** tận dụng CPU cache tối đa.
3. **Sort `50 GB` với `2 GB` RAM:** Dùng **External K-Way Merge Sort**: Pha 1 đọc từng chunk `~250–500 MB` sort trong RAM ghi thành `~100–200` run files; Pha 2 mở các run files với `BufferedReader` (`~1–4 MB`/file, tổng < `500 MB` RAM) + **`PriorityQueue` size `K`** trộn $O(N \log K)$. Nếu `K` quá lớn vượt file descriptor / RAM buffer thì dùng **Multi-Pass Merge** (`64–100` files/lượt).
4. **`lower_bound`, `upper_bound`, `Arrays.binarySearch`:** Với mảng trùng `[10, 20, 20, 20, 35]`, `Arrays.binarySearch` trả về *một vị trí bất kỳ* của `20` (không đảm bảo đầu hay cuối). **`lower_bound`** luôn trả về vị trí đầu tiên $\ge x$; **`upper_bound`** trả về vị trí đầu tiên $> x$ (`upper - lower = count`). Phải dùng `(lo + hi) >>> 1` vì `(lo + hi) / 2` tràn số âm khi `lo + hi > Integer.MAX_VALUE`.
5. **Lỗi Comparator làm TimSort ném contract error:** Quên `return 0;` khi hai phần tử bằng nhau (`(a > b) ? 1 : -1`), dùng phép trừ `a - b` bị tràn số (hoặc ép `(int)(longA - longB)`), so sánh phụ thuộc trạng thái thay đổi được (mutable field), hoặc vi phạm tính đối xứng/bắc cầu.
</details>

