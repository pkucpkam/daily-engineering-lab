---
id: CICD-03
title: "GitHub Actions nâng cao"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-03 · GitHub Actions nâng cao

> **TL;DR** — Pipeline là code: chép qua 12 repo thì sửa 12 lần. Tách phần chung thành **reusable workflow** (cả job) hoặc **composite action** (vài step).
> - Muốn nhanh: *đo trước*, rồi song song hóa đường găng, cache, bỏ việc không cần. Mua runner to là bước sau.
> - `concurrency` cho PR thì hủy lượt cũ; cho deploy thì **không** hủy giữa chừng.
> - `environment` là chỗ đặt người duyệt và bí mật của production.
> - Ghim action theo commit SHA: tag `v4` có thể bị trỏ sang mã khác.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-02](../02-jenkins-pipeline/README.md) |

**Phạm vi bắt buộc**
- matrix
- cache
- reusable workflow
- composite action
- concurrency
- environments & approval

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Reusable workflow khác composite action? → §3.3
- Tăng tốc pipeline 15 phút xuống 5 phút? → §3.5

**Ý tưởng lab / demo**
- Reusable workflow cho nhiều service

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | nói được một đoạn YAML lặp lại nên thành cái gì, vì sao |
| 2 (60') | §3.5–§6 | E4, E5 | vẽ đường găng của pipeline mình đang dùng |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | hai service dùng chung một workflow, có bảng thời gian trước/sau |

**Hướng tiếp cận:** bắt đầu từ trang "Usage" của một lần chạy thật, không bắt đầu từ YAML. Nền tảng: [CICD-01](../01-ci-github-actions/README.md).

## 1. Vấn đề: tại sao phải biết cái này?

12 service, 12 file `ci.yml` giống nhau 95%. Bản vá bảo mật cho một action: 12 PR, sót hai. Mỗi lượt chạy 15 phút; ba lần push liên tiếp chiếm ba runner; và hai lượt deploy của hai commit chạy đè nhau, commit cũ thắng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bếp nhà hàng chuỗi. *Reusable workflow* là quy trình của cả một món, có khu bếp riêng. *Composite action* là một thao tác chuẩn ("sơ chế rau") mà mọi quy trình gọi tới, làm ngay tại bàn đang đứng.

```mermaid
flowchart TB
    subgraph P["repo platform-workflows @ v2"]
      RW["java-service.yml<br/>workflow_call"]
      CA["setup-build/action.yml<br/>composite"]
    end
    A["orders: ci.yml — 10 dòng"] -->|"uses + with"| RW
    B["billing: ci.yml — 10 dòng"] -->|"uses + with"| RW
    RW --> J1["job build"] & J2["job lint"] & J3["job it (matrix)"]
    J1 & J3 --> J4["job image"] --> J5["job deploy<br/>environment: production"]
    CA -.-> J1 & J2 & J3
```
**Chỗ ẩn dụ không còn đúng:** đổi công thức ở trụ sở thì chi nhánh biết. Đổi workflow chung ở nhánh `main` thì 12 repo đổi theo *ngay*, không ai duyệt. Vì vậy phải gắn phiên bản.

## 3. Cơ chế bên trong

### 3.1 Matrix
Một định nghĩa job, nhân theo tổ hợp:
```yaml
strategy:
  fail-fast: false            # một ô đỏ không hủy các ô khác: cần khi muốn thấy toàn cảnh
  max-parallel: 4
  matrix:
    java: [21, 25]
    db: [postgres:16, postgres:17]
```
2 × 2 = 4 job. Matrix cũng dùng để *chia test thành mảnh* (`shard: [1,2,3,4]`). Tính tiền theo tổng phút của mọi job, làm tròn lên từng phút mỗi job: 20 job 10 giây là 20 phút.

### 3.2 Cache
Khóa cache nên gồm hệ điều hành + hash của file khóa dependency; `restore-keys` cho phép lấy bản gần đúng. Cache **bất biến** theo khóa: cùng khóa thì không ghi đè. Phạm vi: nhánh đọc được cache của nhánh mặc định, không đọc được của nhánh anh em. Kho có giới hạn dung lượng mỗi repo (mặc định 10 GB), đầy thì xóa bản lâu không dùng.

Cache không phải nguồn tin cậy: đừng đặt sản phẩm phát hành vào đó.

### 3.3 Reusable workflow khác composite action?
| | Reusable workflow | Composite action |
| :--- | :--- | :--- |
| Đơn vị | một hoặc nhiều **job** | một nhóm **step** |
| Gọi ở | cấp job: `jobs.x.uses` | trong `steps` |
| Runner | tự chọn, máy riêng | dùng máy của job đang gọi |
| Thấy file đã checkout | không, phải tự checkout | có |
| Bí mật | khai báo `secrets`, hoặc `secrets: inherit` | không có; phải truyền qua `inputs` |
| `environment`, `concurrency`, `permissions` | có | không |
| Log | từng job, từng step | gộp dưới một step |

Quy tắc: lặp *cả dây chuyền* → reusable workflow. Lặp *vài bước chuẩn bị* → composite. Hai thứ ghép được với nhau.

### 3.4 Concurrency, environment
```yaml
concurrency:
  group: deploy-production
  cancel-in-progress: false      # deploy dở dang tệ hơn chờ
```
Mỗi nhóm có một lượt đang chạy và (mặc định) một lượt chờ; lượt chờ mới *thay* lượt chờ cũ. Với deploy điều đó thường đúng ý: chỉ cần bản mới nhất.

`environment: production` cho: người duyệt bắt buộc, giới hạn nhánh được deploy, bí mật riêng, lịch sử deploy. Và nó có mặt trong token OIDC, nên AWS kiểm được ([CICD-04](../04-oidc-to-aws/README.md)). Một số quy tắc bảo vệ phụ thuộc gói GitHub với repo private: kiểm tra trước khi dựa vào.

### 3.5 Tăng tốc pipeline 15 phút xuống 5 phút?
1. **Đo.** Ghi thời gian từng step; tìm *đường găng*, chuỗi job dài nhất phụ thuộc nhau. Tối ưu ngoài đường găng không làm lượt chạy ngắn hơn.
2. **Bỏ.** Bước chạy hai lần, build lại jar trong job image, checkout toàn bộ lịch sử, quét nặng ở mỗi PR (chuyển sang hằng đêm).
3. **Song song.** lint, unit, scan không cần chờ nhau.
4. **Cache.** Dependency, layer Docker.
5. **Chia mảnh** bộ integration test.
6. **Chỉ chạy phần liên quan** (`paths`, monorepo).
7. **Runner lớn hơn.** Biên dịch và test song song được thì có ích; phần chờ mạng thì không.

Ví dụ có số, đều nằm trên một job tuần tự 15 phút:
```text
tải dependency 2:30 · compile 1:30 · unit 2:00 · lint 1:00 · integration 5:00 · scan 1:00 · image 2:00
```
Cache: dependency còn 0:20. Tách job: build (0:20+1:30+2:00 = 3:50), song song lint, scan, integration chia 4 mảnh (mỗi mảnh ~1:15 + khởi động 0:40 ≈ 2:00). Image dùng cache layer: 0:45, chờ build và integration.
Đường găng = max(3:50; 2:00) + 0:45 + ~0:25 khởi động job ≈ **5 phút**. Lưu ý: nếu integration phải chờ build xong thì thành 6:35. Cho integration tự biên dịch (có cache) để không phải chờ: *lặp một chút việc để cắt đường găng*.

Chia mảnh nhiều hơn nữa vô ích: thời gian khởi động mỗi job (~20–40 giây) là phần không chia được ([PERF: định luật Amdahl](../../../01-software-engineering/performance/README.md)).

### 3.6 Ghim phiên bản
`uses: actions/checkout@v4`: tag có thể bị di chuyển. Khi một action phổ biến bị chiếm, mọi workflow dùng tag chạy mã độc với bí mật của mình (đã xảy ra với `tj-actions/changed-files` tháng 3/2025). Ghim SHA đầy đủ kèm comment phiên bản, để Dependabot/Renovate nâng qua PR.

## 4. Code minh họa

### 4.1 Reusable workflow
`platform-workflows/.github/workflows/java-service.yml`
```yaml
name: java-service
on:
  workflow_call:
    inputs:
      serviceName: { type: string, required: true }
      javaVersion: { type: string, default: "21" }
      itShards:    { type: string, default: "[1, 2]" }
    outputs:
      imageDigest:
        value: ${{ jobs.image.outputs.digest }}

permissions:
  contents: read

jobs:
  build:
    runs-on: ubuntu-24.04
    timeout-minutes: 10
    steps:
      - uses: actions/checkout@v4                     # thật: ghim SHA
      - uses: acme/platform-workflows/setup-build@v2
        with: { javaVersion: "${{ inputs.javaVersion }}" }
      - run: ./mvnw -B -ntp verify -DskipITs
      - uses: actions/upload-artifact@v4
        with: { name: app, path: target/*.jar, if-no-files-found: error }

  integration:
    runs-on: ubuntu-24.04
    timeout-minutes: 15
    strategy:
      fail-fast: false
      matrix:
        shard: ${{ fromJSON(inputs.itShards) }}
    steps:
      - uses: actions/checkout@v4
      - uses: acme/platform-workflows/setup-build@v2
        with: { javaVersion: "${{ inputs.javaVersion }}" }
      - run: ./mvnw -B -ntp verify -DskipUTs -Dgroups=shard-${{ matrix.shard }}

  image:
    needs: [build, integration]
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-24.04
    permissions: { contents: read, packages: write }
    outputs:
      digest: ${{ steps.push.outputs.digest }}
    steps:
      - uses: actions/checkout@v4
      - uses: actions/download-artifact@v4
        with: { name: app, path: target }
      - uses: docker/login-action@v3
        with: { registry: ghcr.io, username: "${{ github.actor }}", password: "${{ secrets.GITHUB_TOKEN }}" }
      - uses: docker/setup-buildx-action@v3
      - id: push
        uses: docker/build-push-action@v6
        with:
          context: .
          push: true
          tags: ghcr.io/acme/${{ inputs.serviceName }}:git-${{ github.sha }}
          cache-from: type=gha
          cache-to: type=gha,mode=max
```
`-DskipUTs` không có sẵn: khai báo trong cấu hình Surefire (`<skipTests>${skipUTs}</skipTests>`).

### 4.2 Composite action
`platform-workflows/setup-build/action.yml`
```yaml
name: setup-build
inputs:
  javaVersion: { default: "21" }
runs:
  using: composite
  steps:
    - uses: actions/setup-java@v4
      with: { distribution: temurin, java-version: "${{ inputs.javaVersion }}", cache: maven }
    - run: ./mvnw -v
      shell: bash                       # bắt buộc ghi shell trong composite
```

### 4.3 Bên gọi
```yaml
name: ci
on:
  pull_request:
  push: { branches: [main] }

concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: ${{ github.event_name == 'pull_request' }}

jobs:
  service:
    permissions: { contents: read, packages: write }   # job con không thể có nhiều quyền hơn bên gọi
    uses: acme/platform-workflows/.github/workflows/java-service.yml@v2
    with: { serviceName: orders }

  deploy:
    needs: service
    if: github.ref == 'refs/heads/main'
    runs-on: ubuntu-24.04
    environment: production
    concurrency: { group: deploy-orders-production, cancel-in-progress: false }
    steps:
      - run: echo "deploy ${{ needs.service.outputs.imageDigest }}"
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Workflow chung có tag `v2` | service nâng khi sẵn sàng | đổi ở trụ sở không làm đỏ cả công ty |
| Deploy theo digest | đúng bản đã test | tag trỏ đi được, digest thì không |
| Integration không chờ build | phản hồi sớm hơn vài phút | cắt đường găng |

### 4.4 Legacy corner
Jenkins có khái niệm tương đương: *shared library* là reusable workflow ([CICD-02](../02-jenkins-pipeline/README.md)). Chuyển sang GitHub Actions: đưa logic vào script (`./ci/build.sh`) trước, YAML chỉ gọi script. Logic nằm trong script chạy được trên máy bạn và không phụ thuộc hãng.

## 5. Quan sát & đo đạc
```bash
gh run list --workflow ci --limit 50 --json databaseId,createdAt,updatedAt,conclusion
gh api repos/{owner}/{repo}/actions/runs/<id>/jobs --jq '.jobs[]|[.name,.started_at,.completed_at]|@tsv'
```
Theo dõi: p50/p95 thời gian từ push tới kết quả; thời gian chờ runner; tỉ lệ trúng cache; phút tính tiền mỗi tuần.

## 6. Trade-offs & khi nào KHÔNG dùng
Hai repo: cứ chép. Workflow chung có giá: gỡ lỗi qua hai repo, và một interface phải giữ tương thích. Bắt đầu khi sửa cùng một thứ lần thứ ba.

Workflow chung có 30 input là siêu module ([IAC-03 §3.5](../../iac-terraform/03-modules-design/README.md)): tách theo loại service.

## 7. Cạm bẫy production
1. **`cancel-in-progress: true` cho deploy** → dừng giữa migration.
2. **Workflow chung trỏ `@main`.**
3. **`secrets: inherit`** cho workflow của bên ngoài → giao hết bí mật.
4. **Job bắt buộc bị bỏ qua vì `paths`** → PR kẹt chờ mãi. Dùng một job tổng "ci-ok" luôn chạy.
5. **Self-hosted runner cho repo public** → người lạ mở PR là chạy mã trên máy bạn.
6. **Cache khóa quá rộng** → dùng dependency cũ, lỗi "chỉ CI mới có".

## 8. Liên hệ thực tế công việc
- Pipeline chậm nhất ở chỗ bạn: đường găng gồm những bước nào? Bước nào không ai nhớ vì sao có?

## 9. Self-check — Explain-back
1. Ba khác biệt giữa reusable workflow và composite action?
2. Đường găng là gì, vì sao tối ưu ngoài nó vô ích?
3. Vì sao deploy không nên hủy giữa chừng?
4. Ghim theo SHA chặn tấn công nào?
5. Vì sao chia 20 mảnh không nhanh gấp 20?

## 10. Cheatsheet 1 trang
- Cả job → reusable; vài step → composite.
- Đo → bỏ → song song → cache → chia mảnh → máy to.
- PR: hủy lượt cũ. Deploy: xếp hàng.
- SHA + Dependabot. `permissions` tối thiểu. `timeout-minutes` mọi job.

## 11. Tài liệu tham khảo
- GitHub docs: [Reusing workflows](https://docs.github.com/en/actions/how-tos/reuse-automations/reuse-workflows) · [Composite actions](https://docs.github.com/en/actions/tutorials/create-actions/create-a-composite-action) · [Security hardening](https://docs.github.com/en/actions/reference/security/secure-use).
- Jez Humble & David Farley, *Continuous Delivery*, ch. 5.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-04](../04-oidc-to-aws/README.md)
