---
id: AWS-06
title: "ALB & Route 53"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-06 · ALB & Route 53

> **TL;DR** — ALB là lễ tân tầng 7: nhận HTTPS, chọn *target group* theo host/đường dẫn, chỉ gửi tới máy khỏe. Route 53 là danh bạ: tên → địa chỉ, có thể trả lời theo trọng số, độ trễ, hoặc tình trạng.
> - Health check: nông, nhanh, không gọi phụ thuộc chung.
> - TLS bằng ACM: miễn phí, tự gia hạn *nếu* xác thực qua DNS.
> - Canary: đặt trọng số ở **ALB**, không ở DNS, vì DNS bị cache.
> - Timeout: app keep-alive **dài hơn** ALB idle timeout, nếu không sẽ có 502 lẻ tẻ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-05](../05-s3/README.md) |

**Phạm vi bắt buộc**
- listener, target group, health check
- path-based routing
- TLS với ACM
- Route 53 records & routing policies

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Health check ALB khác readiness probe ở đâu? → §3.3
- Weighted routing dùng cho canary thế nào? → §3.5

**Ý tưởng lab / demo**
- ALB trước ASG với HTTPS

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
| 1 (60') | §1–§3.3 | E1, E2 | đọc 502/503/504 và nói lỗi ở đâu |
| 2 (60') | §3.4–§4 | E3, E4 | giải thích được vì sao canary qua DNS không chính xác |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | ALB có HTTPS trước ASG, chia 90/10 đo được |

**Hướng tiếp cận:** theo chân một request từ lúc gõ tên miền: DNS → TCP → TLS → listener → rule → target group → máy. Mỗi mũi tên có một kiểu hỏng riêng và một mã lỗi riêng.

## 1. Vấn đề: tại sao phải biết cái này?

Mỗi lần deploy, vài chục khách thấy 502. "Chắc do mạng". Thật ra máy bị tắt trong khi ALB còn gửi request tới. Hoặc health check trỏ vào `/actuator/health` có kiểm tra DB: DB chậm 5 giây, *mọi* máy bị loại cùng lúc, trang chủ vốn không cần DB cũng chết.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** Route 53 là danh bạ điện thoại. ALB là lễ tân: hỏi "anh cần gặp ai?" rồi chỉ phòng. Health check là gõ cửa từng phòng xem có người không.

```mermaid
flowchart LR
    U[Trình duyệt] -->|"shop.vn?"| R53["Route 53<br/>alias → ALB"]
    U -->|HTTPS 443| L["Listener<br/>chứng chỉ ACM"]
    L --> RU{"Rule theo thứ tự"}
    RU -->|"/api/*"| T1["TG api: máy 1, 2"]
    RU -->|"host = admin.*"| T2["TG admin"]
    RU -->|"mặc định 90/10"| T3["TG web v1 / v2"]
```
**Chỗ ẩn dụ không còn đúng:** danh bạ ở đây được *photo ra khắp nơi* (resolver, hệ điều hành, JVM) và bản photo cũ còn được dùng thêm một thời gian.

## 3. Cơ chế bên trong

### 3.1 Các mảnh của ALB
**Listener** (cổng + giao thức) → **rules** (host, path, header, method, theo độ ưu tiên) → hành động (forward, redirect, trả cố định, xác thực OIDC) → **target group** (instance, IP, Lambda; có health check riêng).

ALB cần subnet ở ≥ 2 AZ, địa chỉ IP *thay đổi*: luôn dùng tên DNS. Cần IP cố định hoặc TCP/UDP: **NLB**.

### 3.2 Đọc mã lỗi
| Mã | Nghĩa thường gặp | Nhìn vào |
| :--- | :--- | :--- |
| 502 | target đóng kết nối hoặc trả lời hỏng | app chết, keep-alive ngắn hơn ALB |
| 503 | không có target khỏe | health check, target group rỗng |
| 504 | target không trả lời trong idle timeout (60 giây) | app chậm; hoặc SG chặn |
| 460 | client bỏ đi trước | app quá chậm |

Phân biệt `HTTPCode_ELB_5XX` (ALB tự trả) và `HTTPCode_Target_5XX` (app trả).

**502 lẻ tẻ:** ALB giữ kết nối tới app để dùng lại. App đóng sau 20 giây rảnh, ALB vừa định gửi → 502. Sửa: keep-alive của app (Tomcat `server.tomcat.keep-alive-timeout=75s`) > idle timeout của ALB (60 giây).

### 3.3 Health check ALB khác readiness probe ở đâu?
| | ALB health check | Readiness probe |
| :--- | :--- | :--- |
| Ai hỏi | từng node ALB, qua mạng | kubelet, trên cùng máy |
| Hỏng thì | ngừng gửi traffic; **ASG có thể giết máy** (nếu bật ELB check) | chỉ rút khỏi Service, không giết |
| Phát hiện | interval × ngưỡng, từ 10 giây | tùy, từ 1 giây |
| Tất cả hỏng | **fail-open**: gửi cho *mọi* target | không còn endpoint nào |

Vì ALB + ASG gộp hai vai (*rút traffic* và *giết*), endpoint phải nông: "tiến trình còn phục vụ được không". Kiểm tra DB ở đó = DB chậm thì ASG thay hết máy ([CTR-08](../../containers-k8s/08-pod-lifecycle-probes/README.md)).

### 3.4 Rút máy êm
Deregister → ALB ngừng gửi request *mới* → chờ request dở tới hết **deregistration delay** (300 giây mặc định; API thường 30) → app nhận SIGTERM, tắt tử tế (`server.shutdown=graceful`). Thứ tự ngược lại sinh 502.

**Slow start:** tăng dần traffic cho máy mới 30–900 giây, hợp với JVM cần JIT.

### 3.5 Weighted routing dùng cho canary thế nào?
**Ở ALB:** một rule forward tới hai target group 95/5. Chính xác theo request, đổi trong vài giây. Bật *target group stickiness* nếu người dùng không được nhảy qua lại giữa hai bản.

**Ở Route 53:** hai record cùng tên, trọng số 95/5. Chỉ là 5% *câu trả lời DNS*: một resolver của nhà mạng đại diện cho hàng chục nghìn người; TTL làm việc quay lại mất vài phút; JVM và vài client phớt lờ TTL. Dùng khi chuyển giữa hai *vùng* hoặc hai hạ tầng khác hẳn.

Canary phải có tiêu chí dừng: so tỉ lệ lỗi và p99 của *hai target group* ([CICD-07](../../ci-cd-pipelines/07-deployment-strategies/README.md)).

### 3.6 Route 53
- **Alias** → ALB/CloudFront/S3: miễn phí truy vấn, dùng được ở gốc miền `shop.vn` (CNAME thì không).
- Chính sách: simple, weighted, latency, failover, geolocation, geoproximity, multivalue, IP-based.
- **Failover:** health check hỏng → trả lời địa chỉ dự phòng. Thời gian = phát hiện (30 giây × 3) + TTL + cache của client.
- Private hosted zone: tên nội bộ trong VPC.
- Đổi hạ tầng: hạ TTL xuống 60 *một ngày trước*, không phải lúc đổi.

### 3.7 TLS với ACM
Miễn phí, tự gia hạn khi record CNAME xác thực còn đó. Khóa không xuất ra được (loại thường). Chứng chỉ phải cùng vùng với ALB; CloudFront bắt buộc `us-east-1`. Chính sách TLS: chọn loại chỉ TLS 1.2/1.3. Listener 80 chỉ để redirect 301 sang 443.

## 4. Code minh họa
```bash
aws elbv2 create-target-group --name api --protocol HTTP --port 8080 --vpc-id $VPC \
  --health-check-path /livez --health-check-interval-seconds 10 --healthy-threshold-count 2 --unhealthy-threshold-count 3
aws elbv2 create-listener --load-balancer-arn $ALB --protocol HTTPS --port 443 --certificates CertificateArn=$CERT \
  --ssl-policy ELBSecurityPolicy-TLS13-1-2-2021-06 --default-actions Type=forward,TargetGroupArn=$TG
aws elbv2 modify-listener --listener-arn $L --default-actions '[{"Type":"forward","ForwardConfig":{"TargetGroups":[
  {"TargetGroupArn":"'$TG_V1'","Weight":95},{"TargetGroupArn":"'$TG_V2'","Weight":5}]}}]'
```
```yaml
server:
  shutdown: graceful
  forward-headers-strategy: native     # tin X-Forwarded-*: chỉ an toàn vì SG chỉ cho ALB gọi vào
  tomcat: { keep-alive-timeout: 75s }
spring.lifecycle.timeout-per-shutdown-phase: 30s
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `/livez` không chạm DB | DB chậm không kéo sập trang tĩnh | tránh loại hàng loạt |
| Canary ở ALB | 5% là 5% thật, quay lại ngay | không phụ thuộc DNS cache |
| TLS kết thúc ở ALB | không phải thay chứng chỉ bằng tay | ACM; chặng sau trong VPC, hoặc mã hóa lại nếu quy định đòi |

### 4.1 Legacy corner
nginx tự quản làm load balancer trên một máy: điểm chết duy nhất và chứng chỉ hết hạn vào Chủ nhật. Đặt ALB *trước* nginx trước, rồi chuyển dần rule. App đọc `request.getRemoteAddr()`: sẽ thấy IP của ALB; dùng `X-Forwarded-For`, lấy phần tử *cuối* do ALB thêm.

## 5. Quan sát & đo đạc
- `TargetResponseTime` p99, `HTTPCode_ELB_5XX_Count`, `UnHealthyHostCount`, `RejectedConnectionCount`, `TargetConnectionErrorCount`.
- **Access log** (ra S3): `request_processing_time`, `target_processing_time`, `response_processing_time`: phân biệt app chậm với client chậm.
- Header `X-Amzn-Trace-Id` để nối log.
- `dig +trace`, `dig @8.8.8.8 shop.vn` để xem TTL còn lại.

## 6. Trade-offs & khi nào KHÔNG dùng
ALB tính theo giờ + LCU: app rất nhỏ thì đây là khoản lớn nhất. Dùng chung một ALB cho nhiều service bằng rule. API Gateway: khi cần khóa API, hạn mức, Lambda; đắt hơn ở lưu lượng lớn. NLB: TCP, IP tĩnh, độ trễ thấp.

## 7. Cạm bẫy production
1. **Health check sâu** → sập dây chuyền.
2. **Deregistration delay 300 giây** → deploy 3 máy mất 15 phút.
3. **Xóa record xác thực ACM** → 13 tháng sau chứng chỉ hết hạn.
4. **SG của app mở cho cả internet** → bỏ qua ALB và WAF, giả `X-Forwarded-For`.
5. **WebSocket/tải lâu** bị cắt ở 60 giây: tăng idle timeout hoặc ping.

## 8. Liên hệ thực tế công việc
- Lần deploy tới, chạy `curl` 10 lần/giây trong lúc deploy. Đếm lỗi. Con số đó khách cũng thấy.

## 9. Self-check — Explain-back
1. 502, 503, 504: ba câu chuyện khác nhau.
2. Vì sao cả cụm unhealthy mà ALB vẫn gửi traffic?
3. 5% ở Route 53 và 5% ở ALB khác nhau thế nào?
4. Vì sao keep-alive của app phải dài hơn ALB?
5. Hạ TTL khi nào?

## 10. Cheatsheet 1 trang
- 502 app đóng · 503 không máy · 504 quá giờ.
- Health check nông; slow start cho JVM.
- keep-alive 75 > idle 60. Dereg delay 30.
- Canary: ALB. Chuyển vùng: Route 53.
- ACM xác thực DNS, giữ record.

## 11. Tài liệu tham khảo
- [ALB User Guide](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/introduction.html) · [Troubleshoot ALB](https://docs.aws.amazon.com/elasticloadbalancing/latest/application/load-balancer-troubleshooting.html).
- [Route 53 routing policies](https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/routing-policy.html).
- [ACM — DNS validation](https://docs.aws.amazon.com/acm/latest/userguide/dns-validation.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
