# DSA-07 · Bài tập — Sorting & Binary search thực dụng

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc TimSort vs Dual-Pivot, stability, lower/upper bound, External Sort | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab External Merge Sort, tái hiện TimSort Contract Error, Binary Search on Answer | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: Nâng cấp Java 7 sập job sort & OOM khi đối soát file 40 GB | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. `Collections.sort()` vs `Arrays.sort(int[])` trong Java
1. Mỗi API trên dùng thuật toán gì bên dưới từ JDK 7+?
2. Vì sao `Collections.sort` bắt buộc phải **stable** còn `Arrays.sort(int[])` thì không cần?
3. Trong thí nghiệm lab của bài này với `300.000` phần tử, vì sao trên dữ liệu **gần sắp xếp (nearly-sorted)**, `Arrays.sort(Integer[])` (TimSort) lại chạy nhanh hơn `Arrays.sort(int[])` (Dual-Pivot Quicksort)?

---

### E2. 3 lỗi kinh điển khi viết Binary Search
Tìm tất cả các lỗi trong hàm tìm vị trí **đầu tiên** xuất hiện của `target` trong mảng `sorted`:
```java
int findFirst(int[] sorted, int target) {
    int lo = 0, hi = sorted.length - 1;
    while (lo <= hi) {
        int mid = (lo + hi) / 2;
        if (sorted[mid] == target) return mid;
        else if (sorted[mid] < target) lo = mid;
        else hi = mid - 1;
    }
    return -1;
}
```

---

### E3. Tính toán External Sort: File `50 GB`, RAM `2 GB`
Bạn phải sort một file log giao dịch `50 GB` trên một máy Docker container chỉ được cấp **`2 GB` RAM** (trong đó JVM `-Xmx1500m`, phần còn lại cho OS / page cache):
1. Nếu chọn mỗi chunk có kích thước `250 MB` thì Pha 1 tạo ra bao nhiêu file run?
2. Ở Pha 2 (K-Way Merge), dùng cấu trúc gì để trộn? Nếu cấp mỗi input stream `2 MB` buffer thì toàn bộ input buffers ở Pha 2 tốn bao nhiêu MB RAM?
3. Điều gì xảy ra nếu bạn đặt kích thước chunk quá nhỏ (vd `5 MB` tạo ra **`10.000` chunk files**)?

---

### E4. Đúng hay Sai + giải thích: "Gọi `Collections.binarySearch(linkedList, key)` chạy trong $O(\log n)$"
Giải thích cơ chế bên trong `Collections.binarySearch` khi nhận `List` không implement `RandomAccess` (như `LinkedList`).

---

### E5. Stability trong phân trang / sắp xếp nhiều cột
Một danh sách đơn hàng đã được DB trả về theo thứ tự `created_at ASC`: `[#1(10:00, HIGH), #2(10:01, LOW), #3(10:02, HIGH), #4(10:03, LOW)]`.
Nếu ở tầng Java bạn chạy `orders.sort(Comparator.comparing(Order::priority))`, kết quả của `#1` và `#3` có bị đảo lộn vị trí với nhau không? Điều gì sẽ xảy ra nếu bạn tự thay bằng Quicksort tự viết (unstable)?

---

## 🟡 L2 — Apply

