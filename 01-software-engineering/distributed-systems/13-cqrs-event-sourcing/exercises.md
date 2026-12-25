# DIST-13 · Bài tập — CQRS & Event sourcing

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Có gì?
CQRS, ES, event-driven, hay không gì: (a) PostgreSQL + outbox → Elasticsearch; (b) Git; (c) service gửi `OrderPlaced` cho service email; (d) materialized view làm mới mỗi giờ; (e) bảng `account_hist` bằng trigger.

### E2. Tên sự kiện
Sửa: `UpdateAddress`, `OrderStatusChanged{old,new}`, `AccountUpdated{…40 trường}`, `SendWelcomeEmail`.

### E3. Replay
Stream: Opened, Deposited 500, Withdrawn 100 phí 2, Deposited 50, Withdrawn 200 phí 2. Số dư? Nay phí đổi thành 5: số dư sau replay là bao nhiêu nếu phí nằm trong sự kiện, và nếu `evolve` tự tính phí?

### E4. Tính
40 triệu sự kiện, projection 8.000/s. Dựng lại bao lâu? Trong lúc đó sự kiện mới tới 500/s: thời điểm bắt kịp?

## 🟡 L2 — Apply
### E5. Sổ tài khoản
Làm [lab/](./lab/README.md).
- [ ] Hai lệnh rút đồng thời: đúng một thành công hoặc cả hai hợp lệ, không bao giờ âm.

### E6. Dựng lại projection không dừng
Viết quy trình và SQL đổi từ `dashboard_v1` sang `dashboard_v2` khi hệ đang chạy.
- [ ] Nêu lúc nào đổi, và cách quay lại.

### E7. Upcaster
`Deposited{amount}` (đồng, số nguyên) nay cần `currency`. Viết v2 và upcaster; test đọc stream lẫn lộn hai phiên bản.
- [ ] Không sửa dòng nào trong bảng `event`.

## 🔴 L3 — Deep
### E8. Đánh giá đề xuất
> "Viết lại hệ quản lý nhân sự (12 màn hình CRUD, 3.000 người dùng nội bộ, 4 dev) bằng event sourcing + CQRS trên Kafka. Lợi ích: audit đầy đủ, scale tốt, dễ thêm tính năng, xem lại trạng thái ở bất kỳ thời điểm nào."

1. Kiểm tra từng lợi ích: có thật, có cần, có cách rẻ hơn? 2. Nêu ≥ 4 rủi ro cụ thể, gồm yêu cầu xóa hồ sơ ứng viên. 3. Vì sao Kafka không phù hợp làm event store ở đây? 4. Đề xuất thay thế đạt yêu cầu "audit" và "xem trạng thái ngày X". 5. Phần nào (nếu có) đáng dùng ES?
- [ ] Đề xuất có schema bảng.

## 🏆 Challenge
Thêm bi-temporal cho lab: "ngày hiệu lực" khác "ngày ghi nhận"; trả lời "ngày 1/3 ta *nghĩ* số dư ngày 15/2 là bao nhiêu?".

---
➡️ Đáp án: [solutions.md](./solutions.md)
