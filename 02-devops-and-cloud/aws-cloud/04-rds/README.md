---
id: AWS-04
title: "RDS PostgreSQL"
domain: 02-devops-and-cloud/aws-cloud
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AWS-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AWS-04 · RDS PostgreSQL

> **TL;DR** — RDS lo sao lưu, vá lỗi, failover. Bạn vẫn phải lo schema, truy vấn, số connection, và **code chịu được failover**.
> - **Multi-AZ** = sẵn sàng, không tăng tốc đọc (bản một standby). **Read replica** = tăng đọc, có độ trễ.
> - Failover thường 60–120 giây. App phục hồi được hay không là do pool, timeout và DNS cache của JVM.
> - Sao lưu chưa từng khôi phục thử thì coi như chưa có.
> - Tổng `pool × số instance` phải nhỏ hơn `max_connections`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AWS Cloud cơ bản |
| **Tiên quyết** | [AWS-03](../03-ec2-autoscaling/README.md) |

**Phạm vi bắt buộc**
- Multi-AZ vs read replica
- backup & PITR
- parameter group
- performance insights
- connection limit

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Multi-AZ có tăng hiệu năng đọc không? → §3.1
- Failover RDS mất bao lâu và app cần làm gì? → §3.2

**Ý tưởng lab / demo**
- RDS + app kết nối, thử failover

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
| 1 (60') | §1–§3.3 | E1, E2 | phân biệt ngay được ba thứ: Multi-AZ, replica, backup |
| 2 (60') | §3.4–§4 | E3, E4 | cấu hình được HikariCP chịu failover và giải thích từng dòng |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | bấm failover và đo số giây app lỗi |

**Hướng tiếp cận:** bài này là phần *vận hành* của những gì bạn đã học ở chủ đề Database và [DIST-03](../../../01-software-engineering/distributed-systems/03-replication-models/README.md). Mỗi tính năng RDS hãy hỏi: nó bảo vệ khỏi *loại hỏng nào*, và không bảo vệ khỏi loại nào?

## 1. Vấn đề: tại sao phải biết cái này?

"Có Multi-AZ rồi, không cần backup". Một lập trình viên chạy `DELETE` thiếu `WHERE`. Standby nhân bản lệnh xóa một cách hoàn hảo, trong vài mili giây. Multi-AZ chống *máy hỏng*; chỉ backup/PITR chống *người sai*.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** Multi-AZ là phi công phụ: ngồi cạnh, sẵn sàng thay, không phục vụ khách. Read replica là tiếp viên thêm: phục vụ khách, nghe thông tin chậm hơn một chút. Backup là hộp đen: quay lại quá khứ.

```mermaid
flowchart LR
    APP --> EP["endpoint DNS<br/>shop.xxx.rds.amazonaws.com"]
    EP --> P[("Primary, AZ-a")]
    P ==>|"sao chép ĐỒNG BỘ"| SB[("Standby, AZ-b<br/>không đọc được")]
    P -.->|"BẤT đồng bộ, có lag"| RR[("Read replica")]
    P -->|"snapshot + WAL"| S3[(Backup)]
    SB -.->|"failover: DNS đổi"| EP
```
**Chỗ ẩn dụ không còn đúng:** phi công phụ thay ngay trong một giây. RDS mất khoảng 1–2 phút, và mọi kết nối đang mở bị cắt.

## 3. Cơ chế bên trong

### 3.1 Multi-AZ có tăng hiệu năng đọc không?
**Bản cổ điển (một standby): không.** Standby không nhận kết nối. Ghi còn *chậm hơn* một chút vì chờ standby xác nhận ở AZ khác.
**Multi-AZ DB cluster (hai standby đọc được):** có; failover thường dưới 35 giây; chỉ một số loại máy, đắt hơn.

| | Multi-AZ instance | Read replica | Backup/PITR |
| :--- | :--- | :--- | :--- |
| Máy/AZ hỏng | ✅ tự động | thủ công (promote) | giờ |
| Xóa nhầm dữ liệu | ❌ | ❌ | ✅ |
| Tăng đọc | ❌ | ✅ | ❌ |
| Mất dữ liệu | 0 | bằng lag | tới ~5 phút |

### 3.2 Failover mất bao lâu và app cần làm gì?
RDS công bố thường 60–120 giây; lâu hơn khi transaction lớn hoặc phục hồi nhiều WAL. Các bước: phát hiện → standby lên → **DNS trỏ IP mới** (TTL 5 giây).

App cần:
1. **Không nhớ DNS mãi:** JVM có `networkaddress.cache.ttl` (mặc định 30 giây khi không có SecurityManager). Đặt 5.
2. **Phát hiện kết nối chết:** máy cũ biến mất không gửi FIN → socket treo tới hàng giờ. `socketTimeout` và `tcpKeepAlive` là bắt buộc.
3. **Pool tự thay kết nối:** Hikari kiểm tra trước khi giao; `maxLifetime` 5–30 phút.
4. **Thử lại có chọn lọc:** đọc và thao tác lũy đẳng. Lỗi đúng lúc `COMMIT` nghĩa là *không biết*.
5. **Trả lời lỗi nhanh** cho người dùng thay vì treo.

**RDS Proxy** giữ kết nối phía app và rút ngắn failover; tính tiền theo vCPU; có trường hợp bị *ghim* (pinning) làm mất tác dụng gộp.

### 3.3 Backup và PITR
Snapshot hằng ngày + WAL → khôi phục tới *bất kỳ giây nào* trong 1–35 ngày, thường tới khoảng 5 phút gần nhất. Khôi phục **luôn tạo instance mới**, endpoint mới. Có thể mất từ vài chục phút tới nhiều giờ; ngay sau đó đĩa còn nạp dần từ S3 nên truy vấn đầu chậm.

Xóa instance: backup tự động mất theo (trừ khi chọn giữ). Bật *deletion protection*, làm *final snapshot*. Bản sao sang account khác để chống chính tài khoản bị chiếm.

### 3.4 Connection
Mỗi connection PostgreSQL là một tiến trình, vài MB. Mặc định RDS: `max_connections ≈ RAM(byte) / 9.531.392`, tức 1 GB ≈ 100 connection (thực tế ít hơn chút). Tăng số này không làm DB mạnh hơn. Ít connection thường *nhanh* hơn ([DB-14](../../../01-software-engineering/database/14-connection-pool-sizing/README.md)).

`(max_connections − 15 dự phòng) / số instance app tối đa (gồm lúc deploy gấp đôi)`.

### 3.5 Parameter group
"File cấu hình" của RDS. Tham số *dynamic* áp ngay, *static* cần reboot (`shared_buffers`, `max_connections`). Không sửa được group mặc định: tạo riêng *ngay từ đầu*, đổi sau phải reboot.

Đáng đặt: `log_min_duration_statement=500`, `idle_in_transaction_session_timeout=60000`, `shared_preload_libraries=pg_stat_statements`, `rds.force_ssl=1`.

### 3.6 Đĩa và nâng cấp
gp3: nền 3.000 IOPS, 125 MB/s (từ 400 GB trở lên với PostgreSQL thì cao hơn). Bật storage autoscaling có trần; **đĩa không co lại được**. Đầy đĩa = DB dừng.
Nâng cấp bản lớn: dùng **Blue/Green deployment**, chuyển thường dưới một phút, có bản cũ để so.

## 4. Code minh họa
```yaml
spring:
  datasource:
    url: jdbc:postgresql://shop.xxx.ap-southeast-1.rds.amazonaws.com:5432/shop?sslmode=verify-full&sslrootcert=/opt/app/rds-ca.pem&connectTimeout=3&socketTimeout=30&tcpKeepAlive=true
    hikari:
      maximum-pool-size: 15
      connection-timeout: 2000
      max-lifetime: 600000
```
```java
static {
    java.security.Security.setProperty("networkaddress.cache.ttl", "5");
}
```
Pool riêng cho báo cáo với `socketTimeout` dài hơn, trỏ về replica.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `socketTimeout=30` | sau failover app tự sống lại, không cần ai khởi động lại | socket chết không tự báo |
| `connection-timeout=2000` | khách thấy lỗi sau 2 giây thay vì trang treo | thread không dồn |
| `sslmode=verify-full` | dữ liệu khách không bị nghe lén | `require` mã hóa nhưng không xác minh máy chủ |

### 4.1 Legacy corner
PostgreSQL tự cài trên EC2/máy vật lý → RDS: dùng **DMS** hoặc logical replication, chuyển trong cửa sổ ngắn. Không có superuser: kiểm tra extension trước. Oracle/SQL Server trên RDS: tính tiền giấy phép.

## 5. Quan sát & đo đạc
- CloudWatch: `DatabaseConnections`, `FreeStorageSpace`, `CPUUtilization`, `ReplicaLag`, `DiskQueueDepth`, `BurstBalance` (gp2), `CPUCreditBalance` (họ `t`).
- **Performance Insights / Database Insights:** tải DB theo *wait event*: `CPU`, `Lock:transactionid`, `IO:DataFileRead`. Đường tải cao hơn số vCPU là có hàng đợi.
- Alert: đĩa < 20%; connection > 80%; replica lag > 30 giây; *không có snapshot trong 26 giờ*.

## 6. Trade-offs & khi nào KHÔNG dùng
RDS so với tự cài: đắt hơn mỗi vCPU, rẻ hơn mỗi đêm mất ngủ. Mất: superuser, một số extension, truy cập hệ điều hành. **Aurora:** kho lưu chia sẻ, failover nhanh hơn, tới 15 replica lag thấp, đắt hơn và tính I/O riêng; cân nhắc khi đã cần. Dev: tắt ban đêm (RDS tự bật lại sau 7 ngày), Single-AZ.

## 7. Cạm bẫy production
1. **Không có `socketTimeout`** → failover xong 1 phút, app treo thêm 15 phút hoặc hơn.
2. **Đọc replica ngay sau khi ghi** ([DIST-04](../../../01-software-engineering/distributed-systems/04-replication-lag/README.md)).
3. **`t4g` cho production** → hết credit lúc cao điểm.
4. **Cửa sổ bảo trì tự động** đúng giờ cao điểm; mặc định do AWS chọn.
5. **Hai instance chia chung mật khẩu master** cho app; tạo user riêng quyền hẹp.
6. **Chưa từng thử khôi phục.**

## 8. Liên hệ thực tế công việc
- Hỏi: "lần cuối chúng ta khôi phục backup thật là khi nào, mất bao lâu?". Không ai trả lời được thì đó là việc quý này.

## 9. Self-check — Explain-back
1. Ba tính năng, ba loại sự cố: ghép.
2. Vì sao app có thể treo lâu sau khi DB đã sống lại?
3. Tính pool cho DB 8 GB, 6 instance app, rolling deploy.
4. PITR trả lại gì, ở đâu?
5. Khi nào chọn Aurora?

## 10. Cheatsheet 1 trang
- Multi-AZ ≠ replica ≠ backup.
- Failover ~1–2 phút; DNS TTL 5; `socketTimeout`; retry chọn lọc.
- `pool × instance < max_connections − 15`.
- Parameter group riêng từ ngày đầu; deletion protection.
- Diễn tập failover và khôi phục mỗi quý.

## 11. Tài liệu tham khảo
- [RDS Multi-AZ](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/Concepts.MultiAZ.html) · [PITR](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/USER_PIT.html).
- [Working with parameters on RDS for PostgreSQL](https://docs.aws.amazon.com/AmazonRDS/latest/UserGuide/Appendix.PostgreSQL.CommonDBATasks.Parameters.html).
- [pgJDBC — connection parameters](https://jdbc.postgresql.org/documentation/use/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
