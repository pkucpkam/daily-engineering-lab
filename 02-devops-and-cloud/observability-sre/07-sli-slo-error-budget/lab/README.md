# OBS-07 · Lab — SLO cho API đặt hàng

> **Mục tiêu:** từ câu tiếng Việt tới "còn 63% ngân sách". **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Dùng app, Prometheus, Grafana của [OBS-02](../../02-prometheus-promql/lab/README.md) và [OBS-04](../../04-grafana-red-use/lab/README.md).

## 1. Viết trước khi đo
| | Trả lời |
| :--- | :--- |
| Hành trình của khách | |
| Sự kiện hợp lệ | |
| Sự kiện tốt | |
| Đo ở đâu, vì sao | |
| SLO và cửa sổ | |

## 2. Rule
Chép nhóm rule ở [README §4.2](../README.md) thành `slo.yml`, thêm `rule_files: [slo.yml]`. Kiểm:
```bash
docker run --rm -v "$PWD:/w" --entrypoint promtool prom/prometheus:v3.1.0 check rules /w/slo.yml
```
Để thấy kết quả trong một giờ, thay cửa sổ 28 ngày bằng **1 giờ**.

## 3. Tiêu ngân sách
SLO 99,9%, tải 100 rps → mỗi giờ 360.000 request, ngân sách **360** lỗi.

| Kịch bản | Dự đoán % ngân sách tiêu | Đo |
| :--- | ---: | ---: |
| 5% lỗi trong 1 phút | | |
| 100% lỗi trong 4 giây | | |
| 0,2% lỗi suốt 30 phút | | |

## 4. Thấy chỗ mù
Dừng hẳn app 1 phút trong khi vẫn gửi tải. SLI đo *trong app* nói gì? Tỉ lệ lỗi do công cụ tải thấy là bao nhiêu? Vậy phải đo ở đâu?

## 5. Panel
Ba ô: SLI hiện tại so với SLO; ngân sách còn lại (%); burn rate 1 giờ.

## 6. Chính sách
Điền bảng §3.5 cho dự án của bạn. Ghi *vai trò* người được duyệt ngoại lệ.

## Kỳ vọng
Ba kịch bản tiêu lần lượt khoảng 83% (300 lỗi), 111% (400 lỗi), 100% (360 lỗi). Bước 4: SLI trong app gần như không đổi.

## 🧹 Teardown
`docker rm -f prom graf`

## Khi gặp lỗi
- Tỉ lệ ra rỗng khi chưa có lỗi nào: chuỗi 5xx chưa tồn tại; thêm `or vector(0)` vào tử số.
