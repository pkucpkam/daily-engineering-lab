---
id: DSA-03
title: "Cây, BST, B-tree"
domain: 00-foundations/dsa
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [DSA-02]
related_lessons: [DB-03]
related_existing: []
last_updated: 2026-11-28
---

# DSA-03 · Cây, BST, B-tree

> **TL;DR** — Cây tìm kiếm nhị phân (BST) thường sẽ suy thoái thành danh sách liên kết dài $O(n)$ khi nạp khóa tăng dần (như `id` auto-increment); **Red-Black Tree** (dùng trong `java.util.TreeMap`) giữ chiều cao tối đa $\le 2 \log_2(n+1)$ trong RAM, nhưng lại **tệ hại trên đĩa cứng/SSD** vì mỗi node chỉ có tối đa `2` nhánh (fan-out = `2`), buộc phải nhảy qua `~27–54` trang bộ nhớ ngẫu nhiên cho bảng `100 triệu` dòng. Database (PostgreSQL, MySQL InnoDB) dùng **B+tree** với fan-out hàng trăm khóa trên mỗi page `8 KB–16 KB`: cây `100 triệu` dòng chỉ cao **3–4 tầng**, và toàn bộ dữ liệu nằm ở tầng lá được nối liên kết ngang giúp range query `BETWEEN` quét tuần tự cực nhanh.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | DSA thực dụng |
| **Tiên quyết** | [DSA-02](../02-hash-map-internals/README.md) |

**Phạm vi bắt buộc**
- BST, cân bằng (Red-Black ý tưởng)
- B-tree/B+tree và vì sao DB dùng
- fan-out, chiều cao cây vs số lần đọc đĩa

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao DB dùng B+tree thay vì BST?
- Bảng 100 triệu dòng thì index B+tree cao bao nhiêu tầng?

**Ý tưởng lab / demo**
- Cài B-tree insert/search đơn giản, in ra cấu trúc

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

Ba tình huống thực tế giải thích vì sao hiểu cấu trúc Cây / B+tree quyết định trực tiếp tốc độ query và ổn định hệ thống:

1. **Tự viết cây tìm kiếm trong RAM nhưng quên cân bằng → sập `StackOverflowError`:** Một module phân loại mức phí nạp `20.000` mã hợp đồng đã sắp xếp sẵn theo thứ tự tăng dần vào một Binary Search Tree tự viết. Cây biến thành một sợi xích thẳng đứng cao **`20.000` tầng**: tìm một phần tử cuối mất **`20.000` bước so sánh** (`684 ms` để nạp hết trong lab thực nghiệm, chậm hơn `TreeMap` ~`42×`) và nếu duyệt đệ quy sẽ tràn call stack (`StackOverflowError`).
2. **Chọn nhầm cấu trúc chỉ mục trên bảng 100 triệu dòng:** Nếu database dùng cây nhị phân cân bằng (fan-out `2`), một bảng `100.000.000` dòng cao tối thiểu **`27` tầng** (tối đa `54` tầng). Mỗi bước rẽ trái/phải là một lần đọc trang ngẫu nhiên (`~0.1 ms` trên NVMe SSD, `~5–10 ms` trên HDD): `30` bước có thể tốn `3–150 ms` chỉ cho **1 lookup duy nhất**, trong khi B+tree chỉ cao **`3–4` tầng** và giữ sẵn 2–3 tầng trên trong RAM!
3. **Dùng UUIDv4 ngẫu nhiên làm Primary Key trong B+tree:** Dev chuyển khóa chính từ `BIGINT` tuần tự sang `UUID.randomUUID()` để "dễ scale". Kết quả là mỗi lần `INSERT`, khóa mới rơi ngẫu nhiên vào các trang lá giữa bảng khiến B+tree liên tục tách trang (`page split` ở mức đầy `50%`), tăng gấp đôi dung lượng index, phá vỡ cache buffer pool và kéo tụt write throughput.

---

## 2. Mô hình tư duy (mental model)

