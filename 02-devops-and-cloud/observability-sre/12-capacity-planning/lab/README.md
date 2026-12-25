# OBS-12 · Lab — Kế hoạch capacity cho Project 1

> **Mục tiêu:** một trang, có số đo, trả lời "gãy ở đâu trước". **Thời lượng:** 90 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.** Dùng [Project 1](../../../../04-projects/01-distributed-backend-system/README.md) nếu đã có; chưa có thì một app Spring Boot + PostgreSQL bất kỳ.

## 1. Đoán trước
| Mắt xích | Sức tôi đoán | Vì sao |
| :--- | ---: | :--- |
| một bản app | | |
| kết nối DB | | |
| DB qps | | |

**Gãy đầu tiên:** ______

## 2. Dữ liệu
Nạp ít nhất 5 triệu dòng, lớn hơn `shared_buffers`. Không có bước này thì đừng làm tiếp.

## 3. Sức một bản
App giới hạn `--cpus=1 --memory=768m`; DB `--cpus=2`. Làm nóng 2 phút. Chạy script k6 ở [README §4.2](../README.md).

| rps | p50 | p99 | lỗi | CPU app | pending pool | CPU DB |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 100 | | | | | | |
| 200 | | | | | | |
| 300 | | | | | | |
| 400 | | | | | | |

Sức tại SLO (p99 < 300 ms): ______ rps. Tài nguyên cạn đầu tiên: ______

## 4. Hai, rồi bốn bản
Thông lượng tại SLO: 1 bản ____ · 2 bản ____ · 4 bản ____. Tỉ lệ so với tuyến tính: ____%

## 5. Spike và soak
Spike ×5 trong 10 giây: hồi phục sau ______. Soak 30 phút ở 70%: bộ nhớ sau GC có tăng không?

## 6. Kế hoạch
Điền bảng ở README §4.2 bằng số của bạn. Rồi trả lời cho đỉnh gấp 3 hiện tại:
- Số bản: ____ (ghi phép tính)
- Kết nối DB lúc rolling update: ____ / ____
- Việc phải làm trước, lead time: ____

## Kỳ vọng
Đoán ở bước 1 sai ít nhất một mắt xích. Từ 2 lên 4 bản không được gấp đôi, vì DB.

## 🧹 Teardown
Xóa container và volume dữ liệu.

## Khi gặp lỗi
- `dropped_iterations` > 0: máy tạo tải không kịp hoặc hết VU; tăng `maxVUs`, hoặc chạy k6 ở máy khác.
- Số dao động > 15% giữa hai lần: máy laptop hạ xung vì nóng; cắm sạc, đợi nguội, chạy 3 lần lấy trung vị.
