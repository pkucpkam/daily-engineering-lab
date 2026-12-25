---
id: CD-11
title: "Rolling vs Blue-Green vs Canary"
domain: 01-software-engineering/concept-decisions
phase: Y2Q2
kind: decision
status: draft
prerequisites: []
related_lessons: [CICD-07]
related_existing: []
last_updated: 2026-12-25
---

# CD-11 · Rolling vs Blue-Green vs Canary

> **TL;DR** — Rolling là mặc định đúng cho phần lớn service. Blue-green mua *tốc độ quay lại* bằng gấp đôi máy. Canary mua *phạm vi ảnh hưởng nhỏ* bằng observability và thời gian. Cả ba đều đòi DB tương thích với hai phiên bản code cùng lúc.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [CICD-07](../../02-devops-and-cloud/ci-cd-pipelines/07-deployment-strategies/README.md) |

**Phạm vi bắt buộc**
- chi phí hạ tầng
- rủi ro
- tốc độ rollback
- yêu cầu DB migration

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Context
Bản mới có thể hỏng. Câu hỏi không phải "làm sao không bao giờ hỏng" mà là: *bao nhiêu người dính, trong bao lâu, và quay lại mất mấy phút?* Nền tảng: [CICD-07](../../02-devops-and-cloud/ci-cd-pipelines/07-deployment-strategies/README.md), [CICD-09](../../02-devops-and-cloud/ci-cd-pipelines/09-automated-rollback/README.md).

## 2. Options
- **A. Rolling:** thay dần từng máy hoặc pod. Mặc định của Kubernetes Deployment và ASG instance refresh.
- **B. Blue-green:** dựng nguyên bộ mới bên cạnh, thử, rồi chuyển toàn bộ traffic một lần.
- **C. Canary:** cho 1–5% traffic vào bản mới, đo, tăng dần.
- **D. Recreate:** tắt hết rồi bật. Có gián đoạn, nhưng không bao giờ có hai phiên bản cùng chạy.

## 3. Key Differences
| Tiêu chí | A. Rolling | B. Blue-green | C. Canary | D. Recreate |
| :--- | :--- | :--- | :--- | :--- |
| Máy thêm khi deploy | 0–25% | **100%** | 1 bản canary, tới 100% tùy cách làm | 0 |
| Người dính khi bản mới hỏng | tăng dần theo tiến độ | 100% ngay khi chuyển | 1–5% | 100% |
| Quay lại | phút (thay ngược) | **giây** (đổi hướng), khi bộ cũ còn đó | giây (về 0%) | phút, có gián đoạn |
| Phát hiện lỗi hiếm | kém | kém | **tốt**, nếu đủ traffic | kém |
| Cần chia traffic theo % | không | không | **có** | không |
| Cần metric theo phiên bản | nên có | nên có | **bắt buộc** | — |
| Hai phiên bản chạy cùng lúc | có, vài phút | ngắn, nhưng *chung DB* | có, tới hàng giờ | không |
| Thời gian một lần deploy | 5–15 phút | 10–20 phút | 30 phút tới vài giờ | 1–5 phút |

## 4. Real-world Trade-offs
**Yêu cầu DB.** A, B, C đều có lúc code cũ và mới cùng đọc ghi một schema. Đổi tên cột trong một bước sẽ làm vỡ cả ba. Blue-green không miễn cho bạn: DB dùng chung, và *quay lại blue* chỉ được khi blue còn hiểu dữ liệu green vừa ghi. Giải pháp là [expand–contract](../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md), không phải chiến lược deploy.

**Chi phí.** Blue-green gấp đôi *trong lúc deploy* (một giờ), không phải cả tháng, nếu bộ cũ được tắt sau đó. 20 máy $15/tháng thêm một giờ là khoảng $0,41. Lý do "tốn gấp đôi" thường bị nói quá; cái khó thật là hạn mức máy và số kết nối DB gấp đôi.

**Canary cần traffic.** 1% của 10 req/s là một request mỗi 10 giây. Muốn phân biệt tỉ lệ lỗi 1% với 2% cần cỡ vài nghìn request mỗi bên: ở tốc độ đó phải chờ nhiều giờ. Service ít traffic làm canary là làm cảnh.

**Lỗi canary không thấy.** Rò bộ nhớ sau 6 giờ, job chạy đêm, luồng chỉ khách lớn dùng.

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| API nội bộ, 3 pod, 5 req/s | A | không đủ traffic cho C |
| Thanh toán, 800 req/s | C + rollback tự động | lỗi 1% người trong 5 phút, thay vì tất cả |
| Nâng JDK hoặc framework lớn | C, hoặc B nếu ít traffic | lỗi khó đoán trước |
| Monolith JBoss khởi động 6 phút | B | quay lại bằng rolling mất nửa giờ |
| Consumer Kafka | A, chú ý rebalance | không có "chia % traffic" theo cách thường |
| Job batch, tool quản trị ban đêm | D | gián đoạn không ai thấy |
| Đổi giao thức không tương thích ngược | D có báo trước, hoặc sửa để tương thích | hai phiên bản không sống chung được |

## 6. Common Mistakes
1. Canary không có ai (hoặc cái gì) nhìn metric, tự tăng lên 100% theo đồng hồ.
2. So canary với *toàn bộ* thay vì với nhóm đối chứng cùng cỡ, cùng thời điểm khởi động (JVM chưa nóng luôn chậm hơn).
3. Blue-green rồi xóa blue sau 5 phút: mất chính thứ đã trả tiền để có.
4. Migration phá tương thích chạy ngay trước khi deploy.
5. Không có graceful shutdown: chiến lược nào cũng rơi request ([CTR-08](../../02-devops-and-cloud/containers-k8s/08-pod-lifecycle-probes/README.md)).
6. Chọn canary vì "Netflix dùng".

## 7. Final Decision Rule
```text
0. Chưa có graceful shutdown, readiness đúng, migration tương thích? → làm ba thứ đó trước.
1. Hai phiên bản tuyệt đối không chạy cùng được?                    → D, có lịch.
2. Có metric theo phiên bản VÀ ≥ ~50 req/s VÀ lỗi gây hại lớn?      → C, kèm rollback tự động.
3. Khởi động chậm, hoặc quay lại phải dưới 1 phút?                  → B.
4. Còn lại                                                          → A.
```
Ngưỡng 50 req/s là quy tắc ngón tay cái: 5% của nó cho 150 request mỗi phút, đủ thấy lỗi thô trong khoảng 10 phút. Tính lại theo tỉ lệ lỗi nền của bạn.

[Feature flag](../../02-devops-and-cloud/ci-cd-pipelines/08-feature-flags/README.md) bổ sung cho cả bốn: deploy code tắt sẵn, bật sau.

## 8. Lesson Learned
Chiến lược deploy chỉ giới hạn thiệt hại; tương thích ngược mới làm cho việc quay lại *có thể*. Đầu tư vào vế thứ hai trước.

**Tự kiểm tra:** lần deploy hỏng gần nhất ở chỗ bạn mất bao lâu để quay lại? Phần lớn thời gian đó là *phát hiện*, *quyết định*, hay *thực hiện*? Mỗi câu trả lời dẫn tới một khoản đầu tư khác.
