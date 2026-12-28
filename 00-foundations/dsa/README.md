# DSA thực dụng

Cấu trúc dữ liệu & thuật toán ở mức *thực dụng*: hiểu vì sao thư viện và database được thiết kế như vậy. 2–3 bài/tuần, ưu tiên hiểu hơn số lượng.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

> **Tiến độ chủ đề:** `7 / 7` bài đã soạn (`✍️ draft`) · `0` hoàn thành (`✅ done`) · Cập nhật: `2026-11-28`.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** nhìn code và nói nó sẽ chậm ở kích thước dữ liệu nào, chọn đúng cấu trúc dữ liệu, và đọc hiểu phần index, cache, scheduler ở các chủ đề sau.

### Bản đồ
```mermaid
flowchart LR
    C["Big-O và hằng số"] --> H[HashMap] --> L[LRU] --> R["Redis, cache"]
    C --> T["Cây, B-tree"] --> I["Index của PostgreSQL"]
    C --> P["Heap"] --> S["Timer, top-K"]
    C --> G[Graph] --> D["Thứ tự build, deadlock"]
```
Mục tiêu ở đây **không phải** giải 500 bài LeetCode, mà là nhận ra những cấu trúc này trong hệ thống thật.

### Khái niệm gốc
| Cấu trúc | Giỏi việc gì | Trả giá bằng |
| :-- | :-- | :-- |
| Mảng | đọc liên tiếp, hợp cache CPU | chèn giữa phải dời |
| HashMap | tìm theo khóa, trung bình O(1) | không có thứ tự; hash kém thì chậm |
| B-tree | tìm, quét khoảng, ít lần đọc đĩa | mỗi lần ghi phải giữ cân bằng |
| Heap | lấy nhỏ nhất liên tục | không tìm được phần tử bất kỳ |
| Graph | quan hệ phụ thuộc | phải nhớ đỉnh đã thăm |

### Thứ tự học
1. **Bắt buộc:** [DSA-01](./01-complexity-analysis/README.md) → [DSA-02](./02-hash-map-internals/README.md) → [DSA-03](./03-trees-btree/README.md) (học ngay trước [DB-03](../../01-software-engineering/database/03-btree-index-internals/README.md)) → [DSA-06](./06-lru-cache/README.md).
2. **Khi cần hoặc ôn phỏng vấn:** [DSA-04](./04-heap-priority-queue/README.md), [DSA-05](./05-graph-bfs-dfs/README.md), [DSA-07](./07-sorting-searching/README.md).
3. **Duy trì:** 2 bài tập mỗi tuần. Mỗi bài viết một câu: "nhận ra nó nhờ dấu hiệu gì?".

### Tự thí nghiệm
- Đo `ArrayList` và `LinkedList` khi duyệt 1 triệu phần tử. Cùng O(n), vì sao khác nhau nhiều lần?
- Cho mọi khóa của `HashMap` cùng `hashCode` và đo lại.

### Kiểm tra cả chủ đề
<details><summary>Vì sao DB dùng B-tree mà không dùng HashMap hay cây nhị phân?</summary>

HashMap không quét khoảng và không sắp xếp được. Cây nhị phân 10 triệu khóa cao khoảng 24 tầng, tức có thể 24 lần đọc đĩa; B-tree mỗi node hàng trăm khóa nên chỉ 3–4 tầng.
</details>
<details><summary>O(n) có thể nhanh hơn O(log n) không?</summary>

Có, khi n nhỏ hoặc dữ liệu liền nhau trong bộ nhớ. Vì thế planner của PostgreSQL chọn đọc cả bảng nhỏ thay vì dùng index.
</details>

**Bẫy khi học:** xem lời giải sau 5 phút. Chịu khó bí 25 phút, viết ra mình bí ở đâu.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| DSA-01 | [Độ phức tạp & Big-O thực dụng](01-complexity-analysis/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-02 | [HashMap internals](02-hash-map-internals/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-03 | [Cây, BST, B-tree](03-trees-btree/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-04 | [Heap & Priority Queue](04-heap-priority-queue/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-05 | [Graph, BFS, DFS, Topological sort](05-graph-bfs-dfs/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-06 | [LRU Cache](06-lru-cache/README.md) | Năm 1 · Q1 | ✍️ |
| DSA-07 | [Sorting & Binary search thực dụng](07-sorting-searching/README.md) | Năm 1 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** CLRS (tham khảo) · Grokking Algorithms · NeetCode roadmap

<!-- CURRICULUM:END -->
