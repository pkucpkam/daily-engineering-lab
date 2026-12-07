---
id: DSA-07
title: "Sorting & Binary search thực dụng"
domain: 00-foundations/dsa
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [DSA-06]
related_lessons: [DSA-01, DSA-03]
related_existing: []
last_updated: 2026-11-28
---

# DSA-07 · Sorting & Binary search thực dụng

> **TL;DR** — Trong Java (`JDK 7+`), `Collections.sort()` / `List.sort()` / `Arrays.sort(Object[])` dùng **TimSort** (**stable**, $O(n \log n)$ worst-case, **$O(n)$** khi dữ liệu gần có thứ tự), còn `Arrays.sort(int[])` cho primitive dùng **Dual-Pivot Quicksort** (**in-place**, nhanh hơn `~3.5×` trên mảng ngẫu nhiên vì không tốn mảng phụ và không có object pointer indirection). Với bài toán **tìm kiếm nhị phân**, đừng dùng công thức `(lo + hi) / 2` dễ tràn số dương, và đừng dùng `Arrays.binarySearch()` nếu có giá trị trùng lặp (phải dùng **`lower_bound` / `upper_bound`**). Khi phải sắp xếp file **`50 GB` trên máy chỉ có `2 GB` RAM**, ta dùng **External K-Way Merge Sort** kết hợp **Min-Heap (`PriorityQueue`)** để giữ RAM tiêu thụ luôn ở mức cố định!

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | DSA thực dụng |
| **Tiên quyết** | [DSA-06](../06-lru-cache/README.md) |

**Phạm vi bắt buộc**
- TimSort, dual-pivot quicksort trong Java
- stability
- binary search và biến thể (lower bound)
- external sort

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Collections.sort dùng thuật toán gì và vì sao stable?
- Sort file 50GB với RAM 2GB?

**Ý tưởng lab / demo**
- External merge sort file lớn

**Tài liệu gốc gợi ý**
- CLRS (tham khảo)
- Grokking Algorithms
- NeetCode roadmap

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Vấn đề: tại sao phải biết cái này?

Ba tình huống thực chiến rất thường gặp trong backend Java & xử lý dữ liệu lớn:

1. **Nâng cấp từ Java 6 lên Java 7 / Java 8+ làm API báo cáo bỗng dưng nổ `IllegalArgumentException: Comparison method violates its general contract!`:** Code cũ có một `Comparator` viết ẩu (`return a.priority > b.priority ? 1 : -1;` quên `return 0;` khi bằng nhau!). Trên Java 6 (Legacy MergeSort), code chạy êm; sang Java 7+ (TimSort kiểm tra chặt bất biến bắc cầu khi trộn `runs`), nó nổ ngay trên production!
2. **Batch đối soát đọc file CSV `50 GB` từ đối tác rồi gọi `Collections.sort()` → nổ `OutOfMemoryError: Java heap space` sau 30 giây:** Máy chỉ có `2 GB` RAM (`-Xmx1500m`), cố nhồi toàn bộ object vào `ArrayList` để sắp xếp là bất khả thi — bắt buộc phải dùng **External K-Way Merge Sort**.
3. **Pagination bị nhảy trùng / sót dòng hoặc Binary Search sai vị trí đầu tiên khi có key trùng:** Khi dùng `Arrays.binarySearch()` trên mảng `[10, 20, 20, 20, 35]`, Java chỉ trả về **một vị trí bất kỳ** có giá trị `20` (thường là index `2` chứ không phải index `1` đầu tiên!), làm sai logic cắt dải range!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung **External K-Way Merge Sort** như **cách dọn và xếp thứ tự một thư viện `50.000` cuốn sách nhưng bàn làm việc của bạn chỉ chứa vừa `500` cuốn**:

1. **Phase 1 (Chia nhỏ để trị — Run Generation):** Mỗi lần bưng đúng `500` cuốn lên bàn, xếp theo thứ tự A–Z rồi đóng gói thành 1 thùng gọn gàng cất xuống sàn (`Chunk 0 .. Chunk 99`). Không bao giờ làm sập bàn!
2. **Phase 2 (Trộn $K$ thùng bằng Min-Heap):** Mở nắp cả `100` thùng cùng lúc, **chỉ nhấc cuốn trên cùng của mỗi thùng** (`100` cuốn — nằm thoải mái trên bàn!) đặt vào một **Min-Heap (`PriorityQueue`)**. Cứ lấy cuốn nhỏ nhất trên đỉnh Heap cho ra thùng kết quả cuối cùng, rồi lại lấy đúng 1 cuốn kế tiếp từ cái thùng vừa bốc bỏ vào Heap!

