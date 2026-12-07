# DSA-05 · Đáp án — Graph, BFS, DFS, Topological sort

> ⚠️ **Chỉ mở sau sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. Đồ thị `A -> B, A -> C, B -> D, C -> D` **KHÔNG có chu trình** (nó là một **DAG** hình kim cương). Có đúng **2 thứ tự Topological Sort hợp lệ**: `[A, B, C, D]` và `[A, C, B, D]`.
2. **Vì sao dùng 1 tập `visited` boolean sai ở `D`:**
   - DFS đi nhánh `A -> B -> D`, thêm `D` vào `visited` rồi quay lui về `A`.
   - DFS đi tiếp nhánh `A -> C -> D`: khi đứng ở `C` kiểm tra kề `D`, thấy `visited.contains("D") == true` $\implies$ code ngây thơ tưởng đó là back-edge quay về tổ tiên đang đi và **báo nhầm có chu trình**, trong khi `D` thực ra thuộc một nhánh đã duyệt xong từ trước!
   - Dùng 3 màu khắc phục hoàn toàn: khi xong nhánh `B -> D`, `D` chuyển sang **`VISITED` (Đen)**, còn chỉ khi gặp lại đỉnh đang **`VISITING` (Xám)** mới kết luận có cycle!
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **So sánh bộ nhớ cho `V = 50.000`, `E = 150.000`:**
   - **Adjacency Matrix (`boolean[50_000][50_000]`):** $50.000 \times 50.000 = \mathbf{2.500.000.000}$ ô `boolean` (mỗi `boolean` Java tốn ~1 byte trong mảng) $\approx$ **`2,5 GB` RAM** (và $99,994\%$ là số `false` vô ích!).
   - **Adjacency List:** Chỉ lưu `50.000` danh sách với tổng cộng `150.000` cạnh $\approx$ **vài chục MB RAM** (nhẹ hơn ~**100×**!).
2. **Khi nào Adjacency Matrix vượt trội:** Khi đồ thị nhỏ ($V \le 1.000$–$2.000$) và **rất dày** ($E \approx V^2$), hoặc cần kiểm tra liên tục `hasEdge(u, v)` trong $O(1)$ thuần mảng / thuật toán Floyd-Warshall hoặc nhân ma trận đồ thị.
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Bảng `inDegree` ban đầu** (cạnh `A -> B` nghĩa là `A` phải build trước `B`):
   - `core`: `0`
   - `logging`: `1` (chờ `core`)
   - `db`: `1` (chờ `core`)
   - `auth`: `2` (chờ `logging`, `db`)
   - `api`: `2` (chờ `auth`, `db`)
   **Các Wave song song:**
   - **Wave 1:** `[core]` (giảm `logging` còn `0`, `db` còn `0`)
   - **Wave 2:** `[logging, db]` (giảm `auth` còn `0`, `api` từ `2` còn `1`)
   - **Wave 3:** `[auth]` (giảm `api` từ `1` còn `0`)
   - **Wave 4:** `[api]`
