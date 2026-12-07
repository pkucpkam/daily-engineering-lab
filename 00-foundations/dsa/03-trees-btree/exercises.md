# DSA-03 · Bài tập — Cây, BST, B-tree

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md) — chỉ mở sau khi đã có câu trả lời của riêng bạn.
> Ghi thời gian làm từng bài vào `my-notes.md` để theo dõi tiến bộ.

| Cấp | Mục đích | Số lượng | Thời gian gợi ý |
| :--- | :--- | :---: | :---: |
| 🟢 L1 — Recall | Nắm chắc cân bằng cây, fan-out, B-tree vs B+tree, ước lượng số tầng | 5 | 20' |
| 🟡 L2 — Apply | Chạy B-tree lab, so sánh BST suy thoái vs B-tree, cài B+tree range scan | 3 | 75' |
| 🔴 L3 — Deep | Ticket Production: Query range trên bảng 100M dòng & phân mảnh UUIDv4 | 1 | 90' |

---

## 🟢 L1 — Recall

### E1. BST thường vs Red-Black Tree khi chèn khóa tăng dần
Bạn nạp `10.000` mã giao dịch tăng dần (`1..10000`) vào một BST thường (không cân bằng) và vào `java.util.TreeMap`.
1. Chiều cao thực tế của BST thường là bao nhiêu? Chiều cao tối đa lý thuyết của `TreeMap` là bao nhiêu?
2. Tại sao Red-Black Tree không cần giữ cây cân bằng hoàn hảo ở mỗi node (như AVL) nhưng vẫn đảm bảo tìm kiếm $O(\log n)$?

---

### E2. Tại sao fan-out quyết định số lần đọc đĩa trên Database?
Một hệ quản trị DB dùng page `8 KB`. Giả sử bạn có bảng `100.000.000` dòng:
1. Nếu lưu chỉ mục bằng Red-Black Tree trong các block đĩa, số tầng tối thiểu cần đi qua là bao nhiêu?
2. Nếu dùng B+tree với fan-out trung bình `250` mỗi trang, tính số tầng tối đa để trùm hết `100.000.000` dòng, và giải thích vì sao thực tế truy vấn chỉ tốn `0–1` lần đọc đĩa.

---

### E3. B-tree thường vs B+tree: khác nhau chỗ nào quan trọng nhất?
Liệt kê **2 điểm khác biệt cấu trúc cốt lõi** giữa B-tree truyền thống và B+tree (được PostgreSQL / MySQL InnoDB sử dụng), và giải thích tác động của từng điểm lên:
1. Chiều cao cây (fan-out).
2. Tốc độ câu lệnh `SELECT * FROM orders WHERE created_at BETWEEN '2026-11-01' AND '2026-11-07'`.

---

### E4. Quy tắc split trong B-tree bậc tối thiểu `t = 3`
Với `SimpleBTree` bậc tối thiểu `t = 3`:
1. Mỗi node (khác root) chứa tối thiểu bao nhiêu key và tối đa bao nhiêu key?
2. Khi một node đầy bị split, key nào được đẩy lên node cha, và hai node con sau khi tách có bao nhiêu key mỗi bên?
3. Trường hợp nào duy nhất làm chiều cao của B-tree tăng thêm `1` tầng?

---

### E5. Đúng hay Sai + giải thích: "Mọi index trên cột `status` hoặc dùng `UUIDv4` đều giúp query nhanh hơn"
Phân tích 2 phát biểu sau:
1. *"Tạo B-tree index trên cột `is_active` (`true`/`false`, 95% dòng là `true`) sẽ làm `WHERE is_active = true` chạy nhanh gấp trăm lần."*
2. *"Đổi khóa chính bảng `transactions` (50M dòng) từ `BIGINT` sang `UUID.randomUUID()` không ảnh hưởng gì tới tốc độ `INSERT` hay kích thước B+tree index."*

---

## 🟡 L2 — Apply

