# Đọc code không cần AI

Kỹ năng đọc code lạ **không cần AI** — nền tảng để review code AI sinh ra và làm việc với legacy.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** mở một codebase lạ và sau một giờ nói được nó chạy từ đâu, dữ liệu đi qua đâu, muốn sửa điều X thì đụng file nào.

### Bản đồ
```mermaid
flowchart LR
    Q["Câu hỏi cụ thể"] --> E["Điểm vào: main, controller, test"]
    E --> F["Lần theo MỘT luồng"]
    F --> S["Vẽ sơ đồ gọi"]
    S --> H["Đoán, rồi kiểm chứng bằng debugger"]
    H --> Q
```
Đọc code là **trả lời câu hỏi**, không phải đọc từ trên xuống. Không có câu hỏi thì mọi dòng đều quan trọng như nhau, và bạn sẽ mệt trước khi hiểu.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn |
| :-- | :-- |
| Điểm vào | nơi thế giới bên ngoài gọi vào: `main`, endpoint, listener, hoặc một test |
| Đường nóng | nhánh chạy trong trường hợp bình thường; đọc nó trước, bỏ qua xử lý lỗi |
| Bất biến | điều luôn đúng mà tác giả ngầm dựa vào; thường nằm trong comment, assert và test |
| Khảo cổ | `git blame`, `git log -S` để biết *vì sao* một dòng tồn tại |

### Thứ tự học
1. **Lượt 1:** [READ-01](./01-code-reading-method/README.md), áp ngay vào một module ở công ty.
2. **Lượt 2:** [READ-02](./02-hikaricp-walkthrough/README.md). HikariCP vừa đủ nhỏ, và bạn sẽ cần nó ở [DB-14](../../01-software-engineering/database/14-connection-pool-sizing/README.md).
3. **Lượt 3 (khi cần):** [READ-03](./03-guava-cache-walkthrough/README.md).

### Tự thí nghiệm
- Đặt breakpoint ở một câu SQL, đọc call stack từ dưới lên. Đó là bản đồ có sẵn.
- Đọc 30 phút **không hỏi AI**, viết ra điều mình tin là đúng. Sau đó mới nhờ AI tìm chỗ sai.

### Kiểm tra cả chủ đề
<details><summary>Có 20 phút với một repo 2.000 file. Làm gì?</summary>

README và file build (biết đó là loại ứng dụng nào, phụ thuộc gì) → cây thư mục → một test đầu-cuối → lần theo một request bằng debugger → vẽ 5–8 ô. Đừng mở file theo thứ tự ABC.
</details>
<details><summary>Một dòng <code>if</code> trông vô lý. Xóa được không?</summary>

Chưa. `git log -S'đoạn code'` tìm commit thêm nó, đọc message và ticket. Không ra thì viết characterization test ([CQ-04](../../01-software-engineering/code-quality/04-legacy-characterization-tests/README.md)) rồi mới thử bỏ.
</details>

**Bẫy khi học:** sa vào chi tiết ở tầng thứ năm. Đặt giới hạn: quá ba lần nhảy vào hàm thì ghi "xem sau" và quay lên.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| READ-01 | [Phương pháp đọc code lạ](01-code-reading-method/README.md) | Quý 0 · Bridge | ✍️ |
| READ-02 | [Đọc source HikariCP](02-hikaricp-walkthrough/README.md) | Quý 0 · Bridge | ✍️ |
| READ-03 | [Đọc source Guava Cache / Caffeine](03-guava-cache-walkthrough/README.md) | Quý 0 · Bridge | ✍️ |

**Tài liệu gốc của chủ đề:** A Philosophy of Software Design · source HikariCP, Guava trên GitHub

<!-- CURRICULUM:END -->
