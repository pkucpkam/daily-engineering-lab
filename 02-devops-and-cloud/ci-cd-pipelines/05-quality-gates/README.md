---
id: CICD-05
title: "Quality gates: lint, SAST, dependency scan"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-05 · Quality gates: lint, SAST, dependency scan

> **TL;DR** — Cổng chất lượng chỉ có giá trị khi *đỏ nghĩa là có việc thật phải làm*. Cổng hay báo nhầm sẽ bị tắt, và khi đó tệ hơn không có.
> - Chặn theo **mã mới**, không theo tồn đọng cũ. "Không tệ hơn hôm qua" là ngưỡng ai cũng theo được.
> - Format: để máy tự sửa. Lint: ít luật, luật nào cũng chặn. Quét lỗ hổng: chỉ chặn mức nghiêm trọng *đã có bản vá*.
> - Bỏ qua một cảnh báo phải kèm **lý do và ngày hết hạn**, nằm trong git.
> - Lỗ hổng xuất hiện khi mã không đổi: phải quét cả theo lịch.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-04](../04-oidc-to-aws/README.md) |

**Phạm vi bắt buộc**
- Checkstyle/Spotless
- SonarQube
- OWASP dependency-check/Trivy
- fail build theo ngưỡng

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Đặt ngưỡng chặn build thế nào để không bị bỏ qua? → §3.4
- SAST cho nhiều false positive xử lý ra sao? → §3.5

