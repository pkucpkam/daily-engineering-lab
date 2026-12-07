# DSA-04 · Bài tập — Heap & Priority Queue

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc mảng heap, Floyd heapify, PriorityQueue traps, Top-K & scheduler | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab 1M log lines, Benchmark Top-K, cài `IndexedTimerHeap` $O(\log N)$ | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: OOM Old Gen do `ScheduledExecutor` + Top-K Heavy Hitters | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Duyệt `PriorityQueue` & Cạm bẫy Comparator trừ trực tiếp
Đoạn code sau có **2 lỗi nghiêm trọng** — hãy chỉ ra và sửa lại:
```java
PriorityQueue<Long> pq = new PriorityQueue<>((a, b) -> (int) (a - b));
pq.offer(3_000_000_000L);
pq.offer(-1_000_000_000L);
for (Long x : pq) {
    System.out.println(x); // Kỳ vọng in theo thứ tự tăng dần?
}
```

---

### E2. Tại sao Top-K lớn nhất lại dùng Min-Heap (không phải Max-Heap)?
Giả sử bạn nhận một stream `1 tỷ` số dương và chỉ được dùng `10 KB` RAM để giữ **Top-100 số lớn nhất**:
1. Giải thích vì sao dùng **Max-Heap** kích thước `100` là bất khả thi hoặc sai, còn **Min-Heap** kích thước `100` lại giải quyết trọn vẹn.
2. So sánh chi phí giữa `poll() + offer(x)` vs `replaceRoot(x)` khi `x > heap.peek()`.

---

### E3. Dựng Heap $O(N)$ vs $O(N \log N)$
Cho mảng `[45, 12, 88, 3, 27, 19, 64, 1, 9]` (`9` phần tử):
1. Trong thuật toán Floyd `heapify`, vì sao ta bắt đầu vòng lặp `siftDown` từ chỉ số `(9 / 2) - 1 = 3` lùi về `0`, bỏ qua các phần tử `4..8`?
2. Vẽ tay trạng thái mảng sau khi Floyd `heapify` chạy xong trên mảng trên.

---

### E4. `ScheduledThreadPoolExecutor` vs `java.util.Timer` vs Timing Wheel
1. `ScheduledThreadPoolExecutor` lưu task chờ chạy trong cấu trúc dữ liệu nào? Trường `heapIndex` trong `ScheduledFutureTask` có tác dụng gì?
2. Nêu 2 lý do khiến `java.util.Timer` rất nguy hiểm trong app server Java 7 / JBoss.
3. Khi nào một hệ thống nên chọn **Hashed Timing Wheel** thay cho `DelayedWorkQueue`?

---

### E5. Đúng hay Sai + giải thích: "`PriorityQueue.remove(obj)` cũng chạy $O(\log n)$ như `poll()`"
Giải thích độ phức tạp của `PriorityQueue.remove(obj)` trong OpenJDK và so sánh với `DelayedWorkQueue.remove(task)` của `ScheduledThreadPoolExecutor`.

---

## 🟡 L2 — Apply

