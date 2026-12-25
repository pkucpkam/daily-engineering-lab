# SEC-05 · Đáp án — Quản lý secret

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Không; không; **có**; không (nhạy cảm nhẹ); **có**; công khai theo thiết kế nhưng phải giới hạn theo referrer và hạn mức; không phải secret dùng được ngay nhưng vẫn phải bảo vệ (dò offline).
</details>

### E2
<details><summary>Xem đáp án</summary>

c → b → g → e → d → a. (f) không thay được gì: đã lộ; làm cũng được nhưng đừng tính là xử lý.
</details>

### E3
<details><summary>Xem đáp án</summary>

Dockerfile `ENV`: `docker history`, ai kéo được image. Env pod: `kubectl describe`/exec, công cụ báo lỗi. `.env`: bản sao lưu server, web server phục vụ nhầm. K8s Secret: RBAC rộng, etcd/backup không mã hóa. Secrets Manager: IAM quá rộng (`secretsmanager:*`), app log giá trị sau khi đọc.
</details>

### E4
<details><summary>Xem đáp án</summary>

10:00: kết nối đang mở vẫn chạy (xác thực chỉ lúc kết nối). Từ đó, mỗi kết nối tới `maxLifetime` bị đóng và kết nối mới *thất bại*. 10:20: pool còn khoảng một phần ba. 10:35: pool rỗng, sập hoàn toàn. Sự cố đến chậm nửa giờ nên khó liên hệ với nguyên nhân.
</details>

### E5
<details><summary>Xem đáp án</summary>

Xem bảng kỳ vọng trong lab. Lưu ý: secret đã commit rồi xóa ở commit sau vẫn bị `gitleaks git` phát hiện, vì nó đọc lịch sử.
</details>

### E6
<details><summary>Xem đáp án</summary>

Regex bỏ sót: mật khẩu in trong `toString()` của record với tên trường khác (`pwd`), JSON lồng, giá trị bị cắt dòng, Base64 trong Basic auth. Kiểu `Secret` chặn ở nguồn. Ngược lại `Secret` không chặn được khi thư viện bên thứ ba tự log.
</details>

### E7
<details><summary>Xem đáp án</summary>

Trình tự: đặt mật khẩu mới cho `shop_b` → cập nhật secret → app đọc lại, `setUsername/setPassword` rồi `softEvictConnections()` → theo dõi `pg_stat_activity WHERE usename='shop_a'` về 0. Nhớ: hai user phải cùng quyền; đối tượng nên thuộc một role chung (`shop_owner`).
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Layer là bất biến, chồng lên nhau; layer 4 vẫn chứa file ([CTR-02](../../../02-devops-and-cloud/containers-k8s/02-overlayfs-image-layers/README.md)).
2. Key đã bị sao chép; và kẻ tấn công đã có đường thứ hai: `support-aws`.
3. (1) Vô hiệu hóa key `ci-deploy` (không xóa ngay: cần chứng cứ). (2) Gắn policy từ chối tất cả cho `ci-deploy` để chặn cả phiên STS đã cấp. (3) Tìm và khóa `support-aws` cùng mọi thứ do hai danh tính này tạo. (4) Dừng máy lạ ở *mọi* region, chụp snapshot một máy. (5) Mở ticket AWS Support. (6) Gỡ image. (7) Đổi mọi secret khác trong `.env`.
4. CloudTrail tất cả region từ lần push image: `CreateUser`, `CreateAccessKey`, `CreateRole`, `UpdateAssumeRolePolicy`, `AttachUserPolicy`, Lambda, `ImportKeyPair`, security group, sửa bucket policy. IAM credential report. Kiểm tra dữ liệu bị đọc.
5. GitHub Actions OIDC → role, trust theo repo và nhánh, quyền tối thiểu; `.dockerignore`; multi-stage; quét image; SCP chặn region không dùng; budget alert.
Không nên: xóa ngay user/máy (mất chứng cứ); đổi mọi mật khẩu production cùng lúc lúc 3 giờ sáng mà không biết ai đang dùng.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Bản sao ở fork, clone, cache, bot; chỉ đổi mới vô hiệu được.
2. Dễ rò, không xoay nóng, không nhật ký/phân quyền, vẫn cần nguồn.
3. Credential để vào kho secret; dùng danh tính nền tảng.
4. Hai credential chồng nhau, đọc lại, chờ kết nối cũ hết.
5. Hook bỏ qua được; CI bắt sau khi đã push; push protection chặn trước khi lên server nhưng chỉ biết các mẫu phổ biến.
</details>