**Chỗ ẩn dụ không còn đúng:**
Nếu có quá nhiều thùng (ví dụ `10.000` thùng nhỏ cho file cực lớn), mở nắp `10.000` thùng cùng lúc sẽ vượt giới hạn số file đang mở của OS (`ulimit -n` file descriptors) và ngốn hết buffer I/O; lúc đó bạn phải trộn qua nhiều vòng trung gian (**Multi-pass Merge**: trộn từng nhóm `50–100` thùng trước).

```mermaid
flowchart TB
    IN["Input 50 GB trên đĩa"] -->|"Đọc từng chunk ~500 MB"| CHUNKS["100 Runs (mỗi run <= 500 MB)<br/>Sort in-memory + ghi xuống đĩa"]
    CHUNKS --> R0["Chunk 0 (sorted)<br/>BufferedReader 4 MB"]
    CHUNKS --> R1["Chunk 1 (sorted)<br/>BufferedReader 4 MB"]
    CHUNKS --> RK["Chunk 99 (sorted)<br/>BufferedReader 4 MB"]
    R0 -->|"1 phần tử đầu"| PQ["Min-Heap (PriorityQueue size 100)<br/>poll() O(log K) + đọc 1 dòng kế tiếp"]
    R1 -->|"1 phần tử đầu"| PQ
    RK -->|"1 phần tử đầu"| PQ
    PQ -->|"BufferedWriter tuần tự"| OUT["Output 50 GB đã sắp xếp!"]
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Trả lời câu hỏi sâu #1: `Collections.sort` dùng thuật toán gì và vì sao stable?

Khi bạn gọi `Collections.sort(list)` (hoặc `list.sort(comparator)` từ Java 8+):
1. **Thuật toán bên dưới là `TimSort`** (do Tim Peters thiết kế và Joshua Bloch tích hợp vào OpenJDK từ **Java 7** thông qua `java.util.TimSort` / `ComparableTimSort`).
2. **Cách TimSort hoạt động:**
   - **Bước 1 — Tìm các `runs` tự nhiên:** Duyệt mảng để nhận diện các đoạn con đã tăng sẵn (hoặc giảm sẵn — nếu giảm ngặt thì đảo ngược lại tại chỗ thành tăng). Nếu một run ngắn hơn `minRun` (tính từ độ dài $n$, thường `16..32`), TimSort dùng **Binary Insertion Sort** chèn nốt các phần tử lân cận để nối dài run đó lên đủ `minRun`.
   - **Bước 2 — Merge cân bằng trên stack (`mergeCollapse`) + Galloping Mode:** Đẩy các runs vào một stack và liên tục trộn 2 run liền kề sao cho độ dài thỏa bất biến Fibonacci (`runLen[i-2] > runLen[i-1] + runLen[i]` và `runLen[i-1] > runLen[i]`), đảm bảo chiều cao cây trộn luôn $O(\log n)$! Khi trộn 2 run mà thấy một bên thắng liên tiếp nhiều lần (`MIN_GALLOP = 7`), TimSort nhảy cóc theo lũy thừa 2 (**galloping**) thay vì so sánh từng phần tử một!
3. **Vì sao `Collections.sort` / `Arrays.sort(Object[])` PHẢI Stable, còn `Arrays.sort(int[])` dùng Dual-Pivot Quicksort?**
   - **Ý nghĩa của Stability:** Một thuật toán sort gọi là **stable** nếu hai phần tử bằng nhau theo khóa so sánh (`a.compareTo(b) == 0`) **luôn giữ nguyên thứ tự tương đối trước khi sort**.
   - Với **Object** (ví dụ `Task(id, priority, createdAt)`): khi dữ liệu đang xếp theo `createdAt`, bạn bấm "Sắp xếp theo `priority`". Nếu sort stable, các task cùng `priority = HIGH` vẫn giữ nguyên thứ tự `createdAt` cũ! Ngược lại, **Dual-Pivot Quicksort** đổi chỗ tầm xa (`swap`) nên làm đảo lộn thứ tự ban đầu (**unstable**) — hoàn toàn chấp nhận được cho `int[]`/`long[]` vì số `5` đứng trước và số `5` đứng sau không thể phân biệt danh tính, đổi lại tiết kiệm hoàn toàn mảng phụ $O(n/2)$ của TimSort và siêu nhanh nhờ CPU cache!
   - **Điểm mạnh thích nghi của TimSort:** Trên dữ liệu thực tế (thường đã sắp xếp một phần hoặc ghép từ vài danh sách đã sort), TimSort chạy tiệm cận **$O(n)$** (như lab đo: `1 ms` vs `5 ms` trên 300k items!).

| API trong JDK | Thuật toán | Stable? | Bộ nhớ phụ | Khi nào dùng |
| :--- | :--- | :---: | :---: | :--- |
| **`Collections.sort(list)` / `List.sort()`** | **TimSort** | **Có** | $O(n)$ (tối đa $n/2$ refs) | Mọi danh sách Object (`DTO`, `Entity`, `String`) |
| **`Arrays.sort(Object[])`** | **TimSort** | **Có** | $O(n)$ (tối đa $n/2$ refs) | Mảng Object |
| **`Arrays.sort(int[] / long[])`** | **Dual-Pivot Quicksort** | Không | $O(\log n)$ stack | Mảng primitive lớn cần tốc độ & không tốn heap |
| **`Arrays.parallelSort(...)`** | Parallel Merge Sort (ForkJoinPool) | Theo kiểu | $O(n)$ | Mảng cực lớn ($\ge 8.192$ phần tử) trên máy nhiều core |

### 3.2 Trả lời câu hỏi sâu #2: Sort file `50 GB` với RAM `2 GB`?

Không bao giờ nạp cả file vào Heap. Ta thực hiện **External K-Way Merge Sort (2 pha)** với ngân sách RAM được tính toán chặt chẽ:

1. **Pha 1 — Chunk & Sort nội bộ (Run Generation):**
   - Trong `2 GB` RAM tổng của máy/container, chỉ cấp cho chunk buffer tối đa **`~500 MB`** (hoặc `256 MB`) để chừa chỗ cho JVM overhead, GC headroom và OS page cache.
   - Đọc tuần tự `50 GB` input theo từng khối `500 MB`:
     - Sắp xếp từng khối trong RAM (tốt nhất trích xuất ra mảng cấu trúc gọn hoặc `Arrays.sort` / `TimSort`) rồi ghi ra `100` file tạm đã sắp xếp (`chunk-00.tmp` ... `chunk-99.tmp`).
     - *(Tối ưu nâng cao: dùng **Replacement Selection** với Min-Heap để tạo các run dài trung bình `2× RAM` $\approx 1\text{ GB}$ $\implies$ giảm xuống còn ~`50` runs!)*
2. **Pha 2 — K-Way Merge qua Min-Heap (`PriorityQueue` size `K = 100`):**
   - Mở `100` file `chunk-*.tmp` đồng thời qua `BufferedReader` / `BufferedInputStream`, cấp cho mỗi reader buffer **`4 MB`** $\implies$ tổng RAM cho toàn bộ I/O input buffer là `100 × 4 MB = 400 MB` (cộng `32 MB` output buffer + `PriorityQueue` `100` phần tử vẫn nằm gọn dưới **`~600 MB`**!).
   - Đặt dòng đầu tiên của cả `100` file vào **`PriorityQueue<ChunkCursor>(100)`**.
   - Vòng lặp trộn: `poll()` cursor có giá trị nhỏ nhất ($O(\log 100) \approx 7$ phép so sánh!) $\to$ ghi ra file output $\to$ đọc 1 dòng kế tiếp từ đúng file của cursor đó và `offer()` lại vào Heap.
   - **Trường hợp biên (khi $K$ quá lớn, vd `5.000` chunks cho file `1 TB`):** Vượt quá `ulimit -n` hoặc ngốn hết RAM buffer $\implies$ dùng **Multi-Pass Merge** (trộn mỗi đợt `64` files thành `~78` files lớn hơn, rồi mới trộn tiếp vòng cuối!).

### 3.3 Binary Search & Các biến thể bắt buộc phải thuộc (`lower_bound`, `upper_bound`, Search on Answer)

`Arrays.binarySearch(a, key)` trong JDK có `2` bẫy kinh điển:
1. Nếu mảng **không** được sort trước $\implies$ kết quả trả về rác hoàn toàn (không ném exception!).
2. Nếu mảng có **nhiều phần tử trùng** (`[10, 20, 20, 20, 35]`), `Arrays.binarySearch` có thể trả về index `2` (giữa) thay vì `1` (đầu tiên) hay `3` (cuối cùng)!

Khi cài đặt thủ công **`lower_bound` (vị trí đầu tiên $\ge \text{target}$)** và **`upper_bound` (vị trí đầu tiên $> \text{target}$)**:
- Dùng nửa khoảng **`[lo, hi)`** (`lo = 0, hi = n`):
  ```java
  int mid = (lo + hi) >>> 1; // KHÔNG BAO GIỜ viết (lo + hi) / 2 -> tràn số âm khi lo + hi > 2^31 - 1!
  if (a[mid] < target) lo = mid + 1; else hi = mid; // lower_bound
  ```
- Kết hợp `upperBound(a, x) - lowerBound(a, x)` ra ngay **số lượng phần tử `== x`** trong $O(\log n)$!
- **Binary Search on Answer:** Bất kỳ bài toán tối ưu nào có tính **đơn điệu** (*công suất $C$ đạt yêu cầu thì mọi $C' > C$ cũng đạt* — ví dụ tìm batch size nhỏ nhất, timeout/rate-limit tối thiểu kịp SLA, số worker tối thiểu) đều giải được bằng `lower_bound` trên khoảng giá trị đáp án `[minPossible, maxPossible]` mà không cần mảng sắp xếp sẵn!

---

## 4. Code minh họa

Xem mã nguồn đầy đủ tại [lab/src/main/java/lab/dsa/sorting/](./lab/src/main/java/lab/dsa/sorting/):

```java
// ❌ SAI 1: (lo + hi) / 2 tràn số nguyên int khi mảng > 1.07 tỷ phần tử -> ArrayIndexOutOfBoundsException âm!
// ❌ SAI 2: Comparator viết ẩu (a, b) -> (a > b) ? 1 : -1; -> TimSort ném IllegalArgumentException!
// ❌ SAI 3: Đọc file 50 GB bằng Files.readAllLines() rồi Collections.sort() -> nổ OOM sau vài giây!
```

```java
// ✅ ĐÚNG 1: Dịch bit không dấu (lo + hi) >>> 1 (hoặc lo + ((hi - lo) >> 1))
int mid = (lo + hi) >>> 1;