Hãy hình dung việc tìm một hồ sơ trong kho lưu trữ `100 triệu` tờ giấy:

- **BST thường / Red-Black Tree** giống như **biển chỉ dẫn ngã ba**: tại mỗi ngã rẽ, bạn chỉ nhận được đúng **1 mẩu thông tin** ("nhỏ hơn thì rẽ trái, lớn hơn thì rẽ phải"). Dù biển chỉ dẫn được sắp khéo để không lệch (Red-Black Tree), bạn vẫn phải dừng xe hỏi đường ít nhất **`27` ngã rẽ** mới tới được tờ hồ sơ!
- **B-tree / B+tree** giống như **tủ mục lục nhiều ngăn của thư viện**: mỗi lần mở **1 ngăn kéo** (tương ứng **1 disk page `8 KB`** đã mất công đi lấy từ đĩa lên!), trong ngăn đó có sẵn **`300` thẻ mục lục** xếp tăng dần chỉ thẳng sang `300` tủ con ở tầng dưới. Bạn chỉ cần mở đúng **`4` ngăn kéo** là chạm tới chính xác 1 hồ sơ trong `8,1 tỷ` hồ sơ!
- Điểm nâng cấp của **B+tree** so với B-tree: các ngăn kéo tầng trên **không nhét hồ sơ thật vào** (để nhét được tối đa thẻ chỉ đường), còn **tất cả hồ sơ thật** được đặt ở ngăn đáy (leaf) và các ngăn đáy được **xếp kề nối đuôi nhau** để khi cần lấy 500 hồ sơ liên tiếp (`BETWEEN ... AND ...`), bạn chỉ việc lướt ngang từ ngăn đáy này sang ngăn đáy kế tiếp!

**Chỗ ẩn dụ không còn đúng:**
Ngăn kéo thư viện ngoài đời không tự nhân đôi khi đầy; còn trong B+tree, khi một trang `8 KB` đầy (`2t - 1` hoặc `maxKeys`), hệ thống tách nó làm 2 trang và đẩy khóa trung vị lên tầng cha — và thao tác tách đó luôn **giữ mọi nhánh lá có độ sâu bằng nhau tuyệt đối** (cây mọc **từ dưới lên root**, ngược với BST mọc từ trên xuống lá!).

```mermaid
flowchart TB
    R["Root Page (L0): [1000 | 5000]"] -->|"key < 1000"| I1["Internal (L1): [200 | 600]"]
    R -->|"1000 <= key < 5000"| I2["Internal (L1): [2400 | 3800]"]
    R -->|"key >= 5000"| I3["Internal (L1): [7200 | 9100]"]

    I1 --> L1["Leaf Page: [10, 50, 199] -> TID"]
    I1 --> L2["Leaf Page: [200, 350, 599] -> TID"]
    I2 --> L3["Leaf Page: [1000, 1450, 2399] -> TID"]

    L1 <-->|"next / prev leaf pointer"| L2
    L2 <-->|"lướt range scan O(log_B N + K)"| L3
```

---

## 3. Cơ chế bên trong (trọng tâm của bài)

### 3.1 BST & Tự cân bằng (Red-Black Tree trong `java.util.TreeMap`)

Một **Binary Search Tree (BST)** thỏa bất biến: mọi nút ở cây con trái có key `< node.key`, mọi nút ở cây con phải có key `> node.key`.

