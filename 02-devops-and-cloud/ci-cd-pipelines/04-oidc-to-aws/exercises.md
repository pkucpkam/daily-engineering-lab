# CICD-04 · Bài tập — OIDC từ CI tới AWS

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. `sub` là gì?
Viết `sub` cho repo `acme/pay`: (a) push `main`; (b) PR từ nhánh `fix`; (c) job ở nhánh `fix` có `environment: staging`; (d) tag `v2.0`.

### E2. Ai vào được?
```text
P1: StringEquals sub = repo:acme/pay:ref:refs/heads/main
P2: StringLike   sub = repo:acme/pay:*
P3: StringLike   sub = repo:acme/*:environment:production
```
Với mỗi policy, trường hợp nào ở E1 qua? P3 còn lỗ nào?

### E3. Khóa tạm và khóa dài hạn
Mã độc trong một action đọc được biến môi trường của job. So thiệt hại hai trường hợp.

### E4. Quyền trong workflow
`id-token: write` cho phép gì, không cho phép gì? Khai báo `permissions` ở job rồi thì các quyền không nhắc tới có giá trị nào?

## 🟡 L2 — Apply
### E5. Dựng
Làm [lab/](./lab/README.md).
- [ ] `main` vào được; nhánh khác và PR bị từ chối, có log.

### E6. Role cho PR
Tạo `ci-plan` chỉ đọc cho `pull_request`.
- [ ] Chứng minh nó không ghi được; nêu một thứ nhạy cảm nó *vẫn* đọc được.

### E7. Truy vết
Từ một sự kiện CloudTrail, tìm ra URL lượt chạy và commit.
- [ ] Dưới 5 phút, có lệnh.

## 🔴 L3 — Deep
### E8. Production bị deploy từ nhánh lạ
```text
CloudTrail: AssumeRoleWithWebIdentity OK, sub=repo:acme/orders:environment:production, session orders-9912
Lượt 9912: nhánh "test-ci-123", người chạy: cộng tác viên có quyền write
Trust policy: StringEquals sub = repo:acme/orders:environment:production
main: có branch protection, 2 người duyệt
```
1. Mọi thứ "đúng", vì sao vẫn lọt? 2. Hai lớp phải thêm, ở đâu? 3. Có thể kiểm thêm nhánh ở phía AWS không? 4. Xử lý trong một giờ tới?
- [ ] Phân biệt "sửa cấu hình" và "xử lý sự cố".

## 🏆 Challenge
Viết script quét mọi role trong account, báo role tin GitHub mà `sub` có `*` hoặc thiếu.

---
➡️ Đáp án: [solutions.md](./solutions.md)
