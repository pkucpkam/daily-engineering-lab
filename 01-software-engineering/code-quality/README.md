# Code Quality, Refactoring & Testing

Clean code có lý do, refactoring legacy an toàn và testing đúng chỗ — áp dụng trực tiếp ở codebase công ty.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** sửa một class 2.000 dòng không có test mà ngủ ngon, và viết ra lý do thiết kế để người khác phản biện được.

### Bản đồ
```mermaid
flowchart LR
    T["Lưới an toàn: test"] --> R["Refactor từng bước nhỏ"]
    R --> D["Thiết kế tốt hơn: ít phụ thuộc, module sâu"]
    D --> T
    D --> W["Ghi lại quyết định: ADR, design doc"]
```
Thứ tự quan trọng: **test trước, refactor sau**. Không có test thì đó là viết lại và cầu may.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Coupling | sửa A buộc phải sửa B | gọi nhau qua interface không tự động hết dính |
| Cohesion | những thứ đổi cùng nhau thì ở cùng chỗ | không phải "cùng loại kỹ thuật" |
| Deep module | giao diện nhỏ che nhiều việc bên trong | class nhỏ chưa chắc đã tốt |
| Characterization test | ghi lại hành vi *hiện có*, kể cả sai | không phải test hành vi mong muốn |
| Seam | chỗ thay được hành vi mà không sửa code tại đó | |

### Thứ tự học
1. **Test:** [CQ-06](./06-junit5-mockito/README.md) → [CQ-07](./07-test-pyramid-mocking/README.md) → [CQ-08](./08-testcontainers/README.md).
2. **Legacy:** [CQ-04](./04-legacy-characterization-tests/README.md) → [CQ-05](./05-seams-strangler/README.md), áp ngay vào code công ty.
3. **Thiết kế:** [CQ-02](./02-cohesion-coupling-deep-modules/README.md) (quan trọng nhất) → [CQ-01](./01-solid-in-practice/README.md) → [CQ-03](./03-refactoring-catalog/README.md) → [CQ-09](./09-design-docs-adr/README.md).

### Tự thí nghiệm
- Chọn một test, cố tình làm hỏng code. Test không đỏ thì test đó vô dụng.
- `git log --format= --name-only | sort | uniq -c | sort -rn | head`: file đổi nhiều nhất chính là nơi đáng refactor nhất.

### Kiểm tra cả chủ đề
<details><summary>Refactor xong, 40 test đỏ nhưng hành vi không đổi. Điều đó nói gì?</summary>

Test gắn vào *cách làm* (mock từng lời gọi) thay vì *kết quả*. Chuyển chúng lên biên của module, chỉ thay thế những gì chậm hoặc nằm ngoài tiến trình.
</details>
<details><summary>Khi nào không nên refactor?</summary>

Code xấu nhưng không ai phải đụng tới; sắp bị thay thế; hoặc chưa có cách kiểm chứng hành vi. Lợi ích của refactor nằm ở *lần sửa sau*.
</details>

**Bẫy khi học:** áp SOLID để có thêm interface. Mỗi lớp trừu tượng phải trả lời được: nó che giấu quyết định nào?
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| CQ-01 | [SOLID áp dụng thực tế](01-solid-in-practice/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-02 | [Cohesion, Coupling, Deep modules](02-cohesion-coupling-deep-modules/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-03 | [Refactoring catalog & code smells](03-refactoring-catalog/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-04 | [Legacy code & Characterization tests](04-legacy-characterization-tests/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-05 | [Seams & Strangler Fig](05-seams-strangler/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-06 | [JUnit 5 & Mockito](06-junit5-mockito/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-07 | [Test pyramid & khi nào KHÔNG mock](07-test-pyramid-mocking/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-08 | [Integration test với Testcontainers](08-testcontainers/README.md) | Năm 1 · Q1 | ✍️ |
| CQ-09 | [Viết design doc và ADR](09-design-docs-adr/README.md) | Năm 1 · Q3 | ✍️ |

**Tài liệu gốc của chủ đề:** Working Effectively with Legacy Code · Refactoring (Fowler) · A Philosophy of Software Design · JUnit 5 User Guide

<!-- CURRICULUM:END -->
