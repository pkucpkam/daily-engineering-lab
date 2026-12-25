---
id: CICD-06
title: "Supply chain: SBOM, image signing"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [CICD-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-06 · Supply chain: SBOM, image signing

> **TL;DR** — Ba câu hỏi, ba công cụ: *bên trong có gì?* → **SBOM**; *đúng là hệ thống của mình build không?* → **chữ ký + provenance**; *ai chặn thứ không đạt?* → **policy lúc deploy**.
> - Ký mà không ai kiểm = không ký.
> - SBOM có giá trị nhất vào ngày có CVE mới: trả lời "mình có dính không, ở đâu" trong phút, không phải ngày.
> - Chữ ký chứng minh *nguồn gốc*, không chứng minh *an toàn*.
> - Ký theo **digest**, không theo tag.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-05](../05-quality-gates/README.md) |

**Phạm vi bắt buộc**
- SBOM (Syft)
- ký image (cosign)
- SLSA
- verify khi deploy (policy)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- SBOM dùng để làm gì khi có CVE mới? → §3.2
- Ký image ngăn được tấn công gì? → §3.4

**Ý tưởng lab / demo**
- Sinh SBOM + ký image + verify bằng Kyverno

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
| 1 (45') | §1–§3.3 | E1, E2, E3 | chỉ được trên sơ đồ: mỗi tấn công vào ở khâu nào |
| 2 (45') | §3.4–§6 | E4, E5 | nói chính xác chữ ký ngăn gì và *không* ngăn gì |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | image không ký bị cluster từ chối |

**Hướng tiếp cận:** làm theo thứ tự ngược với độ hấp dẫn: ghim phiên bản và gọn quyền CI trước, SBOM thứ hai, ký và verify sau cùng. Ba việc đầu cho phần lớn giá trị.

## 1. Vấn đề: tại sao phải biết cái này?

Tháng 12/2021, Log4Shell. Câu hỏi của giám đốc: "Mình có dính không?" Đội có SBOM trả lời sau 10 phút bằng một câu truy vấn. Đội không có mất hai tuần `grep` từng repo, rồi vẫn sót jar nằm trong jar.

Chuyện thứ hai: SolarWinds. Mã nguồn sạch, review đủ. Kẻ tấn công sửa ở *máy build*. Sản phẩm ký hợp lệ, gửi cho 18.000 khách hàng.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** thực phẩm đóng gói. *SBOM* là bảng thành phần. *Provenance* là "sản xuất tại nhà máy X, lô Y". *Chữ ký* là tem chống giả. *Policy* là nhân viên kho từ chối hàng không tem. Bỏ nhân viên kho đi thì tem chỉ để trang trí.

```mermaid
flowchart LR
    S["mã nguồn"] --> B["build"] --> R["registry"] --> D["deploy"]
    P["dependency"] --> B
    A1["① lén sửa mã"] -.-> S
    A2["② gói độc, typosquat"] -.-> P
    A3["③ chiếm CI"] -.-> B
    A4["④ thay image"] -.-> R
    A5["⑤ deploy ngoài luồng"] -.-> D
```
**Chỗ ẩn dụ không còn đúng:** thực phẩm hỏng theo hạn in sẵn. Image "sạch" hôm nay có thể thành có lỗ hổng ngày mai mà không đổi một byte: vì *hiểu biết* thay đổi.

## 3. Cơ chế bên trong

### 3.1 SBOM
Danh sách mọi thành phần: tên, phiên bản, định danh `purl` (`pkg:maven/org.apache.logging.log4j/log4j-core@2.14.1`), giấy phép, hash. Hai định dạng: **SPDX**, **CycloneDX**. Sinh bằng Syft (quét image) hoặc plugin CycloneDX của Maven (đọc cây phụ thuộc).

Hai cách thấy hai thứ khác nhau: plugin build biết rõ phụ thuộc bắc cầu; Syft thấy cả gói của hệ điều hành và JRE, nhưng có thể sót thư viện đã *shade* (đổi tên package). Image production: quét image.

### 3.2 SBOM dùng để làm gì khi có CVE mới?
1. **Tìm ngay:** SBOM của mọi image *đang chạy* nằm một chỗ. Truy vấn `purl` + khoảng phiên bản → danh sách service, môi trường, chủ. Không cần build lại, không cần quét lại image.
2. **Xếp ưu tiên:** có trong image ≠ khai thác được. Hỏi: có nạp class đó không, có nhận dữ liệu ngoài không, có hướng ra internet không. Ghi kết luận bằng **VEX** ("có mặt, không bị ảnh hưởng, vì…").
3. **Chứng minh đã xong:** truy vấn lại ra 0.

Điều kiện: SBOM gắn với *digest*, và bạn biết digest nào đang chạy ở đâu. SBOM của "phiên bản mới nhất" không trả lời được câu "production đang chạy gì".

Quét định kỳ *SBOM đã lưu* (`grype sbom:x.json`) mỗi ngày bắt được CVE công bố sau khi build. Chỉ quét lúc build là chưa đủ.

### 3.3 Provenance và SLSA
**Provenance** là lời khai có ký của *hệ thống build*: image này (digest) sinh từ repo này, commit này, workflow này. **SLSA** là thang đo mức tin được của lời khai đó. Rút gọn, Build track:

| Mức | Có | Chống |
| :---: | :--- | :--- |
| L1 | có provenance | nhầm lẫn |
| L2 | provenance do nền tảng build ký | sửa sau khi build |
| L3 | build cô lập; bước do người dùng viết không chạm được khóa ký | kẻ tấn công *trong* job giả mạo provenance |

### 3.4 Ký image ngăn được tấn công gì?
| Tấn công | Chữ ký có verify |
| :--- | :--- |
| ④ ghi đè tag / thay image trong registry | ✅ chặn |
| ⑤ deploy image tự build từ máy cá nhân | ✅ chặn |
| Kéo từ registry giả/mirror bị chiếm | ✅ chặn |
| ③ chiếm CI | ❌ CI ký luôn thứ độc. Một phần nhờ L3 và kiểm *workflow nào* đã ký |
| ② dependency độc | ❌ ký hợp lệ một thứ có mã độc |
| ① mã xấu được review qua | ❌ |
| Image cũ có CVE | ❌ chữ ký vẫn đúng |

Nói gọn: chữ ký trả lời *"có đúng từ đường ống của mình không"*.

### 3.5 cosign keyless
Khóa riêng để ký là một bí mật nữa phải giữ. **Keyless:** CI xin token OIDC ("tôi là workflow `release.yml` của repo `acme/orders`"), Fulcio đổi lấy chứng thư sống 10 phút, ký, và ghi vào nhật ký công khai Rekor. Không còn khóa dài hạn.

Khi kiểm phải nêu **ai được phép ký**:
```bash
cosign verify ghcr.io/acme/orders@sha256:… \
  --certificate-identity-regexp '^https://github.com/acme/orders/\.github/workflows/release\.yml@refs/heads/main$' \
  --certificate-oidc-issuer https://token.actions.githubusercontent.com
```
Bỏ hai cờ đó hoặc viết `.*` thì bất kỳ ai có tài khoản GitHub cũng "ký hợp lệ". Lưu ý: Rekor công khai → tên repo private lộ ra; cần kín thì dùng khóa trong KMS.

### 3.6 Verify khi deploy
Admission controller (Kyverno, Sigstore policy-controller) kiểm chữ ký trước khi pod được tạo và *thay tag bằng digest*. Bật `Audit` trước, xem ai vi phạm, rồi `Enforce`.

## 4. Code minh họa

### 4.1 Sai
```yaml
- run: docker build -t $IMG:latest . && docker push $IMG:latest && cosign sign $IMG:latest
  # ký tag: giữa push và sign có người đẩy đè thì bạn ký hàng của họ
```

### 4.2 Đúng
```yaml
name: release
on: { push: { branches: [main] } }
jobs:
  image:
    runs-on: ubuntu-24.04
    permissions: { contents: read, packages: write, id-token: write, attestations: write }
    env: { IMAGE: ghcr.io/acme/orders }
    steps:
      - uses: actions/checkout@v4                      # thật: ghim theo SHA của commit
      - uses: docker/login-action@v3
        with: { registry: ghcr.io, username: "${{ github.actor }}", password: "${{ github.token }}" }
      - id: build
        uses: docker/build-push-action@v6
        with: { push: true, tags: "${{ env.IMAGE }}:${{ github.sha }}" }
      - uses: anchore/sbom-action@v0
        with: { image: "${{ env.IMAGE }}@${{ steps.build.outputs.digest }}", format: cyclonedx-json, output-file: sbom.json }
      - uses: sigstore/cosign-installer@v3
      - run: |
          cosign sign --yes "$IMAGE@$DIGEST"
          cosign attest --yes --type cyclonedx --predicate sbom.json "$IMAGE@$DIGEST"
        env: { DIGEST: "${{ steps.build.outputs.digest }}" }
      - uses: actions/attest-build-provenance@v2
        with: { subject-name: "${{ env.IMAGE }}", subject-digest: "${{ steps.build.outputs.digest }}", push-to-registry: true }
```

### 4.3 Kyverno
```yaml
apiVersion: kyverno.io/v1
kind: ClusterPolicy
metadata: { name: signed-images }
spec:
  webhookTimeoutSeconds: 30
  rules:
    - name: acme-images-signed-by-release
      match: { any: [{ resources: { kinds: [Pod], namespaces: ["shop-*"] } }] }
      verifyImages:
        - imageReferences: ["ghcr.io/acme/*"]
          failureAction: Audit                # một tuần, rồi Enforce
          mutateDigest: true
          attestors:
            - entries:
                - keyless:
                    issuer: https://token.actions.githubusercontent.com
                    subject: "https://github.com/acme/*/.github/workflows/release.yml@refs/heads/main"
```
Kyverno đang chuyển sang loại policy mới (`ImageValidatingPolicy`); kiểm cú pháp theo bản bạn cài.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Ký digest | thứ được ký đúng là thứ vừa build | digest bất biến |
| Chỉ tin `release.yml` ở `main` | PR của nhánh lạ không tạo được hàng production | kiểm `subject` |
| SBOM gắn vào image | ngày có CVE, tra theo thứ đang chạy | attestation đi cùng digest |

### 4.4 Legacy corner
JAR/WAR trên VM: CycloneDX Maven plugin sinh SBOM, nộp vào Dependency-Track; ký bằng GPG hoặc `cosign sign-blob`, script deploy kiểm trước khi chép. App cũ không còn build được: Syft quét thẳng thư mục cài đặt; SBOM không hoàn hảo vẫn hơn không có.

## 5. Quan sát & đo đạc
- **Thời gian trả lời "có dính CVE X không, ở đâu":** diễn tập mỗi quý với một thư viện ngẫu nhiên. Đây là số đo thật của cả bài này.
- Tỉ lệ pod production có chữ ký và SBOM.
- Tuổi trung bình của CVE nghiêm trọng còn mở.

## 6. Trade-offs & khi nào KHÔNG dùng
Verify ở admission thêm một phụ thuộc vào đường deploy: Kyverno hoặc registry chết thì không tạo được pod, kể cả *khi đang khôi phục sự cố*. Chạy nhiều bản, loại trừ `kube-system`, có cách mở khẩn cấp được ghi nhật ký.

Đội nhỏ: làm trước **ghim action theo SHA, quyền CI tối thiểu, OIDC, Renovate, quét image**. Ký + Kyverno khi có nhiều đội cùng deploy hoặc khách hàng/kiểm toán yêu cầu.

## 7. Cạm bẫy production
1. **Ký mà không verify.**
2. **`--certificate-identity-regexp '.*'`.**
3. **Policy chỉ khớp `ghcr.io/acme/*`:** image từ nơi khác lọt hoàn toàn. Cần thêm luật giới hạn registry.
4. **SBOM lưu làm artifact 90 ngày** rồi mất.
5. **Action ghim theo tag** (`@v4`) → chủ tag đổi được nội dung; đã xảy ra với các action phổ biến.
6. **Chạy theo số CVE = 0**, bỏ qua câu hỏi khai thác được không.

## 8. Liên hệ thực tế công việc
- Chọn một thư viện (ví dụ `jackson-databind`). Bao lâu bạn liệt kê được mọi hệ production đang dùng nó và phiên bản?

## 9. Self-check — Explain-back
1. Ba câu hỏi, ba công cụ?
2. Vì sao phải quét lại SBOM mỗi ngày?
3. Chữ ký không ngăn được gì? Kể ba.
4. Keyless thay khóa bí mật bằng cái gì?
5. Vì sao ký digest?

## 10. Cheatsheet 1 trang
- `syft img -o cyclonedx-json`, `grype sbom:…`, `cosign sign|attest|verify`.
- verify luôn kèm identity + issuer.
- Audit → Enforce. Digest, không tag.
- Ghim action theo SHA; `id-token: write` chỉ ở job cần.

## 11. Tài liệu tham khảo
- [SLSA](https://slsa.dev/spec/v1.0/levels) · [Sigstore/cosign](https://docs.sigstore.dev/) · [Syft](https://github.com/anchore/syft) · [CycloneDX](https://cyclonedx.org/) · [Kyverno verify images](https://kyverno.io/docs/).
- GitHub: [Artifact attestations](https://docs.github.com/en/actions/security-for-github-actions/using-artifact-attestations).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-07](../07-deployment-strategies/README.md)
