# DSA-05 · Bài tập — Graph, BFS, DFS, Topological sort

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc biểu diễn đồ thị, BFS/DFS, Kahn topo sort, 3-color cycle & Wait-For Graph | 5 | 20' |
| 🟡 L2 — Apply | Chạy lab module graph + deadlock thật, giải bài Critical Path trên DAG | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: Deadlock dây chuyền DB + Circular Spring/Module Dependency | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. Vì sao đồ thị kim cương `A -> B, A -> C, B -> D, C -> D` đánh bại code DFS 1 màu?
Cho đồ thị có hướng `A -> B`, `A -> C`, `B -> D`, `C -> D`.
1. Đồ thị này có chu trình không? Có mấy thứ tự Topological Sort hợp lệ?
2. Giải thích vì sao nếu dùng `Set<String> visited` duy nhất mà không có trạng thái `VISITING`, thuật toán DFS sẽ kết luận sai ở đỉnh `D`.

---

### E2. Adjacency List vs Adjacency Matrix trong bài toán thực tế
Một hệ thống có `50.000` microservices/endpoints, mỗi endpoint gọi trung bình `3` service khác.
1. Tính bộ nhớ tối thiểu để lưu bằng Adjacency Matrix (`boolean[50_000][50_000]`) so với Adjacency List.
2. Trong tình huống nào (hiếm gặp hơn) Adjacency Matrix lại vượt trội hơn Adjacency List?

---

### E3. Thứ tự các bước trong thuật toán Kahn (Topological Sort)
Cho 5 module và phụ thuộc:
- `core`: không phụ thuộc
- `logging`: phụ thuộc `core`
- `db`: phụ thuộc `core`
- `auth`: phụ thuộc `logging`, `db`
- `api`: phụ thuộc `auth`, `db`

1. Lập bảng `inDegree` ban đầu và liệt kê từng **Wave** build song song của thuật toán Kahn.
2. Nếu dev thêm cạnh phụ thuộc `core` vào `api` (`api -> core`), chuyện gì xảy ra với biến `processedCount` trong thuật toán Kahn?

---

### E4. Đúng hay Sai + giải thích: "Trong BFS, đánh dấu `visited` lúc `poll()` hay lúc `offer()` đều cho kết quả như nhau"
Phân tích điều gì xảy ra với một đồ thị dạng lưới hoặc nhiều đường cắt nhau khi đặt `visited.add(next)` sau lúc `queue.poll()` thay vì ngay trước `queue.offer(next)`.

---

### E5. Wait-For Graph trong PostgreSQL & JVM
1. Trong Wait-For Graph, một cạnh `TX-1 -> TX-2` nghĩa là gì?
2. Nếu Wait-For Graph có hình chữ Y (`TX-1 -> TX-3` và `TX-2 -> TX-3`, trong khi `TX-3` không chờ ai), đây có phải Deadlock không? Giải thích.
3. Khi 2 thread Java cùng chờ monitor `synchronized`, làm thế nào JVM phát hiện và báo cáo được trong `jstack` / `ThreadMXBean`?

---

## 🟡 L2 — Apply

### E6. Chạy Lab Module Graph, Circular Dependency & JVM `ThreadMXBean` Deadlock
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `DirectedGraph.java`, `ModuleBuildPlanner.java`, `WaitForDeadlockDetector.java`.
**Yêu cầu:**
1. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
2. Quan sát 5 Wave build song song ở phần `[1]`, chuỗi vòng lặp bị bắt ở phần `[2]`, và số thread deadlock được `ThreadMXBean.findDeadlockedThreads()` phát hiện ở phần `[3]`.

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `3/3` tests.
- [ ] Giải thích chính xác đoạn code trong `WaitForDeadlockDetector.reproduceAndDetectJvmDeadlock()` vì sao luôn dọn sạch thread mà không làm treo `mvn verify`.

<details><summary>💡 Hint</summary>

