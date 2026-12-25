---
id: CD-08
title: "Jenkins vs GitHub Actions"
domain: 01-software-engineering/concept-decisions
phase: Y1Q3
kind: decision
status: draft
prerequisites: []
related_lessons: [CICD-01, CICD-02]
related_existing: []
last_updated: 2026-12-24
---

# CD-08 · Jenkins vs GitHub Actions

> **TL;DR** — Code ở GitHub và runner được phép ra internet → **GitHub Actions**. Mạng khép kín, phải deploy vào hạ tầng nội bộ, hoặc đã có nhiều Jenkins job và người biết vận hành → **Jenkins** (chạy bằng cấu hình trong git, không bấm tay). Phương án giữa: GitHub Actions với self-hosted runner đặt trong mạng nội bộ. Dù chọn gì, để logic build trong script/Maven, pipeline chỉ gọi nó.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [CICD-01](../../02-devops-and-cloud/ci-cd-pipelines/01-ci-github-actions/README.md), [CICD-02](../../02-devops-and-cloud/ci-cd-pipelines/02-jenkins-pipeline/README.md) |

**Phạm vi bắt buộc**
- on-prem vs SaaS
- bảo trì
- plugin
- bảo mật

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
Cả hai làm cùng một việc: khi có commit thì build, test, đóng gói, deploy. Khác nhau ở câu hỏi **ai vận hành máy chủ CI, và nó đứng ở đâu trong mạng**. Quyết định này khó đổi hơn vẻ ngoài: sau hai năm sẽ có hàng trăm pipeline viết theo cú pháp riêng.

Kiến thức nền: [CICD-01 GitHub Actions](../../02-devops-and-cloud/ci-cd-pipelines/01-ci-github-actions/README.md), [CICD-02 Jenkins](../../02-devops-and-cloud/ci-cd-pipelines/02-jenkins-pipeline/README.md).

## 2. Options
- **A. GitHub Actions, runner của GitHub:** không phải vận hành gì, máy sạch cho mỗi job.
- **B. GitHub Actions, self-hosted runner:** GitHub điều phối, job chạy trên máy của bạn trong mạng nội bộ. Runner chủ động kết nối *ra*, không cần mở cổng vào.
- **C. Jenkins tự vận hành:** controller và agent đều của bạn.

## 3. Key Differences
| Tiêu chí | A. GHA hosted | B. GHA self-hosted | C. Jenkins |
| :--- | :--- | :--- | :--- |
| Chạy khi mất internet / mạng kín | không | không (cần tới GitHub) | **có** |
| Ai vá, sao lưu, nâng cấp | GitHub | bạn: runner | bạn: controller, agent, plugin |
| Môi trường mỗi job | máy ảo mới | tùy bạn (nên dùng runner dùng một lần) | tùy bạn |
| Chạm hạ tầng nội bộ | phải mở đường vào | trực tiếp | trực tiếp |
| Mã nguồn ở | GitHub | GitHub | bất kỳ đâu |
| Mở rộng bằng | action trong Marketplace | như A | plugin, shared library Groovy |
| Cấu hình | YAML trong repo | YAML | Jenkinsfile trong repo + cấu hình controller |
| Chi phí | phút chạy với repo private | máy + công vận hành | máy + công vận hành |
| Danh tính tới cloud | OIDC, không cần khóa dài hạn | OIDC | có plugin, phải tự cấu hình |

