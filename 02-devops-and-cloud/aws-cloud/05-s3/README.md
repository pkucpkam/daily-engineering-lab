---
id: AWS-05
title: "S3"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-05 · S3

> **TL;DR** — S3 là kho *object*: khóa → byte + metadata. Không phải ổ đĩa, không có thư mục, không sửa một phần file.
> - Nhất quán mạnh: ghi xong là đọc thấy ngay.
> - **Presigned URL:** client tải lên/xuống thẳng S3, file không đi qua app. URL là một chìa khóa có hạn: ai cầm cũng dùng được.
> - Chặn public ở cấp **account** (Block Public Access), không trông vào từng bucket.
> - Versioning chống xóa nhầm, *và* phải có lifecycle đi kèm nếu không tiền tăng mãi.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-04](../04-rds/README.md) |

**Phạm vi bắt buộc**
- consistency model
- storage classes
- lifecycle
- presigned URL
- bucket policy
- versioning

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Presigned URL dùng khi nào? → §3.3
- Chặn bucket public đúng cách? → §3.4

**Ý tưởng lab / demo**
- Upload file qua presigned URL

**Tài liệu gốc gợi ý**
- AWS Well-Architected Framework
- AWS docs
- AWS Skill Builder
- Adrian Cantrill courses

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | vẽ được luồng upload bằng presigned URL |
| 2 (60') | §3.4–§4 | E3, E4 | viết được bucket policy + lifecycle và giải thích từng dòng |
| 3 | §5–§8 | [lab/](./lab/README.md) (LocalStack hoặc thật), E5–E8 | upload được, và chứng minh được 4 cách dùng sai bị từ chối |

**Hướng tiếp cận:** bắt đầu từ *luồng upload ảnh*. Nó chạm vào mọi thứ: quyền, presigned URL, CORS, sự kiện, lifecycle.

## 1. Vấn đề: tại sao phải biết cái này?

App nhận file 500 MB qua `MultipartFile`, giữ trong bộ nhớ, rồi đẩy lên S3. 10 người upload cùng lúc: hết RAM, thread bận hàng phút, băng thông trả tiền hai lần. Còn chuyện ngược lại: bucket "tạm public để frontend đọc" chứa cả bản sao lưu DB. Rất nhiều vụ lộ dữ liệu lớn là một bucket để mở.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** kho gửi hành lý. Bạn đưa vali kèm mã số; lấy lại đúng vali bằng mã đó. Không ai mở vali sửa một chiếc áo: muốn đổi thì gửi vali mới. Presigned URL là phiếu lấy đồ có giờ hết hạn: ai nhặt được cũng lấy được.

```mermaid
sequenceDiagram
    participant C as Trình duyệt
    participant A as App
    participant S as S3
    C->>A: POST /uploads {tên, loại, kích thước}
    A->>A: kiểm tra quyền, loại, hạn mức
    A-->>C: {uploadUrl (5 phút), key}
    C->>S: PUT file, thẳng tới S3
    S-->>C: 200
    S-)A: sự kiện ObjectCreated (SQS)
    A->>A: kiểm tra nội dung thật, đánh dấu READY
```
**Chỗ ẩn dụ không còn đúng:** kho hành lý trả lại đúng một chiếc. S3 trả *bản sao*, bao nhiêu lần cũng được, và mỗi lần đều tính tiền.

## 3. Cơ chế bên trong

### 3.1 Object, khóa, tính nhất quán
Khóa `products/2026/a.jpg` là *một chuỗi*; dấu `/` chỉ để hiển thị. "Đổi tên thư mục" = copy + xóa từng object.

Từ cuối 2020: **nhất quán mạnh** cho PUT, DELETE, GET, LIST. Hai PUT cùng khóa: cái cuối thắng. Muốn không ghi đè: `If-None-Match: *`; muốn cập nhật có điều kiện: `If-Match: <etag>`.

Tối đa 5 TB mỗi object theo mức lâu nay (AWS đã nâng giới hạn; tra tài liệu). Một PUT tối đa 5 GB; trên 100 MB dùng **multipart**: song song, thử lại từng phần. Mỗi *prefix* chịu ít nhất 3.500 ghi và 5.500 đọc mỗi giây.

Độ bền 99,999999999% là chống *hỏng đĩa*, không chống bạn gõ lệnh xóa.

### 3.2 Lớp lưu trữ
| Lớp | $/GB/tháng (us-east-1, tham khảo) | Lưu ý |
| :--- | ---: | :--- |
| Standard | 0,023 | mặc định |
| Intelligent-Tiering | 0,023 → 0,0125 → 0,004 | tự chuyển; phí theo dõi theo object |
| Standard-IA | 0,0125 | tính tối thiểu 30 ngày, 128 KB; phí đọc theo GB |
| Glacier Instant | 0,004 | tối thiểu 90 ngày |
| Deep Archive | 0,00099 | lấy ra sau 12–48 giờ; tối thiểu 180 ngày |

Bẫy: hàng triệu file 5 KB chuyển sang IA bị tính như 128 KB → *đắt hơn*.

### 3.3 Presigned URL dùng khi nào?
Khi *client* cần đọc/ghi một object cụ thể mà không có danh tính AWS. App ký bằng khóa của mình; S3 kiểm tra chữ ký.
- Quyền của URL = quyền của **người ký**, tại **lúc dùng**. Role mất quyền → URL hỏng.
- Hạn tối đa 7 ngày, nhưng ký bằng khóa tạm (role) thì **chết cùng khóa đó**, thường vài giờ.
- Không thu hồi được từng URL. Đặt 5–15 phút.
- PUT presigned **không giới hạn kích thước** trừ khi ký cả `Content-Length`. Muốn đặt khoảng kích thước từ phía server: *presigned POST* với `content-length-range`.
- Dùng một lần? Không. Trong hạn thì dùng lại được bao nhiêu lần tùy thích.

Không dùng khi: ảnh công khai xem nhiều (dùng **CloudFront + OAC**), file nhỏ cần xử lý ngay trong request.

### 3.4 Chặn bucket public đúng cách?
1. **Block Public Access ở cấp account**, cả 4 công tắc. Nó thắng mọi bucket policy và ACL. Bucket mới từ 2023 bật sẵn; bucket cũ thì chưa chắc.
2. Tắt ACL: *Object Ownership = Bucket owner enforced*.
3. SCP cấm gọi `s3:PutAccountPublicAccessBlock`.
4. Nội dung công khai thật sự: bucket vẫn private, CloudFront đọc qua OAC.
5. Policy bắt buộc TLS: `Deny` khi `aws:SecureTransport = false`.
6. **IAM Access Analyzer** báo bucket nào người ngoài đọc được.

### 3.5 Versioning và lifecycle
Bật versioning: xóa = thêm *delete marker*, ghi đè = giữ bản cũ. Phiên bản cũ **vẫn tính tiền**, nên luôn kèm lifecycle:
```json
{"Rules":[
 {"ID":"old-versions","Status":"Enabled","Filter":{},"NoncurrentVersionExpiration":{"NoncurrentDays":30}},
 {"ID":"stuck-uploads","Status":"Enabled","Filter":{},"AbortIncompleteMultipartUpload":{"DaysAfterInitiation":7}},
 {"ID":"tmp","Status":"Enabled","Filter":{"Prefix":"tmp/"},"Expiration":{"Days":1}}]}
```
Multipart dở dang *vô hình* trong danh sách object nhưng vẫn tính tiền. Dữ liệu không được xóa theo luật: Object Lock.

### 3.6 Mã hóa
Mặc định mọi object mới mã hóa SSE-S3. SSE-KMS: kiểm soát và ghi vết ai giải mã, thêm phí mỗi lời gọi KMS → bật *bucket key*.

## 4. Code minh họa
```java
public record UploadTicket(String key, URL url, Instant expiresAt) {}

UploadTicket createUpload(long userId, String contentType, long size) {
    if (!ALLOWED_TYPES.contains(contentType)) throw new UnsupportedFileType(contentType);
    if (size > MAX_BYTES) throw new FileTooLarge(size);
    String key = "uploads/%d/%s".formatted(userId, UUID.randomUUID());        // server đặt khóa, không dùng tên client gửi
    PresignedPutObjectRequest signed = presigner.presignPutObject(request -> request
            .signatureDuration(Duration.ofMinutes(5))
            .putObjectRequest(put -> put.bucket(bucket).key(key).contentType(contentType).contentLength(size)));
    uploads.save(key, userId, UploadState.PENDING);
    return new UploadTicket(key, signed.url(), signed.expiration());
}
```
Client phải gửi *đúng* `Content-Type` và độ dài đã ký, nếu không chữ ký sai.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Khóa do server sinh | không ai ghi đè ảnh người khác | tên file client là đầu vào không tin được |
| Trạng thái PENDING → READY | không hiện ảnh hỏng, ảnh cấm | client nói gì chưa chắc đúng; kiểm tra sau khi có file thật |
| 5 phút | link lộ cũng ít hại | không thu hồi được |

Tải xuống: `Content-Disposition: attachment` và phục vụ từ tên miền khác để file HTML độc hại không chạy trong origin của bạn ([SEC-04](../../../01-software-engineering/security/04-injection-xss-csrf/README.md)).

### 4.1 Legacy corner
App cũ ghi file ra `/data/upload` trên NFS. Bước 1: lớp `FileStore` với hai cài đặt. Bước 2: ghi cả hai, đọc S3 trước rồi NFS. Bước 3: `aws s3 sync` file cũ. Bước 4: bỏ NFS. Đừng gắn S3 làm ổ đĩa cho app cần ghi giữa file.

## 5. Quan sát & đo đạc
- **S3 Storage Lens:** dung lượng theo bucket, phiên bản cũ, multipart dở dang.
- `4xxErrors`, `5xxErrors`, `FirstByteLatency` (request metrics, có phí).
- 503 `SlowDown`: thử lại có backoff (SDK làm sẵn), rải prefix.
- CloudTrail data events: ai đọc object nào; bật cho bucket nhạy cảm.

## 6. Trade-offs & khi nào KHÔNG dùng
S3: rẻ, vô hạn, độ trễ hàng chục ms, không khóa file, không ghi giữa file. Cần POSIX dùng chung: EFS (đắt gấp ~10 lần). Cần đĩa nhanh cho DB: EBS. File nhỏ < 100 KB cần transaction cùng dữ liệu: `bytea` trong PostgreSQL chấp nhận được.

## 7. Cạm bẫy production
1. **Versioning không lifecycle** → tiền tăng đều.
2. **Đọc S3 qua NAT gateway** → thêm gateway endpoint ([AWS-02](../02-vpc-networking/README.md)).
3. **LIST để kiểm tra tồn tại** → dùng HEAD.
4. **Trigger ghi vào chính bucket nó nghe** → vòng lặp vô hạn, hóa đơn lớn.
5. **Log URL presigned** → log thành kho chìa khóa.
6. **CORS thiếu** → trình duyệt báo lỗi, `curl` thì chạy.

## 8. Liên hệ thực tế công việc
- Chỗ nào trong hệ của bạn file đi *qua* app server? Tính băng thông và thời gian thread nó chiếm.

## 9. Self-check — Explain-back
1. Vì sao không có "thư mục" trong S3?
2. Ai cầm presigned URL thì làm được gì, tới khi nào?
3. Bốn lớp chặn public.
4. Versioning tốn tiền ở đâu?
5. Hai trường hợp IA đắt hơn Standard.

## 10. Cheatsheet 1 trang
- Client ↔ S3 trực tiếp, app chỉ ký.
- Khóa server sinh, hạn 5–15', kiểm tra sau upload.
- BPA cấp account; công khai qua CloudFront OAC.
- Versioning + lifecycle + dọn multipart: đi cùng nhau.
- Gateway endpoint.

## 11. Tài liệu tham khảo
- [S3 User Guide](https://docs.aws.amazon.com/AmazonS3/latest/userguide/Welcome.html) · [Presigned URLs](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html).
- [Block public access](https://docs.aws.amazon.com/AmazonS3/latest/userguide/access-control-block-public-access.html).
- [Performance guidelines](https://docs.aws.amazon.com/AmazonS3/latest/userguide/optimizing-performance.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
