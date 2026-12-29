# Technical Leadership & Kiến trúc

Phần việc của staff engineer và kiến trúc sư: quyết định *cái gì đáng làm*, đưa nhiều người đi cùng hướng, và chịu trách nhiệm về kết quả.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** biến một mong muốn mơ hồ thành quyết định có số, có người đồng ý, có đường lùi, và biết sau sáu tháng nó đúng hay sai.

### Bản đồ
```mermaid
flowchart LR
    S["07 Chiến lược, tổ chức"] --> Q["01 Thuộc tính chất lượng"]
    Q --> E["02 Ước lượng, rủi ro"] & C["06 Chi phí, tự làm hay mua"]
    E & C --> D["03 Đồng thuận, quyết định"]
    D --> M["05 Nợ kỹ thuật, di trú"]
    D --> P["04 Review, kèm người"]
    M & P -->|"học được gì"| S
```
Mọi mũi tên đều đi qua **quyết định**. Kỹ thuật giỏi mà không đưa được tới quyết định thì dừng lại ở mức cá nhân.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn |
| :-- | :-- |
| Kịch bản chất lượng | tính từ ("nhanh") được viết lại thành tình huống có số đo |
| Phân phối, không phải con số | thời gian và chi phí luôn có khoảng; cam kết chọn một điểm trên đó |
| Độ khó đảo ngược | thước đo để biết nên bàn bao lâu |
| Đánh đổi | được gì và *mất gì*; đề xuất không có phần mất là chưa nghĩ xong |
| Sức chứa nhận thức | lượng thứ một đội hiểu đủ để vận hành |

### Thứ tự học
1. **Bắt đầu sớm, không cần đợi Năm 3:** [LEAD-04](./04-code-review-and-mentoring/README.md) dùng được từ ngày bạn review PR đầu tiên; [LEAD-02](./02-estimation-and-risk/README.md) từ lần đầu bị hỏi "bao lâu?".
2. **Khi thiết kế cho nhiều người:** [LEAD-01](./01-architecture-from-quality-attributes/README.md) → [LEAD-03](./03-technical-consensus/README.md) → [LEAD-06](./06-cost-and-build-vs-buy/README.md).
3. **Khi chịu trách nhiệm trên một đội:** [LEAD-05](./05-tech-debt-and-large-migrations/README.md) → [LEAD-07](./07-org-design-and-technical-strategy/README.md).

Cần trước: viết design doc và ADR ([CQ-09](../code-quality/09-design-docs-adr/README.md)).

### Khác các chủ đề kia ở đâu
Lab ở đây một nửa là giấy bút và **không có đáp án duy nhất**. Đọc bài chỉ cho bạn từ vựng và khung nghĩ. Kỹ năng đến từ việc làm thật, trên thay đổi nhỏ, rồi nhìn lại. Mỗi bài có mục "Liên hệ công việc" với một việc làm được ngay trong tuần.

### Tự thí nghiệm
- Ghi lại 10 quyết định kỹ thuật của mình kèm lý do và điều bạn dự đoán. Sáu tháng sau đọc lại.
- Đếm trong một tuần: bao nhiêu lần bạn trả lời thay vì hỏi?

### Kiểm tra cả chủ đề
<details><summary>Sếp: "Viết lại hệ này bằng công nghệ mới, 6 tháng." Bạn làm gì trong tuần đầu?</summary>

Hỏi vấn đề thật đằng sau và đo nó (thay đổi mất bao lâu, bao nhiêu sự cố). Viết 3–5 kịch bản chất lượng. Chạy hotspot để biết phần nào gây đau. Đưa ba phương án có khoảng thời gian, chi phí và đường lùi, trong đó có "thay dần phần đau nhất" và "không làm gì". Nói rõ điều gì sẽ làm bạn đổi ý.
</details>
<details><summary>Quyết định của bạn hóa ra sai sau 8 tháng. Xử lý thế nào?</summary>

Nói ra trước khi bị hỏi, kèm số liệu. Phân biệt quyết định *tồi* (bỏ qua thông tin đã có) và quyết định *hợp lý nhưng xui*. Viết ADR mới thay thế ADR cũ, giữ cái cũ. Làm công khai việc này cho phép cả đội cũng làm vậy.
</details>

**Bẫy khi học:** đọc sách lãnh đạo thay cho việc làm. Mỗi bài áp dụng một lần thật rồi mới sang bài kế.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| LEAD-01 | [Kiến trúc bắt đầu từ thuộc tính chất lượng](01-architecture-from-quality-attributes/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-02 | [Ước lượng, dự báo và quản lý rủi ro dự án](02-estimation-and-risk/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-03 | [Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh](03-technical-consensus/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-04 | [Code review có chiều sâu và kèm người khác](04-code-review-and-mentoring/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-05 | [Nợ kỹ thuật và di trú hệ thống lớn](05-tech-debt-and-large-migrations/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-06 | [Chi phí, ROI và quyết định tự làm hay mua](06-cost-and-build-vs-buy/README.md) | Năm 3 · Q2 | ✍️ |
| LEAD-07 | [Tổ chức, Conway và chiến lược kỹ thuật](07-org-design-and-technical-strategy/README.md) | Năm 3 · Q2 | ✍️ |

**Tài liệu gốc của chủ đề:** *Staff Engineer* (Larson) · *The Staff Engineer's Path* (Reilly) · *Software Architecture in Practice* (Bass) · *Team Topologies* · *Good Strategy Bad Strategy* (Rumelt)

<!-- CURRICULUM:END -->