- **Vấn đề suy thoái:** Khi dữ liệu chèn vào theo thứ tự tăng dần (`1, 2, 3, ..., N` — rất hay gặp với `AUTO_INCREMENT`, `SEQUENCE`, hoặc `timestamp`), mọi phần tử mới luôn rẽ phải. Chiều cao $h = N$, tìm kiếm mất $O(n)$ thay vì $O(\log n)$.
- **Ý tưởng cân bằng của Red-Black Tree:** Thay vì cố giữ cân bằng tuyệt đối như AVL (tốn nhiều phép xoay khi ghi), Red-Black Tree gắn thêm `1 bit` màu (`RED` / `BLACK`) vào mỗi node và duy trì 5 bất biến (nổi bật nhất là: *không có 2 node Đỏ đứng liền cha-con*, và *mọi đường đi từ một node xuống các lá `NIL` đều chứa cùng số lượng node Đen — black-height*).
- Nhờ 5 quy tắc này kết hợp tối đa **2 phép xoay (`rotateLeft` / `rotateRight`)** + đổi màu sau khi chèn/xóa, đường dài nhất từ root xuống lá không bao giờ vượt quá **2 lần** đường ngắn nhất:
  $$h_{\text{RB}} \le 2 \log_2(n + 1)$$
- Trong Java chuẩn, **`java.util.TreeMap`** và **`TreeNode` của `HashMap` (từ Java 8, JEP 180)** đều là Red-Black Tree trong RAM! Khi cần cấu trúc có thứ tự trong bộ nhớ (vd consistent hashing ring, range query in-memory nhỏ), hãy dùng `TreeMap`.

### 3.2 Cơ chế B-tree (CLRS) — Cây cân bằng đa nhánh (Multi-way)

Khác với cây nhị phân chỉ giữ `1` key và `2` con, một **B-tree** bậc tối thiểu $t \ge 2$ (order $m = 2t$) tuân thủ chặt chẽ các bất biến:
1. Mọi node (trừ root) có ít nhất **$t - 1$ keys** (và $t$ con nếu không phải lá).
2. Mọi node có tối đa **$2t - 1$ keys** (và $2t$ con).
3. Mọi node lá đều nằm ở **cùng một độ sâu**!
4. Khi chèn bằng thuật toán **proactive split** (1 lượt đi xuống từ root): hễ chuẩn bị đi vào một node con đã đầy ($2t - 1$ keys), ta tách đôi nó ngay thành `2` node mỗi bên $t - 1$ keys và đẩy **1 key trung vị (median)** lên node cha. Khi chính `root` đầy, tách `root` và tạo một `root` mới phía trên — đây là **cách duy nhất** khiến B-tree tăng chiều cao lên `1` tầng!

Chiều cao tối đa của B-tree chứa $n$ keys với bậc tối thiểu $t$ là:
$$h \le \left\lfloor \log_t \left(\frac{n + 1}{2}\right) \right\rfloor + 1$$

### 3.3 Trả lời câu hỏi sâu #1: Vì sao DB dùng B+tree thay vì BST?

Database (PostgreSQL, MySQL InnoDB, Oracle, SQL Server) lưu index trên **block/page đĩa cứng & SSD** (`8 KB` ở PostgreSQL, `16 KB` ở MySQL InnoDB), không lưu từng object rải rác trong heap như Java. Có **4 lý do kỹ thuật sống còn** khiến B+tree đánh bại BST (và cả B-tree thường):

1. **Đơn vị I/O là Page (`8 KB–16 KB`), không phải `48 bytes`:**
   Hệ điều hành và storage controller luôn đọc/ghi theo cả trang (page/block). Nếu đặt 1 node BST (~`48 bytes`) vào 1 page `8 KB`, hơn `99%` dữ liệu đọc từ đĩa bị lãng phí! Nếu nhồi nhiều node BST rời rạc vào bộ nhớ, con trỏ trái/phải vẫn trỏ lung tung gây **CPU cache miss** và **random page fault** liên tục ở tầng thấp. B+tree gói hàng trăm khóa vào **cùng 1 page liên tiếp** (high **fan-out** $B$).
2. **Giảm số tầng cây (và số lần đọc đĩa) theo hàm $\log_B(N)$ thay vì $\log_2(N)$:**
   Với fan-out $B \approx 300$, số tầng giảm từ $\log_2(10^8) \approx 27$ xuống $\log_{300}(10^8) \approx 4$ tầng. Giảm từ `27–54` lần nhảy trang ngẫu nhiên xuống `3–4` lần!
