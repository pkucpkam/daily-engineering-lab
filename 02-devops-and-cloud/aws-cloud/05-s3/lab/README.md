# AWS-05 · Lab — Upload qua presigned URL

> **Mục tiêu:** client đưa file thẳng lên S3, app chỉ ký; chứng minh các cách dùng sai bị chặn.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** LocalStack: **0 đồng**. AWS thật: vài MB và vài chục request, **dưới $0,01**.

## 1. Chọn môi trường
**LocalStack:**
```bash
docker run --rm -d --name ls -p 127.0.0.1:4566:4566 localstack/localstack
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1
aws --endpoint-url http://localhost:4566 s3 mb s3://lab-uploads
```
(Bản mới của LocalStack có thể yêu cầu tài khoản/token: xem tài liệu của họ. Thay thế: MinIO.) LocalStack kiểm tra chữ ký và quyền lỏng hơn AWS: bước 3 nên làm trên AWS thật.

## 2. Ký
Dự án Maven với `software.amazon.awssdk:s3`. Dùng code ở [README §4](../README.md); in URL ra. Với LocalStack: `endpointOverride(URI.create("http://localhost:4566"))` và path-style.

## 3. Thử
```bash
head -c 1048576 /dev/urandom > photo.bin
curl -i -X PUT -H 'Content-Type: image/jpeg' --data-binary @photo.bin "$URL"
```

| Phép thử | Dự đoán | Mã HTTP | Mã lỗi S3 |
| :--- | :--- | ---: | :--- |
| đúng | | | |
| `Content-Type: text/html` | | | |
| file 2 MB trong khi ký 1 MB | | | |
| sửa khóa trong URL | | | |
| sau 5 phút | | | |
| gửi đúng lần thứ hai | | | |

Dòng cuối thường làm người ta bất ngờ.

## 4. Kiểm tra sau upload
Đọc vài byte đầu bằng `Range: bytes=0-11` và so *magic number* (JPEG: `FF D8 FF`). File ngẫu nhiên ở trên phải bị từ chối, dù `Content-Type` ghi `image/jpeg`.

## 5. Versioning
Bật, ghi đè 3 lần, xóa, liệt kê `list-object-versions`, khôi phục bằng cách xóa delete marker. Thêm lifecycle ở §3.5.

## 🧹 Teardown
```bash
docker stop ls
# AWS thật, bucket có versioning: phải xóa mọi phiên bản trước; dễ nhất là nút "Empty" trên Console, rồi:
aws s3 rb s3://<bucket>
aws s3api list-multipart-uploads --bucket <bucket>     # trước khi xóa bucket: phải rỗng
```

## Khi gặp lỗi
- `SignatureDoesNotMatch`: in phần `<StringToSign>` trong lỗi, so header.
- Trình duyệt lỗi CORS: cấu hình CORS của bucket (`AllowedMethods: PUT`, đúng origin, không `*` ở production).
