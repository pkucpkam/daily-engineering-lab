---
id: CICD-02
title: "Jenkins pipeline-as-code"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CICD-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-02 · Jenkins pipeline-as-code

> **TL;DR** — Jenkins là CI bạn tự vận hành: mạnh ở mạng nội bộ, đổi lại bạn phải chăm nó.
> - **Jenkinsfile** trong git là pipeline-as-code; dùng **declarative**, chỉ xuống Groovy khi thật cần.
> - **Controller** điều phối, **agent** làm việc. Không bao giờ build trên controller.
> - **Shared library** đưa phần lặp lại của 50 Jenkinsfile vào một chỗ, có version.
> - Secret đi qua **credentials binding**; cấu hình controller bằng **JCasC** để dựng lại được từ git.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-01](../01-ci-github-actions/README.md) |

**Phạm vi bắt buộc**
- Jenkinsfile declarative vs scripted
- agent
- shared library
- credentials
- chạy Jenkins bằng Docker

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao doanh nghiệp on-prem vẫn chọn Jenkins? → §3.5
- Shared library giải quyết gì? → §3.4

**Ý tưởng lab / demo**
- Jenkins trong Docker build cùng project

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
| 1 (60') | §1–§3.3 | E1, E2 | đọc được một Jenkinsfile lạ |
| 2 (90') | §3.4–§4 | E3, E4, [lab/](./lab/README.md) | Jenkins chạy bằng Docker, dựng lại được từ file |
| 3 | §5–§8 | E5–E8 | trả lời được "mất máy Jenkins thì bao lâu có lại?" |

**Hướng tiếp cận:** đã biết GitHub Actions ([CICD-01](../01-ci-github-actions/README.md)) thì học bằng cách *dịch* cùng một pipeline sang Jenkins. Cái mới thật sự không phải cú pháp mà là phần vận hành.

## 1. Vấn đề: tại sao phải biết cái này?

Rất nhiều công ty chạy Jenkins. Kịch bản quen thuộc: một máy đặt tên `jenkins-old`, 140 job tạo bằng tay qua giao diện, plugin không ai dám nâng, người dựng nó đã nghỉ việc. Ngày ổ đĩa hỏng, không ai deploy được gì trong ba ngày.

Bài này giúp bạn làm việc với Jenkins mà không tạo ra thêm một cái như vậy.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** công trường. Controller là *văn phòng chỉ huy* (kế hoạch, chìa khóa, sổ sách). Agent là *đội thợ*. Để thợ làm việc trong văn phòng thì bụi bặm và chìa khóa để lung tung.

```mermaid
flowchart LR
    G[git: Jenkinsfile] --> C["Controller<br/>lịch, credential, giao diện"]
    L[git: shared library] --> C
    J[git: jenkins.yaml JCasC] --> C
    C --> A1["Agent Docker<br/>dùng một lần"]
    C --> A2["Agent Windows"]
    A1 --> R[(registry nội bộ)]
```
**Chỗ ẩn dụ không còn đúng:** mã Groovy của pipeline chạy *trong controller*, chỉ các bước như `sh` mới chạy ở agent. Vòng lặp xử lý file 200 MB bằng Groovy sẽ làm chậm cả công trường.

## 3. Cơ chế bên trong

### 3.1 Declarative và scripted
| | Declarative | Scripted |
| :--- | :--- | :--- |
| Dạng | `pipeline { stages { … } }`, cấu trúc cố định | `node { … }`, Groovy tự do |
| Kiểm tra trước khi chạy | có | không |
| Hợp với | 95% trường hợp | logic động, thư viện dùng chung |

Cần chút logic trong declarative: khối `script { }`. Thấy nó dài quá 10 dòng thì đưa vào shared library hoặc shell script.

Pipeline được biến đổi (CPS) để sống sót qua việc controller khởi động lại: biến cục bộ phải serialize được. Đó là nguồn của `NotSerializableException` khó hiểu. Method thuần tính toán đánh dấu `@NonCPS`.

### 3.2 Agent
- `agent any`: chạy đâu cũng được, kể cả controller nếu nó có executor. Đặt executor của controller về **0**.
- `agent { docker { image 'maven:3.9-eclipse-temurin-21' } }`: môi trường khai báo trong git, không phụ thuộc máy cài gì.
- `agent { kubernetes { … } }`: mỗi lần build một Pod mới.
- Agent cố định, dùng lại: nhanh nhờ cache, nhưng rác của build trước ảnh hưởng build sau. `cleanWs()` hoặc agent dùng một lần.

### 3.3 Credentials
Lưu mã hóa trong `JENKINS_HOME`, khóa giải mã cũng nằm đó: ai đọc được thư mục là đọc được hết. Dùng trong pipeline:
```groovy
withCredentials([usernamePassword(credentialsId: 'nexus', usernameVariable: 'NEXUS_USER', passwordVariable: 'NEXUS_PASS')]) {
    sh 'mvn -B deploy -s settings.xml'         // nháy ĐƠN: shell tự đọc biến môi trường
}
```
Nháy **kép** `"… $NEXUS_PASS"` làm Groovy chèn secret vào chuỗi lệnh, lộ ở danh sách tiến trình và một số log. Jenkins có cảnh báo điều này. Phạm vi: đặt credential ở *folder* của đội, không đặt toàn cục.

### 3.4 Shared library giải quyết gì?

50 repo, mỗi repo một Jenkinsfile 120 dòng gần giống nhau. Đổi địa chỉ registry là 50 PR. Shared library đưa phần chung vào một repo:
```text
vars/javaService.groovy        → dùng như một lệnh: javaService(...)
src/com/shop/ci/Version.groovy → class Groovy
resources/…                    → file mẫu
```
```groovy
@Library('ci-lib@v3') _
javaService(name: 'order-api', javaVersion: 21, deployTo: ['staging'])
```
**Ghim version** (`@v3`), đừng dùng `@main`: một commit sai trong thư viện làm đỏ 50 dự án cùng lúc. Global library "trusted" chạy ngoài sandbox, nên quyền ghi vào repo đó tương đương quyền admin Jenkins; review nghiêm ngặt.

Đừng nhét quá nhiều tham số: khi thư viện có 40 tùy chọn, nó khó hơn 50 Jenkinsfile ban đầu.

### 3.5 Vì sao doanh nghiệp on-prem vẫn chọn Jenkins?
1. **Mạng cách ly.** Mã nguồn không được ra ngoài; CI phải chạy khi không có internet.
2. **Nằm cạnh hạ tầng cần chạm:** JBoss, Oracle, máy Windows cũ, thiết bị trong nhà máy.
3. **Không gắn với nơi chứa mã nguồn:** SVN, GitLab nội bộ, Bitbucket.
4. **Plugin cho mọi thứ cũ.**
5. **Đã có sẵn** hàng trăm job và người biết dùng. Chi phí chuyển đổi là thật.

Cái giá: bạn là đội vận hành. Xem [CD-08](../../../01-software-engineering/concept-decisions/jenkins-vs-github-actions.md).

### 3.6 Multibranch và vòng đời
Multibranch Pipeline quét repo, tự tạo job cho mỗi nhánh/PR có Jenkinsfile, tự xóa khi nhánh mất. Dùng webhook thay cho quét định kỳ. Với PR từ fork: đặt mức tin cậy để Jenkinsfile của người lạ không được dùng kèm credential.

## 4. Code minh họa

### 4.1 Jenkinsfile cho Project 1
```groovy
pipeline {
    agent none
    options {
        timeout(time: 30, unit: 'MINUTES')
        disableConcurrentBuilds(abortPrevious: true)
        buildDiscarder(logRotator(numToKeepStr: '30'))     // không giới hạn thì đầy đĩa
        timestamps()
    }
    stages {
        stage('Build & unit test') {
            agent { docker { image 'maven:3.9-eclipse-temurin-21'; args '-v maven-cache:/var/maven/.m2 -e MAVEN_CONFIG=/var/maven/.m2' } }
            steps {
                sh 'mvn -B -ntp -Duser.home=/var/maven verify -DskipITs'
                stash name: 'jar', includes: 'target/*.jar'
            }
            post { always { junit '**/target/surefire-reports/*.xml' } }
        }
        stage('Image') {
            when { branch 'main' }
            agent { label 'docker' }
            steps {
                unstash 'jar'
                script {
                    def image = docker.build("registry.local/shop/api:git-${env.GIT_COMMIT.take(12)}", '-f Dockerfile.ci .')
                    docker.withRegistry('https://registry.local', 'registry-credentials') { image.push() }
                }
            }
        }
        stage('Deploy production') {
            when { branch 'main' }
            input { message 'Deploy lên production?'; submitter 'release-managers' }
            agent { label 'docker' }
            steps { sh './scripts/deploy.sh production' }
        }
    }
    post { failure { echo 'Gửi thông báo tới kênh của đội' } }
}
```
Volume cache cần thuộc UID chạy container của Jenkins; nếu gặp lỗi quyền, tạo thư mục trước với đúng chủ.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `input` đặt trong stage, `agent none` ở ngoài | chờ duyệt cả đêm không chặn người khác | `input` của stage được hỏi trước khi cấp agent |
| `stash` jar | cái được test là cái được giao | mỗi stage có thể ở một agent khác |
| Logic trong `scripts/deploy.sh` | chạy tay được khi Jenkins chết | thử được ở máy cá nhân |

### 4.2 Dựng controller từ git
```dockerfile
FROM jenkins/jenkins:lts-jdk21
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt
COPY jenkins.yaml /var/jenkins_conf/jenkins.yaml
ENV CASC_JENKINS_CONFIG=/var/jenkins_conf/jenkins.yaml JAVA_OPTS="-Djenkins.install.runSetupWizard=false"
```
`plugins.txt` ghi **phiên bản cụ thể**. Nâng cấp là sửa file, dựng một bản thử, chạy vài job, rồi thay.

### 4.3 Legacy corner
Build Java 7 + deploy JBoss: agent có JDK 7 (hoặc image Docker riêng), Jenkins thì chạy JDK mới; hai thứ độc lập. Deploy qua `jboss-cli.sh --connect --commands="deploy app.ear --force"` từ agent nằm trong cùng mạng. Bước đầu với đống job cũ tạo bằng tay: chép lệnh trong job vào một script trong git, để job chỉ gọi script.

## 5. Quan sát & đo đạc
- Thời gian *chờ agent* tách khỏi thời gian build. Chờ lâu là thiếu agent, không phải build chậm.
- Dung lượng `JENKINS_HOME`, heap của controller.
- Tuổi của plugin; số cảnh báo ở *Manage Jenkins*.
- Diễn tập: dựng controller mới từ git + bản sao lưu, bấm giờ.

## 6. Trade-offs & khi nào KHÔNG dùng
Đội nhỏ, code trên GitHub/GitLab cloud, không ràng buộc mạng: dùng CI có sẵn. Jenkins đáng khi có người *được giao* chăm nó, tính bằng giờ mỗi tháng.

## 7. Cạm bẫy production
1. **Build trên controller** — job đọc được mọi secret, làm sập giao diện.
2. **Mount docker.sock vào agent** — mọi job là root của máy đó → máy agent riêng, hoặc build không cần daemon (Kaniko, Buildah, Jib).
3. **Nâng plugin trực tiếp trên production** — một phụ thuộc hỏng, Jenkins không lên.
4. **Không sao lưu, hoặc sao lưu mà thiếu `secrets/`** — khôi phục xong không giải mã được credential.
5. **Mở Jenkins ra internet** — có danh sách dài lỗ hổng đã bị khai thác hàng loạt → để sau VPN.
6. **Matrix quyền "ai đăng nhập cũng làm được mọi thứ".**

## 8. Liên hệ thực tế công việc
- Hỏi: `JENKINS_HOME` được sao lưu ở đâu, lần cuối khôi phục thử là khi nào?
- Đếm job không có Jenkinsfile. Đó là số job sẽ mất khi máy hỏng.

## 9. Self-check — Explain-back
1. Mã Groovy của pipeline chạy ở đâu, `sh` chạy ở đâu? Hệ quả?
2. Vì sao dùng nháy đơn khi có secret?
3. Shared library giải quyết gì, và vì sao phải ghim version?
4. Ba lý do hợp lệ để chọn Jenkins ở on-prem.
5. Dựng lại Jenkins từ con số không cần những gì?

## 10. Cheatsheet 1 trang
- Declarative · `agent` bằng Docker · executor controller = 0.
- `options`: timeout, buildDiscarder, disableConcurrentBuilds.
- `withCredentials` + nháy đơn; credential theo folder.
- JCasC + `plugins.txt` ghim version + sao lưu `JENKINS_HOME`.
- Logic trong script, không trong Groovy.

## 11. Tài liệu tham khảo
- [Pipeline Syntax](https://www.jenkins.io/doc/book/pipeline/syntax/), [Pipeline Best Practices](https://www.jenkins.io/doc/book/pipeline/pipeline-best-practices/).
- [Shared Libraries](https://www.jenkins.io/doc/book/pipeline/shared-libraries/), [Using credentials](https://www.jenkins.io/doc/book/using/using-credentials/).
- [Configuration as Code](https://www.jenkins.io/projects/jcasc/), [Official Docker image](https://github.com/jenkinsci/docker).
- [Securing Jenkins](https://www.jenkins.io/doc/book/security/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