### E6. Tìm Top-10 URL từ file log `1.000.000` dòng & Benchmark Streaming Top-K
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `BinaryMinHeap.java`, `LogTopKAnalyzer.java`, và `HeapLabRunner.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. Ghi lại thời gian đọc + tìm Top-10 URL trên `1.000.000` dòng log (`~46 MB`), và so sánh tốc độ giữa Min-Heap Top-10 vs `Arrays.sort` trên `1.000.000` latency samples.

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `4/4` tests.
- [ ] Giải thích được vì sao `LogTopKAnalyzer.findTopKUrlsFromLog` chỉ dùng `BufferedReader` đọc từng dòng mà không làm tràn heap khi file log lớn hơn RAM nhiều lần (với điều kiện số distinct URL vừa đủ).

<details><summary>💡 Hint</summary>

`Files.newBufferedReader` chỉ giữ 1 buffer vài KB mỗi lần đọc thay vì `Files.readAllLines()` nạp cả triệu dòng thành `List<String>`. Sau khi có bảng tần suất `HashMap`, chỉ đưa vào `BinaryMinHeap(10)` các phần tử thắng ngưỡng `minHeap.peek()`.
</details>

---

### E7. Tìm K phần tử xuất hiện nhiều nhất từ $N$ luồng đã sắp xếp (Merge $K$ Sorted Lists)
**Bối cảnh:** Ngoài Top-K, Binary Min-Heap là lõi của thuật toán **K-way Merge** (dùng trong External Merge Sort ở [DSA-07](../07-sorting-searching/README.md) và RocksDB compaction!).
**Yêu cầu:**
1. Viết một hàm dùng `PriorityQueue` (hoặc `BinaryMinHeap`) trộn `K` mảng `int[]` đã sắp xếp tăng dần (tổng $N$ phần tử) thành 1 danh sách tăng dần duy nhất trong thời gian **$O(N \log K)$** (thay vì gộp hết rồi sort lại $O(N \log N)$).
2. Viết test JUnit kiểm chứng với ít nhất `5` mảng có độ dài khác nhau (gồm cả mảng rỗng và phần tử trùng).

**Tiêu chí hoàn thành:**
- [ ] Hàm xử lý được mảng rỗng, không dùng `Collections.sort()` toàn bộ.
- [ ] Độ phức tạp bộ nhớ phụ cho heap chỉ đúng bằng $O(K)$.

<details><summary>💡 Hint</summary>

Tạo record `Cursor(int arrayIdx, int elementIdx, int value)` đặt vào Min-Heap so sánh theo `value`. Ban đầu `offer` phần tử đầu tiên (index 0) của mỗi mảng không rỗng vào heap. Mỗi lần `poll()` lấy ra phần tử nhỏ nhất `c`, thêm `c.value` vào output và nếu `c.elementIdx + 1 < arrays[c.arrayIdx].length` thì `offer` phần tử kế tiếp của chính mảng `c.arrayIdx` đó!
</details>

---

### E8. Cài đặt `IndexedTimerHeap` hỗ trợ hủy task trong $O(\log N)$
**Bối cảnh:** Mở `lab/solutions/IndexedTimerHeap.java` (làm tự lực trước khi xem đáp án!).
**Yêu cầu:**
1. Tự thiết kế lớp `TimerTask` giữ `int heapIndex` và lớp `IndexedTimerHeap` có các phương thức `schedule(task)`, `cancel(task)`, `pollDue(nowMs)`.
2. Khi gọi `cancel(task)` ở vị trí `idx`, thay vì `siftDown` đơn thuần, kiểm tra trường hợp phần tử cuối `moved` đưa lên thay thế có thể **nhỏ hơn cha ở `idx`** (cần `siftUp`) hoặc **lớn hơn con** (cần `siftDown`)!
3. Chạy thử `java solutions\IndexedTimerHeap.java` để đối chiếu.

**Tiêu chí hoàn thành:**
- [ ] `cancel(task)` không cần duyệt mảng, giữ nguyên bất biến Min-Heap mọi trường hợp (kể cả khi `moved` nhỏ hơn `parent(idx)`).

<details><summary>💡 Hint</summary>

Sau khi đặt phần tử cuối `moved` vào `idx`: gọi `siftDown(idx, moved)`. Nếu sau `siftDown`, `queue.get(idx) == moved` (tức `moved` không hề bị đẩy xuống dưới), hãy gọi tiếp `siftUp(idx, moved)` để xử lý trường hợp `moved < parent(idx)`! (Đây cũng chính là kỹ thuật trong `PriorityQueue.removeAt(int i)` của OpenJDK!)
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Old Gen tăng vọt lên `95%` mỗi giờ cao điểm + Timeout Scheduler trễ `8 giây`
**Tình huống:**
> Một service thanh toán trên **Java 7 / JBoss AS 7.1.1** tạo timeout guard cho mỗi giao dịch qua ngân hàng bằng `ScheduledThreadPoolExecutor(4)`:
> ```java
> private static final ScheduledThreadPoolExecutor TIMEOUT_SCHEDULER =
>         new ScheduledThreadPoolExecutor(4);
>
> public void handlePayment(String txId) {
>     final ScheduledFuture<?> timeoutTask = TIMEOUT_SCHEDULER.schedule(new Runnable() {
>         @Override public void run() { markTimedOut(txId); }
>     }, 5, TimeUnit.MINUTES);
>
>     try {
>         callBankGateway(txId); // 99% trả lời trong 300ms
>     } finally {
>         timeoutTask.cancel(false);
>     }
> }
> ```
> Ngoài ra, một job định kỳ khác dùng `TIMEOUT_SCHEDULER.scheduleAtFixedRate(syncJob, 0, 1, TimeUnit.MINUTES)` đột nhiên ngừng chạy hoàn toàn từ 02:00 sáng mà không có log crash server.
> Lúc 10:00 sáng (lưu lượng `1.500 req/s`), hệ thống ghi nhận:
> - Heap dump cho thấy **`DelayedWorkQueue` giữ tới `~450.000` `ScheduledFutureTask` đã bị `CANCELLED`**, chiếm `1.4 GB` Old Gen!
> - Những task timeout thật bị trễ tới **`8 giây`** so với mốc 5 phút dù CPU chỉ 35%.

**Yêu cầu:**
1. Giải thích **cả 3 nguyên nhân gốc** từ cơ chế của `ScheduledThreadPoolExecutor` / `DelayedWorkQueue`:
   - Tại sao `450.000` task đã `cancel(false)` vẫn kẹt trong RAM (`1.500 * 300s = 450.000`)?
   - Tại sao các task timeout thật lại bị trễ tới `8 giây` dù CPU chỉ 35%?
   - Tại sao job `syncJob` chạy bằng `scheduleAtFixedRate` lại biến mất lúc 02:00 sáng?
2. Đưa ra bản sửa hoàn chỉnh cho Java 7 / JBoss (và nhận xét kiến trúc khi lưu lượng tăng lên `20.000 req/s`).

**Tiêu chí hoàn thành:**
- [ ] Chỉ ra `removeOnCancelPolicy` mặc định `false` trên `ScheduledThreadPoolExecutor`.
- [ ] Giải thích tại sao `DelayedWorkQueue` chứa 450k phần tử làm `siftUp/siftDown` + GC pause + 1 lock trên 4 thread gây trễ execution.
- [ ] Giải thích đặc tả `scheduleAtFixedRate` tự hủy khi `run()` ném exception không bắt.

<details><summary>💡 Hint</summary>

1. `1.500 req/s × 300 giây = 450.000` task chờ trong `DelayedWorkQueue` nếu `removeOnCancelPolicy` chưa bật `true`! Dù chúng có cờ `state = CANCELLED`, chúng vẫn nằm lỳ trong mảng heap suốt 5 phút cho đến khi lết lên tới `queue[0]` mới bị vứt bỏ!
2. Ngoài `setRemoveOnCancelPolicy(true)`, với `1.500–20.000` timeout/giây, nếu `callBankGateway` đã có socket read timeout ở tầng HTTP client (`HttpClient` / `HttpURLConnection.setReadTimeout`) thì không cần tạo thêm `ScheduledFutureTask` rác cho từng request; hoặc dùng **Hashed Timing Wheel**!
</details>

