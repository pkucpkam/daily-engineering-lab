# BASE-05 · Lab — Phá để tin

> **Mục tiêu:** chạy project Maven đầu tiên và tự kiểm xem test có bắt được lỗi không.
> **Thời lượng:** 60 phút · **Cấp:** L1–L2
> ✅ Đã chạy ngày 29/12/2026: 8/8 test xanh (JDK 26 với `--release 21`, Windows 11).

## 0. Chuẩn bị
JDK 21 trở lên và [Maven 3.9+](https://maven.apache.org/install.html) trong `PATH`: `mvn -v` phải chạy được. Lần đầu cần mạng để tải thư viện.

## 1. Chạy
```bash
mvn verify
```
Tìm dòng `Tests run: 8`. Mở `target/`: có gì mới?

## 2. Phá
Đọc `ShippingFee.java`. Với mỗi cách phá dưới đây, **đoán** test nào đỏ, chạy `mvn test`, rồi sửa lại:

1. `orderTotal >= FREE_FROM` thành `>`.
2. `weightKg - 1` thành `weightKg`.
3. Bỏ đoạn kiểm cân nặng.
4. Trả `1` thay vì `0` khi miễn phí.
5. Bỏ chữ `L` trong `5_000L`.

Có một cách không test nào bắt được. Đó là bài E5.

## 3. Đổi luật
Nghiệp vụ mới: hội viên miễn phí từ 300.000 đ. Viết test trước, thấy đỏ, rồi sửa code.

## 4. Dọn dẹp
```bash
mvn clean
```
