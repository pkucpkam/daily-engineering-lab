# DSA-03 · Đáp án — Cây, BST, B-tree

> ⚠️ **Chỉ mở sau khi đã tự làm.** Đọc đáp án mà chưa tự làm = mất 80% giá trị bài tập.
> Mỗi đáp án được bọc trong `<details>` để tránh lộ khi lướt.

---

### E1
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Chiều cao thực tế:**
   - **BST thường:** khi nạp `1..10000` tăng dần, mọi node mới luôn rẽ phải → cây suy thoái thành danh sách liên kết dài đúng **`10.000` tầng** ($O(n)$).
   - **`TreeMap` (Red-Black Tree):** chiều cao tối đa được chặn bởi $2 \log_2(10000 + 1) \approx \mathbf{26}$ (thực tế thường ~`14–18` tầng).
2. **Vì sao Red-Black Tree không cần cân bằng tuyệt đối như AVL?**
   AVL bắt buộc chênh lệch độ cao 2 nhánh con ở *mọi* node $\le 1$ nên rất chặt (tìm nhanh hơn một chút nhưng khi `put`/`remove` có thể phải xoay liên hoàn từ lá lên tới root). Red-Black Tree nới lỏng điều kiện thành *đường dài nhất $\le 2\times$ đường ngắn nhất*, nhờ vậy vẫn giữ chặt $O(\log n)$ trong khi mỗi lần chèn/xóa chỉ cần **tối đa 2–3 phép xoay**, rất tối ưu cho cấu trúc đọc/ghi hỗn hợp như `TreeMap`.

*(Sai lầm phổ biến: Nghĩ rằng mọi BST tự động có độ phức tạp $O(\log n)$ bất chấp thứ tự dữ liệu đầu vào.)*
</details>

---

### E2
<details><summary>Xem đáp án</summary>

**Đáp án:**
1. **Red-Black Tree trên block đĩa cho `100.000.000` dòng:** chiều cao tối thiểu là $\lceil \log_2(10^8 + 1) \rceil = \mathbf{27}$ tầng (tối đa tới **`54` tầng** trong trường hợp lệch đỏ-đen). Mỗi bước rẽ nhánh trỏ tới một node rời rạc có nguy cơ phát sinh random I/O và lãng phí phần lớn trang `8 KB`.
2. **B+tree với fan-out `250`:**
   - Tầng 1: `250`
   - Tầng 2: $250^2 = 62.500$
   - Tầng 3: $250^3 = 15.625.000$
   - Tầng 4: $250^4 = 3.906.250.000$ (~3,9 tỷ!) $\implies$ chỉ cao **`4` tầng**!
   - **Vì sao thực tế chỉ tốn `0–1` lần đọc đĩa?** Vì tầng 1 (`1` page = `8 KB`), tầng 2 (`250` pages = `2 MB`) và phần lớn tầng 3 nóng luôn nằm gọn trong RAM (`shared_buffers` / OS page cache). Do đó hầu như chỉ có lần chạm **leaf page** (nếu lạnh) mới phải đọc từ SSD!
</details>

---

### E3
<details><summary>Xem đáp án</summary>

**Đáp án:**
Hai điểm khác biệt cấu trúc cốt lõi giữa B+tree và B-tree thường:
1. **Internal node của B+tree KHÔNG lưu dữ liệu / row pointer (`ctid`), chỉ lưu routing key + child pointer:**
   - Nhờ nhẹ hơn, mỗi page `8 KB` chứa được nhiều nhánh hơn đáng kể (**fan-out cao hơn**) $\implies$ cây thấp hơn và các tầng internal dễ nằm gọn trong RAM.
2. **Toàn bộ dữ liệu / con trỏ dòng tập trung ở tầng lá, và các trang lá được nối thành Doubly Linked List (`prev` / `next`):**
   - Với `WHERE created_at BETWEEN '2026-11-01' AND '2026-11-07'`, B+tree chỉ đi từ root xuống đúng leaf đầu tiên (`2026-11-01`), rồi **lướt ngang tuần tự** qua `next_leaf` cho tới `2026-11-07`. Ngược lại, B-tree thường phải nhảy lên xuống qua lại các internal node để duyệt in-order, gây tốn CPU và random I/O hơn nhiều.
