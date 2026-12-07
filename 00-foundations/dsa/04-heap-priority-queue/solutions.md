# DSA-04 · Đáp án — Heap & Priority Queue

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án — 2 lỗi nghiêm trọng:**
1. **Integer overflow khi ép `(int) (a - b)`:** Với `3_000_000_000L - (-1_000_000_000L) = 4_000_000_000L`, khi ép `(int)` sẽ tràn thành số **âm** (`-294967296`), khiến comparator nói `3 tỷ < -1 tỷ` và phá vỡ hoàn toàn tính bắc cầu của heap!
   - **Sửa:** dùng `Long::compare` (hoặc `Long.compare(a, b)` trên Java 7).
2. **`for (Long x : pq)` KHÔNG duyệt theo thứ tự đã sắp xếp:** Iterator của `PriorityQueue` chỉ chạy tuần tự qua mảng nội bộ `queue[0..size-1]` (mảng heap chỉ đảm bảo cha $\le$ con, không sort ngang hàng).
   - **Sửa:** dùng `while (!pq.isEmpty()) { System.out.println(pq.poll()); }`.
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Tại sao phải dùng Min-Heap (không phải Max-Heap) cho Top-100 lớn nhất:**
   - Nếu dùng **Max-Heap** kích thước `100`, đỉnh `heap.peek()` là phần tử *lớn nhất* (`#1`), còn phần tử yếu nhất trong Top-100 (`#100`) nằm tít ở đáy lá nào đó — khi có số mới `x` tới, bạn **không biết được `x` có lớn hơn `#100` hay không** và không đẩy `#100` ra khỏi heap được trong $O(1)$! (Nếu nhét hết vào Max-Heap rồi mới `poll` 100 lần thì tốn `1 tỷ` phần tử RAM $\implies$ OOM ngay!)
   - Ngược lại, **Min-Heap** kích thước `100` giữ đúng phần tử **nhỏ nhất trong Top-100 (`#100`) ở ngay đỉnh `heap.peek()`**! Mỗi số mới `x` đến chỉ cần 1 phép so sánh `x > heap.peek()` ($O(1)$): nhỏ hơn thì vứt ngay, lớn hơn thì đuổi `#100` ra và đưa `x` vào ($O(\log 100)$). RAM cố định đúng `100` phần tử!
2. **`replaceRoot(x)` vs `poll() + offer(x)`:**
   `poll()` làm `1` lần `siftDown` (kéo phần tử cuối lên rồi đẩy xuống), sau đó `offer(x)` lại đặt `x` xuống cuối rồi `siftUp` ngược lên (`2` lượt dịch chuyển). `replaceRoot(x)` đặt thẳng `x` vào `heap[0]` và chỉ chạy **đúng `1` lần `siftDown`**, giảm phân nửa số lần so sánh & ghi mảng!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Tại sao bỏ qua chỉ số `4..8`?** Với mảng độ dài $n = 9$, các phần tử có chỉ số từ $\lfloor n/2 \rfloor = 4$ đến $n - 1 = 8$ đều **không có con nào** (`2*4 + 1 = 9 >= 9`). Một cây 1 node tự nó đã là Min-Heap hợp lệ nên không cần `siftDown`. Chỉ cần xử lý từ nút cha cuối cùng `i = (9 / 2) - 1 = 3` lùi về `0`.
2. **Trace Floyd `heapify` trên `[45, 12, 88, 3, 27, 19, 64, 1, 9]`:**
   - `i = 3` (`val=3`, con tại `7: 1`, `8: 9`): đổi `3 <-> 1` $\implies$ `[45, 12, 88, 1, 27, 19, 64, 3, 9]`.
   - `i = 2` (`val=88`, con tại `5: 19`, `6: 64`): đổi `88 <-> 19` $\implies$ `[45, 12, 19, 1, 27, 88, 64, 3, 9]`.
   - `i = 1` (`val=12`, con tại `3: 1`, `4: 27`): đổi `12 <-> 1`, rồi tại `3` (`12` vs `7: 3`, `8: 9`) đổi `12 <-> 3` $\implies$ `[45, 1, 19, 3, 27, 88, 64, 12, 9]`.
   - `i = 0` (`val=45`, con tại `1: 1`, `2: 19`): đổi `45 <-> 1`, rồi xuống `1` (`3` vs `27`) đổi `45 <-> 3`, rồi xuống `3` (`12` vs `9`) đổi `45 <-> 9` $\implies$ kết quả cuối:
     **`[1, 3, 19, 9, 27, 88, 64, 12, 45]`** (thỏa mãn cha $\le$ con ở mọi nhánh!).
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **`ScheduledThreadPoolExecutor`** dùng **`DelayedWorkQueue`** — một Min-Heap mảng nội bộ giữ **`int heapIndex`** bên trong mỗi `ScheduledFutureTask` để có thể xóa task bị `cancel()` ngay ở vị trí bất kỳ trong **$O(\log N)$** thay vì quét $O(N)$.
2. **2 nguy cơ của `java.util.Timer` trên JBoss:**
   - Chỉ có **1 thread duy nhất** thực thi tuần tự mọi task: một task chậm (I/O/DB lock) làm trễ dây chuyền toàn bộ task khác.
   - Bất kỳ `RuntimeException` nào không được catch trong `TimerTask.run()` sẽ **giết chết thread của `Timer`** và mọi task sau đó không bao giờ chạy nữa (`Timer already cancelled`).
