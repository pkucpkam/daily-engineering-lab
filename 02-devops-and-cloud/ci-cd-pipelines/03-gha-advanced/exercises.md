# CICD-03 · Bài tập — GitHub Actions nâng cao

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Reusable hay composite?
(a) cài JDK + cache + in phiên bản; (b) build–test–image cho 12 service; (c) deploy cần người duyệt; (d) gửi thông báo Slack có định dạng.

### E2. Matrix
`java: [21, 25]`, `db: [16, 17]`, `os: [ubuntu, windows]`, loại trừ windows+16. Mấy job? Mỗi job 90 giây thì tính bao nhiêu phút (làm tròn lên từng phút)?

### E3. Concurrency
Ba push liên tiếp vào `main` trong lúc lượt đầu đang deploy, `cancel-in-progress: false`. Những lượt nào chạy?

### E4. Đường găng
```text
lint 2' · build 4' · unit(sau build) 3' · it(sau build) 7' · image(sau unit, it) 2'
```
Tổng thời gian? Giảm `lint` còn 0 thì sao? Chia `it` làm hai thì sao?

## 🟡 L2 — Apply
### E5. Tách workflow chung
Làm [lab/](./lab/README.md).
- [ ] Hai service, file gọi dưới 20 dòng; đổi `v1`→`v2` ở một service không ảnh hưởng service kia.

### E6. Tăng tốc có số đo
Lấy một pipeline thật, giảm ít nhất 40%.
- [ ] Bảng trước/sau từng step, trung vị của ≥ 5 lần chạy.

### E7. Job tổng
Viết job `ci-ok` luôn chạy, đỏ khi bất kỳ job cần thiết nào đỏ, xanh khi chúng bị bỏ qua hợp lệ.
- [ ] Thử đủ: thành công, thất bại, bỏ qua, hủy.

## 🔴 L3 — Deep
### E8. Commit cũ thắng
```text
10:00 commit A push main → deploy A bắt đầu, chờ duyệt
10:05 commit B push main → deploy B, được duyệt ngay, xong 10:12
10:20 ai đó duyệt A → production chạy A. Dashboard: "last deploy: success"
concurrency: group: deploy-${{ github.sha }}
```
1. Vì sao không bị chặn? 2. Sửa group. Khi đó A đang chờ duyệt thì B ra sao? 3. Thêm chốt nào để một bản cũ không bao giờ đè bản mới? 4. Khi *cố ý* lùi bản thì chốt đó xử lý thế nào?
- [ ] Có đoạn YAML hoặc bash cho câu 3.

## 🏆 Challenge
Tự chia test theo thời gian chạy lần trước thay vì theo nhãn: đọc báo cáo surefire, gán vào N mảnh cân bằng.

---
➡️ Đáp án: [solutions.md](./solutions.md)