### E6. Quan sát từng bước split của `SimpleBTree` & Đo sự suy thoái BST
**Bối cảnh:** Mở [lab/](./lab/README.md), đọc `SimpleBTree.java`, `NaiveUnbalancedBst.java`, và `TreeLabRunner.java`.
**Yêu cầu:**
1. Trước khi chạy lệnh, vẽ tay cấu trúc `SimpleBTree(t=2)` sau khi chèn lần lượt `{10, 20, 5, 6, 12, 30, 7, 17}`.
2. Chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.
3. Đối chiếu hình vẽ tay với output của phần `[1]` và bảng so sánh phần `[2]` (`20.000` key tăng dần).

**Tiêu chí hoàn thành:**
- [ ] `mvn -o -B verify` pass `4/4` tests.
- [ ] Giải thích chính xác vì sao với `t = 2`, phần tử `10` và `20` nằm ở `L0 [INT]` còn `12, 17` nằm ở node lá giữa.

<details><summary>💡 Hint</summary>

Với `t = 2`, `maxKeys = 2*2 - 1 = 3`. Sau khi chèn `{10, 20, 5}`, root có `[5, 10, 20]` (đầy 3 key). Khi chèn `6`, root bị tách: `10` nhảy lên làm root mới, bên trái `[5]`, bên phải `[20]`, rồi `6` chèn vào bên trái thành `[5, 6]`. Khi chèn `12, 30, 7`, các lá dần đầy; đến lúc chèn `17` thì lá `[12, 20, 30]` đã đầy → tách `20` lên root!
</details>

---

### E7. Mở rộng `TreeDepthModel`: ước lượng chiều cao B+tree cho composite index
**Bối cảnh:** Mở `TreeDepthModel.java` trong `lab/`. Hiện tại lớp này chỉ tính cho khóa `BIGINT` (`8 bytes`, tổng entry ~`24 bytes`).
**Yêu cầu:**
1. Thêm hoặc viết test tính kích thước B+tree khi tạo **composite index** `(tenant_id BIGINT, created_at TIMESTAMP, status VARCHAR(16))` với giả định tổng entry size trên trang là `~48 bytes` (thay vì `24 bytes`), `fillFactor = 70%`, và số dòng `N = 100.000.000` và `N = 500.000.000`.
2. So sánh `effectiveFanOut`, `bPlusTreeHeight` và tổng số leaf pages cần lưu trữ giữa khóa `24 bytes` và `48 bytes`.

**Tiêu chí hoàn thành:**
- [ ] Tính ra `effectiveFanOut` cho `48 bytes` ở `fillFactor = 70%` và kiểm chứng xem ở `100M` dòng cây cao mấy tầng, `500M` dòng cao mấy tầng.

<details><summary>💡 Hint</summary>

Với `usableBytes = 8152` và `entryBytes = 48`: `maxFanOut = 8152 / 48 = 169`. Nhân `0.70` ra `effectiveFanOut ≈ 118`. Tính $118^3 \approx 1,64 \text{ triệu}$ và $118^4 \approx 193,9 \text{ triệu}$! Như vậy `100M` dòng vẫn nằm trong `4` tầng, nhưng tới `500M` dòng thì **vọt lên `5` tầng** (tăng số leaf pages lên gần gấp đôi!).
</details>

---

### E8. Cài đặt & kiểm chứng `MiniBPlusTree` hỗ trợ Range Scan `BETWEEN [from, to]`
**Bối cảnh:** `SimpleBTree` lưu value ngay cả ở internal node và không có con trỏ nối các leaf. Xem bài mẫu `lab/solutions/MiniBPlusTree.java`.
**Yêu cầu:**
1. Tự cài lại (hoặc chạy thử sau khi đọc cấu trúc) `MiniBPlusTree` với `LeafNode.next` nối các lá với nhau.
2. Viết test kiểm chứng: nạp `1.000` key ngẫu nhiên (hoặc bội số của `10`), chạy `rangeScan(55, 115)` trả về đúng thứ tự tăng dần các entry trong đoạn `[55, 115]` mà **chỉ duyệt từ root xuống leaf đúng 1 lần duy nhất**.