`WaitForDeadlockDetector` dùng `ReentrantLock.lockInterruptibly()` thay vì `synchronized` block cứng! Do đó trong khối `finally`, khi gọi `t1.interrupt(); t2.interrupt();`, cả 2 thread bị kẹt lập tức thoát khỏi trạng thái `WAITING` qua `InterruptedException` và kết thúc an toàn trong vài mili-giây.
</details>

---

### E7. Phát hiện và ngăn chặn chu trình khi cập nhật cây danh mục (`parent_id`)
**Bối cảnh:** Trong hệ thống nghiệp vụ Java 7 / JDBC, người dùng có thể sửa `category.parent_id` từ giao diện quản trị. Nếu user chọn `parent_id` là chính nó hoặc một node con cháu của nó, cây biến thành chu trình và làm sập job xuất báo cáo đệ quy!
**Yêu cầu:**
1. Viết hàm `boolean wouldCreateCycle(Map<Long, Long> parentOf, long nodeId, Long newParentId)` kiểm tra **trước khi chạy SQL `UPDATE`** xem việc đặt `parent(nodeId) = newParentId` có tạo chu trình không (độ phức tạp $O(\text{depth})$, không cần dựng cả đồ thị lớn!).
2. Viết test JUnit kiểm chứng với 3 trường hợp: gán tự trỏ chính mình (`nodeId == newParentId`), gán `parent` là con cháu (tạo cycle 3 node), và gán sang nhánh hợp lệ khác.

**Tiêu chí hoàn thành:**
- [ ] Phát hiện được mọi cycle kể cả tự trỏ (`A -> A`) và cycle gián tiếp (`A -> B -> C -> A`), trả về `false` cho di chuyển nhánh hợp lệ.

<details><summary>💡 Hint</summary>

Để gán `nodeId` làm con của `newParentId` không tạo chu trình, chỉ cần đi ngược từ `cur = newParentId` lên cha của nó (`cur = parentOf.get(cur)`) cho tới `null`: nếu trên đường đi lên gốc mà **chạm lại `nodeId`**, chứng tỏ `newParentId` đang là hậu duệ của `nodeId` $\implies$ gán xong sẽ thành vòng tròn (`return true`)! (Đừng quên đặt giới hạn bước tối đa để phòng dữ liệu cũ đã có sẵn chu trình!)
</details>

---

### E8. Tính Critical Path (thời gian build ngắn nhất có thể) của hệ thống Multi-Module
**Bối cảnh:** Trong `ModuleBuildPlanner`, ngay cả khi CI runner có vô hạn CPU cores (`mvn -T 16`), tổng thời gian build vẫn bị khống chế bởi **đường phụ thuộc dài nhất (Critical Path)** từ `Wave 1` tới module cuối!
**Yêu cầu:**
1. Đọc đề bài và tự cài thuật toán tính `minParallelBuildSeconds` + chuỗi module bottleneck trên DAG có trọng số `buildSeconds` cho từng module (dựa trên Topological Sort Kahn).
2. Đối chiếu với lời giải tại `lab/solutions/CriticalPathBuildEstimator.java` và chạy `java solutions\CriticalPathBuildEstimator.java`.

**Tiêu chí hoàn thành:**
- [ ] Tính đúng `earliestFinish[v] = max(earliestFinish[u]) + duration[v]` theo thứ tự topological.
- [ ] In ra được cả tổng thời gian tối thiểu (`48s` trên bộ dữ liệu mẫu) lẫn danh sách chuỗi module bottleneck.

<details><summary>💡 Hint</summary>