</details>

---

### E4
<details><summary>Xem đáp án</summary>

**Đáp án:**
Với bậc tối thiểu `t = 3`:
1. Mỗi node (ngoại trừ root) có tối thiểu $t - 1 = \mathbf{2}$ keys và tối đa $2t - 1 = \mathbf{5}$ keys (tối đa $2t = 6$ con).
2. Khi một node đầy (`5` keys, index `0..4`) bị split:
   - Key trung vị tại index $t - 1 = \mathbf{2}$ (key thứ 3) được đẩy lên node cha.
   - Node trái giữ `2` keys đầu (`0, 1`), node phải nhận `2` keys cuối (`3, 4`).
3. Trường hợp **duy nhất** làm chiều cao B-tree tăng thêm `1` tầng là khi **chính `root` bị đầy (`2t - 1` keys) và bị tách đôi**: khi đó một `root` mới chứa đúng `1` key trung vị được tạo ra phía trên làm cha của 2 nửa vừa tách. *(Khác hẳn BST mọc thêm tầng ở dưới đáy lá!)*
</details>

---

### E5
<details><summary>Xem đáp án</summary>

**Đáp án:**
Cả hai phát biểu đều **SAI**:
1. **Index trên cột `is_active` (95% là `true`):** Khi điều kiện lọc trả về `95%` số dòng của bảng, dùng B+tree phải đi qua hàng triệu leaf entries rồi nhảy ngẫu nhiên vào gần như mọi heap page của bảng — chậm hơn rất nhiều so với đọc tuần tự từ đầu đến cuối (`Seq Scan`)! Query planner của PostgreSQL sẽ bỏ qua index này (chỉ hữu ích nếu bạn dùng **Partial Index** `WHERE is_active = false` để lọc phần `5%` thiểu số!).
2. **`UUID.randomUUID()` (v4) làm Primary Key trên bảng 50M dòng:** Vì UUIDv4 hoàn toàn ngẫu nhiên, mỗi lệnh `INSERT` rơi vào một trang lá ngẫu nhiên thay vì nối tiếp ở trang cuối cùng như `BIGINT`. Điều này gây: (a) **`page split` ở mức đầy `~50%`** khiến index phình to gấp ~1.5–2×, (b) **cache miss liên tục** trên `shared_buffers` khi kích thước index vượt RAM, làm tụt mạnh tốc độ ghi.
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
Với `t = 2` (`maxKeys = 3`) và dãy `{10, 20, 5, 6, 12, 30, 7, 17}`:
- `[10, 20, 5]` → sắp xếp `[5, 10, 20]` trong root.
- Thêm `6`: root đầy → tách tại `10`: `L0=[10]`, `L1=[[5, 6], [20]]`.
- Thêm `12, 30, 7`: `L1=[[5, 6, 7], [12, 20, 30]]`.
- Thêm `17`: định đi xuống nhánh phải `[12, 20, 30]` nhưng nhánh này đã đầy `3` keys → proactive split đẩy `20` lên `L0` thành `[10, 20]`, tách thành `[12]` và `[30]`, rồi chèn `17` vào `[12, 17]`!
- Output cuối:
  ```text
  L0 [INT ] [10, 20]
    L1 [LEAF] [5, 6, 7]
    L1 [LEAF] [12, 17]
    L1 [LEAF] [30]
  ```
*(Số đo benchmark trên `20.000` keys: Naive BST đạt `height=20000`, `insert=684.38 ms`; `SimpleBTree(t=64)` chỉ `height=3`, `insert=14.69 ms`.)*
</details>

---

### E7
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Với page PostgreSQL `8 KB` (`usableBytes = 8152`) và composite entry `48 bytes`:
- `maxFanOut = 8152 / 48 = 169` entries/page.
- Ở `fillFactor = 70%`: `effectiveFanOut = floor(169 * 0.70) = 118` nhánh/page.
- Sức chứa theo tầng:
  - Tầng 1: `118`
  - Tầng 2: `13.924`
  - Tầng 3: `1.643.032` (~1,64 triệu)
  - Tầng 4: `193.877.776` (~193,9 triệu)
  - Tầng 5: `~22,8 tỷ`
