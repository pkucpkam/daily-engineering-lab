# LEAD-03 · Bài tập — Tạo đồng thuận kỹ thuật và ảnh hưởng không cần chức danh

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Kiểu quyết định nào?
(a) Đổi thư viện mock trong một module. (b) Format log chung cho 12 service. (c) Lịch trực đêm. (d) Production đang mất đơn, có nên rollback không?

### E2. Sự thật hay ưu tiên?
(a) "PostgreSQL không chịu nổi." (b) "Ta nên ra mắt trước rồi dọn sau." (c) "Viết bằng Go sẽ nhanh hơn." (d) "Đội mình không nên giữ thêm hệ thống nào nữa."

### E3. Tìm lợi ích
Viết hai lợi ích có thể nằm sau: "Tôi không đồng ý bỏ stored procedure."

### E4. Sửa câu mở đầu
"Mọi người đọc RFC đính kèm (14 trang) và cho ý kiến nhé, cảm ơn!"

## 🟡 L2 — Apply

### E5. Phân loại 9 comment
Làm [lab/](./lab/README.md), phần 1 và 2.
- [ ] Mỗi comment có loại, cách trả lời, và ai cần nói chuyện trực tiếp.

<details><summary>💡 Hint</summary>Tìm comment ngắn nhất. Ai viết, và họ đang lo gì?</details>

### E6. Viết quyết định
Lab phần 3: dưới 150 chữ.
- [ ] Có: quyết gì, vì sao, mất gì, ai phản đối và dấu hiệu xem lại, bước đầu tiên.

<details><summary>💡 Hint</summary>Người vắng mặt đọc xong phải làm được việc của họ ngay.</details>

### E7. Đổi giọng
Viết lại cho giám đốc tài chính, tối đa 4 câu: "Ta cần nâng PostgreSQL 13 vì EOL, rủi ro CVE, và không có MERGE, cần downtime hoặc logical replication."
- [ ] Không thuật ngữ. Có hậu quả, chi phí, thời điểm, điều cần họ làm.

<details><summary>💡 Hint</summary>EOL nghĩa là gì với công ty, tính bằng tiền hoặc nghĩa vụ?</details>

## 🔴 L3 — Deep

### E8. Hai kỹ sư giỏi
```text
Bình (8 năm, viết hệ hiện tại): "Tách service lúc này là tự sát. Đội 7 người, không ai trực được 6 hệ."
Khoa (từ công ty lớn sang, 4 tháng): "Monolith này deploy 2 tuần một lần. Không tách thì chết chìm."
3 tuần, 2 cuộc họp, 1 kênh chat căng thẳng. Đội bắt đầu chia phe. Bạn là staff engineer mới được nhờ "giải quyết".
Số liệu có sẵn: 26 lần deploy năm qua, 9 lần rollback; build + test 55 phút; 70% rollback do module khuyến mãi.
```
1. Lợi ích thật của mỗi người là gì? Hai người đồng ý với nhau ở điểm nào mà chưa nhận ra?
2. Bất đồng nào đo được? Bất đồng nào là ưu tiên?
3. Bạn nói gì với từng người trong buổi 1–1 đầu tiên? Viết hai câu mở đầu.
4. Đề xuất một bước đi mà cả hai cam kết được trong 4 tuần, và con số để đánh giá.
5. Một người vẫn không đồng ý sau đó. Bạn làm gì?
- [ ] Đề xuất ở câu 4 không phải "tách một nửa cho công bằng".

## 🏆 Challenge
Đưa một thay đổi nhỏ có thật vào đội trong vòng 6 tuần theo §8. Viết lại: ai phản đối, vì sao, bạn đổi gì trong đề xuất ban đầu. Nếu không đổi gì, bạn đã thật sự nghe chưa?

---
➡️ Đáp án: [solutions.md](./solutions.md)