2. **Khi thêm phụ thuộc `core` chờ `api` (`api -> core`):** `inDegree[core]` ban đầu tăng từ `0` lên `1`! Khi bắt đầu thuật toán Kahn, **KHÔNG CÓ module nào có `inDegree == 0`**, vòng lặp dừng ngay với **`processedCount = 0 < 5`** $\implies$ phát hiện ngay có chu trình (`core -> db -> auth -> api -> core`)!
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án — SAI:**
Kết quả cuối cùng có thể vẫn tìm thấy đích, **nhưng hiệu năng và bộ nhớ sụp đổ nghiêm trọng**!
- Nếu đợi tới khi `poll()` mới đánh dấu `visited`, hãy xét đồ thị dạng chuỗi $N$ hình thoi nối tiếp (tầng 1 nối 2 đỉnh tầng 2, mỗi đỉnh tầng 2 đều nối 2 đỉnh tầng 3...): cả 2 đỉnh ở tầng $k$ đều thấy các đỉnh ở tầng $k+1$ *chưa được đánh dấu* nên đều đẩy bản sao vào queue!
- Sau $d$ tầng, số phần tử rác bị nhồi trùng lặp vào queue tăng theo cấp số nhân **$O(2^d)$** thay vì $O(V)$!
- Đánh dấu `visited` **ngay trước khi `queue.offer(next)`** đảm bảo mỗi đỉnh trong toàn đồ thị chỉ được `offer` vào queue **tối đa 1 lần duy nhất**.
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **`TX-1 -> TX-2` trong Wait-For Graph:** Transaction `TX-1` đang bị block (ngủ chờ) một khóa (row/table/advisory lock) mà `TX-2` hiện đang nắm giữ.
2. **Hình chữ Y (`TX-1 -> TX-3`, `TX-2 -> TX-3`):** **KHÔNG phải Deadlock!** Vì `TX-3` không chờ ai cả (bậc ra = `0`, không có chu trình). Khi `TX-3` `COMMIT` và nhả lock, `TX-1` hoặc `TX-2` sẽ chạy tiếp bình thường.
3. **JVM phát hiện deadlock trong `jstack` / `ThreadMXBean`:** JVM theo dõi thread nào đang `BLOCKED` chờ monitor nào (hoặc `LockSupport.park` với `AbstractOwnableSynchronizer.getExclusiveOwnerThread()`), dựng Wait-For Graph giữa các thread bị kẹt và tìm **chu trình đóng** để in chi tiết stack trace + lock object trong báo cáo `Found one Java-level deadlock`.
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
Output thực tế trên máy soạn:
- `3/3` tests trong `GraphLabTest` pass trong `0.155 s`.
- Phần `[1]`: Kahn chia `7` module thành `5` Waves (`Wave 2: [common-security, db-migration]`, `Wave 3: [payment-service, inventory-service]`).
- Phần `[2]`: Khi `common-security` phụ thuộc ngược `order-service`, `ModuleBuildPlanner` trả về `valid=false` và DFS 3 màu trích xuất đúng vòng `[common-security, payment-service, order-service, common-security]`.
- Phần `[3]`: Wait-For Graph bắt được `[TX-101, TX-102, TX-103, TX-101]`, và `ThreadMXBean.findDeadlockedThreads()` bắt được đúng **`2`** thread deadlock thật rồi tự ngắt an toàn bằng `interrupt()`.
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải — Kiểm tra chu trình trước khi `UPDATE parent_id`:**
```java
public static boolean wouldCreateCycle(Map<Long, Long> parentOf, long nodeId, Long newParentId) {
    if (newParentId == null) {
        return false; // Đưa lên làm root node -> không bao giờ tạo chu trình
    }
    Long cur = newParentId;
    int maxSteps = parentOf.size() + 1; // Chặn vòng lặp vô hạn nếu DB sẵn có dữ liệu hỏng
    while (cur != null && maxSteps-- > 0) {
        if (cur.longValue() == nodeId) {
            return true; // newParentId là chính nodeId hoặc là con cháu của nodeId -> sẽ tạo cycle!
        }
        cur = parentOf.get(cur);
    }
    return false;
}
```
- **Giải thích:** Một node trong cây chỉ có tối đa `1` cha (`parentOf`), nên đi ngược từ `newParentId` lên gốc tốn tối đa $O(\text{depth})$ (không cần cấp phát queue/stack đệ quy). Nếu gặp `nodeId` trên đường đi lên tổ tiên $\implies$ đặt `nodeId` làm con của `newParentId` chắc chắn khép thành vòng tròn!
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem lời giải hoàn chỉnh tại [lab/solutions/CriticalPathBuildEstimator.java](./lab/solutions/CriticalPathBuildEstimator.java).
- Tư duy cốt lõi: Trên DAG, `earliestFinish[v]` phụ thuộc vào người tiền nhiệm hoàn thành **muộn nhất**:
  $$\texttt{earliestFinish}[v] = \max_{(u \to v)} (\texttt{earliestFinish}[u]) + \texttt{duration}[v]$$
- Khi chạy Kahn Topological Sort, mỗi lần hoàn tất `u` đi sang `v`, ta cập nhật `earliestFinish[v]` và lưu `prevOnCritical[v] = u` nếu tìm thấy nhánh dài hơn.
- Chạy `java lab/solutions/CriticalPathBuildEstimator.java` cho ra kết quả:
  `Min parallel build time = 48s | Critical path: [common-model, common-security, payment, order-service, api-gateway]`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Wait-For Graph & Tại sao DB chờ ~`1.000 ms`:**
- **2 bên (`A=101, B=205`):** `TX_A` khóa `101` và chờ `205` (`TX_A -> TX_B`); `TX_B` khóa `205` và chờ `101` (`TX_B -> TX_A`). Tạo chu trình 2 đỉnh `TX_A <-> TX_B`.
- **3 bên (`A -> B -> C -> A`):** `TX_1` giữ `A` chờ `B`, `TX_2` giữ `B` chờ `C`, `TX_3` giữ `C` chờ `A` $\implies$ chu trình 3 đỉnh `TX_1 -> TX_2 -> TX_3 -> TX_1`.
- **Tại sao mất ~`1.000 ms`?** Kiểm tra đồ thị chờ trên mỗi lệnh xin lock rất tốn CPU dưới tải cao. PostgreSQL mặc định đặt **`deadlock_timeout = 1s`** (`1000ms`): một backend process chỉ kích hoạt bộ quét chu trình Wait-For Graph *sau khi ngủ chờ lock đủ `1 giây`*. Trong `1 giây` đó, hàng chục HTTP worker thread của JBoss bị giữ kết nối DB và nghẽn dây chuyền!

