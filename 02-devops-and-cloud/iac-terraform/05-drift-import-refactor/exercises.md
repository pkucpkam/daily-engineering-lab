# IAC-05 · Bài tập — Drift, import & refactor

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Cái nào đổi?
Đánh dấu state / code / thực tế cho: `import`, `moved` + apply, `state rm`, `apply -refresh-only`, sửa trên Console.

### E2. Xử lý drift
(a) `desired_capacity` 2 → 5. (b) SG thêm `0.0.0.0/0:22`. (c) `engine_version` 17.2 → 17.4. (d) cỡ DB tăng gấp đôi lúc 03:12.

### E3. Đọc plan sau import
```text
# aws_db_instance.main will be updated in-place
# (imported from "orders-db")
~ backup_retention_period = 7 -> 0
~ tags                    = { + "project" = "lab" }
Plan: 1 to import, 0 to add, 1 to change, 0 to destroy.
```
Dòng nào chấp nhận được? Sửa gì?

### E4. Viết `moved`
Danh sách `["orders","emails"]` với `count` chuyển sang `for_each`, đồng thời đưa vào `module "queues"`.

## 🟡 L2 — Apply
### E5. Refactor không phá
Làm [lab phần A](./lab/README.md).
- [ ] Ba bước refactor, mỗi bước plan `0 add, 0 destroy`.

### E6. Import AWS-08
Làm lab phần B.
- [ ] Plan rỗng; không còn ID ghi cứng ngoài khối import.

### E7. Drift job
Viết workflow chạy hằng ngày, mở issue khi có drift, không mở trùng.
- [ ] Phân biệt mã thoát 1 (lỗi) và 2 (drift).

## 🔴 L3 — Deep
### E8. Tách DB sang state riêng
```text
State "prod/all": 340 resource, có aws_db_instance.main (dữ liệu thật, 800 GB)
Mục tiêu: chuyển DB, subnet group, SG của DB sang state "prod/data"
Ràng buộc: không gián đoạn. CI tự apply "prod/all" mỗi khi merge vào main
```
1. Thứ tự các bước. 2. Khoảng thời gian nguy hiểm nằm ở đâu, chặn bằng gì? 3. Nếu dừng giữa chừng ở mỗi bước thì sao? 4. `app` trong `prod/all` đang dùng `aws_db_instance.main.address`: sửa thế nào?
- [ ] Mỗi bước có câu "biết là đúng khi…".

## 🏆 Challenge
Viết script liệt kê tài nguyên AWS không nằm trong bất kỳ state nào (Resource Groups Tagging API trừ đi ARN trong `state pull`).

---
➡️ Đáp án: [solutions.md](./solutions.md)
