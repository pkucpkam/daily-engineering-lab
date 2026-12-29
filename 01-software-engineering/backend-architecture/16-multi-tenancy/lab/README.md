# ARCH-16 · Lab — Để database nhớ hộ `WHERE tenant_id`

> **Mục tiêu:** bật Row-Level Security trên PostgreSQL thật, rồi tự làm nó thủng theo ba cách.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 6/6 test xanh (JDK 26 với `--release 21`, PostgreSQL 17.5, Windows 11, khoảng 20 giây).

## 0. Yêu cầu môi trường
JDK 21 trở lên, Maven 3.9+. **Không cần Docker**: PostgreSQL thật được tải về qua Maven.

## 1. Cấu trúc
```text
lab/src/
├── main/java/lab/arch/tenancy/TenantTransactions.java      # đặt tenant theo transaction
└── test/java/lab/arch/tenancy/RowLevelSecurityTest.java    # 6 thí nghiệm
```
Có hai connection: `owner` là superuser, `pooled` đóng vai connection của ứng dụng (user `app_user`) được mượn đi mượn lại.

## 2. Các bước thí nghiệm

### Bước 1 — Dự đoán
Khách 1 có 3 hóa đơn, khách 2 có 5. **Ghi dự đoán** kết quả của `SELECT count(*) FROM invoice` khi:
1. đã đặt tenant 1 trong transaction;
2. chưa đặt gì;
3. request trước đã `SET app.tenant_id = '1'`, request này không đặt gì;
4. nối bằng superuser;
5. nối bằng superuser, đã bật `FORCE ROW LEVEL SECURITY`.

### Bước 2 — Chạy
```bash
mvn -B clean verify
```

### Bước 3 — Phá
- Bỏ `NULLIF(…, '')` trong policy. Đọc lỗi, và giải thích vì sao lần đếm đầu tiên vẫn chạy.
- Đổi tham số `true` thành `false` trong `TenantTransactions`. Test nào đỏ?
- Thêm một bảng mới có `tenant_id` mà không bật RLS. Test nào của bạn sẽ phát hiện? Hãy viết nó.

## 3. Kết quả tham khảo

| Tình huống | Số dòng |
| :--- | ---: |
| Tenant 1 / tenant 2, truy vấn không có WHERE | 3 / 5 |
| Chưa đặt tenant | 0 |
| Thừa hưởng `SET` của request trước | **3** |
| Superuser, có hay không có `FORCE` | **8** |

## 4. Biến thể
- E6: ứng dụng nối bằng chủ sở hữu bảng.
- `EXPLAIN` một truy vấn khi RLS bật: điều kiện của policy hiện ở đâu? Nó có dùng index không?

## 5. Dọn dẹp
```bash
mvn clean
```