3. **B+tree tách bạch routing key và dữ liệu (tốt hơn B-tree thường):**
   - Trong **B-tree thường**, mỗi internal node cũng phải gánh thêm `row pointer` (`ctid` / dữ liệu hàng) → chiếm chỗ → giảm số khóa nhét được trên 1 page → giảm fan-out → cây cao hơn.
   - Trong **B+tree**, **internal node chỉ chứa `key` + `child page pointer`**! Toàn bộ dữ liệu (hoặc `ItemPointerData` trỏ tới heap tuple ở PostgreSQL, hay cả row dữ liệu đối với Clustered Index của InnoDB) chỉ nằm ở **tầng lá (leaf pages)**. Nhờ đó internal nodes chứa được rất nhiều nhánh và **gần như toàn bộ tầng trên (root + L1 + đa phần L2) nằm gọn trong RAM (`shared_buffers` / `innodb_buffer_pool`)**.
4. **Leaf pages nối thành Doubly Linked List cho Range Query:**
   Khi chạy `SELECT * FROM orders WHERE created_at >= '2026-11-01' AND created_at < '2026-11-08'`, B+tree chỉ đi từ root xuống đúng 1 leaf đầu tiên ở biên dưới, rồi **lướt tuần tự sang phải** qua các con trỏ `next_leaf` mà không bao giờ phải trèo ngược lên internal node (đọc tuần tự rất thân thiện với OS read-ahead và SSD).

| Tiêu chí | BST (Red-Black Tree) | B-tree thường | B+tree (PostgreSQL / InnoDB) |
| :--- | :--- | :--- | :--- |
| **Fan-out mỗi node/page** | `2` nhánh | Trung bình (~`100–200`) | **Rất cao (~`250–400`+)** vì internal node không giữ data |
| **Chiều cao cho `100M` dòng** | `27` (best) đến `54` (worst) | `~4–5` tầng | **`3–4` tầng** |
| **Vị trí lưu data / TID** | Mọi node đều chứa data | Cả internal node và leaf | **Chỉ tại tầng lá (Leaf)** |
| **Range Scan (`BETWEEN`)** | Nhảy lên/xuống in-order, dễ cache miss | Nhảy lên/xuống giữa internal & leaf | **Lướt ngang qua Doubly Linked List ở tầng lá** |
| **Môi trường phù hợp** | In-memory map có thứ tự (`TreeMap`) | Một số filesystem/embedded engine | **Index trên Disk/SSD của RDBMS** |

### 3.4 Trả lời câu hỏi sâu #2: Bảng `100 triệu` dòng thì index B+tree cao bao nhiêu tầng?

Hãy tính trực tiếp bằng thông số thật của **PostgreSQL** (một page = `8192 bytes`, xem [DB-03](../../../01-software-engineering/database/03-btree-index-internals/README.md)):

1. **Kích thước khả dụng trên 1 page `8 KB`:**
   - Tổng page: `8192 bytes`
   - Trừ `PageHeaderData` (`24 bytes`) và `BTPageOpaqueData` special space (`16 bytes`): còn **`~8152 bytes`**.
2. **Kích thước 1 index entry cho cột `BIGINT` (`8 bytes`):**
   - Trong PostgreSQL: `ItemIdData` (`4 bytes` line pointer) + `IndexTupleData` header (`8 bytes`) + giá trị khóa `BIGINT` (`8 bytes`) + alignment/padding (`4 bytes`) $\approx$ **`24 bytes`** mỗi entry.
   - Số entry tối đa nhét được trên 1 trang đầy `100%`: $\lfloor 8152 / 24 \rfloor \approx \mathbf{339}$ entries.
3. **Tính đến hệ số đầy (fill factor):**
   - Mặc định `fillfactor` khi tạo B-tree index trong PostgreSQL là **`90%`** ($\implies 339 \times 0.9 \approx \mathbf{305}$ nhánh/page).
   - Sau thời gian dài `INSERT`/`UPDATE`/`DELETE` ngẫu nhiên gây page splits, độ đầy trung bình ổn định ngoài thực tế thường khoảng **`~70%`** ($\implies 339 \times 0.7 \approx \mathbf{237}$ nhánh/page).
