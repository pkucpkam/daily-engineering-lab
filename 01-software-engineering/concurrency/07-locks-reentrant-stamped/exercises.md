# CONC-07 · Bài tập — ReentrantLock, ReadWriteLock, StampedLock

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm AQS, fairness tax, `Condition`, `ReadWriteLock` vs `StampedLock` | 5 | 25' |
| 🟡 L2 — Apply | Chạy benchmark 3-lock, thử `tryLock` & cài `StampedGeoPointCache` nâng khóa | 3 | 70' |
| 🔴 L3 — Deep | Ticket Production: Treo toàn hệ thống do self-deadlock `StampedLock` & Nỗi oan đổi `synchronized` sang `RWLock` | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao đoạn code `ReentrantLock` rất phổ biến của dev mới dưới đây lại cực kỳ nguy hiểm?
```java
try {
    if (lock.tryLock(100, TimeUnit.MILLISECONDS)) {
        processOrder();
    }
} finally {
    lock.unlock();
}
```
Chỉ ra **2 lỗi kinh điển** khi đặt `tryLock` hoặc `lock()` bên trong khối `try { ... } finally { lock.unlock(); }`.

---

### E2. Tại sao trong AQS chỉ có duy nhất một biến `int state` mà `ReentrantReadWriteLock` vẫn đếm độc lập được cả số Reader lẫn số Writer?
Giải thích cách chia bit trên 32-bit `state` và cơ chế ngăn **Writer Starvation** khi đầu hàng đợi CLH đang là một Writer.

---

### E3. Hai bug chết người nếu viết `StampedLock` Optimistic Read theo kiểu "lười biếng" sau:
```java
double computeNormBuggy() {
    long stamp = sl.tryOptimisticRead();
    if (!sl.validate(stamp)) {
        stamp = sl.readLock();
        try {
            return Math.hypot(x, y);
        } finally {
            sl.unlockRead(stamp);
        }
    }
    return Math.hypot(x, y); // (A) Đọc x, y SAU KHI đã validate(stamp)!
}
```
Tại sao dòng `(A)` chắc chắn sẽ gây **torn read (`(x mới, y cũ)`)** dù đã gọi `sl.validate(stamp)`? Sửa lại theo đúng chuẩn 4 bước.

---

### E4. Khi nào KHÔNG nên thay `synchronized` bằng `ReentrantReadWriteLock`?
Dựa vào cơ chế nội bộ của `readLock().lock()` trên AQS `state`, giải thích lý do kết quả đo lab chỉ ra `ReentrantReadWriteLock` (`897 ms`) lại **chậm hơn `synchronized` (`95 ms`) gần 10 lần** ở bài toán đọc 2 trường đơn giản.

---

### E5. Tại sao Producer-Consumer dùng `ReentrantLock` + `2 Condition` (`notFull`, `notEmpty`) lại sạch hơn `synchronized` + `wait/notify`?
Phân tích hiện tượng "đánh thức nhầm chuồng" nếu dùng `synchronized` + `notify()` (chỉ đánh thức 1 thread bất kỳ) khi cả hàng Producer lẫn hàng Consumer đang cùng chờ trên 1 monitor.

---

## 🟡 L2 — Apply

### E6. Benchmark 3 cơ chế khóa (`synchronized` vs `RWLock` vs `StampedLock`) & Đo thuế Fairness
<details><summary>💡 Hint (mở nếu cần)</summary>

Mở `ReadHeavyCacheBenchmark.java` và `LocksLabRunner.java` trong `./lab/`, chạy `mvn -o -B exec:java` và quan sát mục `[1]`, `[2]`, `[3]`.

</details>

1. Chạy `mvn -o -B verify exec:java` trong `./lab/`.
2. Đối chiếu kết quả phần `[1]` (`11 readers + 1 writer`), `[2]` (`12 readers`), `[3]` (`nonFair` vs `fair(FIFO)`).
3. Tính tỷ lệ tốc độ của `StampedLock` so với `ReentrantReadWriteLock` trong hai bài đo và tỷ lệ `optimisticHits / totalReads`.

---

### E7. Kiểm chứng Non-Reentrant của `StampedLock` và thử `DualConditionBoundedQueue`
<details><summary>💡 Hint (mở nếu cần)</summary>

Xem `StampedOptimisticCache.isNonReentrantWriteVerified()` và `DualConditionBoundedQueue` trong `ReadHeavyCacheBenchmark.java` cùng `LocksLabTest.java`.

</details>

1. Trong `isNonReentrantWriteVerified()`, tại sao tác giả dùng **`sl.tryWriteLock()`** (kiểm tra trả về `0L`) để kiểm chứng non-reentrant thay vì gọi thẳng `sl.writeLock()` bên trong `writeLock()`? Chuyện gì xảy ra nếu test gọi `sl.writeLock()` lần 2?
2. Xem lại `DualConditionBoundedQueue.put()` và `take()`: tại sao dù dùng `Condition.await()`, ta **VẪN PHẢI bọc trong vòng lặp `while (items.size() == capacity)`** chứ không dùng `if`?