- **Kết luận:**
  - Tại **`100M` dòng**: composite index `48B` vẫn vừa khít trong **`4` tầng** (vì `100M <= 193,9M`), nhưng số leaf pages cần đọc/cache tăng gần **gấp đôi** so với khóa `24B` (`~847.458` leaf pages thay vì `~421.941`).
  - Tại **`500M` dòng**: khóa `24B` (`fanOut=237`, chứa tối đa `3,15 tỷ` ở tầng 4) **vẫn chỉ `4` tầng**, còn composite index `48B` đã **vượt ngưỡng `193,9M` và nhảy lên `5` tầng**! Đó là lý do các DBA luôn giữ key của B+tree index càng gọn càng tốt (tránh nhét nhiều cột chuỗi dài vào index không cần thiết).
</details>

---

### E8
<details><summary>Xem đáp án</summary>

**Hướng giải:**
Xem lời giải hoàn chỉnh tại [lab/solutions/MiniBPlusTree.java](./lab/solutions/MiniBPlusTree.java).
- Điểm then chốt của `LeafNode`: khi tách ở leaf (`keys.size() > maxKeysPerNode`), ta **giữ lại** phần nửa phải (bao gồm `right.keys.getFirst()`) ở `LeafNode`, nối `right.next = leaf.next; leaf.next = right;`, rồi chỉ **copy** khóa `right.keys.getFirst()` lên `InternalNode` làm khóa dẫn đường (`routing key`).
- Khi gọi `rangeScan(fromInclusive, toInclusive)`: `findLeaf(root, fromInclusive)` đi từ root xuống đúng `1` leaf duy nhất trong $O(\log_B N)$, sau đó chỉ dùng vòng `while (leaf != null)` theo con trỏ `leaf.next` cho tới khi `key > toInclusive`.
- Output khi chạy `java lab/solutions/MiniBPlusTree.java`:
  `Range [55..115]: [Entry[key=60, value=order-60], ..., Entry[key=110, value=order-110]]`.
</details>

---

### E9
<details><summary>Xem đáp án</summary>

**Phân tích Ticket Production:**

**1. Nguyên nhân gốc rễ:**
- **(a) Query chậm `15–22 giây`:** Hàm `TO_CHAR(created_at, 'YYYY-MM-DD')` biến đổi cột `created_at` trước khi so sánh (**non-sargable predicate**). Vì B+tree `idx_tx_created_at` sắp xếp theo giá trị `TIMESTAMP` gốc chứ không sắp theo chuỗi `TO_CHAR(...)`, PostgreSQL planner **không thể** xác định điểm bắt đầu trên cây → buộc phải dùng `Seq Scan` đọc toàn bộ `120M` dòng rồi format từng dòng để lọc!
- **(b) Index `id` phình `9.4 GB` & tụt TPS xuống `900`:** `UUID.randomUUID()` (v4) tạo khóa ngẫu nhiên đều trên toàn dải 128-bit. Khi bảng đạt `120M` dòng, phần leaf của `id` index lớn hơn phần RAM cấp cho `shared_buffers`. Mỗi `INSERT` mới rơi vào một leaf page ngẫu nhiên lạnh trên đĩa (gây random read I/O để nạp trang vào buffer pool trước khi ghi, làm đầy WAL với Full Page Writes) và tách trang ở mức `~50%` gây phình index (`index bloat`) gấp ~1.5–2×.

**2. Cách khắc phục:**
- **Sửa ngay lập tức trong JDBC (Java 7) — khôi phục range scan trên B+tree:**
  ```java
  // ❌ SAI: TO_CHAR(created_at, ...) làm mất tác dụng idx_tx_created_at
  // ✅ ĐÚNG: Dùng nửa khoảng [startOfDay, startOfNextDay) trên cột created_at gốc
  String sql = "SELECT id, amount, status FROM payment_transactions "
             + "WHERE created_at >= ? AND created_at < ? "
             + "ORDER BY created_at DESC LIMIT 100";
  try (PreparedStatement ps = conn.prepareStatement(sql)) {
      ps.setTimestamp(1, startOfDayTimestamp);     // 2026-11-27 00:00:00.000
      ps.setTimestamp(2, startOfNextDayTimestamp); // 2026-11-28 00:00:00.000
      // PostgreSQL đi 4 tầng xuống leaf '2026-11-28' rồi lướt ngược leaf linked-list lấy đúng 100 dòng (< 5 ms)!
  }
  ```