3. **Chuyển sang Hashed Timing Wheel khi:** Số lượng timer đồng thời cực lớn (hàng chục nghìn → hàng triệu timer ngắn hạn như socket/RPC timeout mỗi request) khiến thao tác $O(\log N)$ và tranh chấp `ReentrantLock` của `DelayedWorkQueue` trở thành nút thắt CPU, trong khi không cần độ chính xác từng nanosecond.
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án — SAI:**
`PriorityQueue.remove(Object o)` **KHÔNG** chạy trong $O(\log n)$ mà chạy trong **$O(n)$**!
- Lý do: Binary Heap chỉ duy trì bất biến `cha <= con`, chứ không có thứ tự trái-nhỏ-phải-lớn như BST nên không thể tìm nhị phân vị trí của `o`. `PriorityQueue.remove(o)` phải chạy vòng lặp `indexOf(o)` duyệt tuyến tính mảng $O(n)$ mới tìm được chỉ số `i`, sau đó mới chạy `removeAt(i)` ($O(\log n)$).
- Ngược lại, `DelayedWorkQueue.remove(Runnable)` của `ScheduledThreadPoolExecutor` chạy trong **$O(\log n)$** vì chính task đó (`ScheduledFutureTask`) **lưu sẵn vị trí `heapIndex` của mình**, bỏ qua hoàn toàn bước tìm kiếm $O(n)$!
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
Kết quả tham khảo trên máy soạn (Windows 11 · Intel i5-11400H · JDK 21.0.10):
- `4/4` tests pass.
- Tạo + đọc streaming `1.000.000` dòng log (~`46 MB`): phân tích Top-10 URL mất **`240 ms`**.
- So sánh Top-10 giá trị lớn nhất trên `1.000.000` latency samples:
  - `Min-Heap (RAM = 10 items)`: **`15.04 ms`**
  - `Full Arrays.sort (RAM = 1M items)`: **`137.33 ms`** (Min-Heap nhanh hơn ~`9.1×`, RAM nhỏ hơn `100.000×`).
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải — Merge `K` Sorted Arrays với Min-Heap $O(N \log K)$:**
```java
record Cursor(int arrayIdx, int elemIdx, int value) implements Comparable<Cursor> {
    @Override public int compareTo(Cursor o) {
        return Integer.compare(this.value, o.value);
    }
}

public static List<Integer> mergeKSorted(int[][] arrays) {
    PriorityQueue<Cursor> pq = new PriorityQueue<>(Math.max(1, arrays.length));
    int total = 0;
    for (int i = 0; i < arrays.length; i++) {
        if (arrays[i].length > 0) {
            pq.offer(new Cursor(i, 0, arrays[i][0]));
            total += arrays[i].length;
        }
    }
    List<Integer> merged = new ArrayList<>(total);
    while (!pq.isEmpty()) {
        Cursor c = pq.poll();
        merged.add(c.value());
        int nextIdx = c.elemIdx() + 1;
        if (nextIdx < arrays[c.arrayIdx()].length) {
            pq.offer(new Cursor(c.arrayIdx(), nextIdx, arrays[c.arrayIdx()][nextIdx]));
        }
    }
    return merged;
}
```
- Kích thước `pq` không bao giờ vượt quá `K` phần tử $\implies$ mỗi phần tử vào/ra heap đúng 1 lần mất $O(\log K)$, tổng $O(N \log K)$.
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem mã nguồn đầy đủ tại [lab/solutions/IndexedTimerHeap.java](./lab/solutions/IndexedTimerHeap.java).
- Điểm tinh tế khi xóa tại vị trí `idx` giữa mảng: lấy phần tử cuối `moved` đặt vào `idx`. Vì `moved` có thể đến từ một nhánh hoàn toàn khác nên có 2 khả năng:
  1. `moved` lớn hơn con của `idx` $\implies$ gọi `siftDown(idx, moved)`.
  2. `moved` thực ra *nhỏ hơn* cha của `idx` (`parent(idx)`) $\implies$ `siftDown` không đẩy `moved` đi (`queue.get(idx) == moved`), lúc này phải gọi thêm `siftUp(idx, moved)`!
- Output chạy `java lab/solutions/IndexedTimerHeap.java`:
  `Cancel timeout-order-99 in O(log N): true`
  `Next due at 150ms: heartbeat | remaining=1`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. 3 nguyên nhân gốc:**
