---
id: DSA-05
title: "Graph, BFS, DFS, Topological sort"
domain: 00-foundations/dsa
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [DSA-04]
related_lessons: [CONC-09]
related_existing: []
last_updated: 2026-11-28
---

# DSA-05 · Graph, BFS, DFS, Topological sort

> **TL;DR** — Đồ thị có hướng dùng **Adjacency List** (`Map<V, List<V>>`) tốn bộ nhớ $O(V + E)$ (thay vì ma trận $O(V^2)$) và là mô hình chuẩn phía sau **build tool (Maven Reactor, Gradle)**, **Spring Bean dependency**, và **bộ phát hiện deadlock** trong JVM / PostgreSQL. **Topological Sort (thuật toán Kahn theo `inDegree`)** vừa tìm được thứ tự phụ thuộc hợp lệ (kèm các đợt build song song) vừa phát hiện ngay chu trình nếu `processed < V`. Để truy vết chính xác chu trình có hướng trên đồ thị (kể cả **Wait-For Graph** của deadlock), không được dùng 1 tập `visited` boolean đơn thuần mà phải dùng **DFS 3 màu** (`UNVISITED / VISITING / VISITED`) để phân biệt cấu trúc kim cương hợp lệ với chu trình thật.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | DSA thực dụng |
| **Tiên quyết** | [DSA-04](../04-heap-priority-queue/README.md) |

**Phạm vi bắt buộc**
- biểu diễn graph
- BFS/DFS
- topo sort
- phát hiện chu trình
- ứng dụng: dependency resolution, deadlock detection

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Phát hiện deadlock bằng wait-for graph như thế nào?
- Build tool sắp thứ tự module ra sao?

**Ý tưởng lab / demo**
- Phát hiện chu trình trong dependency graph của các module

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

Ba tình huống hàng ngày của backend engineer thực chất đều là bài toán đồ thị:

1. **Multi-module Maven / Spring báo `Circular dependency` hoặc build sai thứ tự:** Dự án tách thành `20` module (`common-model`, `security`, `inventory`, `payment`, `order`, `gateway`). Khi 2 dev lỡ thêm phụ thuộc vòng chéo (`common-security` gọi sang `order-service`), build thất bại với `The projects in the reactor contain a cyclic reference`. Hiểu Kahn + DFS 3 màu giúp bạn đọc/viết được bộ kiểm tra DAG cho module, workflow job, hay migration script.
2. **Deadlock làm treo cả thread pool hoặc hủy hàng loạt giao dịch DB:** Hai transaction PostgreSQL khóa chéo dòng `id=1` và `id=2`, hoặc 2 thread Java khóa chéo `Lock A` và `Lock B`. Hệ thống phát hiện ra chỉ sau vài mili-giây đến `1 giây` bằng cách dựng **Wait-For Graph** và tìm **chu trình có hướng**.
3. **Dữ liệu cây danh mục / tổ chức trong DB bị chèn nhầm vòng lặp (`A -> B -> A`):** Một API Java 7 dùng DFS đệ quy duyệt cây phòng ban không có đánh dấu 3 màu → gặp bản ghi trỏ vòng tròn lập tức treo CPU rồi nổ `StackOverflowError` sập worker thread trên JBoss!

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung **2 bài toán kinh điển** như sau:

1. **BFS (lan sóng mặt nước) vs DFS (chui hầm sâu):**
   - **BFS** dùng `Queue` (`ArrayDeque`): ném một viên sỏi xuống hồ — sóng lan theo từng vòng đồng tâm khoảng cách `1 hop, 2 hop, 3 hop`. Vừa chạm đích là chắc chắn tìm ra đường **ít bước nhảy nhất** trên đồ thị không trọng số.
   - **DFS** dùng `Stack` (hoặc call stack): chui thẳng vào một ngõ tới tận cùng rồi mới quay lui (*backtrack*). Phù hợp để **phát hiện chu trình**, tìm thành phần liên thông, kiểm tra đường đi phụ thuộc.
