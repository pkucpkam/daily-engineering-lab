---
id: CD-10
title: "Helm vs Kustomize"
domain: 01-software-engineering/concept-decisions
phase: Y2Q3
kind: decision
status: draft
prerequisites: []
related_lessons: [CTR-15, CTR-16]
related_existing: []
last_updated: 2026-12-25
---

# CD-10 · Helm vs Kustomize

> **TL;DR** — **Kustomize** khi app là *của bạn* và chỉ khác nhau vài chỗ giữa các môi trường. **Helm** khi bạn *phát chart cho người khác dùng*, hoặc cài phần mềm của người khác. Dùng cả hai được: Helm sinh YAML, Kustomize vá phần chart không cho chỉnh.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [CTR-15](../../02-devops-and-cloud/containers-k8s/15-helm/README.md), [CTR-16](../../02-devops-and-cloud/containers-k8s/16-kustomize/README.md) |

**Phạm vi bắt buộc**
- templating vs overlay
- phân phối
- độ phức tạp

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
Cùng một app, ba môi trường, YAML giống nhau 90%. Chép ba bản thì lệch dần. Hai công cụ giải bài này theo hai triết lý ngược nhau: Helm coi YAML là *văn bản có chỗ trống*, Kustomize coi YAML là *dữ liệu để vá*. Nền tảng: [CTR-15](../../02-devops-and-cloud/containers-k8s/15-helm/README.md), [CTR-16](../../02-devops-and-cloud/containers-k8s/16-kustomize/README.md).

## 2. Options
- **A. Kustomize:** base + overlay, có sẵn trong `kubectl`.
- **B. Helm:** chart có `values.yaml`, template Go, release có phiên bản.
- **C. Helm + Kustomize:** `helm template` rồi vá, hoặc `helmCharts` trong Kustomize.
- **D. YAML thuần:** một môi trường, vài file.

## 3. Key Differences
| Tiêu chí | A. Kustomize | B. Helm |
| :--- | :--- | :--- |
| Cách tùy biến | vá *bất kỳ* trường nào | chỉ trường mà tác giả chart mở ra |
| File gốc | YAML hợp lệ, `kubectl apply` được | template, không phải YAML cho tới khi render |
| Logic (if, vòng lặp) | không có, cố ý | có, đầy đủ |
| Phân phối | qua git | chart đóng gói, có phiên bản, đẩy lên OCI registry |
| Phụ thuộc giữa các gói | không | có |
| Theo dõi release, rollback | không (để GitOps lo) | có, lưu trong Secret của cluster |
| Dọn tài nguyên đã bỏ | không tự dọn khi `apply -k` | có, khi upgrade |
| Hook trước/sau cài | không | có |
| Lỗi hay gặp | patch không khớp mục tiêu | thụt dòng, kiểu dữ liệu, dấu nháy |
| Người mới đọc hiểu sau | ~30 phút | vài giờ |

## 4. Real-world Trade-offs
**Bao đóng.** Helm có một interface: `values.yaml`. Người dùng không cần biết bên trong. Cái giá: thiếu một tham số là phải sửa chart. Vì vậy chart phổ biến phình tới hàng trăm giá trị, và `values.yaml` trở thành một ngôn ngữ thứ hai mô tả lại Kubernetes. Kustomize không có interface: vá được mọi thứ, đổi lại overlay *biết* cấu trúc bên trong của base và vỡ khi base đổi.

**Đọc diff.** PR đổi overlay Kustomize cho thấy đúng trường nào đổi. PR đổi template Helm: phải render mới biết. Với cả hai, CI nên đăng *kết quả render* của từng môi trường vào PR.

**GitOps làm mờ ranh giới.** Argo CD render cả hai, tự dọn, tự theo dõi. Khi đó lợi thế "release và rollback" của Helm gần như không dùng tới: rollback là `git revert`.

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| 3 microservice nội bộ, dev/staging/prod | A | khác nhau vài trường |
| 40 service cùng khuôn | B: một chart chung, mỗi service một file values | một chỗ sửa cho cả 40 |
| Cài Prometheus, Argo CD, ingress | B | nhà phát hành đã làm chart |
| Chart bên ngoài thiếu một tùy chọn | C | vá sau khi render, không phải fork |
| Bán phần mềm cho khách tự cài | B | phiên bản, interface, tài liệu |
| Một app, một cluster | D | chưa có vấn đề để giải |

## 6. Common Mistakes
1. Viết chart Helm cho một app duy nhất, mở 60 giá trị, chỉ dùng 4.
2. Overlay prod có 30 patch: base không còn là base.
3. Cài chart công khai không ghim phiên bản.
4. Đặt bí mật trong `values.yaml` rồi commit.
5. Fork chart bên ngoài để đổi một nhãn; hai năm sau không nâng cấp được.
6. Trộn hai cách cho cùng loại service trong một công ty.

## 7. Final Decision Rule
```text
1. Phần mềm của người khác?                              → B, dùng chart chính thức; thiếu chỗ chỉnh → C.
2. Người ngoài đội sẽ cài thứ này?                       → B.
3. ≥ ~10 service cùng khuôn, muốn sửa một chỗ?           → B, chart chung.
4. App của mình, vài môi trường?                         → A.
5. Một môi trường?                                       → D.
```
Phân vân giữa A và B cho app nội bộ: chọn A. Chuyển từ YAML thuần sang A mất một giờ; quay lại từ B mất nhiều hơn.

## 8. Lesson Learned
Câu hỏi thật là *ai là người dùng bản cấu hình này*. Người lạ cần interface ổn định; đồng đội cần nhìn thấy và sửa được mọi thứ.

**Tự kiểm tra:** mở `values.yaml` của một chart ở chỗ bạn. Bao nhiêu giá trị *thật sự* khác nhau giữa các môi trường? Dưới 10 thì Kustomize có thể đã đủ.
