# CICD-01 · Bài tập — CI với GitHub Actions

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Đọc đồ thị
Job `a`, `b` (needs a), `c` (needs a), `d` (needs b, c). Thời gian: 3, 6, 4, 2 phút. Tổng thời gian chờ? Rút ngắn job nào có lợi nhất? `b` hỏng thì `d` ra sao?

### E2. Artifact hay cache?
`~/.m2`; jar đã build; báo cáo Surefire; layer Docker; `node_modules`; file SBOM.

### E3. Tìm lỗi
```yaml
on: [push, pull_request]
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - run: mvn package
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - run: java -jar target/app.jar --self-test
```

### E4. Tính flaky
(a) 500 test, mỗi cái ổn định 99,95%: xác suất cả bộ xanh? (b) Cho phép chạy lại mỗi test hỏng một lần thì sao? (c) Vì sao con số (b) đẹp mà vẫn nguy hiểm?

## 🟡 L2 — Apply
### E5. Viết CI cho Project 1
Theo [lab/](./lab/README.md).
- [ ] PR đỏ khi test hỏng, có báo cáo tải về; main tạo image có tag commit.
- [ ] Jar trong image có cùng SHA-256 với jar trong artifact.

### E6. Từ 14 xuống 6 phút
```text
checkout 0:10 · JDK 0:20 · tải dependency 3:10 · biên dịch 0:50 · unit 1:30 (tuần tự)
integration 6:20 (12 class, mỗi class tự khởi động PostgreSQL ~12 s; 3 class có Thread.sleep tổng 90 s) · image 1:40 (build lại jar)
```
Đề xuất ≥ 4 thay đổi, ước lượng tiết kiệm từng cái, sắp thứ tự.
- [ ] Ước lượng có phép tính.

### E7. Săn flaky
Viết workflow chạy đêm: chạy bộ test 10 lần trên cùng commit, liệt kê test có kết quả không đồng nhất.
- [ ] Tạo một test flaky cố ý và chứng minh workflow bắt được.

## 🔴 L3 — Deep
### E8. Đội không còn tin CI
12 người. CI 38 phút, đỏ 45% số lần trên PR; 70% trong số đó xanh khi chạy lại. Main đỏ trung bình 3 giờ mỗi ngày. Mọi người gộp khi đỏ nếu "chỉ là test kia". Tháng trước một lỗi tính thuế lên production: test có bắt được, nhưng bị bấm qua.
1. Tính chi phí chờ mỗi tuần. 2. Bao nhiêu phần trăm lần chạy là đỏ thật? 3. Kế hoạch 4 tuần, mỗi tuần một mục tiêu đo được. 4. Quy tắc nào phải thống nhất với cả đội? 5. Điều gì sẽ khiến kế hoạch thất bại?
- [ ] Kế hoạch không bắt đầu bằng "viết thêm test".

## 🏆 Challenge
Viết một composite action dùng chung cho 3 repo (checkout + JDK + cache + verify).

---
➡️ Đáp án: [solutions.md](./solutions.md)
