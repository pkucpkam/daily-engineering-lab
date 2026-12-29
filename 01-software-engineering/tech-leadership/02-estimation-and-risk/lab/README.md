# LEAD-02 · Lab — Mười tuần hay mười lăm tuần?

> **Mục tiêu:** đổi dữ liệu quá khứ thành xác suất, và thấy phạm vi phình phá lời hứa thế nào.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026 (JDK 26, Windows 11), hạt giống cố định nên chạy lại ra cùng số.

## 1. Đoán
40 việc, 12 tuần gần nhất xong `5, 3, 6, 0, 4, 7, 2, 5, 1, 6, 4, 5`. Bạn sẽ hứa mấy tuần? Bạn chắc bao nhiêu phần trăm?

## 2. Chạy
```bash
java -Dstdout.encoding=UTF-8 Forecast.java
```
```text
40 việc / trung bình 4.0 việc mỗi tuần = 10 tuần
phạm vi không đổi                  P50 = 10 tuần, P85 = 12, P95 = 13; hứa 10 tuần thì kịp 54%
phạm vi phình thêm 10-40%          P50 = 13 tuần, P85 = 15, P95 = 17; hứa 10 tuần thì kịp 8%
```

## 3. Thử
- Thay bằng một đội *đều* hơn, cùng trung bình: `4,4,4,4,5,3,4,4,4,4,4,4`. P85 đổi thế nào? Sự đều đặn đáng giá mấy tuần?
- Thay bằng dữ liệu của bạn.

## 4. Giới hạn
Mô hình coi các tuần độc lập với nhau. Một tuần tệ vì mất người thì tuần sau cũng tệ. Kết quả thật lệch theo hướng nào?