---

### E8. Nâng cấp từ `readLock` sang `writeLock` (`tryConvertToWriteLock`) với `StampedLock`
<details><summary>💡 Hint (mở nếu cần)</summary>

Tham khảo [StampedGeoPointCache.java](./lab/solutions/StampedGeoPointCache.java). Nhớ rằng `tryConvertToWriteLock(stamp)` trả về `0L` nếu thất bại (khi đang có reader khác cùng giữ khóa), lúc đó phải `unlockRead(stamp)` trước rồi mới `writeLock()` (nâng cấp an toàn) và kiểm tra lại điều kiện trong vòng `while`!

</details>

Xem và giải thích hàm `moveIfAt(expectedX, expectedY, newX, newY)` trong [StampedGeoPointCache.java](./lab/solutions/StampedGeoPointCache.java):
1. Chạy thử `java .\solutions\StampedGeoPointCache.java`.
2. Giải thích tại sao khi `tryConvertToWriteLock(stamp)` trả về `0L`, ta bắt buộc phải nhả `unlockRead(stamp)` rồi mới xin `writeLock()`, **và sau đó vòng lặp `while` lại chạy kiểm tra `(x == expectedX && y == expectedY)` thêm lần nữa**? Nếu đổi `while` thành `if` sẽ gặp bug gì?

---

## 🔴 L3 — Deep

### E9. Ticket Production: Server treo toàn bộ luồng cập nhật Geo-Cache & Tối ưu sai chiều bằng `RWLock`
Bạn nhận được 2 báo cáo hiệu năng và sự cố nghiêm trọng trong một dịch vụ tính cước tài xế (Java 17):

**Sự cố 1 (Treo chết các thread cập nhật vị trí với `StampedLock`):**
Dev đọc bài viết khen `StampedLock` siêu nhanh nên thay `ReentrantReadWriteLock` bằng `StampedLock`:
```java
public void updateDriverZone(String id, Point p) {
    long stamp = sl.writeLock();
    try {
        cache.put(id, p);
        recalculateZoneStats(id); // gọi hàm nội bộ bên dưới!
    } finally {
        sl.unlockWrite(stamp);
    }
}
private void recalculateZoneStats(String id) {
    long readStamp = sl.readLock(); // <-- Gọi lấy readLock từ CHÍNH thread đang giữ writeLock!
    try { ... } finally { sl.unlockRead(readStamp); }
}
```
Sau khi lên production 5 phút, thread dump thấy tất cả các luồng cập nhật đều dừng ở trạng thái **`WAITING` tại `StampedLock.readLock`**, CPU `0%`!

**Sự cố 2 (Dịch vụ Bảng giá — Java 7 / JBoss AS 7.1.1):**
Một EJB Service lưu cặp `(double minPrice, double maxPrice)` được đọc `100,000 lần/giây` (chỉ tính `maxPrice - minPrice` mất `5 nanosecond`) và ghi `10 lần/giây`. Dev kỳ vọng tăng tốc nên thay `synchronized` sang `ReentrantReadWriteLock`, ai dè sau khi deploy p99 latency tăng vọt gấp 4 lần và CPU tăng gấp đôi!

**Yêu cầu:**
1. Giải thích nguyên nhân gây treo ở **Sự cố 1** (`writeLock` lồng `readLock` trên `StampedLock` so với *lock downgrading* hợp lệ ở `ReentrantReadWriteLock`), và đề xuất cách sửa chuẩn xác.
2. Phân tích tại sao **Sự cố 2** lại chậm thảm hại khi đổi sang `ReentrantReadWriteLock`, và đưa ra thiết kế **nhanh nhất không cần `StampedLock`** cho môi trường **Java 7 / JBoss AS 7.1.1**!

<details><summary>💡 Hint</summary>

- **Sự cố 1:** `StampedLock` **không có khái niệm thread ownership / reentrancy**! Ngay cả chính thread đang giữ `writeLock()` khi gọi `readLock()` cũng tự chặn chính mình mãi mãi! Cách sửa: tách `recalculateZoneStatsUnsafe()` không lấy lock (hoặc dùng `tryConvertToReadLock` nếu đã ghi xong muốn nhả dần sang read!).
- **Sự cố 2 (Java 7):** `5 ns` đọc quá ngắn so với 2 lệnh CAS `LOCK CMPXCHG` vào AQS `state` trong `readLock()`/`unlock()`. Trên Java 7 không có `StampedLock`, phương án tối ưu nhất cho `(minPrice, maxPrice)` là bọc thành **immutable object `PriceRange(min, max)` (các field `final`)** đặt sau **1 tham chiếu `volatile PriceRange currentRange;`** (`0` lock khi đọc!) + `synchronized` chỉ dùng bên hàm `update()`!

</details>