**Tiêu chí hoàn thành:**
- [ ] Chạy được `java lab/solutions/MiniBPlusTree.java` hoặc tích hợp vào JUnit test pass 100%.

<details><summary>💡 Hint</summary>

Điểm khác biệt lúc split leaf của B+tree so với B-tree: ở B-tree, key trung vị bị **rút lên** cha và biến mất khỏi node con; ở B+tree, key trung vị được **copy lên** internal node nhưng **vẫn giữ lại** ở node lá bên phải (`right.keys.getFirst()`) để không bị mất dữ liệu khi range scan ở tầng lá!
</details>

---

## 🔴 L3 — Deep

### E9. Ticket Production: API báo cáo giao dịch bất ngờ chậm `15 giây` & Index phình gấp `2×`
**Tình huống:**
> Một hệ thống thanh toán chạy **Java 7 / JBoss AS 7.1.1** kết nối **PostgreSQL 15** có bảng `payment_transactions` hiện đạt **`120.000.000` dòng**:
> - Khóa chính `id` đang dùng **`UUID` (`UUID.randomUUID()` v4 sinh từ Java)** và có B+tree index `idx_tx_created_at` trên cột `created_at (TIMESTAMP)`.
> - Tuần vừa rồi, bộ phận đối soát kêu 2 vấn đề nghiêm trọng:
>   1. Câu query lấy giao dịch trong ngày trên JDBC DAO chạy mất **`15–22 giây`**:
>      ```sql
>      SELECT id, amount, status FROM payment_transactions
>      WHERE TO_CHAR(created_at, 'YYYY-MM-DD') = '2026-11-27'
>      ORDER BY created_at DESC LIMIT 100;
>      ```
>   2. Bảng có `120M` dòng nhưng riêng B+tree index trên `id` (UUIDv4) đã chiếm tới **`9.4 GB`** và tốc độ `INSERT` vào giờ cao điểm tụt từ `4.000 TPS` xuống `900 TPS` kèm disk IOPS bão hòa `100%`.

**Yêu cầu:**
1. Giải thích **cơ chế bên trong B+tree** gây ra **cả hai** hiện tượng: (a) vì sao query `TO_CHAR(created_at, ...)` chậm `15–22s` dù đã có `idx_tx_created_at`, và (b) vì sao `UUIDv4` làm index phình to + sụt write TPS khi bảng vượt RAM buffer pool.
2. Đưa ra **phương án sửa cụ thể** cho cả SQL/JDBC (Java 7) và thiết kế khóa chính/index (cả hướng dài hạn lẫn hướng giảm thiểu trên hệ thống đang chạy).

**Tiêu chí hoàn thành:**
- [ ] Chỉ rõ why `TO_CHAR(created_at, ...)` phá vỡ tính sargable / thứ tự B+tree khiến PostgreSQL chạy `Seq Scan`.
- [ ] Chỉ rõ cơ chế random leaf lookup + `50%` page split + `shared_buffers` thrashing của UUIDv4 vs `BIGINT` / `UUIDv7`.
- [ ] Viết lại đúng câu SQL range scan với `PreparedStatement` chuẩn JDBC Java 7.

<details><summary>💡 Hint</summary>

1. B+tree sắp xếp theo giá trị nhị phân của `TIMESTAMP` (`created_at`), không phải theo chuỗi `TO_CHAR(...)`. Để dùng được leaf linked-list của B+tree, điều kiện phải là range trên chính cột gốc: `created_at >= ? AND created_at < ?`.
2. Với `UUIDv4`: các khóa mới phân bố đều ngẫu nhiên trên toàn bộ `9.4 GB` không gian lá, nên `shared_buffers` (ví dụ `4 GB`) không giữ nổi tập leaf pages đang nóng → mỗi `INSERT` gây random disk read để nạp leaf page cũ + `page split` liên tục để lại trang chỉ đầy ~50–60% (bloat).
</details>

