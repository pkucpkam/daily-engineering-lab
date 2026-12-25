# SEC-05 · Bài tập — Quản lý secret

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).
> Chỉ dùng secret **giả** trong bài tập.

## 🟢 L1 — Recall
### E1. Secret hay không?
Khóa công khai JWKS; `client_id` OAuth; chuỗi `jdbc:postgresql://db:5432/shop?user=a&password=b`; tên bucket S3; webhook signing secret; khóa Google Maps dùng trong trình duyệt; hash bcrypt của mật khẩu.

### E2. Sắp thứ tự
Xếp và loại bước thừa: (a) `git filter-repo`; (b) xem CloudTrail; (c) vô hiệu hóa key; (d) thêm gitleaks; (e) tạo role thay key; (f) chuyển repo thành riêng tư; (g) kiểm tra IAM user/key mới xuất hiện.

### E3. Đường rò
Với mỗi cách lưu, nêu hai cách nó có thể lộ: `ENV` trong Dockerfile; env var của pod; file `.env` trên server; Kubernetes Secret; AWS Secrets Manager.

### E4. Xoay
Pool Hikari `maxLifetime` 30 phút, app đọc secret lúc khởi động. Đổi mật khẩu của *cùng một* user DB lúc 10:00. Chuyện gì xảy ra lúc 10:00, 10:20, 10:35?

## 🟡 L2 — Apply
### E5. gitleaks ba chốt
Làm [lab/](./lab/README.md).
- [ ] Commit có secret giả bị chặn ở hook; bỏ qua hook thì CI chặn.

### E6. Che log
Cài `Secret` và bộ lọc logback cho `Authorization`, `password=`. Viết test khẳng định log không chứa giá trị.
- [ ] Ít nhất một đường rò mà regex bỏ sót nhưng kiểu `Secret` chặn được.

### E7. Xoay không gián đoạn
PostgreSQL với `shop_a`, `shop_b`; app Java nhỏ chạy tải; kịch bản xoay.
- [ ] 0 lỗi trong lúc xoay; đo thời gian tới khi không còn phiên của user cũ.

## 🔴 L3 — Deep
### E8. Key trong image
```text
02:10 GuardDuty: InstanceCredentialExfiltration? Không: IAM user "ci-deploy" gọi RunInstances ở 11 region
Key của ci-deploy có AdministratorAccess, tạo 3 năm trước
Nguồn: image Docker công khai của công ty, layer 4: COPY . /app (gồm .env), layer 7: RUN rm .env
02:40 người trực xóa image trên Docker Hub. 03:15 máy lạ vẫn tiếp tục xuất hiện
CloudTrail 02:12: ci-deploy gọi CreateUser "support-aws", CreateAccessKey, AttachUserPolicy
```
1. Vì sao xóa `.env` ở layer 7 vô ích? 2. Vì sao xóa image không dừng được tấn công? 3. Trình tự hành động đúng từ 02:10. 4. Tìm mọi thứ kẻ tấn công để lại. 5. Thay kiến trúc để không còn key này.
- [ ] Nêu một việc *không* nên làm vì phá chứng cứ hoặc phá production.

## 🏆 Challenge
Đặt một canary token (canarytokens.org) vào chỗ hợp lý trong hệ của bạn và viết quy trình khi nó kêu.

---
➡️ Đáp án: [solutions.md](./solutions.md)
