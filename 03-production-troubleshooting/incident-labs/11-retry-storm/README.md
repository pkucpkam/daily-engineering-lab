---
id: INC-11
title: "Service đã khỏe lại mà khách vẫn không thanh toán được"
kind: incident
status: draft
related_lessons: [ARCH-08, ARCH-09]
---

# INC-11 · Service đã khỏe lại mà khách vẫn không thanh toán được

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1211` · **Mức:** P1 · **Hệ thống:** `checkout → pricing → tax`
- **Diễn biến:**
  - Service `tax` chậm lên 1,5 giây trong **4 giây** vì bảo trì DB, rồi trở lại 50 ms.
  - Khách tiếp tục lỗi thanh toán trong khoảng **9 giây nữa** sau khi `tax` đã bình thường.
  - Đội `tax`: "Chúng tôi nhận lượng request gấp 9 lần bình thường. Ai đang DDoS chúng tôi vậy?"
  - Đội `checkout`: "Số khách không đổi, vẫn 50 người mỗi giây."
- Cả hai đội đều nói đúng.

### 📊 Tín hiệu có sẵn
- Số liệu từng giây của cả ba tầng: [evidence/services.log](./evidence/services.log) (output thật của lab)

### 🧪 Tái hiện
```bash
cd lab
java Checkout.java      # khoảng 17 giây
```

### 🎯 Nhiệm vụ
1. Tính hệ số khuếch đại ở từng chặng (`->pricing / users`, `->tax / users`) lúc xấu nhất. Con số đó từ đâu ra trong code?
2. Ở t=9–14s `tax` xử lý xong 500 request mỗi giây cho 50 khách. Vì sao khách vẫn lỗi? 500 request đó là của ai?
3. Tìm ≥ 3 vấn đề khác nhau trong thiết kế, không chỉ một.
4. Nếu là người trực, bạn làm gì trong 5 phút đầu để hệ hồi phục, không deploy?
5. Đề xuất sửa cho *từng* tầng.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