// ✅ ĐÚNG 2: Comparator chuẩn luôn trả 0 khi bằng nhau, không bao giờ trừ thẳng (a - b) dễ tràn số!
Comparator<TaskItem> safe = Comparator.comparing(TaskItem::priority)
                                      .thenComparingInt(TaskItem::createdOrder);

// ✅ ĐÚNG 3: ExternalMergeSorter.sortLongFile(inputFile, outputFile, tempDir, maxRecordsInMemory)
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Lỗi nâng cấp từ Java 6 lên Java 7 — `Comparison method violates its general contract!`:**
   Java 7 lần đầu đưa **TimSort** vào thay cho MergeSort cũ. Rất nhiều code Java 6 viết `Comparator` sai bất biến (quên `return 0;` khi bằng nhau, vi phạm phản xạ `compare(x, x) == 0` hoặc tràn số `return a - b;`) trước đây chạy trót lọt trên Java 6, nhưng khi chuyển lên Java 7 / JBoss 7 bỗng ném `IllegalArgumentException` giữa giờ cao điểm! Giải pháp đúng là sửa `Comparator` dùng `Integer.compare(a, b)` / `Long.compare(a, b)` (cờ `-Djava.util.Arrays.useLegacyMergeSort=true` chỉ là thuốc giảm đau tạm thời).