2. **Topological Sort (Kahn):** Giống như **xếp lịch nấu ăn**: món nào không phải chờ nguyên liệu sơ chế (`inDegree == 0`) thì nấu ngay ở **Wave 1**; nấu xong món nào thì gạch bỏ điều kiện chờ ở các món sau (`inDegree--`), món nào về `0` đưa vào **Wave 2**!

**Chỗ ẩn dụ không còn đúng:**
Trên **đồ thị có hướng (Directed Graph)**, thấy một đỉnh đã đi qua trước đó **KHÔNG đồng nghĩa có chu trình**! Ví dụ cấu trúc kim cương `A -> B -> D` và `A -> C -> D`: khi DFS đi từ `B` tới `D` xong rồi quay ra đi từ `C` gặp lại `D`, `D` đã đi qua rồi nhưng đồ thị hoàn toàn **không có vòng lặp**. Bạn bắt buộc phải phân biệt *"đang đi dở trên đường hiện tại (`VISITING` / Xám)"* với *"đã thoát ra xong xuôi từ nhánh khác (`VISITED` / Đen)"*.

```mermaid
flowchart LR
    subgraph "DAG Build Graph (Kahn)"
        CM["common-model<br/>(in=0, Wave 1)"] --> CS["common-security<br/>(in=1, Wave 2)"]
        CM --> DBM["db-migration<br/>(in=1, Wave 2)"]
        CS --> PAY["payment-service<br/>(in=2, Wave 3)"]
        CM --> PAY
        DBM --> INV["inventory-service<br/>(in=2, Wave 3)"]
        CM --> INV
        PAY --> ORD["order-service<br/>(in=2, Wave 4)"]
        INV --> ORD
    end

    subgraph "Wait-For Graph (Deadlock!)"
        T1["TX-101"] -->|"chờ lock của"| T2["TX-102"]
        T2 -->|"chờ lock của"| T3["TX-103"]
        T3 -->|"chờ lock của (Cycle!)"| T1
    end
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 Biểu diễn Graph: Adjacency List vs Adjacency Matrix

| Cách biểu diễn | Bộ nhớ | Kiểm tra cạnh `(u, v)` | Duyệt các kề của `u` | Dùng khi nào |
| :--- | :---: | :---: | :---: | :--- |
| **Adjacency List** (`Map<V, Set<V>>` / `List<Integer>[]`) | **$O(V + E)$** | $O(\text{deg}(u))$ (hoặc $O(1)$ nếu `HashSet`) | **$O(\text{deg}(u))$** | **95% bài toán thực tế** (đồ thị thưa: dependency graph, social network, wait-for graph) |
| **Adjacency Matrix** (`boolean[V][V]`) | $O(V^2)$ | **$O(1)$** | $O(V)$ | Đồ thị rất dày ($E \approx V^2$) và $V$ nhỏ (vài trăm → vài nghìn đỉnh) |

Ví dụ: với $V = 100.000$ module/node nhưng mỗi node trung bình chỉ nối `4` cạnh ($E = 400.000$): Adjacency List tốn vài chục MB, còn Adjacency Matrix `boolean[100_000][100_000]` ngốn ngay **`10 GB` RAM**!

### 3.2 BFS, DFS & Phát hiện chu trình 3 màu

- **BFS (`ArrayDeque`):** Đánh dấu `visited` **ngay lúc `offer()` vào queue** (KHÔNG đợi lúc `poll()` mới đánh dấu — nếu đợi lúc `poll()`, cùng 1 đỉnh có thể bị nhét vào queue hàng chục lần bởi nhiều đỉnh cha gây nổ bộ nhớ và sai hiệu năng!).
- **Phát hiện chu trình trên Đồ thị Có hướng (Directed Graph) bằng DFS 3 màu:**
  Mỗi đỉnh mang 1 trong 3 trạng thái:
  1. `UNVISITED` (**Trắng**): chưa từng chạm tới.
  2. `VISITING` (**Xám**): đã bước vào nhưng **chưa thoát khỏi nhánh đệ quy/stack** (đang nằm trên đường đi hiện tại).
  3. `VISITED` (**Đen**): đã duyệt hết toàn bộ con cháu của nó và **không thấy chu trình**.
  - **Quy tắc vàng:** Trong khi duyệt `u -> v`, nếu `color[v] == VISITING` (gặp lại một đỉnh *đang nằm ngay trên nhánh đi hiện tại*) $\implies$ chắc chắn tồn tại **Back-Edge tạo chu trình**! Nếu `color[v] == VISITED` $\implies$ nhánh `v` đã sạch sẽ từ trước, bỏ qua an toàn (tránh báo nhầm ở cấu trúc kim cương!).

*(Lưu ý đối chiếu: Với **đồ thị vô hướng**, phát hiện chu trình đơn giản hơn nhiều bằng DFS kiểm tra `v != parent[u]` hoặc dùng **Disjoint Set / Union-Find** trong gần $O(1)$ mỗi cạnh.)*

### 3.3 Trả lời câu hỏi sâu #1: Phát hiện deadlock bằng Wait-For Graph như thế nào?

Trong cả **Database (PostgreSQL, MySQL InnoDB)** lẫn **JVM (`ThreadMXBean`)**, cơ chế phát hiện deadlock hoạt động qua `3` bước dựa trên **Wait-For Graph**:

1. **Xây dựng đồ thị có hướng `Wait-For Graph`:**
   - **Đỉnh ($V$):** mỗi Transaction (`TX`) hoặc Thread đang hoạt động.
   - **Cạnh có hướng ($u \to v$):** tồn tại cạnh `TX_A -> TX_B` nếu và chỉ nếu **`TX_A` đang bị block (chờ)** một tài nguyên (row lock, table lock, Java monitor / `ReentrantLock`) mà **`TX_B` đang là chủ sở hữu (holder)**.
2. **Tìm chu trình có hướng (Directed Cycle Detection):**
   - Trong môi trường bình thường không deadlock, đồ thị chờ chỉ là cây/rừng không chu trình (ví dụ `TX_A -> TX_B -> TX_C`: `TX_C` đang chạy, chạy xong nhả lock cho `TX_B`, rồi tới `TX_A`).
   - Deadlock xảy ra **khi và chỉ khi** xuất hiện **một chu trình có hướng** (như `TX-101 -> TX-102 -> TX-103 -> TX-101`): không một bên nào trong vòng có thể tự tiến lên để nhả lock!
   - **PostgreSQL** không chạy kiểm tra ngay mọi microsecond vì tốn CPU: khi một transaction chờ lock lâu hơn **`deadlock_timeout`** (mặc định **`1s`**), PostgreSQL mới kích hoạt bộ kiểm tra DFS tìm chu trình trên wait-for graph; nếu thấy chu trình, nó chọn 1 victim để `ABORT` (`ERROR: deadlock detected`) nhằm bẻ gãy vòng lặp cho các bên còn lại chạy tiếp!
   - **JVM (`jstack` / `ThreadMXBean.findDeadlockedThreads()`):** Quét các thread đang `BLOCKED` (chờ `synchronized` monitor) hoặc `WAITING` (chờ `AbstractOwnableSynchronizer` như `ReentrantLock`), nối từ `thread` tới `lock.getOwner()`, rồi chạy tìm chu trình để báo đúng cặp/nhóm thread kẹt nhau. *(Xem thêm ở [CONC-09](../../../01-software-engineering/concurrency/09-deadlock-livelock-starvation/README.md).)*

### 3.4 Trả lời câu hỏi sâu #2: Build tool sắp thứ tự module ra sao?

Các build tool như **Maven (Reactor `ProjectDependencyGraph`)**, **Gradle (Task Execution Graph)**, hay **Spring IoC (`DefaultSingletonBeanRegistry`)** xử lý thứ tự biên dịch/khởi tạo theo mô hình **DAG (Directed Acyclic Graph)** bằng **Topological Sort (thuật toán Kahn)**:

1. **Biểu diễn phụ thuộc:** Nếu module `B` khai báo `<dependency>A</dependency>`, ta dựng cạnh có hướng **`A -> B`** (*`A` phải build xong trước `B`*) và tăng `inDegree[B]++`.
2. **Thuật toán Kahn (theo tầng / parallel waves):**
   - Khởi tạo `Queue` gồm tất cả module có `inDegree == 0` (không phụ thuộc ai — đây là **Wave 1**, build song song được ngay khi chạy `mvn -T 1C`!).
   - Lặp khi `Queue` còn phần tử:
     - Lấy hết các module trong wave hiện tại ra để build; với mỗi `u` build xong, duyệt các module `v` phụ thuộc vào `u`, giảm `inDegree[v]--`.
     - Khi `inDegree[v] == 0` (tức *mọi* dependency của `v` đều đã xong), đẩy `v` vào wave kế tiếp.
3. **Phát hiện Circular Dependency:**
   - Sau khi `Queue` rỗng, nếu số module đã đưa vào kế hoạch build `< tổng số module V` $\implies$ các module còn lại có `inDegree > 0` đều đang kẹt trong (hoặc chờ) một **vòng phụ thuộc chéo**!
   - Khi đó, build tool chạy DFS 3 màu trên phần đỉnh còn lại để in chính xác chuỗi vòng lặp cho developer:
     `[common-security -> payment-service -> order-service -> common-security]`.

---

## 4. Code minh họa

Xem mã nguồn đầy đủ trong [lab/src/main/java/lab/dsa/graph/](./lab/src/main/java/lab/dsa/graph/):

```java
// ❌ SAI: Phát hiện chu trình trên đồ thị CÓ HƯỚNG chỉ dùng 1 Set<String> visited!
// Gặp cấu trúc kim cương (A->B, A->C, B->D, C->D) sẽ báo NHẦM là có cycle tại D!
boolean hasCycleBroken(String u, Set<String> visited) {
    if (visited.contains(u)) return true; // BUG: D đi qua từ nhánh B rồi, nhánh C gặp lại vẫn không phải cycle!
    visited.add(u);
    for (String v : neighbors(u)) {
        if (hasCycleBroken(v, visited)) return true;
    }
    return false;
}
```

```java
// ✅ ĐÚNG: DFS 3 màu (UNVISITED / VISITING / VISITED) phân biệt nhánh đang đi vs nhánh đã xong!
if (colors.get(v) == Color.VISITING) {
    return extractCycle(u, v, parent); // Chạm lại đỉnh ĐANG trên đường đi hiện tại -> Cycle thật 100%!
}
if (colors.get(v) == Color.UNVISITED) {
    parent.put(v, u);
    // đệ quy tiếp, chỉ đánh dấu VISITED (Đen) sau khi duyệt xong hết các con của u
}
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên **Java 7 / JBoss AS 7.1.1**:
1. **Phát hiện deadlock thread pool ngay trên JBoss đang treo:** Chạy `kill -3 <PID>` (hoặc `jstack <PID>` — xem [LNX-01](../../../02-devops-and-cloud/linux-networking/01-processes-signals/README.md)), JVM tự chạy thuật toán tìm chu trình Wait-For Graph và in hẳn mục **`Found one Java-level deadlock:`** ở cuối thread dump!
2. **Tránh `StackOverflowError` khi duyệt graph/tree sâu trên Java 7:** Khi viết bộ kiểm tra cây danh mục / quyền hạn / bill-of-materials bằng JDBC trên JBoss (stack mỗi thread thường chỉ `512 KB–1 MB`), đồ thị/cây `~5.000` cấp dễ làm tràn stack đệ quy. Hãy viết DFS lặp dùng `Deque<Frame>` (`ArrayDeque` có sẵn từ Java 6) thay cho đệ quy nếu độ sâu dữ liệu không giới hạn.

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **JUnit (`GraphLabTest`):** **3/3 tests pass** (trong `0.155 s`), kiểm chứng Kahn topological sort, bảo vệ cấu trúc kim cương không bị báo nhầm chu trình, và phát hiện deadlock thật.
2. **Kahn Topological Sort & Parallel Waves (`7` modules):**
   ```text
   Wave 1 (build song song): [common-model]
   Wave 2 (build song song): [common-security, db-migration]
   Wave 3 (build song song): [payment-service, inventory-service]
   Wave 4 (build song song): [order-service]
   Wave 5 (build song song): [api-gateway]
   ```
