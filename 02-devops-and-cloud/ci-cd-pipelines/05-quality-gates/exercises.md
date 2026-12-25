# CICD-05 · Bài tập — Quality gates

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Công cụ nào bắt?
(a) nối chuỗi vào SQL; (b) log4j 2.14; (c) khóa AWS trong `application.yml`; (d) `equals` trên hai kiểu khác nhau; (e) người dùng xem được đơn của người khác; (f) openssl cũ trong image nền.

### E2. Chặn, ticket, hay bỏ?
| # | CVE | Có bản vá | Ngữ cảnh |
| :---: | :--- | :---: | :--- |
| 1 | CVSS 9,8, trong KEV | có | bộ đọc JSON của API công khai |
| 2 | CVSS 9,1 | không | gói hệ điều hành, không dùng tới |
| 3 | CVSS 7,5 | có | thư viện phạm vi `test` |
| 4 | CVSS 5,3 | có | client HTTP |

### E3. Ngưỡng nào tốt hơn
"Coverage tổng ≥ 80%" và "coverage dòng mới ≥ 80%" cho hệ đang 22%. Hệ quả sau 6 tháng?

### E4. Viết lại thông báo
`Quality gate failed. Exit code 1.` Viết thông báo giúp người ta sửa trong 2 phút.

## 🟡 L2 — Apply
### E5. Dựng cổng
Làm [lab/](./lab/README.md).
- [ ] Bốn lỗi cài sẵn đều bị bắt bởi đúng cổng; PR sạch xanh dưới 5 phút.

### E6. Ngoại lệ có hạn
Thêm một ngoại lệ hết hạn *hôm qua*.
- [ ] Cổng đỏ lại; mô tả người nhận thông báo.

### E7. Thử khai thác
Lấy một cảnh báo SAST injection ở mã của bạn (hoặc của lab), viết test chứng minh đúng hoặc sai.
- [ ] Kết luận dựa trên test, không dựa trên đọc mã.

## 🔴 L3 — Deep
### E8. Cổng bị vô hiệu
```text
90 ngày: 640 PR · đỏ vì cổng 41% · merge bằng quyền admin 23% · thời gian cổng p50 = 11 phút
Đỏ do: dependency 58% (71% trong đó chưa có bản vá), SAST 24% (đội nói "toàn báo nhầm"), format 12%, khác 6%
Tuần trước: rò dữ liệu qua path traversal. SAST ĐÃ báo dòng đó, PR được admin merge.
```
1. Vì sao 23% bỏ qua là *kết quả hợp lý* của hệ này? 2. Ba thay đổi, mỗi cái giảm bao nhiêu lần đỏ (tính từ số liệu)? 3. Với SAST, làm gì tuần này và tháng này? 4. Có nên khóa quyền merge của admin không, khi nào?
- [ ] Con số ở câu 2 có phép tính.

## 🏆 Challenge
Viết script lấy danh sách image *đang chạy* (kubectl hoặc docker), quét, và mở ticket cho CVE trong KEV.

---
➡️ Đáp án: [solutions.md](./solutions.md)