4. **Sức chứa theo từng tầng (với $B = 237$ ở mức `70%` và $B = 305$ ở mức `90%`):**

| Tầng | Mức đầy `70%` ($B = 237$) | Mức đầy `90%` ($B = 305$) |
| :--- | ---: | ---: |
| **Tầng 1 (Root)** | `237` nhánh | `305` nhánh |
| **Tầng 2 (Internal)** | $237^2 = 56.169$ | $305^2 = 93.025$ |
| **Tầng 3 (Internal/Leaf)** | $237^3 = 13.312.053$ (~13,3 triệu) | $305^3 = 28.372.625$ (~28,4 triệu) |
| **Tầng 4 (Leaf)** | **$237^4 \approx 3,15 \text{ tỷ}$** | **$305^4 \approx 8,65 \text{ tỷ}$** |

- **Kết luận định lượng:** Với khóa `BIGINT`, index B+tree cho bảng **`100.000.000` (100 triệu) dòng cao đúng `4` tầng** (kể cả khi `fillfactor = 90%`, $305^3 = 28,4 \text{ triệu} < 100 \text{ triệu}$, nên vẫn cần **tầng thứ 4**; nếu khóa nhỏ hơn như `INT 4B` trên page `16 KB` của MySQL InnoDB thì fan-out có thể đạt `~600–800`, khi đó $600^3 = 216 \text{ triệu}$ có thể gói trong **3 tầng**!).
- **Ý nghĩa I/O thực tế:** Trong 4 tầng đó, tầng 1 (1 page = `8 KB`), tầng 2 (`~300` pages $\approx$ `2,4 MB`) và phần lớn tầng 3 nóng nằm sẵn trong RAM (`shared_buffers`). Do đó một câu `SELECT ... WHERE id = ?` trên bảng 100 triệu dòng thường chỉ phải đọc từ đĩa **0 đến 1 page**!

---

## 4. Code minh họa

Mã nguồn tự cài đặt `SimpleBTree` (CLRS proactive split + `prettyPrint()`), `NaiveUnbalancedBst`, và `TreeDepthModel` nằm trong [lab/src/main/java/lab/dsa/trees/](./lab/src/main/java/lab/dsa/trees/).

```java
// ❌ SAI: Nạp key tăng dần (order_id) vào BST không cân bằng -> suy thoái thành LinkedList O(N)
NaiveUnbalancedBst<Integer, Integer> skewedBst = new NaiveUnbalancedBst<>();
for (int id = 0; id < 20_000; id++) {
    skewedBst.insert(id, id); // height = 20.000! Search phần tử cuối tốn 20.000 bước nhảy!
}
```

```java
// ✅ ĐÚNG: Dùng cấu trúc tự cân bằng (TreeMap cho in-memory, B-tree/B+tree cho page/disk)
TreeMap<Integer, Integer> inMemoryIndex = new TreeMap<>(); // Red-Black Tree: height <= 2*log2(N+1)
SimpleBTree<Integer, Integer> pageIndex = new SimpleBTree<>(64); // Fan-out cao -> height = 3 cho 50.000 keys!
```

### 4.1 Legacy corner (Java 7 / JBoss AS 7.1.1)