Khởi tạo `earliestFinish[m] = duration[m]`. Trong vòng lặp Kahn, khi lấy xong đỉnh `u` và đi qua cạnh `u -> v`, cập nhật `earliestFinish[v] = Math.max(earliestFinish[v], earliestFinish[u] + duration[v])` (nhớ lưu `prevOnCritical[v] = u` mỗi khi đạt giá trị `max` mới để truy vết ngược lại chuỗi Critical Path!).
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: Deadlock 40 lần/phút ở API chuyển tiền & Lỗi Circular Dependency lúc nâng cấp module
**Tình huống:**
> Hệ thống ví điện tử **Java 7 / JBoss AS 7.1.1 / PostgreSQL** gặp 2 sự cố trong cùng một tuần:
> 1. **Production DB Deadlock (40 lỗi/phút giờ cao điểm):** API `transfer(fromWalletId, toWalletId, amount)` thực hiện:
>    ```sql
>    BEGIN;
>    SELECT balance FROM wallets WHERE id = :fromId FOR UPDATE;
>    SELECT balance FROM wallets WHERE id = :toId   FOR UPDATE;
>    -- ... kiểm tra đủ tiền, cộng trừ balance ...
>    COMMIT;
>    ```
>    Khi 2 người dùng A (`id=101`) và B (`id=205`) chuyển tiền qua lại cho nhau cùng lúc, PostgreSQL báo:
>    `ERROR: deadlock detected | Process 412 waits for ShareLock on transaction 88912; blocked by process 419.`
>    Tuy nhiên ở các giao dịch 3 bên (`A -> B`, `B -> C`, `C -> A`), kỹ sư thấy DB mất đúng **`~1.000 ms` (`1 giây`)** trước khi ném lỗi, làm cạn hết thread pool của JBoss!
> 2. **Module Refactoring Failure:** Nhóm tách code thành `wallet-core`, `ledger`, `fraud-check`, `notification`, nhưng lúc build Maven báo:
>    `[ERROR] The projects in the reactor contain a cyclic reference: Edge between 'Vertex{label='fraud-check'}' and 'Vertex{label='ledger'}' introduces to cycle in the graph`

**Yêu cầu:**
1. Vẽ/mô tả **Wait-For Graph** cho cả tình huống 2 bên (`A <-> B`) và 3 bên (`A -> B -> C -> A`), và giải thích **tại sao PostgreSQL chờ đúng ~`1.000 ms`** mới hủy transaction (gây nghẽn JBoss thread pool).
2. Viết lại code **Java 7 / JDBC** cho hàm `transfer(...)` triệt tiêu hoàn toàn deadlock về mặt toán học (chứng minh bằng tính chất DAG!).
3. Giải thích cách Maven phát hiện lỗi `cyclic reference` và đề xuất mẫu thiết kế (Dependency Inversion / Event) phá vỡ chu trình giữa `fraud-check` và `ledger`.

**Tiêu chí hoàn thành:**
- [ ] Giải thích chính xác `deadlock_timeout = 1s` của PostgreSQL và cơ chế Wait-For Graph.
- [ ] Code Java 7 sắp xếp thứ tự khóa (`Math.min(fromId, toId)` trước `Math.max(fromId, toId)`) + chứng minh mọi cạnh Wait-For Graph chỉ đi từ ID nhỏ $\to$ lớn nên vô chu trình.
- [ ] Đưa ra hướng tách interface (`shared-events` / `fraud-spi`) phá chu trình build.

<details><summary>💡 Hint</summary>

1. Nếu khóa `wallet` theo thứ tự `first = Math.min(fromId, toId)`, `second = Math.max(fromId, toId)` (lưu ý xử lý thêm case `fromId == toId` tự chuyển cho chính mình!), thì không bao giờ có transaction nào giữ lock ở ID lớn mà đi chờ lock ở ID nhỏ hơn. Wait-For Graph khi đó chỉ có thể tạo cạnh $u \to v$ với điều kiện đơn điệu tăng về ID (hoặc giảm tùy quy ước chờ) $\implies$ không thể khép thành vòng tròn!
2. Với `fraud-check <-> ledger`, rút interface hoặc event DTO chung sang một module cấp dưới (như `wallet-api` / `shared-kernel`) mà cả hai cùng phụ thuộc một chiều!
</details>