Giá và số phút miễn phí thay đổi: xem [trang billing](https://docs.github.com/en/billing) lúc quyết định.

## 4. Real-world Trade-offs
**Bảo trì.** Jenkins không khó chạy ngày đầu; khó ở tháng thứ 18. Plugin phụ thuộc phiên bản của nhau, nâng một cái kéo theo năm cái. Tính công này vào chi phí: "miễn phí" nghĩa là không trả tiền bản quyền.

**Plugin và action đều là code lạ chạy với secret của bạn.**
- Jenkins: plugin chạy *trong controller*, có quyền với mọi job. Theo dõi [Security Advisories](https://www.jenkins.io/security/advisories/).
- Actions: tag có thể bị trỏ sang commit khác. Năm 2025 action `tj-actions/changed-files` bị chiếm và làm lộ secret qua log. Ghim theo **commit SHA**, không ghim theo tag.

**Bảo mật runner.** Self-hosted runner cho repo *public* là nguy hiểm: bất kỳ ai mở pull request cũng có thể chạy code trong mạng của bạn. GitHub khuyến cáo không làm vậy. Jenkins gặp đúng vấn đề đó nếu build PR từ fork.

**Trạng thái.** Jenkins giữ trạng thái trong `JENKINS_HOME`. Mất thư mục này mà không sao lưu là mất cấu hình, credential, lịch sử. Chữa bằng Configuration as Code (JCasC): dựng lại controller từ git.

**Linh hoạt.** Scripted Pipeline cho phép viết Groovy tùy ý. Đó vừa là sức mạnh vừa là nguồn của những Jenkinsfile 800 dòng không ai dám sửa.

## 5. Production Scenarios
| Tình huống | Chọn |
| :--- | :--- |
| Dự án cá nhân, mã nguồn mở | A |
| Startup, tất cả trên cloud, code ở GitHub | A, OIDC tới AWS |
| Code ở GitHub, deploy vào JBoss trong data center | B, runner trong mạng nội bộ |
| Ngân hàng, mạng cách ly, GitLab/SVN nội bộ | C (hoặc CI đi kèm GitLab) |
| 300 Jenkins job đang chạy tốt, đội rành | ở lại C, chuẩn hóa bằng shared library + JCasC |
| Jenkins không ai dám đụng, plugin 3 năm chưa nâng | chuyển dần: dự án mới dùng A/B, job cũ chuyển khi cần sửa |

## 6. Common Mistakes
1. **Nhét logic vào pipeline.** 200 dòng shell trong YAML không chạy thử được ở máy cá nhân. Đưa vào `mvn`, script; pipeline chỉ gọi.
2. **Cấu hình Jenkins bằng tay.** Không ai nhớ đã bấm gì.
3. **Build trên controller của Jenkins.** Job đọc được mọi credential; đặt số executor của controller là 0.
4. **Khóa AWS dài hạn trong secret của CI.** Dùng OIDC ([CICD-04](../../02-devops-and-cloud/ci-cd-pipelines/04-oidc-to-aws/README.md)).
5. **Chuyển đổi hàng loạt trong một đợt.** Chạy song song hai hệ, chuyển từng repo.

## 7. Final Decision Rule
```text
Runner/controller được phép kết nối tới github.com?
├─ Không → C. Jenkins (JCasC, agent dùng một lần, sao lưu JENKINS_HOME)
└─ Có → Mã nguồn ở GitHub?
         ├─ Không → dùng CI đi kèm nơi chứa mã nguồn; Jenkins nếu không có
         └─ Có → Cần chạm hạ tầng nội bộ?
                  ├─ Có  → B. self-hosted runner, chỉ cho repo private
                  └─ Không → A. hosted runner
Đang có Jenkins chạy ổn và có người giữ → không chuyển chỉ vì thời trang.
```

## 8. Lesson Learned
- Câu hỏi thật là "ai trực khi CI hỏng lúc 5 giờ chiều thứ Sáu?", không phải cú pháp nào đẹp hơn.
- Pipeline mỏng, build script dày: đổi công cụ CI sẽ là chuyện vài ngày.
- CI giữ chìa khóa production. Bảo vệ nó như production.

**Liên quan:** [CICD-02](../../02-devops-and-cloud/ci-cd-pipelines/02-jenkins-pipeline/README.md) · [CICD-04](../../02-devops-and-cloud/ci-cd-pipelines/04-oidc-to-aws/README.md) · [GitHub — Security hardening](https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions)