Trên hệ thống **Java 7 / JBoss AS 7.1.1 / JDBC thuần**:
1. **`java.util.TreeMap` đã có đầy đủ Red-Black Tree từ Java 1.2:** Tuy nhiên `HashMap` của Java 7 **chưa** có Red-Black Tree bên trong bucket (JEP 180 chỉ có từ Java 8 — xem [DSA-02](../02-hash-map-internals/README.md)), nên mọi collision trên Java 7 vẫn chạy danh sách liên kết $O(n)$.
2. **Đệ quy duyệt cây tự viết trên Java 7:** Nếu bạn có cây danh mục (category tree / org chart) lưu trong DB và code Java 7 duyệt bằng đệ quy DFS mà dữ liệu có chuỗi sâu hoặc chu trình lỗi, stack mặc định (`-Xss` ~`512 KB–1 MB`) sẽ văng `StackOverflowError` ngay trên HTTP worker thread của JBoss. Hãy luôn kiểm tra độ sâu tối đa hoặc chuyển sang duyệt lặp dùng `ArrayDeque`.
3. **JDBC Query trên bảng lớn:** Trên Oracle / DB2 / SQL Server legacy, nếu viết `WHERE TRUNC(created_date) = ?` hoặc `WHERE UPPER(code) = ?`, optimizer **không dùng được B+tree index** vì hàm bọc quanh cột làm hỏng thứ tự sắp xếp của cây → ép thành `FULL TABLE SCAN` trên hàng chục triệu dòng! Phải viết dạng range: `WHERE created_date >= ? AND created_date < ?`.

---

## 5. Quan sát & đo đạc

Chạy lab kiểm chứng trực tiếp trên **Windows 11 Home · Intel Core i5-11400H (6C/12T) · 15.8 GB RAM · JDK 21.0.10** từ thư mục `lab/`:

