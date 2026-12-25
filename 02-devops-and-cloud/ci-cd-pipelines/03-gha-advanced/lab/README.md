# CICD-03 · Lab — Một workflow cho nhiều service

> **Mục tiêu:** rút phần chung, gắn phiên bản, đo thời gian trước và sau.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** $0 với repo public; repo private dùng phút miễn phí hằng tháng.

## 1. Mốc ban đầu
Hai service Spring Boot nhỏ trong hai repo (`lab-orders`, `lab-billing`), mỗi repo một `ci.yml` viết thẳng, một job tuần tự: checkout, setup-java *không cache*, lint, unit, integration, docker build. Chạy 5 lần (`gh workflow run` cần trigger `workflow_dispatch`), ghi trung vị.

**Dự đoán** đường găng sau khi tách: ______ phút.

## 2. Repo dùng chung
Tạo `platform-workflows` với hai file ở [README §4.1–4.2](../README.md). Đổi `acme` thành tài khoản của bạn. Repo private: vào Settings → Actions → General → Access, cho phép repo khác gọi.
```bash
git tag v1.0.0 && git tag v1 && git push --tags
```

## 3. Bên gọi
Thay `ci.yml` của cả hai bằng bản §4.3. Thêm `timeout-minutes` cho mọi job chưa có.

| | Trước | Sau |
| :--- | ---: | ---: |
| push → kết quả (trung vị 5 lần) | | |
| tổng phút của các job | | |
| dòng YAML mỗi service | | |

Tổng phút tăng hay giảm? Giải thích đánh đổi.

## 4. Nâng phiên bản
Trong `platform-workflows`: thêm input bắt buộc `team`, tag `v2`. Chỉ nâng `lab-orders`. `lab-billing` phải không hề hấn gì. Rồi thử sai: di chuyển tag `v1` sang commit mới. `lab-billing` ra sao?

## 5. Concurrency và duyệt
Tạo environment `production`, đặt bạn làm người duyệt. Push hai commit liền nhau, duyệt chúng *ngược thứ tự*. Tái hiện E8, rồi thêm chốt.

## Kỳ vọng
Thời gian chờ giảm rõ; tổng phút có thể *tăng* vì nhiều job khởi động hơn.

## 🧹 Dọn
Xóa hai repo lab và package image trên ghcr.io.

## Khi gặp lỗi
- `workflow was not found`: sai đường dẫn (phải nằm trong `.github/workflows/`), sai tag, hoặc chưa mở quyền truy cập ở bước 2.
- `The nested job is requesting 'packages: write', but is only allowed …`: thêm `permissions` ở bên gọi.
- Composite báo `Required property is missing: shell`.