2. **`Collections.sort` trên Java 7:** Trước Java 8 (`List.sort`), `Collections.sort(list)` luôn gọi `list.toArray()`, chạy `Arrays.sort(Object[])` (TimSort), rồi lặp `ListIterator` ghi đè ngược lại từng phần tử vào `list`. Tránh gọi `Collections.sort()` liên tục trong vòng lặp nóng; nếu cần sort cố định theo tiêu chí hay dùng `TreeSet` hoặc sort 1 lần.

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **JUnit (`SortSearchLabTest`):** **3/3 tests pass** (`0.334 s`) — kiểm chứng `lowerBound`/`upperBound`, `minBatchCapacityForDeadline`, tính stable của TimSort, và `ExternalMergeSorter` sắp xếp `100.000` bản ghi qua `14` chunk files + dọn sạch file tạm.
2. **TimSort Stability & Benchmark (`300.000` phần tử, sau warmup JIT):**
   - `Random 300k`: Dual-Pivot Quicksort (`int[]`) = **`75 ms`** vs TimSort (`Integer[]`) = **`261 ms`** (primitive nhanh hơn **`~3.5×`**).
   - `Nearly-sorted 300k`: Dual-Pivot Quicksort (`int[]`) = **`5 ms`** vs TimSort (`Integer[]`) = **`1 ms`** (TimSort phát hiện runs có sẵn nên chạy nhanh gấp `5×`!).