3. **Phát hiện Circular Dependency (`common-security` phụ thuộc ngược `order-service`):**
   - `Build plan valid=false | Cycle detected: [common-security, payment-service, order-service, common-security]`
4. **Wait-For Graph & Deadlock thật trên JVM:**
   - DB Wait-For Graph cycle: `[TX-101, TX-102, TX-103, TX-101]`
   - `ManagementFactory.getThreadMXBean().findDeadlockedThreads()` phát hiện chính xác **`2`** thread deadlock thật (`deadlock-demo-t1` & `deadlock-demo-t2`).

*(Chi tiết hướng dẫn & mở rộng bài toán Critical Path xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Thuật toán / Cấu trúc | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **Kahn's Topological Sort (BFS + `inDegree`)** | Trả về cả thứ tự hợp lệ lẫn **các wave song song**, không lo `StackOverflowError` | Muốn in ra đúng chuỗi chu trình cụ thể vẫn cần thêm bước DFS/lần ngược | Lập lịch build module, DAG workflow, chạy task song song theo tầng |
| **DFS 3 màu** | Trích xuất ngay chính xác **chuỗi vòng lặp `[A -> B -> A]`** ngay khi chạm back-edge | Bản đệ quy dễ tràn stack nếu đồ thị có đường đi sâu hàng chục nghìn đỉnh | Kiểm tra circular reference, deadlock cycle trace, kiểm tra DAG hợp lệ |
| **BFS (`ArrayDeque`)** | Tìm được **đường đi ngắn nhất theo số cạnh** (không trọng số) ngay khi vừa chạm đích | Tốn RAM bằng bề rộng lớn nhất của đồ thị (`O(V)`) | Tìm khoảng cách hop (network hops, cấp độ kết nối, reachability) |
| **Dijkstra (Binary Heap)** | Tìm đường đi ngắn nhất khi cạnh **có trọng số không âm** | Tốn $O((V + E) \log V)$ thay vì $O(V + E)$ | Định tuyến mạng có latency/chi phí trên từng cạnh |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Đánh dấu `visited` ở lúc `poll()` thay vì lúc `offer()` trong BFS** — *Triệu chứng:* Cùng một đỉnh bị đẩy vào queue hàng nghìn lần trên đồ thị có nhiều cạnh hội tụ (như lưới/kim cương nối tiếp), khiến thuật toán $O(V + E)$ nổ thành $O(2^V)$ và văng `OutOfMemoryError`. *Nguyên nhân:* Khi đỉnh `D` còn đang nằm chờ trong queue, `B` và `C` đều thấy `D` chưa `visited` nên cùng `offer(D)`. *Cách tránh:* Luôn đưa vào `visited` (hoặc `parent.put(v, u)`) **ngay trước khi `queue.offer(v)`**.
2. **Dùng 1 tập `visited` boolean để tìm cycle trên đồ thị có hướng** — *Triệu chứng:* Hệ thống báo lỗi giả `Circular dependency` cho một DAG kim cương hoàn toàn hợp lệ (`A -> B, A -> C, B -> D, C -> D`). *Nguyên nhân:* Nhầm lẫn giữa "đã từng đi qua từ nhánh khác (`VISITED`)" và "đang đi trên chính nhánh hiện tại (`VISITING`)". *Cách tránh:* Luôn dùng 3 trạng thái màu (hoặc thuật toán Kahn kiểm tra `processedCount < vertexCount`).
3. **Bỏ qua quy tắc thứ tự khóa tài nguyên khi nhiều transaction/service chạy đồng thời** — *Triệu chứng:* Deadlock lặp đi lặp lại giờ cao điểm khiến DB hủy giao dịch (`deadlock detected`) hoặc thread pool JBoss đứng im. *Nguyên nhân:* `TX-1` khóa tài khoản `A` rồi xin `B`, còn `TX-2` khóa `B` rồi xin `A` — tạo chu trình 2 đỉnh trên Wait-For Graph. *Cách tránh:* Ép **thứ tự khóa toàn cục** (luôn khóa theo `account_id` tăng dần: `if (fromId > toId) swap` — đồ thị chỉ có cạnh hướng từ nhỏ sang lớn nên **toán học đảm bảo là DAG không bao giờ có chu trình!**).

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1 / JDBC**:
1. Rà soát các hàm cập nhật nhiều bản ghi trong cùng 1 transaction (ví dụ chuyển trạng thái hoặc trừ số dư 2 tài khoản/ví): đảm bảo luôn `ORDER BY id ASC` trước khi chạy `SELECT ... FOR UPDATE` để đồ thị chờ là **DAG một chiều**, triệt tiêu tận gốc chu trình Wait-For Graph.
2. Kiểm tra các hàm đệ quy duyệt cây danh mục / quyền hạn / quy trình duyệt nhiều cấp: nếu dữ liệu cho phép user tự gán `parent_id`, hãy thêm kiểm tra chu trình bằng DFS 3 màu (hoặc chặn ở tầng service không cho gán cha là chính mình hay con cháu của mình) trước khi lưu xuống DB!

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Tại sao với đồ thị thưa ($E \approx 3V$) người ta luôn chọn Adjacency List thay vì Adjacency Matrix, và khi nào Adjacency Matrix mới có lợi?
2. Trong BFS, vì sao phải đánh dấu `visited` ngay lúc `offer()` chứ không đợi lúc `poll()`, và vì sao BFS tìm được đường ngắn nhất (không trọng số)?
3. Tại sao kiểm tra chu trình trên đồ thị **có hướng** bắt buộc phải dùng **3 màu** thay vì 1 tập `visited` boolean? Cho ví dụ phản chứng cụ thể.
4. Mô tả cách **Database** và **JVM (`ThreadMXBean`)** phát hiện deadlock bằng **Wait-For Graph**, và cách phá vỡ chu trình deadlock về mặt thiết kế (lock ordering).
5. Build tool (Maven / Gradle) dùng thuật toán nào để sắp xếp thứ tự build các module, làm sao nó biết có thể build song song các module nào, và phát hiện circular dependency ở bước nào?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **Adjacency List** | Bộ nhớ **$O(V + E)$**; chuẩn cho đồ thị thưa (dependency, wait-for graph) |
| **BFS (`Queue`)** | Đánh dấu `visited` **trước `offer()`**; tìm đường ngắn nhất theo số cạnh trong $O(V + E)$ |
| **DFS 3 màu (Directed Cycle)** | `UNVISITED` (Trắng) · `VISITING` (Xám) · `VISITED` (Đen); chạm **`VISITING`** $\implies$ có cycle! |
| **Kahn Topological Sort** | Đưa `inDegree == 0` vào queue theo từng **Wave**; kết thúc nếu `processed < V` $\implies$ **có cycle!** |
| **Wait-For Graph Deadlock** | Đỉnh = TX/Thread, cạnh `A -> B` = `A` đang chờ lock của `B`; **Deadlock $\iff$ có chu trình** |
| **Phòng deadlock triệt để** | Khóa theo thứ tự tăng dần (`id1 < id2`) $\implies$ ép đồ thị thành **DAG (vô chu trình)**! |

---

## 11. Tài liệu tham khảo

- Cormen, Leiserson, Rivest, Stein (*CLRS*), *Introduction to Algorithms* — Chapter 20 (*Elementary Graph Algorithms*: BFS, DFS, Topological Sort).
- PostgreSQL Official Documentation, [*Lock Management / Deadlock Detection*](https://www.postgresql.org/docs/current/explicit-locking.html#LOCKING-DEADLOCKS).
- OpenJDK JavaDoc, [`java.lang.management.ThreadMXBean#findDeadlockedThreads()`](https://docs.oracle.com/en/java/javase/21/docs/api/java.management/java/lang/management/ThreadMXBean.html#findDeadlockedThreads()).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DSA-06 · LRU Cache](../06-lru-cache/README.md)