**Ý tưởng lab / demo**
- Pipeline có lint + test + Trivy scan

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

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
| 1 (60') | §1–§3.3 | E1, E2, E3 | ghép được loại lỗi với công cụ bắt được nó |
| 2 (45') | §3.4–§6 | E4, E5 | viết được chính sách cổng dưới một trang |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | cổng chặn đúng bốn lỗi cài sẵn, không chặn nhầm |

**Hướng tiếp cận:** thêm *từng* cổng một, chạy ở chế độ chỉ cảnh báo hai tuần, xem tỉ lệ báo nhầm, rồi mới cho chặn.

## 1. Vấn đề: tại sao phải biết cái này?

Bật SonarQube cho hệ 8 năm tuổi: 14.000 cảnh báo, build đỏ. Ai đó đặt `continue-on-error: true`. Một năm sau, dependency có lỗ hổng thực thi mã từ xa nằm ở dòng 9.312 của báo cáo không ai mở.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** cổng an ninh sân bay. Kêu với mọi khóa thắt lưng thì nhân viên sẽ vẫy tay cho qua cả người mang dao. Độ nhạy phải đi cùng độ chính xác.

```mermaid
flowchart LR
    D["Máy dev<br/>format, lint nhanh"] --> P["PR (dưới 5 phút)<br/>compile, unit, SAST mã mới,<br/>secret, dependency mới"]
    P --> M["main<br/>image scan, SBOM"]
    M --> R["registry"]
    N["Hằng đêm<br/>quét lại image ĐANG CHẠY"] --> T["ticket có chủ, có hạn"]
    R -.-> N
```
**Chỗ ẩn dụ không còn đúng:** hành khách qua cổng rồi thì xong. Phần mềm đã qua cổng *tự trở nên nguy hiểm* khi một CVE mới được công bố.

## 3. Cơ chế bên trong

### 3.1 Các loại cổng
| Cổng | Tìm gì | Ví dụ công cụ | Báo nhầm |
| :--- | :--- | :--- | :--- |
| Format | dấu cách, import | Spotless | không |
| Lint | mẫu mã xấu, lỗi hay gặp | Checkstyle, Error Prone, SpotBugs | thấp tới vừa |
| SAST | luồng dữ liệu nguy hiểm trong *mã của bạn* | SonarQube, CodeQL, Semgrep | vừa tới cao |
| SCA | CVE trong *thư viện* | Trivy, OWASP Dependency-Check, Dependabot | vừa |
| Image scan | CVE trong gói hệ điều hành | Trivy, Grype | vừa |
| Secret scan | khóa trong git | Gitleaks, GitHub push protection | thấp |
| Coverage | dòng chưa được test | JaCoCo | — |

Mã của bạn thường là phần nhỏ của file jar; phần lớn là thư viện. SCA vì vậy hay cho kết quả nhiều nhất trên mỗi giờ bỏ ra.

### 3.2 SAST hoạt động thế nào
Phân tích mã thành cây cú pháp và đồ thị luồng, rồi tìm đường đi từ **nguồn** (tham số HTTP) tới **đích** (`Statement.executeQuery`) mà không qua **bộ làm sạch**. Nó không chạy chương trình, nên không biết `userId` đã được kiểm tra ở tầng gateway: đó là gốc của báo nhầm. Nó cũng không thấy lỗi logic: "người dùng A xem được đơn của B" là mã hoàn toàn hợp lệ ([SEC-01](../../../01-software-engineering/security/01-owasp-top10-backend/README.md)).

### 3.3 CVSS, EPSS, và "có bị dính thật không"
- **CVSS:** nặng tới đâu *nếu* bị khai thác, 0–10.
- **EPSS:** xác suất bị khai thác trong 30 ngày tới, 0–1.
- **KEV** (danh sách của CISA): *đã* bị khai thác ngoài đời.
- **Reachability:** mã của bạn có gọi tới hàm lỗi không?

CVSS 9,8 ở thư viện chỉ dùng trong test ít gấp hơn CVSS 7,5 nằm trong KEV ở bộ đọc JSON của API công khai.

### 3.4 Đặt ngưỡng chặn build thế nào để không bị bỏ qua?
Sáu nguyên tắc:
1. **Chỉ xét mã mới.** Cổng "Clean as You Code": coverage *trên dòng mới* ≥ 80%, 0 lỗi mới. Tồn đọng cũ ghi nhận làm mốc và giảm dần, không chặn.
2. **Đỏ phải sửa được ngay bởi người đang mở PR.** CVE chưa có bản vá mà chặn PR đổi chữ trên nút bấm là phạt nhầm người. Chặn khi: CRITICAL/HIGH *và* có bản vá. Còn lại vào ticket.
3. **Nhanh.** Cổng trong PR dưới 5 phút; thứ nặng chạy đêm.
4. **Thông báo chỉ ra cách sửa:** file, dòng, lệnh. `mvn spotless:apply`.
5. **Có lối thoát ghi lại được.** Không có lối thoát chính thức, người ta tự tạo lối không chính thức.
6. **Đo chính cổng đó:** tỉ lệ đỏ, tỉ lệ bị bỏ qua, tỉ lệ báo nhầm. Bỏ qua trên ~10% nghĩa là *cổng* có lỗi.

Đừng đặt cổng coverage tổng 80% cho hệ đang 20%: bạn sẽ nhận được test không có assert.

### 3.5 SAST cho nhiều false positive xử lý ra sao?
1. **Bớt luật trước.** Bắt đầu với 10–20 luật bảo mật tin cậy cao (injection, path traversal, deserialization), thay vì bộ đầy đủ.
2. **Dạy công cụ** về bộ làm sạch của bạn (CodeQL, Semgrep cho phép khai báo).
3. **Phân loại có ba kết quả:** đúng → sửa; đúng nhưng chấp nhận → ghi lý do, hạn; sai → tắt *tại chỗ* kèm giải thích.
4. **Một luật sai quá nửa số lần → tắt hẳn luật đó** và ghi lại vì sao.
5. **Có người chịu trách nhiệm.** Phân loại 20 phút mỗi tuần, luân phiên.

Tắt tại chỗ, có lý do:
```java
@SuppressWarnings("java:S2077") // Tên bảng lấy từ enum ReportTable, không từ người dùng. Xem ReportTableTest.
```
Trước khi kết luận "báo nhầm", viết một test cố khai thác. Khá nhiều "báo nhầm" hóa ra đúng.

### 3.6 Secret scan phải chạy *trước* khi push
Khóa đã lên remote thì coi như lộ: xóa commit không giúp gì, phải xoay ([SEC-05](../../../01-software-engineering/security/05-secret-handling/README.md)). Vì vậy đặt ở pre-commit và ở phía máy chủ (push protection); quét trong CI chỉ là lưới cuối.

## 4. Code minh họa

### 4.1 Sai
```yaml
- run: mvn sonar:sonar
  continue-on-error: true                      # cổng đã tháo bản lề
- run: trivy image app:latest --exit-code 1    # chặn cả LOW chưa có bản vá: đỏ mãi mãi
```

### 4.2 Đúng: Maven
```xml
<plugin>
  <groupId>com.diffplug.spotless</groupId>
  <artifactId>spotless-maven-plugin</artifactId>
  <version>2.44.0</version>
  <configuration>
    <ratchetFrom>origin/main</ratchetFrom>     <!-- chỉ kiểm file khác main: áp dụng được cho hệ cũ -->
    <java>
      <googleJavaFormat><style>AOSP</style></googleJavaFormat>
      <removeUnusedImports/>
    </java>
  </configuration>
  <executions>
    <execution><phase>validate</phase><goals><goal>check</goal></goals></execution>
  </executions>
</plugin>
```

### 4.3 Workflow
```yaml
name: quality
on:
  pull_request:
  schedule: [{ cron: "0 19 * * *" }]            # 02:00 giờ Việt Nam
permissions: { contents: read }

jobs:
  code:
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }                # ratchetFrom và Sonar cần lịch sử
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: 21, cache: maven }
      - run: ./mvnw -B -ntp verify

  dependencies:
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@v4
      - name: Chặn lỗ hổng nặng đã có bản vá
        uses: aquasecurity/trivy-action@<commit-sha>
        with:
          scan-type: fs
          scanners: vuln,secret
          severity: CRITICAL,HIGH
          ignore-unfixed: true
          exit-code: "1"
          trivyignores: .trivyignore.yaml
```
Ghim action theo SHA: công cụ quét bảo mật chạy với quyền của bạn cũng là một mắt xích có thể bị chiếm.

`.trivyignore.yaml`:
```yaml
vulnerabilities:
  - id: CVE-2025-00000
    expired_at: 2027-01-31
    statement: "Chỉ ảnh hưởng khi bật XSLT; hệ không dùng. Chủ: đội orders. Ticket SEC-142"
```
Hết hạn thì cảnh báo tự quay lại.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `ignore-unfixed` | không chặn việc khi chưa ai sửa được | vẫn hiện trong báo cáo đêm |
| `ratchetFrom` | không có PR "format lại 3.000 file" | chỉ xét file đã đổi |
| Bỏ qua có hạn | không có ngoại lệ vĩnh viễn | công cụ tự nhắc |

### 4.4 Legacy corner
Java 7: Checkstyle và SpotBugs bản cũ vẫn chạy; Trivy quét jar không cần build. Máy không ra internet: tải sẵn cơ sở dữ liệu của Trivy hoặc Dependency-Check rồi đặt ở mirror nội bộ. Dependency 10 năm tuổi có hàng trăm CVE: xếp theo KEV → EPSS → có tiếp xúc với đầu vào bên ngoài, sửa mười cái đầu.

## 5. Quan sát & đo đạc
| Số đo | Khỏe | Có vấn đề |
| :--- | :---: | :--- |
| PR đỏ vì cổng | 5–15% | > 30%: ngưỡng sai, hoặc thiếu kiểm tra ở máy dev |
| Bị bỏ qua | < 5% | > 10% |
| Tuổi CVE nghiêm trọng (có bản vá) | < 7 ngày | không ai biết |
| Thời gian cổng | < 5 phút | > 10 phút |

## 6. Trade-offs & khi nào KHÔNG dùng
SonarQube cần máy chủ, DB, người trông; đội nhỏ có thể đủ với Error Prone + CodeQL/Semgrep + Trivy. CodeQL cho repo private cần giấy phép.

Bản thử nghiệm sống hai tuần: chỉ giữ format và secret scan.

## 7. Cạm bẫy production
1. **`continue-on-error`** đặt tạm.
2. **Chỉ quét khi có commit** → service ổn định một năm không ai quét.
3. **Quét image ở registry, không phải image đang chạy.**
4. **Bỏ qua cả thư mục** thay vì một dòng.
5. **Coverage làm KPI** → test không assert.
6. **Tự động gộp mọi PR nâng dependency** → đường vào cho gói bị chiếm. Tự gộp bản vá có test, chờ vài ngày sau khi phát hành.

## 8. Liên hệ thực tế công việc
- Lần cuối một cổng ở chỗ bạn bắt được lỗi *thật* là khi nào? Lần cuối nó bị bỏ qua?

## 9. Self-check — Explain-back
1. SAST và SCA khác nhau ở đối tượng nào?
2. Vì sao xét mã mới thay vì toàn bộ?
3. Khi nào một CVE CRITICAL *không* nên chặn PR?
4. Quy trình với một cảnh báo SAST?
5. Vì sao phải quét theo lịch?

## 10. Cheatsheet 1 trang
- Format tự sửa; lint ít mà chặt; SAST mã mới; SCA nặng + có bản vá.
- Bỏ qua = lý do + chủ + hạn.
- PR < 5 phút; đêm quét thứ đang chạy.
- Đo cổng: tỉ lệ đỏ, bỏ qua, báo nhầm.

## 11. Tài liệu tham khảo
- [Trivy docs](https://trivy.dev/latest/docs/) · [Spotless](https://github.com/diffplug/spotless) · [Sonar: Clean as You Code](https://docs.sonarsource.com/sonarqube-server/latest/core-concepts/clean-as-you-code/introduction/).
- [FIRST EPSS](https://www.first.org/epss/) · [CISA KEV](https://www.cisa.gov/known-exploited-vulnerabilities-catalog) · [Error Prone](https://errorprone.info/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-06](../06-supply-chain-security/README.md)
