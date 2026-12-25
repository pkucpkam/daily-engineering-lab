# CICD-06 · Bài tập — Supply chain

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Vào ở khâu nào?
Gắn số ①–⑤ (§2): (a) gói `reqeusts` thay `requests`; (b) SolarWinds; (c) dev `docker push` từ laptop rồi `kubectl set image`; (d) token registry bị lộ, tag `1.4` bị ghi đè.

### E2. Chữ ký giúp được không?
Với từng trường hợp ở E1, và vì sao.

### E3. Ba lệnh
Lệnh nào: sinh SBOM; tìm CVE từ SBOM đã có; kiểm chữ ký với đúng danh tính?

### E4. Đọc policy
`subject: "https://github.com/acme/*"`. Nó còn cho phép điều gì ngoài ý muốn?

## 🟡 L2 — Apply
### E5. Từ build tới bị từ chối
Làm [lab/](./lab/README.md).
- [ ] Image ký chạy; không ký bị chặn; ký bằng danh tính khác bị chặn.

### E6. Diễn tập CVE
Sinh SBOM cho 5 image bạn có. Viết script trả lời "ai dùng thư viện X, phiên bản nào".
- [ ] Dưới 1 phút cho một thư viện bất kỳ.

### E7. Ghim
Viết script liệt kê mọi `uses:` không ghim theo SHA trong một repo.
- [ ] Có kế hoạch cập nhật tự động (Renovate/Dependabot), nếu không ghim sẽ thành cũ.

## 🔴 L3 — Deep
### E8. Chữ ký hợp lệ, mã độc hợp lệ
```text
Một action bên thứ ba (uses: some/lint@v2) bị chiếm; tag v2 trỏ sang commit mới
Job: lint, build, push, sign chung MỘT job, permissions: id-token: write, packages: write
Image chứa mã đào coin; cosign verify: OK; Kyverno: OK
Phát hiện sau 3 ngày nhờ CPU
```
1. Vì sao mọi kiểm tra đều xanh? 2. Sắp lại workflow để action lint không thể chạm vào image và danh tính ký. 3. SBOM và provenance giúp gì cho *điều tra*? 4. Liệt kê những gì phải coi là đã lộ, và thứ tự xử lý.
- [ ] Workflow mới có quyền theo từng job.

## 🏆 Challenge
Đạt SLSA Build L3 bằng reusable workflow, và viết policy kiểm *cả* provenance (repo + workflow).

---
➡️ Đáp án: [solutions.md](./solutions.md)