- **Giải pháp cho khóa chính `UUIDv4`:**
  - *Ngắn hạn (giảm phình & tăng hiệu suất tạm):* Chạy `REINDEX INDEX CONCURRENTLY` định kỳ ngoài giờ thấp điểm hoặc tăng RAM cho `shared_buffers` nếu có thể; nếu không cần tìm theo PK ngẫu nhiên ở mọi nơi, cân nhắc phân vùng bảng (**Partitioning by `created_at` theo tháng**) để mọi `INSERT` chỉ chạm vào tập index của partition tháng hiện tại (~vài trăm MB nằm gọn trong RAM!).
  - *Dài hạn (bảng mới / migration):* Dùng **`BIGINT` Sequence** (`8 bytes`, tuần tự) hoặc **`UUIDv7`** (48-bit timestamp đầu + random sau → khóa tăng dần theo thời gian, giữ nguyên lợi ích sinh ở app mà vẫn nối tiếp vào cuối B+tree như `BIGINT`!).
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. **BST suy thoái & Red-Black Tree:** Chèn `20.000` khóa tăng dần làm BST thường biến thành chuỗi lệch phải cao `20.000` tầng ($O(n)$). Red-Black Tree giữ 5 bất biến màu Đỏ/Đen (không 2 Đỏ liền nhau, mọi nhánh có cùng số Đen) kết hợp xoay cây giúp $h \le 2\log_2(n+1)$, đảm bảo `get`/`put` $O(\log n)$.
2. **`4` lý do DB dùng B+tree thay BST / B-tree:** (1) Đọc/ghi đĩa theo **page `8–16 KB`**, B+tree nhồi hàng trăm nhánh vào 1 page thay vì pointer chasing rời rạc; (2) **fan-out $B \approx 250–400$** giảm chiều cao từ `27–54` xuống `3–4` tầng; (3) **internal node không lưu data** nên fan-out cao tối đa và các tầng trên nằm gọn trong RAM; (4) **tầng lá nối thành Doubly Linked List** giúp range scan lướt ngang siêu nhanh.
3. **Tính chiều cao B+tree cho `100 triệu` dòng (`PG 8 KB`):** Page `8192 B` trừ header ~`40 B` còn `~8152 B`. Với khóa `BIGINT` (~`24 B`/entry), tối đa `~339` nhánh/page; nhân fill factor `70%–90%` ra `fanOut ≈ 237–305`. Ở mức `4` tầng: $237^4 \approx 3,15 \text{ tỷ}$ và $305^4 \approx 8,65 \text{ tỷ}$ (còn tầng 3 chỉ `13,3M–28,4M`), nên bảng `100M` dòng có chiều cao **`4` tầng** (phụ thuộc kích thước khóa, kích thước page và fill factor).
4. **Proactive split & tăng chiều cao B-tree:** Khi đi xuống gặp node con đã có đủ $2t - 1$ keys, ta tách đôi thành 2 node mỗi bên $t - 1$ keys và đẩy key trung vị lên node cha. Chiều cao B-tree chỉ tăng thêm `1` tầng duy nhất khi **chính `root` đầy và bị tách đôi**, tạo ra một `root` mới phía trên.
5. **Tác hại của `UUIDv4` trong B+tree:** Khóa ngẫu nhiên làm mỗi `INSERT` nhảy vào leaf page bất kỳ (gây cache miss liên tục khi index vượt RAM + random disk I/O) và gây `page split` giữa chừng liên tục ở mức đầy ~`50%`, khiến index phình gần gấp đôi và write TPS sụt mạnh so với khóa tăng dần (`BIGINT` / `UUIDv7`).
</details>

