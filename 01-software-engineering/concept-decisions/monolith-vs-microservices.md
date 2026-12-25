---
id: CD-07
title: "Modular Monolith vs Microservices"
domain: 01-software-engineering/concept-decisions
phase: Y1Q3
kind: decision
status: draft
prerequisites: []
related_lessons: [ARCH-11]
related_existing: []
last_updated: 2026-12-24
---

# CD-07 · Modular Monolith vs Microservices

> **TL;DR** — Mặc định chọn **modular monolith**. Chọn microservices khi có nhiều đội bị chặn bởi lịch deploy chung *và* đội đã có CI/CD tự động, giám sát, tracing. Tách một phần (một, hai service có hồ sơ tài nguyên khác hẳn) thường tốt hơn tách tất cả. Đừng bao giờ tách tiến trình khi dữ liệu còn dùng chung.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [ARCH-11](../backend-architecture/11-modular-monolith-vs-microservices/README.md) |

**Phạm vi bắt buộc**
- quy mô team
- deploy
- dữ liệu
- chi phí vận hành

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
Câu hỏi xuất hiện ở hai thời điểm: khởi động dự án mới ("làm microservices ngay cho đỡ phải sửa sau?") và khi monolith bắt đầu đau (deploy chậm, đội giẫm chân nhau).

Cái giá của quyết định sai không đối xứng:
- Chọn monolith rồi cần tách: tốn công, nhưng lúc đó bạn đã *biết* ranh giới nằm ở đâu.
- Chọn microservices rồi ranh giới sai: đổi ranh giới nghĩa là đổi API, chuyển dữ liệu, phối hợp nhiều lần deploy.

Cơ chế chi tiết ở [ARCH-11](../backend-architecture/11-modular-monolith-vs-microservices/README.md); bài này chỉ tập trung vào việc chọn.

## 2. Options
- **A. Monolith một khối:** một ứng dụng, không ranh giới bắt buộc.
- **B. Modular monolith:** một ứng dụng, module có ranh giới được máy kiểm tra (Spring Modulith, ArchUnit, Maven module), mỗi module sở hữu bảng của mình.
- **C. Modular monolith + vài service vệ tinh:** lõi chung, tách riêng phần có lý do đo được.
- **D. Microservices:** mỗi năng lực nghiệp vụ là một service, DB riêng, đội riêng.

## 3. Key Differences
| Tiêu chí | A. Một khối | B. Modular | C. Lõi + vệ tinh | D. Microservices |
| :--- | :--- | :--- | :--- | :--- |
| Quy mô đội hợp lý | 1–5 | 1–30 | 10–60 | ≥ 40, chia ≥ 5 đội |
| Deploy | tất cả cùng lúc | tất cả cùng lúc | lõi + từng vệ tinh | từng service |
| Transaction | ACID | ACID trong DB chung | ACID trong lõi, outbox ra ngoài | saga, eventual consistency |
| Join dữ liệu | tự do | trong module | trong lõi | gọi API / sao chép |
| Chi phí hạ tầng | 1× | 1× | 1,2–1,5× | thường 2–5× |
| Pipeline, dashboard, on-call | 1 | 1 | 2–4 | N |
| Tìm nguyên nhân lỗi | một stack trace | một stack trace | thêm trace | bắt buộc distributed tracing |
| Đổi ranh giới | khó (không có ranh giới) | **dễ nhất** | dễ trong lõi | rất khó |
| Cô lập lỗi | kém | kém | tốt cho phần đã tách | tốt *nếu* có timeout, bulkhead |

> Các con số quy mô đội và chi phí là *kinh nghiệm thô* để định hướng, không phải ngưỡng đã được chứng minh. Hãy thay bằng số đo của bạn.

## 4. Real-world Trade-offs
**Quy mô đội.** Kênh trao đổi trong một đội `n` người là `n(n−1)/2`: 8 người là 28, 40 người là 780. Microservices đổi *trao đổi giữa người* thành *hợp đồng giữa service*. Với 8 người, bạn không có vấn đề đó để giải.

