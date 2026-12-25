# OBS-08 · Lab — Cháy nhanh, cháy chậm

> **Mục tiêu:** hai cảnh báo burn rate, chứng minh từng cái kêu đúng lúc. **Thời lượng:** 75 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.** Nối tiếp [OBS-07 lab](../../07-sli-slo-error-budget/lab/README.md).

## 1. Thu nhỏ thời gian 60 lần
Để không phải chờ một ngày: 1 giờ → 1 phút, 5 phút → 15 giây (cần ≥ 4 mẫu: scrape mỗi **2 giây**), 1 ngày → 24 phút, 2 giờ → 2 phút.

Viết `rate1m`, `rate15s`, `rate24m`, `rate2m` và hai luật như [README §4.2](../README.md), giữ nguyên hệ số 14,4 và 3.

## 2. Alertmanager + nơi nhận
```bash
docker run -d --name am -p 9093:9093 -v "$PWD/alertmanager.yml:/etc/alertmanager/alertmanager.yml" prom/alertmanager:v0.28.0
```
Webhook: server Java 15 dòng in ra thời điểm, `status` (firing/resolved), `alertname`. Đặt `group_wait: 1s`, `group_interval: 5s` cho lab.

## 3. Kịch bản
SLO 99,9%; tải đều 200 rps.

| # | Lỗi | Dự đoán: ai kêu, sau bao lâu | Đo: kêu | Đo: tắt |
| :---: | :--- | :--- | ---: | ---: |
| 1 | 50% trong 3 phút | | | |
| 2 | 2% trong 5 phút | | | |
| 3 | 0,5% trong 30 phút | | | |
| 4 | 20% trong 3 giây | | | |
| 5 | tắt app 2 phút | | | |

## 4. Bỏ cửa sổ ngắn
Chạy lại kịch bản 1 với luật chỉ có cửa sổ dài. Tắt chậm hơn bao nhiêu?

## 5. Nhóm và nén
Thêm luật theo pod, chạy 4 bản, tắt DB. Đếm tin nhắn: ______. Thêm `group_by` và `inhibit_rules`: ______

## 6. Watchdog
Luật `vector(1)` luôn kêu. Dừng Prometheus: bao lâu sau Alertmanager gửi "resolved"? Vì sao đó chưa đủ, và phải có nơi nhận ở *ngoài*?

## Kỳ vọng
#3 chỉ làm luật chậm kêu. #5: hai luật burn rate im; chỉ luật "không có traffic" kêu.

## 🧹 Teardown
`docker rm -f prom am`

## Khi gặp lỗi
- Luật ở trạng thái `pending` mãi: có `for` dài hơn thời gian lỗi.
