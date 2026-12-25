# DIST-07 · Bài tập — Thời gian & thứ tự

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Chọn đồng hồ
(a) Đo thời gian query; (b) ngày sinh nhật khách; (c) timeout 2 giây; (d) `created_at`; (e) quyết định bản cập nhật nào mới hơn; (f) token hết hạn.

### E2. Đồng hồ trôi
Hai máy trôi +40 ppm và −30 ppm, mất NTP. Sau 1 ngày lệch bao nhiêu? Sau 30 ngày? Hai lần ghi cách nhau 2 giây có bị LWW đảo không?

### E3. Lamport
P: p1, gửi m1 (p2), p3, nhận m2 (p4). Q: q1, nhận m1 (q2), gửi m2 (q3). R: r1, r2. Tính L cho mọi sự kiện (bắt đầu từ 0). So p3 và q3; r2 và q3.

### E4. Vector
So từng cặp: `[2,1,0]`/`[2,2,0]`; `[1,0,3]`/`[1,1,2]`; `[0,0,0]`/`[0,0,1]`; `[4,4,4]`/`[4,4,4]`.

## 🟡 L2 — Apply
### E5. LWW mất dữ liệu
Làm [lab/](./lab/README.md).
- [ ] Bảng tỉ lệ mất theo độ lệch đồng hồ; bản dùng version mất 0.

### E6. Săn đồng hồ
Tìm trong một codebase: đo thời lượng bằng wall clock; so timestamp từ hai nguồn; dùng giờ mặc định của máy. Sửa ít nhất hai chỗ.
- [ ] Kèm test dùng `Clock` giả.

### E7. Đồng bộ tăng dần
Job đọc `WHERE updated_at > :last` mỗi phút, bỏ sót bản ghi. Tái hiện bằng hai phiên PostgreSQL (một transaction mở 90 giây). Viết hai cách sửa.
- [ ] Nêu đánh đổi: trùng lặp hay độ trễ.

## 🔴 L3 — Deep
### E8. Bản ghi bất tử
```text
Đồng bộ danh bạ giữa 3 vùng, LWW theo updated_at (ms, giờ của app server)
Khách #8821 sửa số điện thoại 6 lần trong 2 ngày qua vùng VN, giao diện báo "Thành công", hôm sau lại về số cũ
Bản đang thắng: phone=…123, updated_at=2027-01-01T00:00:05Z, region=SG (hôm nay: 2026-12-25)
Vùng SG: một node khôi phục từ snapshot ngày 20/12, NTP bị chặn; node đã bị thay ngày 21/12
SELECT count(*) WHERE updated_at > now()  →  4.312
```
1. Giải thích vì sao sửa mãi không được. 2. Vì sao vấn đề không hết khi thay node? 3. Sửa 4.312 bản ghi thế nào, làm ở vùng nào trước? 4. Phòng ngừa ngắn hạn trong LWW. 5. Thiết kế thay thế.
- [ ] Kế hoạch sửa không tự tạo ra xung đột LWW mới.

## 🏆 Challenge
Cài HLC 64-bit (48 bit thời gian, 16 bit đếm) và viết test tính chất: nhân quả luôn giữ, giá trị không lùi khi wall clock lùi.

---
➡️ Đáp án: [solutions.md](./solutions.md)
