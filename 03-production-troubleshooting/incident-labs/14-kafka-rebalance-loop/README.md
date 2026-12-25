---
id: INC-14
title: "Consumer chạy hết công suất nhưng lag vẫn tăng"
kind: incident
status: draft
related_lessons: [DIST-09]
---

# INC-14 · Consumer chạy hết công suất nhưng lag vẫn tăng

> Đọc đề bài như một ticket production thật. **Đừng mở `BRIEF.md`, `hints.md`, `solution.md` hay `lab/fixed/` trước khi tự điều tra xong.**

### 📟 Ticket
- **Mã:** `#INC-2026-1214` · **Mức:** P1 · **Service:** `scoring-consumer` (2 instance, topic `orders` 4 partition)
- **Bối cảnh:** 09:00 bảo trì, dừng consumer 20 phút. 09:20 bật lại. Không đổi code, không đổi cấu hình.
- **Triệu chứng:**
  - Lag không giảm mà tăng đều, đúng bằng tốc độ đơn vào.
  - Hai consumer đều "đang làm việc". API chấm điểm gian lận nhận *nhiều* lời gọi hơn ngày thường.
  - Không có lỗi nghiệp vụ nào. Có vài dòng `CommitFailedException`, đội cho là "nhiễu lúc khởi động".
- **Đã thử:** khởi động lại cả hai pod (3 lần). Lag tiếp tục tăng.

### 📊 Tín hiệu có sẵn
- Log lúc sự cố: [evidence/incident.log](./evidence/incident.log)
- Log một ngày bình thường, cùng code: [evidence/normal-day.log](./evidence/normal-day.log)

Thời gian trong lab rút ngắn khoảng 100 lần: giới hạn 3 giây tương ứng `max.poll.interval.ms` = 5 phút. Lab **mô phỏng** coordinator của Kafka trong một JVM; dạng thông báo được viết lại cho gọn.

### 🧪 Tái hiện
```bash
cd lab
java -Dstdout.encoding=UTF-8 ScoringConsumer.java          # tồn đọng 100 bản ghi mỗi partition
java -Dstdout.encoding=UTF-8 ScoringConsumer.java 5        # gần như không tồn đọng
```

### 🎯 Nhiệm vụ
1. `scored` tăng đều, `distinct` đứng yên, `lag` tăng. Ba con số này cùng nói lên điều gì?
2. Tính thời gian xử lý một lô đầy. So với giới hạn nào?
3. Vì sao cùng code, cùng cấu hình mà ngày thường không sao?
4. Vì sao khởi động lại làm mọi thứ tệ hơn?
5. Đề xuất hotfix *không cần deploy code*, và bản sửa đúng.

### ⏱️ Timebox: 35 phút. Hết giờ mới mở [hints.md](./hints.md).