**Deploy.** Lợi ích của D chỉ có thật khi mỗi service deploy *độc lập*. Nếu mỗi yêu cầu chạm 3 repo và phải deploy theo thứ tự, bạn có D trên giấy và A trong thực tế.

**Dữ liệu.** Đây là phần đắt nhất và hay bị ước lượng thấp nhất. "Báo cáo doanh thu theo hạng khách" từ một câu SQL thành một dự án đồng bộ dữ liệu.

**Chi phí vận hành.** Với N service: N lần nâng Spring Boot khi có lỗ hổng, N bộ secret, N runbook. Ước lượng thử: mỗi service tốn trung bình 2 giờ bảo trì mỗi tháng, 25 service là 50 giờ, hơn một phần tư một người làm toàn thời gian, trước khi viết dòng tính năng nào.

**Độ sẵn sàng.** Chuỗi 6 lời gọi đồng bộ, mỗi cái 99,9% → 99,4%.

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| Startup 6 người, sản phẩm chưa chắc thị trường | **B** | ranh giới nghiệp vụ còn đổi hằng tháng |
| Hệ nội bộ 15 người, 60 req/s, chạy tại chỗ | **B** | tải và đội không đòi hỏi gì hơn |
| Sàn thương mại 70 người, 8 đội, deploy tuần một lần vì chờ nhau | **C → D dần** | lịch deploy là nút cổ chai đo được |
| Hệ xử lý hồ sơ, bước OCR cần GPU | **C** | tách OCR: tài nguyên khác hẳn, giao tiếp bất đồng bộ |
| Có dữ liệu thẻ thanh toán | **C** | cô lập để thu hẹp phạm vi kiểm toán |
| Legacy EAR 12 năm | **Strangler sang B/C** | xem [PAT-19](../patterns/strangler-fig.md) |

## 6. Common Mistakes
1. **Tách để sửa code rối.** Rối là do ranh giới, và ranh giới sẽ rối tiếp qua mạng.
2. **Chung DB "tạm thời".** Lịch deploy vẫn dính nhau vì schema dính nhau.
3. **Chia theo tầng kỹ thuật** (service dữ liệu, service nghiệp vụ, service giao diện): mọi yêu cầu chạm cả ba.
4. **So D lý tưởng với A tồi.** So sánh công bằng là D với B.
5. **Gọi B là monolith rồi không gác ranh giới.** Sáu tháng sau nó thành A.
6. **Coi quyết định là vĩnh viễn.** Gộp service lại là lựa chọn hợp lệ.

## 7. Final Decision Rule
```text
1. Có ranh giới module được máy kiểm tra chưa?       Chưa → làm B trước, dừng ở đây.
2. Có vấn đề ĐO ĐƯỢC mà chỉ deploy/scale/cô lập riêng mới giải quyết?
                                                     Không → ở lại B.
3. Vấn đề đó nằm ở 1–2 module?                       Có → C: chỉ tách đúng module đó.
4. Có đủ: CI/CD tự động, tracing, giám sát, đội sở hữu tới lúc 3 giờ sáng?
                                                     Chưa → xây những thứ này trước.
5. ≥ 5 đội cùng bị chặn, dữ liệu đã cắt được?       Có → D, tách từng service một.
```
**Một câu:** *modular monolith cho tới khi có số liệu chứng minh ngược lại.*

## 8. Lesson Learned
- "Có ranh giới" và "chạy riêng tiến trình" là hai quyết định khác nhau; làm cái đầu trước.
- Lý do tốt nhất để tách là tổ chức, không phải hiệu năng.
- Trước khi quyết định, lấy 30 yêu cầu gần nhất và đếm: mỗi cái chạm mấy module, chờ deploy bao lâu. Hai con số đó giá trị hơn mọi bài blog.

**Liên quan:** [ARCH-11](../backend-architecture/11-modular-monolith-vs-microservices/README.md) · [PAT-14 Saga](../patterns/saga.md) · [PAT-15 Outbox](../patterns/outbox.md) · [Fowler — MonolithFirst](https://martinfowler.com/bliki/MonolithFirst.html)