```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

Kết quả đo thực tế:
1. **Minh họa `SimpleBTree (t=2)`** khi nạp `{10, 20, 5, 6, 12, 30, 7, 17}`:
   ```text
   L0 [INT ] [10, 20]
     L1 [LEAF] [5, 6, 7]
     L1 [LEAF] [12, 17]
     L1 [LEAF] [30]
   Search 17 -> found=true, nodesVisited=2, height=2
   ```
2. **So sánh `20.000` khóa tăng dần:**
   - `Naive BST (sorted insert)`: `height = 20000 | hops(last key) = 20000 | insert = 684.38 ms`
   - `TreeMap (Red-Black Tree)`: `theoretical height <= 28 | insert = 16.29 ms` (nhanh hơn **~42×**)
   - `SimpleBTree (t=64, max 127 keys/node)`: `height = 3 | nodesVisited(last key) = 3 | totalNodes = 317 | insert = 14.69 ms` (chiều cao chỉ **3 tầng**!)
3. **Mô hình PostgreSQL `8 KB` page cho `100.000.000` dòng (`BIGINT`):**
   - `fillFactor = 70%`: `fanOut = 237` → **`B+Tree height = 4 tầng`** vs `Red-Black depth = 27..54 tầng`.
   - `fillFactor = 90%`: `fanOut = 305` → **`B+Tree height = 4 tầng`** vs `Red-Black depth = 27..54 tầng`.

*(Chi tiết test & hướng dẫn thí nghiệm xem tại [lab/README.md](./lab/README.md).)*

---

## 6. Trade-offs & khi nào KHÔNG dùng

| Cấu trúc | Được gì | Mất / Đánh đổi gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| **`HashMap` (Hash Index)** | Tra cứu chính xác `=` trung bình **$O(1)$** | **Không hỗ trợ** range query (`<`, `>`, `BETWEEN`), `ORDER BY`, `LIKE 'abc%'` | Lookup đơn khóa chính xác (`key = val`) trong RAM hoặc hash join |
| **`TreeMap` (Red-Black Tree)** | In-memory có thứ tự, hỗ trợ `ceilingKey` / `subMap`, $O(\log n)$ ổn định | Tốn node object + 3 con trỏ mỗi phần tử, pointer chasing kém thân thiện CPU cache/đĩa | Cần sorted map / range nhỏ trong RAM (consistent hash ring, scheduler timeline) |
| **B+tree** | Chiều cao cực thấp (**3–4 tầng** cho 100M dòng), quét dải qua leaf linked list siêu nhanh | Ghi ngẫu nhiên gây `page split`, tốn 15–30% không gian trống (`fillfactor`), **write amplification** cao hơn LSM-Tree | **Đa số workload OLTP trên RDBMS** (PostgreSQL, MySQL, Oracle) có cả đọc điểm & range |
| **LSM-Tree (RocksDB / Cassandra)** | Ghi tuần tự append-only (MemTable + SSTable), throughput **ghi** cực cao | Đọc điểm phải check nhiều tầng SSTable (+ Bloom filter), compaction ngốn CPU/IOPS | Hệ thống write-heavy (time-series, log ingestion, Kafka/RocksDB state store) |

---

## 7. Cạm bẫy production (ít nhất 3)

1. **Dùng UUIDv4 ngẫu nhiên làm Clustered/B-tree Primary Key** — *Triệu chứng:* Dung lượng index phình gấp 1.5–2×, write latency tăng đột biến khi vượt RAM cache (`buffer pool` miss rate vọt lên). *Nguyên nhân:* UUIDv4 ngẫu nhiên ép mỗi lệnh `INSERT` chạm vào một leaf page ngẫu nhiên lạnh trên đĩa và gây `page split` liên tục ở mức đầy ~50%. *Cách tránh:* Dùng `BIGINT` sequence (`IDENTITY`), `UUIDv7` (time-ordered), hoặc tách khóa chính nội bộ tuần tự + cột `public_id` riêng.
2. **Đánh B-tree index cho cột độ phân biệt thấp (low-cardinality) hoặc bọc hàm lên cột indexed** — *Triệu chứng:* Đã tạo index trên `status` (`NEW/DONE`, 2 giá trị) hoặc viết `WHERE LOWER(email) = ?`, nhưng `EXPLAIN ANALYZE` vẫn báo `Seq Scan` toàn bảng 50 triệu dòng. *Nguyên nhân:* Nếu điều kiện lọc khớp > 5–15% bảng, đọc ngẫu nhiên qua B+tree leaf đắt hơn đọc tuần tự cả bảng; còn hàm `LOWER(email)` phá vỡ thứ tự sắp xếp theo `email` gốc của B+tree. *Cách tránh:* Dùng **Partial Index** (`WHERE status = 'NEW'`) hoặc **Expression Index** (`ON users (LOWER(email))`).
3. **`Comparable.compareTo()` trong `TreeMap`/`TreeSet` không nhất quán với `equals()`** — *Triệu chứng:* Hai object khác nhau bị `TreeSet` coi là trùng và ghi đè mất phần tử! *Nguyên nhân:* `TreeMap`/`TreeSet` kiểm tra trùng bằng `compareTo(k) == 0`, không gọi `equals()` (vd `BigDecimal("1.0")` vs `BigDecimal("1.00")` có `compareTo == 0` nhưng `equals == false`, hoặc `Comparator` chỉ so sánh theo `score` mà quên tie-break bằng `id`). *Cách tránh:* Mọi `Comparator` đưa vào `TreeMap`/`TreeSet` phải thêm `.thenComparing(Entity::id)` làm tie-breaker duy nhất.
4. **Duyệt cây danh mục tự viết bằng đệ quy không kiểm tra độ sâu/chu trình** — *Triệu chứng:* `StackOverflowError` làm sập request thread trên JBoss khi dữ liệu DB bị lỗi `parent_id = id` hoặc cây sâu > `3.000` cấp. *Nguyên nhân:* Call stack mỗi thread chỉ có giới hạn cố định (`-Xss`). *Cách tránh:* Chuyển sang duyệt lặp bằng stack/queue (`ArrayDeque`) hoặc kiểm tra chu trình trước khi lưu ([DSA-05](../05-graph-bfs-dfs/README.md)).

---

## 8. Liên hệ thực tế công việc

Ngay tuần này trên codebase **Java 7 / JBoss AS 7.1.1 / JDBC thuần**:
1. Kiểm tra các câu SQL tra cứu báo cáo theo ngày trên bảng lớn trong JDBC DAO: nếu thấy điều kiện kiểu `WHERE TO_CHAR(tx_date, 'YYYY-MM-DD') = ?` hoặc `TRUNC(tx_date) = ?` khiến query chạy hàng chục giây, hãy đổi sang range query chuẩn B+tree: `WHERE tx_date >= ? AND tx_date < ?` (với tham số `Timestamp` đầu ngày và đầu ngày hôm sau).
2. Kiểm tra lại các chỗ dùng `TreeSet` / `TreeMap` với custom `Comparator`: đảm bảo có tiêu chí tie-break duy nhất (`id`) để không bao giờ đánh mất phần tử có cùng giá trị xếp hạng.

---

## 9. Self-check — Explain-back

> Trả lời **không nhìn tài liệu**, nói to trong 5 phút. Không trả lời được = chưa xong. (Đáp án nằm trong [solutions.md](./solutions.md).)

1. Tại sao một BST thường nhận `20.000` khóa tăng dần bị suy thoái thành $O(n)$, và Red-Black Tree trong `TreeMap` giải quyết vấn đề đó bằng nguyên lý cốt lõi nào?
2. Giải thích `4` lý do vì sao RDBMS (PostgreSQL, MySQL InnoDB) dùng **B+tree** thay cho Red-Black Tree hoặc B-tree thường để làm index trên đĩa/SSD.
3. Trình bày cách tính chiều cao index B+tree trên bảng **`100 triệu` dòng** với trang `8 KB` của PostgreSQL (những yếu tố nào quyết định số tầng `3` hay `4`?).
4. Trong B-tree chuẩn CLRS bậc tối thiểu $t$, điều gì xảy ra khi node con chuẩn bị đi xuống đã chứa đủ $2t - 1$ keys, và khi nào chiều cao B-tree mới tăng thêm `1`?
5. Tại sao dùng `UUIDv4` ngẫu nhiên làm Primary Key của bảng lớn lại làm B+tree phình kích thước và chậm thao tác `INSERT` so với `BIGINT` tuần tự hoặc `UUIDv7`?

---

## 10. Cheatsheet 1 trang

| Khái niệm | Ghi nhớ nhanh |
| :--- | :--- |
| **BST suy thoái** | Dữ liệu đã sắp xếp $\implies$ height $= N$, lookup $O(n)$, nguy cơ `StackOverflowError` nếu đệ quy |
| **Red-Black Tree** | Cân bằng theo black-height, $h \le 2 \log_2(n+1)$; dùng trong **`TreeMap`** & `HashMap` bucket (`>= 8`) |
| **B-tree (CLRS bậc $t$)** | Mỗi node (trừ root) có $[t-1, 2t-1]$ keys; proactive split node đầy khi đi xuống; mọi lá cùng độ sâu |
| **B+tree vs B-tree** | Internal node **chỉ giữ key + pointer** (fan-out tối đa); mọi data/TID ở **leaf nối đôi (`next`/`prev`)** |
| **Index `100M` dòng (PG `8 KB`)** | ~`24 B`/entry $\implies$ `237–305` nhánh/page (`70–90%` fill) $\implies$ **`4` tầng** (tầng 1–3 dễ nằm trong RAM!) |
| **Sai lầm hay gặp** | `UUIDv4` PK gây random page split 50%; bọc hàm `LOWER(col)` / `TRUNC(date)` làm vô hiệu hóa B+tree index |

---

## 11. Tài liệu tham khảo

- Cormen, Leiserson, Rivest, Stein (*CLRS*), *Introduction to Algorithms* — Chapter 13 (Red-Black Trees) & Chapter 18 (B-Trees).
- PostgreSQL Official Documentation, [*Chapter 64. B-Tree Indexes*](https://www.postgresql.org/docs/current/btree.html).
- Alex Petrov, *Database Internals* (O'Reilly) — Part I, Chapters 2–4 (*B-Tree Basics*, *Implementing B-Trees*).
- OpenJDK Source Code, [`java.util.TreeMap`](https://github.com/openjdk/jdk/blob/master/src/java.base/share/classes/java/util/TreeMap.java).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · Bài kế: [DSA-04 · Heap & Priority Queue](../04-heap-priority-queue/README.md)
