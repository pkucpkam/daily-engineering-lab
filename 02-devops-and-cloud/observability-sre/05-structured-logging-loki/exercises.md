# OBS-05 · Bài tập — Log có cấu trúc

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Mức nào?
Sai mật khẩu; đối tác timeout, thử lại thành công; không kết nối được DB sau 3 lần; đơn được tạo; message vào DLQ; cấu hình thiếu nên dùng mặc định.

### E2. Nhãn hay trường?
`namespace`, `customerId`, `level`, `durationMs`, `region`, `pod`, `traceId`.

### E3. Sửa
```java
log.info("User " + user + " bought " + items.size() + " items in " + ms + "ms");
try { … } catch (Exception e) { log.error("Error: " + e.getMessage()); throw e; }
```

### E4. Sắp lại
`{env="prod"} | json | traceId="abc" |= "orders"` với khoảng 7 ngày. Vì sao chậm, viết lại.

## 🟡 L2 — Apply
### E5. Ba service, một trace
Làm [lab/](./lab/README.md).
- [ ] Một truy vấn ra log của cả ba, đúng thứ tự.

### E6. MDC qua thread
Viết test chứng minh `requestId` mất trong `CompletableFuture.supplyAsync`, rồi sửa.
- [ ] Test thứ hai: không rò sang request sau.

### E7. Quét bí mật
Test chạy các luồng chính, thu log, đỏ khi thấy mẫu thẻ, JWT, `password=`.
- [ ] Có ít nhất một ca bắt được thật (tự cài lỗi).

## 🔴 L3 — Deep
### E8. Log làm sập service
```text
Đối tác hỏng 10:00. Mỗi lần gọi lỗi: 3 lần thử × log.error kèm stack trace 120 dòng ở 4 tầng
rps 800 → log từ 2 MB/s lên 210 MB/s. Đĩa node đầy sau 9 phút → node DiskPressure → đuổi pod của MỌI service
Loki: "ingestion rate limit exceeded" → rơi cả log của service khác
```
1. Kiểm con số: 800 × 3 × 4 × 120 dòng × ~180 byte. 2. Tách nguyên nhân gốc và yếu tố khuếch đại. 3. Bốn thay đổi trong mã/cấu hình log. 4. Hai giới hạn ở nền tảng để một service không kéo cả node.
- [ ] Phép tính sai khác thực tế không quá 2 lần, và giải thích.

## 🏆 Challenge
Viết appender/turbo filter giới hạn: cùng một mẫu message tối đa 10 dòng/giây, phần còn lại cộng thành một dòng "đã bỏ N dòng".

---
➡️ Đáp án: [solutions.md](./solutions.md)
