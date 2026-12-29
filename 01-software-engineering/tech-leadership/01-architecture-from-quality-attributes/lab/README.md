# LEAD-01 · Lab — Bao nhiêu số chín?

> **Mục tiêu:** thấy bằng số vì sao chuỗi phụ thuộc và nguyên nhân chung quan trọng hơn số bản dự phòng.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11). Đây là phép tính, không phải số đo của một hệ thật.

## 1. Đoán
Viết ra: năm thành phần 99,9% nối tiếp còn bao nhiêu phút hỏng mỗi tháng? Hai bản dự phòng giảm được bao nhiêu lần? Bản thứ ba thêm được gì?

## 2. Chạy
```bash
java -Dstdout.encoding=UTF-8 Availability.java
```
```text
1 thành phần 99,9%                                   99.9000%  ~43.2 phút/tháng
5 thành phần nối tiếp                                99.5010%  ~215.6 phút/tháng
5 thành phần, 2 cái chuyển sang gọi bất đồng bộ      99.7003%  ~129.5 phút/tháng
2 bản dự phòng, hỏng độc lập                         99.9999%  ~0.0 phút/tháng
2 bản dự phòng, 10% sự cố dùng chung                 99.9899%  ~4.4 phút/tháng
3 bản dự phòng, 10% sự cố dùng chung                 99.9900%  ~4.3 phút/tháng
```

## 3. Dùng cho hệ của bạn
Sửa `main`: mỗi thành phần đồng bộ trong một luồng thật, với số lấy từ SLA hoặc từ log sự cố. Đổi `0.10` thành tỉ lệ nguyên nhân chung đếm được từ các post-mortem.

## 4. Giới hạn của mô hình
Nó coi các thành phần nối tiếp hỏng độc lập, và không tính thời gian chuyển sang bản dự phòng. Hai giả định này làm kết quả thực tế lệch theo hướng nào?