1. **`450.000` task đã hủy vẫn kẹt trong RAM (`1.4 GB`):** Mặc định trên `ScheduledThreadPoolExecutor`, thuộc tính `removeOnCancelPolicy` là **`false`**! Khi gọi `timeoutTask.cancel(false)`, JVM chỉ đánh dấu trạng thái task là `CANCELLED` chứ **không gỡ task khỏi mảng `DelayedWorkQueue`**. Với `1.500 req/s × 300s = 450.000` task (mỗi task giữ closure tham chiếu `txId` + lớp ẩn danh), tất cả nằm kẹt trong Old Gen suốt 5 phút cho đến khi lần lượt tới giờ hẹn mới bị dọn.
2. **Task timeout thật bị trễ `8 giây` dù CPU chỉ 35%:**
   - Do `DelayedWorkQueue` bị phình lên `450.000` phần tử (thay vì vài trăm task thực sự còn sống), mọi thao tác `offer` / `poll` bị chậm theo $\log_2(450000) \approx 19$ bước dưới **1 `ReentrantLock` chung** giữa toàn bộ HTTP threads và 4 scheduler worker threads (lock contention cực cao dù CPU toàn hệ thống mới 35%!).
   - Thêm vào đó, 4 worker thread vẫn phải chạy qua và dọn dẹp hàng loạt task `CANCELLED` khi chúng trồi lên `queue[0]` + tác động pause của GC trên `1.4 GB` rác Old Gen.
3. **`syncJob` biến mất lúc 02:00 sáng:** Theo contract của `ScheduledThreadPoolExecutor.scheduleAtFixedRate`, nếu bất kỳ lần thực thi nào ném ra `Exception`/`Error` không được catch bên trong `run()`, scheduler **tự động ngừng toàn bộ các lần chạy kế tiếp của task đó** (và không in stacktrace ra stderr trừ khi bạn giữ `ScheduledFuture` và gọi `.get()`).

**2. Bản sửa chuẩn cho Java 7 / JBoss:**
```java
private static final ScheduledThreadPoolExecutor TIMEOUT_SCHEDULER =
        new ScheduledThreadPoolExecutor(4);

static {
    // Bắt buộc: gỡ ngay task bị cancel khỏi DelayedWorkQueue trong O(log N) nhờ heapIndex!
    TIMEOUT_SCHEDULER.setRemoveOnCancelPolicy(true);
}

// Với scheduleAtFixedRate: luôn bọc try-catch(Throwable) để không bao giờ chết ngầm!
TIMEOUT_SCHEDULER.scheduleAtFixedRate(new Runnable() {
    @Override public void run() {
        try {
            runSyncJob();
        } catch (Throwable t) {
            LOGGER.error("syncJob failed", t);
        }
    }
}, 0, 1, TimeUnit.MINUTES);
```
- **Lưu ý kiến trúc:** Khi `callBankGateway` đã có socket connect/read timeout trên HTTP client, không nên tạo thêm `ScheduledFutureTask` cho mỗi request; ở mức `20.000 req/s`, nếu bắt buộc có timer tầng ứng dụng, hãy chuyển sang **Hashed Timing Wheel** ($O(1)$).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Công thức & `siftUp`/`siftDown`:** `parent = (i - 1) >>> 1`, `left = 2*i + 1`, `right = 2*i + 2`. `offer(x)` đặt vào cuối mảng rồi `siftUp` so ngược lên cha cho tới khi `cha <= x`; `poll()` lấy `heap[0]`, bốc phần tử cuối lên `0` rồi `siftDown` chọn con nhỏ hơn để đẩy xuống tới khi `x <= minChild`.
2. **Floyd `heapify` $O(N)$:** Nửa sau mảng (`i >= N/2`) là nút lá, không cần chạy `siftDown`. Các nút gần đáy chiếm số lượng lớn nhất nhưng chỉ tụt tối đa `1–2` tầng; tổng chi phí chuỗi hình học $\sum_{h=0}^{\log N} \frac{N}{2^{h+1}} \cdot h \le 2N = O(N)$.
3. **Top-K lớn nhất trên stream vô hạn:** Dùng **Min-Heap kích thước `K`** (nếu có sẵn giá trị) giữ ngưỡng `#K` ở `heap.peek()`: `x <= peek` thì bỏ, `x > peek` thì `replaceRoot(x)` ($O(N \log K)$, RAM $O(K)$). Max-Heap sai vì không biết/không đuổi được phần tử nhỏ nhất trong Top-K. Nếu đếm tần suất với số khóa vô hạn thì kết hợp Count-Min Sketch / Space-Saving + Min-Heap.
4. **`ScheduledThreadPoolExecutor`:** Dùng **`DelayedWorkQueue`** (Binary Min-Heap mảng theo `time`), mỗi `ScheduledFutureTask` giữ thêm **`heapIndex`** để `remove(task)` khi `cancel()` chạy trong **$O(\log N)$** (thay vì $O(N)$ như `PriorityQueue`/`DelayQueue`).
5. **Chuyển sang Hashed Timing Wheel khi:** Số lượng timer đồng thời quá lớn (hàng chục nghìn → hàng triệu timeout ngắn hạn) khiến $O(\log N)$ heap + `ReentrantLock` contention thành nút thắt cổ chai, và chấp nhận làm tròn theo `tickDuration`.
</details>

