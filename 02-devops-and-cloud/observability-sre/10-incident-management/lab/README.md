# OBS-10 · Lab — Game day và post-mortem

> **Mục tiêu:** đi trọn một sự cố với vai trò rõ ràng, rồi viết lại. **Thời lượng:** 90–120 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Chỉ làm trên môi trường thử.

## 1. Chuẩn bị (người tổ chức)
Chọn một sự cố trong [incident-labs](../../../../03-production-troubleshooting/incident-labs/README.md) hoặc trong bảng ở [OBS-09 lab](../../09-runbooks-oncall/lab/README.md). Chỉ người tổ chức biết. Tạo kênh/file `timeline.md`.

## 2. Vai
| Vai | Người |
| :--- | :--- |
| IC | |
| Ops | |
| Comms | |
| Scribe | |

**Một mình?** Làm IC + Ops, nhưng *viết* mỗi quyết định trước khi gõ lệnh: `HH:MM [giả thuyết] [hành động] [mong thấy gì]`. Đặt chuông 10 phút một lần để tự hỏi "tình trạng, giả thuyết, việc tiếp theo?".

## 3. Chạy (tối đa 45 phút)
Tuyên bố → mức độ → ổn định → vòng 10 phút → kết thúc. Người tổ chức đóng vai giám đốc, hỏi "bao giờ xong?" ở phút 8 và 15.

| Mốc | Giờ |
| :--- | :---: |
| Bắt đầu thật | |
| Phát hiện | |
| Tuyên bố | |
| Biết nguyên nhân | |
| Giảm thiểu | |
| Kết thúc | |

Giảm thiểu có xảy ra *trước* khi biết nguyên nhân không? Nếu không, vì sao?

## 4. Viết
Theo mẫu của repo: [03-production-troubleshooting](../../../../03-production-troubleshooting/README.md). Hạn: 48 giờ. Tối đa hai trang. Dùng các mục ở README §3.5.

## 5. Rà chéo
Đưa cho người không tham gia. Họ gạch chân: câu nào đổ lỗi; hành động nào không kiểm được; chỗ nào phải hỏi thêm mới hiểu.

## Kỳ vọng
Lần đầu, IC gần như luôn tự nhảy vào sửa. Ghi lại lúc đó.

## 🧹 Teardown
Tắt lỗi giả. Đưa ít nhất **một** hành động vào backlog thật.

## Khi gặp lỗi
- Người chơi giải xong trong 5 phút: thêm yếu tố thứ hai (rollback cũng hỏng, dashboard không mở được).
