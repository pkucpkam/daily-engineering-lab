# Git nâng cao

Git không chỉ là commit/push: hiểu object model để tự cứu mình khi lỡ tay và dùng lịch sử để tìm bug.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** sửa lịch sử mà không sợ mất code, tìm commit gây lỗi trong vài phút, và giải thích được vì sao một lệnh Git làm điều nó làm.

### Bản đồ
```mermaid
flowchart LR
    W[Working tree] -->|git add| I[Index]
    I -->|git commit| O["Object: blob, tree, commit"]
    R["Branch, HEAD: chỉ là con trỏ"] --> O
    L["Reflog: lịch sử của con trỏ"] --> R
```
Hầu hết lệnh Git chỉ làm một trong hai việc: **tạo object mới** hoặc **dời con trỏ**. Hiểu câu đó thì `rebase`, `reset`, `cherry-pick` không còn là phép thuật.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Commit | ảnh chụp *toàn bộ* cây thư mục, kèm cha và tác giả | không phải "phần khác biệt" |
| Branch | file chứa một mã commit | tạo branch không copy gì cả |
| Index | bản nháp của commit kế tiếp | không phải bước thừa |
| Rebase | tạo commit **mới** có nội dung tương tự trên nền khác | commit cũ vẫn còn, reflog tìm lại được |

### Thứ tự học
1. **Lượt 1:** [GIT-01](./01-git-internals/README.md), tự mở `.git` bằng `git cat-file -p`. Đây là bài quyết định.
2. **Lượt 2:** [GIT-02](./02-rebase-cherry-pick-reflog/README.md) trên một repo nháp; cố tình làm mất commit rồi cứu bằng reflog. Sau đó [GIT-03](./03-git-bisect/README.md).
3. **Lượt 3:** [GIT-04](./04-branching-conventional-commits/README.md) và áp vào repo thật.

### Tự thí nghiệm
- `git log --all --graph --oneline` trước và sau mỗi lệnh. Đoán hình trước khi chạy.
- `git reset --hard HEAD~3` trên repo nháp, rồi lấy lại 3 commit.

### Kiểm tra cả chủ đề
<details><summary>Rebase xong push bị từ chối. Vì sao, và khi nào <code>--force-with-lease</code> an toàn hơn <code>--force</code>?</summary>

Rebase tạo commit mới nên nhánh trên server không còn là tổ tiên của nhánh local. `--force-with-lease` chỉ ghi đè khi server vẫn ở đúng chỗ bạn thấy lần cuối, nên không xóa mất commit người khác vừa đẩy. Dù vậy, đừng viết lại nhánh nhiều người dùng chung.
</details>
<details><summary>Lỗi xuất hiện đâu đó trong 1.000 commit. Cần thử bao nhiêu lần?</summary>

Khoảng 10 (log₂ 1000), nếu có script kiểm tra tự động và mỗi commit build được. Đó là lý do nên commit nhỏ.
</details>

**Bẫy khi học:** học thuộc lệnh theo tình huống. Hãy hỏi "con trỏ nào dời đi đâu?".
**Đọc thêm:** [Pro Git](https://git-scm.com/book/en/v2) chương 3, 7, 10.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| GIT-01 | [Git Internals: objects, refs, index](01-git-internals/README.md) | Quý 0 · Bridge | ✍️ |
| GIT-02 | [Rebase, Cherry-pick, Reflog](02-rebase-cherry-pick-reflog/README.md) | Quý 0 · Bridge | ✍️ |
| GIT-03 | [Tìm bug bằng git bisect](03-git-bisect/README.md) | Quý 0 · Bridge | ✍️ |
| GIT-04 | [Branching strategy & Conventional Commits](04-branching-conventional-commits/README.md) | Quý 0 · Bridge | ✍️ |

**Tài liệu gốc của chủ đề:** Pro Git (git-scm.com/book) · Git internals docs

<!-- CURRICULUM:END -->