3. **External K-Way Merge Sort (`300.000` dòng ngẫu nhiên, giới hạn tối đa `25.000` dòng trong RAM):**
   - Tự tách thành **`12` chunk files**, trộn lại qua Min-Heap kích thước `12` thành file kết quả trong **`289 ms`**, `verifiedSorted = true`.
4. **Tái hiện TimSort Contract Error (`TimSortContractPitfallSolution.java`):**
   - Comparator `(a, b) -> (a > b) ? 1 : -1` ném ngay `IllegalArgumentException: Comparison method violates its general contract!`.

*(Chi tiết xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Phương pháp | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`TimSort` (`List.sort`)** | **Stable**, siêu nhanh $O(n)$ trên dữ liệu gần sorted, worst-case $O(n \log n)$ | Cần bộ nhớ tạm $O(n/2)$ refs, chậm hơn Dual-Pivot trên mảng primitive ngẫu nhiên | Sắp xếp danh sách Object/DTO/Entity |
| **`Dual-Pivot Quicksort` (`Arrays.sort(int[])`)** | In-place ($O(\log n)$ stack), cực thân thiện CPU cache | **Unstable**, không dùng cho Object | Sắp xếp mảng số nguyên thủy lớn (`int[]`, `long[]`, `double[]`) |
| **External K-Way Merge Sort** | Sort file lớn hơn RAM hàng chục lần với RAM cố định | Tốn I/O ghi/đọc chunk trung gian xuống đĩa (nên đặt trên SSD/NVMe) | Sort batch file `10 GB–1 TB`, xây index offline |
| **Binary Search (`lower_bound`)** | Tìm vị trí biên trong $O(\log n)$ | Bắt buộc dữ liệu phải **đã sắp xếp** và **truy cập ngẫu nhiên $O(1)$** (mảng/list random-access, không dùng cho `LinkedList`!) | Tra cứu khoảng trên mảng/sorted list hoặc Binary Search on Answer |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **`Comparator` vi phạm strict weak ordering làm TimSort ném `IllegalArgumentException`** — *Triệu chứng:* Code sort danh sách nhỏ (< 32 phần tử) chạy bình thường lúc test local, nhưng lên production gặp mảng $\ge 32$ phần tử với dữ liệu thực tế bỗng crash `Comparison method violates its general contract!`. *Nguyên nhân:* Dùng `a - b` bị tràn số, quên `return 0;` khi bằng nhau, hoặc dùng giá trị biến đổi (mutable field / `Random`) bên trong `compare()`. *Cách tránh:* Luôn dùng `Comparator.comparing(...)` / `Integer.compare(...)` / `Long.compare(...)`.
2. **Gọi `Collections.binarySearch(linkedList, key)`** — *Triệu chứng:* Nghĩ gọi binary search là $O(\log n)$, nhưng API chạy chậm như rùa mất $O(n \log n)$! *Nguyên nhân:* `LinkedList` không implement `RandomAccess`; mỗi bước nhảy `mid` của binary search phải đi bộ tuần tự từ đầu danh sách! *Cách tránh:* Chỉ dùng binary search trên `ArrayList` hoặc mảng nguyên thủy.
3. **Tính `mid = (lo + hi) / 2` trong binary search hoặc tràn giới hạn file descriptors khi External Merge** — *Triệu chứng:* Tràn số âm `ArrayIndexOutOfBoundsException` khi `lo + hi > Integer.MAX_VALUE` (vd tìm trên dải offset byte/answer lớn); hoặc mở cùng lúc `5.000` chunk files gây `Too many open files` (`EMFILE`). *Cách tránh:* Luôn viết `mid = (lo + hi) >>> 1` (hoặc `lo + ((hi - lo) >>> 1)`), và giới hạn fan-in K-way merge $\le 64–128$ file mỗi pass!

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1**:
1. Kiểm tra lại toàn bộ các class implement `Comparator<T>` trong codebase công ty: loại bỏ 100% các phép trừ `return o1.getAmt() - o2.getAmt();` hoặc câu `return a > b ? 1 : -1;` thiếu nhánh `0`, thay bằng `Long.compare` / `Integer.compare` / `BigDecimal.compareTo` để miễn nhiễm vĩnh viễn lỗi TimSort contract.
2. Khi xử lý đối soát file lớn hoặc xuất/trộn dữ liệu hàng triệu dòng từ nhiều nguồn, thay vì load hết vào `ArrayList` rồi `Collections.sort()`, hãy kiểm tra xem DB có `ORDER BY` trên B+tree index được không (xem [DSA-03](../03-trees-btree/README.md)), hoặc chia chunk + trộn K-way bằng `PriorityQueue`.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. `Collections.sort()` trong Java 7+ dùng thuật toán gì? Giải thích ngắn gọn ý tưởng *natural runs*, *Binary Insertion Sort*, và *galloping* của nó.
2. Tại sao OpenJDK chọn **TimSort (stable)** cho `Object[]` / `List`, nhưng lại chọn **Dual-Pivot Quicksort (unstable)** cho `int[]` / `long[]`?
3. Trình bày kiến trúc chi tiết để sắp xếp một file **`50 GB` trên máy chỉ có `2 GB` RAM** (nêu rõ kích thước chunk, số file run, ngân sách RAM cho I/O buffer, cấu trúc trộn K-way, và cách xử lý khi số chunk quá lớn).
4. Phân biệt `lower_bound`, `upper_bound`, và `Arrays.binarySearch()` khi mảng có phần tử trùng nhau; tại sao phải viết `(lo + hi) >>> 1` thay vì `(lo + hi) / 2`?
5. Những lỗi nào trong `Comparator` khiến TimSort ném `IllegalArgumentException: Comparison method violates its general contract!` dù trên Java 6 cũ không hề báo lỗi?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **TimSort (`Object[]` / `List`)** | Merge + Binary Insertion Sort trên *natural runs*; **Stable**; best-case **$O(n)$** nếu gần sorted |
| **Dual-Pivot Quicksort (`int[]`)** | **Unstable** (primitive không cần stability), **in-place** $O(\log n)$ stack, siêu nhanh & cache-friendly |
| **`Comparator` an toàn** | Cấm `a - b` (overflow) và thiếu `0` khi bằng nhau $\implies$ dùng `Integer.compare` / `Comparator.comparing` |
| **Binary Search chuẩn** | Dùng `mid = (lo + hi) >>> 1`; **`lowerBound`** tìm vị trí đầu tiên `>= x`; **`upperBound`** tìm `> x` |
| **External Sort (`50GB` / `2GB` RAM)** | **Pha 1:** sort từng chunk `256–500 MB` ghi thành `100` runs; **Pha 2:** mở `100` buffered streams + **Min-Heap size `100`** trộn tuần tự |

---

## 11. Tài liệu tham khảo

- OpenJDK Source Code, [`java.util.TimSort`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/TimSort.java) & [`java.util.DualPivotQuicksort`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/DualPivotQuicksort.java).
- Tim Peters, [*Timsort description (CPython listsort.txt)*](https://github.com/python/cpython/blob/main/Objects/listsort.txt).
- Joshua Bloch, *Effective Java* (3rd ed.) — Item 14 (*Consider implementing `Comparable`* — strict weak ordering contract).
- Jon Bentley, *Programming Pearls* — Column 4 (*Writing Correct Programs*: Binary Search invariants & overflow) & *Extra, Extra — Read All About It: Nearly All Binary Searches and Mergesorts are Broken* (Joshua Bloch, 2006).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Quay về mục lục: [DSA README](../README.md)