**2. Code sửa chuẩn Java 7 / JDBC (Khóa theo thứ tự toàn cục → ép thành DAG):**
```java
public void transfer(Connection conn, long fromId, long toId, BigDecimal amount) throws SQLException {
    if (fromId == toId) {
        throw new IllegalArgumentException("Cannot transfer to same wallet");
    }
    long firstId = Math.min(fromId, toId);
    long secondId = Math.max(fromId, toId);

    // Khóa hai dòng theo thứ tự ID tăng dần trong 1 lệnh (hoặc 2 SELECT FOR UPDATE đúng thứ tự firstId -> secondId)
    String lockSql = "SELECT id, balance FROM wallets WHERE id IN (?, ?) ORDER BY id ASC FOR UPDATE";
    try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
        ps.setLong(1, firstId);
        ps.setLong(2, secondId);
        try (ResultSet rs = ps.executeQuery()) {
            // Đọc balance, kiểm tra điều kiện và UPDATE cả 2 ví rồi COMMIT
        }
    }
}
```
- **Chứng minh vô chu trình (DAG):** Mọi transaction chỉ xin lock từ `id` nhỏ $\to$ `id` lớn. Do đó nếu `TX_1` (đang giữ `id_x`) phải chờ `TX_2` (đang giữ `id_y`), ta luôn có **`id_x < id_y`**. Một đồ thị mà mọi cạnh có hướng đều làm tăng ngặt một đại lượng số học ($id_1 < id_2 < \dots < id_k < id_1$ là vô lý!) thì **không bao giờ tồn tại chu trình** $\implies$ xác suất deadlock giảm về **`0`**!

**3. Phá chu trình Maven `fraud-check <-> ledger`:**
- Maven Reactor chạy Topological Sort (Kahn) trên graph `<dependency>` và DFS phát hiện back-edge giữa `fraud-check` và `ledger`.
- **Cách phá vòng lặp:** Áp dụng **Dependency Inversion Principle**: tách các interface/DTO hợp đồng chung (`TransactionCheckedEvent`, `RiskEvaluator` SPI) sang một module nhẹ ở tầng dưới (ví dụ `wallet-contracts`), để cả `ledger` và `fraud-check` đều phụ thuộc một chiều xuống `wallet-contracts`, hoặc giao tiếp bất đồng bộ qua sự kiện miền (Domain Events).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **Adjacency List vs Matrix:** Với đồ thị thưa ($E \approx 3V$), Adjacency List chỉ tốn $O(V + E)$ bộ nhớ thay vì $O(V^2)$ (tiết kiệm hàng GB RAM và duyệt kề nhanh trong $O(\text{deg}(u))$). Matrix chỉ có lợi khi $V$ nhỏ và đồ thị cực dày cần tra `hasEdge(u, v)` trong $O(1)$.
2. **BFS đánh dấu lúc `offer()` & đường ngắn nhất:** Đánh dấu `visited` trước `offer()` tránh cùng 1 đỉnh bị nhiều cha đẩy trùng hàng loạt vào queue (bùng nổ $O(2^V)$). Vì BFS duyệt từng lớp theo khoảng cách `1, 2, 3...` edges, lần đầu chạm đích luôn là đường ít cạnh nhất.
3. **3 màu cho Directed Cycle:** Phân biệt đỉnh đang nằm trên đường đi hiện tại (`VISITING` / Xám) với đỉnh thuộc nhánh đã duyệt xong (`VISITED` / Đen). Phản chứng: DAG kim cương `A -> B, A -> C, B -> D, C -> D` chạm `D` lần 2 từ nhánh `C` — không phải cycle!
4. **Wait-For Graph:** Đỉnh = TX/Thread; cạnh `A -> B` = `A` chờ lock của `B`. Deadlock $\iff$ có chu trình. PostgreSQL chờ `deadlock_timeout = 1s` mới quét cycle và hủy 1 victim; JVM `ThreadMXBean` quét monitor/synchronizer owners. Ngăn triệt để bằng cách ép thứ tự khóa tăng dần theo ID (biến đồ thị thành DAG).
5. **Build tool:** Dùng **Topological Sort (thuật toán Kahn)** trên đồ thị `dependency -> module`. Các module cùng wave có `inDegree == 0` build song song được ngay; khi kết thúc queue mà `processedCount < V` tức có circular dependency, lúc đó chạy DFS 3 màu trích xuất vòng lặp.
</details>