### E6. Chạy Lab External K-Way Merge Sort, TimSort Benchmark & Binary Search Variants
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `ExternalMergeSorter.java`, `BinarySearchVariants.java`, và `StabilityAndSortDemo.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. Đối chiếu tốc độ `Dual-Pivot Quicksort` vs `TimSort` ở dữ liệu ngẫu nhiên vs gần sắp xếp, và kiểm tra kết quả `ExternalMergeSorter` tách `300.000` dòng thành `12` chunks (`maxInMemory = 25.000`).

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `3/3` tests.
- [ ] Giải thích chính xác vì sao trong Pha 2 của `ExternalMergeSorter`, bộ nhớ heap chỉ giữ tối đa **`K` đối tượng `ChunkCursor`** (bằng số file chunk) chứ không phụ thuộc vào tổng số dòng `300.000` hay `500 triệu` của file gốc.

<details><summary>💡 Hint</summary>

`ChunkCursor` chỉ lưu `BufferedReader` + đúng `1` số `long currentValue` hiện tại ở đầu file đó. Khi `minHeap.poll()` lấy ra cursor nhỏ nhất và ghi xuống output, ta gọi `smallest.reader.readLine()` nạp đè số mới vào chính `smallest` rồi `offer` lại — kích thước heap không bao giờ vượt quá `chunkFiles.size()`!
</details>

---

### E7. Tái hiện & Sửa lỗi `Comparison method violates its general contract!`
**Bối cảnh:** Mở `lab/solutions/TimSortContractPitfallSolution.java` (thử tự đoán xem `Comparator` nào làm TimSort crash trước khi chạy!).
**Yêu cầu:**
1. Chạy `java solutions\TimSortContractPitfallSolution.java` để chứng kiến tận mắt TimSort ném `IllegalArgumentException`.
2. Viết lại Comparator đúng chuẩn cho một lớp `Invoice(String status, BigDecimal amount, long id)` sắp xếp ưu tiên theo: `status` (theo thứ tự `"URGENT"` trước `"NORMAL"`), cùng status thì theo `amount` **giảm dần**, cùng amount thì theo `id` **tăng dần** — đảm bảo không bao giờ null pointer hay vi phạm contract!

**Tiêu chí hoàn thành:**
- [ ] Tái hiện được exception của TimSort và viết được `Comparator` 3 tầng an toàn tuyệt đối (kể cả khi `amount` hoặc `status` có thể `null`).

<details><summary>💡 Hint</summary>

Dùng chuỗi `Comparator.comparing(...)`: với `status`, map sang trọng số `0` / `1`; với `amount` giảm dần dùng `Comparator.nullsLast(Comparator.reverseOrder())`; cuối cùng `.thenComparingLong(Invoice::id)`! Không bao giờ dùng `(a, b) -> ... ? 1 : -1` thiếu nhánh `0`!
</details>

---

### E8. Mở rộng `ExternalMergeSorter` để lọc trùng (Streaming Deduplication) khi trộn
**Bối cảnh:** Khi trộn log ID hoặc email từ nhiều file cực lớn (`50 GB`), bạn vừa muốn **sắp xếp tăng dần** vừa muốn **loại bỏ dòng trùng lặp** mà không dùng `HashSet<Long>` trong RAM (vì `HashSet` chứa 1 tỷ ID sẽ nổ OOM!).
**Yêu cầu:**
1. Sửa/mở rộng logic Pha 2 (`mergeSortedChunks`) của `ExternalMergeSorter` để xuất ra file đã sắp xếp **không có giá trị trùng lặp** với **$O(1)$ RAM bổ sung** (chỉ giữ 1 biến `lastWritten`!).
2. Viết JUnit test với dữ liệu `50.000` số trong dải `0..1.000` (rất nhiều bản sao trùng nhau qua nhiều chunk) và kiểm chứng output chỉ còn đúng các giá trị duy nhất đã sort!

**Tiêu chí hoàn thành:**
- [ ] Không dùng `Set` hay `List` lưu kết quả trong RAM khi lọc trùng.
- [ ] Output hoàn toàn tăng ngặt (`cur > prev`) không còn bản sao.

<details><summary>💡 Hint</summary>

Vì Min-Heap luôn nhả phần tử ra theo thứ tự **không giảm**, tất cả các bản sao giống hệt nhau chắc chắn sẽ xuất hiện **liền kề ngay cạnh nhau**! Chỉ cần 2 biến `boolean hasWritten = false; long lastWritten = 0;` trong vòng lặp `while (!minHeap.isEmpty())`: chỉ ghi ra file khi `!hasWritten || smallest.currentValue != lastWritten`!
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Upgrade lên Java 7 làm sập Job đối soát + `OutOfMemoryError` khi trộn file `40 GB`
**Tình huống:**
> Một hệ thống ngân hàng vừa chuyển môi trường chạy từ **Java 6** sang **Java 7 / JBoss AS 7.1.1** (container giới hạn **RAM `2 GB`**, `-Xmx1400m`), ngay lập tức gặp 2 sự cố ở batch job ban đêm:
> 1. **Sự cố A (Job xếp hạng hồ sơ):** Sau khi chạy `Collections.sort(items, comparator)` trên tập `1.200` hồ sơ, job đột nhiên văng:
>    ```text
>    java.lang.IllegalArgumentException: Comparison method violates its general contract
>        at java.util.TimSort.mergeHi(TimSort.java:868)
>    ```
>    Code `comparator` cũ viết từ năm 2012 là:
>    ```java
>    Collections.sort(items, new Comparator<Claim>() {
>        @Override public int compare(Claim a, Claim b) {
>            return (int) (b.getScore() - a.getScore()); // score kiểu long!
>        }
>    });
>    ```
> 2. **Sự cố B (Job đối soát giao dịch cuối tháng):** File CSV giao dịch đầu vào tăng lên **`40 GB` (`~500 triệu` dòng)**. Job hiện tại dùng `BufferedReader` đọc hết `40 GB` vào `ArrayList<String>` để `Collections.sort()` theo `tx_id` (lọc trùng & đối chiếu với file ngân hàng đối tác) nên luôn chết với **`OutOfMemoryError: Java heap space`** sau `45` giây!

**Yêu cầu:**
1. Giải thích **cơ chế vì sao Sự cố A chỉ bùng phát khi nâng lên Java 7+** (chỉ rõ *cả 2 lỗi* trong `(int) (b.getScore() - a.getScore())` và vai trò của TimSort `mergeHi`), và viết lại đoạn code Java 7 đúng chuẩn (cảnh báo cả tại sao KHÔNG nên chỉ ỷ lại vào `-Djava.util.Arrays.useLegacyMergeSort=true`).
2. Thiết kế kiến trúc **External K-Way Merge Sort + Streaming Deduplication** giải quyết Sự cố B cho file **`40 GB` trên máy RAM `2 GB` (`-Xmx1400m`)**: tính rõ kích thước chunk, số chunk files, RAM buffer cho Pha 1 & Pha 2, độ phức tạp thời gian, và cách xử lý nếu đối tác gửi file tới **`400 GB`**!

**Tiêu chí hoàn thành:**
- [ ] Chỉ ra `long -> int` truncation overflow + vi phạm tính bắc cầu của `TimSort`.
- [ ] Đưa ra kiến trúc External Sort cụ thể với con số tính toán RAM chứng minh chạy an toàn dưới `1.4 GB` heap (kể cả phương án Multi-pass merge khi file lên tới `400 GB`).

<details><summary>💡 Hint</summary>

1. Với `b.getScore() - a.getScore()` ép `(int)`: nếu hiệu > `Integer.MAX_VALUE` (`~2.14 tỷ`), kết quả ép kiểu bị **tràn thành số âm** (hoặc thậm chí có thể ra đúng `0` nếu hiệu là bội số của `2^32`!), làm vi phạm hoàn toàn tính phản đối xứng / bắc cầu trong `TimSort.mergeHi`! Sửa bằng `Long.compare(b.getScore(), a.getScore())`.
2. Với `40 GB` và `-Xmx1400m`: chia chunk ~`200–256 MB` text (tương đương ~`160–200` chunks). Trong Pha 2, mở `160–200` `BufferedReader` mỗi cái `1–2 MB` (`~200–400 MB` RAM) + Min-Heap `200` phần tử (`< 1 MB`) + biến `lastKey` lọc trùng $O(1)$ RAM! Nếu file `400 GB` (`~1.600` chunks vượt ngưỡng mở file/buffer), chạy **2-pass merge**: trộn từng batch `100` chunks thành `16` super-chunks, rồi trộn `16` super-chunks ở pass cuối!
</details>

