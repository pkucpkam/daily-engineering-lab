# DIST-10 · Bài tập — Delivery semantics

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đặt dấu ✂️
Các bước: đọc tin → ghi DB → commit offset. Crash ở mỗi khe: mất hay trùng? Đổi thứ tự hai bước cuối thì sao?

### E2. Lời hứa của ai?
Cơ chế nào giúp, hoặc không gì giúp: (a) producer retry do mất ack; (b) người dùng bấm nút hai lần; (c) consumer crash sau khi ghi DB; (d) job Kafka → Kafka crash giữa chừng; (e) outbox gửi lại sau restart.

### E3. Lũy đẳng tự nhiên?
`SET status='SHIPPED'` · `balance = balance - 10` · `INSERT` không khóa · `DELETE WHERE id=5` · `SET price=20 WHERE version=7` · gửi SMS.

### E4. Kích thước bảng khóa
2.000 tin/s, giữ 60 ngày, mỗi dòng cả index ~120 byte. Bao nhiêu dòng, bao nhiêu GB? Đề xuất cách giảm.

## 🟡 L2 — Apply
### E5. Crash ở mọi điểm
Làm [lab/](./lab/README.md).
- [ ] Số dư đúng cho cả bốn điểm crash.

### E6. Khóa theo offset
Thay bảng khóa bằng bảng `consumer_offset(topic, partition, next_offset)` cập nhật cùng transaction, và `seek` theo nó khi nhận partition.
- [ ] Nêu một tình huống cách này bỏ sót trùng mà khóa nghiệp vụ bắt được.

### E7. PSP với PENDING
Cài §4.3 với PSP giả có hỗ trợ khóa và một PSP giả *không* hỗ trợ.
- [ ] Với PSP thứ hai, nêu cách tốt nhất có thể và rủi ro còn lại.

## 🔴 L3 — Deep
### E8. Bật exactly-once rồi mà vẫn sai
```text
Luồng: payments → [enricher: Kafka→Kafka, transactional] → payments.enriched → [ledger: ghi PostgreSQL] → [email]
enricher: transactional.id = "enricher-" + UUID.randomUUID()
ledger:   isolation.level mặc định; khử trùng bằng Redis SETNX(eventId) TTL 24h trước khi ghi DB
eventId do enricher sinh mới cho mỗi tin ra
Triệu chứng sau một lần deploy enricher: 0,4% giao dịch ghi hai lần, 0,02% giao dịch KHÔNG được ghi
```
1. Tìm mọi lỗi (≥ 5). 2. Lỗi nào gây trùng, lỗi nào gây mất? 3. Sửa từng cái, xếp theo ưu tiên. 4. Tìm và sửa các giao dịch sai đã có. 5. Email nên làm gì?
- [ ] Giải thích riêng vai trò của `transactional.id` ngẫu nhiên.

## 🏆 Challenge
Viết test ngẫu nhiên: consumer giả, crash ngẫu nhiên ở mọi bước, 10.000 lần; bất biến: tổng sổ cái = tổng sự kiện.

---
➡️ Đáp án: [solutions.md](./solutions.md)
