# IAC-07 · Bài tập — Provisioning, config, image

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Build, boot hay run?
JDK; chứng chỉ CA công ty; hostname của DB; mật khẩu DB; jar; mức log; agent CloudWatch; `vm.max_map_count`; tên môi trường; danh sách IP chặn cập nhật hằng giờ.

### E2. Công cụ nào?
Terraform, Ansible, Packer hay Dockerfile: (a) thêm subnet; (b) đổi cấu hình 40 switch mạng; (c) AMI cho node EKS có agent bảo mật; (d) image app cho K8s; (e) vá khẩn 12 máy on-premise trong một giờ.

### E3. Thời gian sẵn sàng
```text
A: AMI gốc    boot 25s + dnf 95s + tải jar 15s + JVM 20s + 2 health check × 10s
B: AMI nền    boot 25s + tải jar 15s + JVM 20s + health check 20s
C: AMI đầy đủ boot 25s + JVM 20s + health check 20s
```
Tính từng cách. Phần nào không giảm được bằng image? Giảm bằng gì?

### E4. Vì sao sai
"Chúng tôi immutable rồi, chỉ dùng Ansible cập nhật app trên máy mỗi tuần."

## 🟡 L2 — Apply
### E5. Build image
Làm [lab](./lab/README.md).
- [ ] Hai AMI/image với hai git SHA; thay được và lùi được.

### E6. Đo
So thời gian sẵn sàng giữa cài lúc boot và image đầy đủ.
- [ ] Bảng ít nhất 3 lần đo mỗi cách.

### E7. Pipeline build lại hằng tuần
Viết workflow: build theo lịch, quét lỗ hổng, mở PR đổi `amiId`.
- [ ] Không tự động lên prod; có bước dọn AMI và snapshot cũ hơn 60 ngày *không còn dùng*.

## 🔴 L3 — Deep
### E8. ASG thay máy liên tục
```text
Từ 14:02, ASG "orders": launch → 5 phút → terminate (ELB health check failed) → launch…
AMI không đổi từ 3 tuần. Hai máy cũ (tuổi 3 tuần) vẫn khỏe.
cloud-init-output.log của máy mới:
  Error: Failed to download metadata for repo 'corretto'
  /var/lib/cloud/instance/scripts/part-001: line 9: java: command not found
```
1. Vì sao máy cũ khỏe mà máy mới không? 2. Nguy cơ trong giờ tới là gì? 3. Hành động ngay (hai việc). 4. Sửa gốc và cách phát hiện sớm loại lỗi này.
- [ ] Hành động đầu tiên phải giữ được hai máy đang sống.

## 🏆 Challenge
Viết kiểm thử image bằng Testinfra hoặc Goss chạy trong bước build: cổng, phiên bản JDK, quyền file, không có `authorized_keys`.

---
➡️ Đáp án: [solutions.md](./solutions.md)
