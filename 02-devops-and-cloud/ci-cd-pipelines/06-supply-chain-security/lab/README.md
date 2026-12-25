# CICD-06 · Lab — SBOM, ký, và bị cluster từ chối

> **Mục tiêu:** ba image: có ký đúng, không ký, ký sai người. Chỉ một cái chạy được.
> **Thời lượng:** 90 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. SBOM (chỉ cần Docker + syft + grype)
```bash
syft nginx:1.27 -o cyclonedx-json > nginx.json
jq '.components | length' nginx.json
grype sbom:nginx.json | tail -20
syft gcr.io/distroless/java21-debian12 -o cyclonedx-json | jq '.components | length'
```
**Dự đoán** tỉ lệ số thành phần giữa hai image. Thật: ______

Log4Shell thu nhỏ: chọn một thư viện trong app của bạn, viết câu `jq` tìm phiên bản. Bấm giờ.

## 2. Registry và khóa cục bộ
Dùng cặp khóa cho lab (keyless cần đăng nhập và ghi vào nhật ký công khai):
```bash
docker run -d -p 5001:5000 --name reg registry:2
cosign generate-key-pair                       # của mình
COSIGN_PASSWORD= cosign generate-key-pair --output-key-prefix other
for t in good unsigned wrong; do docker tag nginx:1.27 localhost:5001/app:$t; done
```
Ba tag cùng nội dung có *cùng digest*, nên ký một là ký cả ba. Build ba image khác nhau một dòng `LABEL t=<tên>` rồi đẩy.
```bash
D() { docker inspect --format '{{index .RepoDigests 0}}' localhost:5001/app:$1; }
cosign sign --key cosign.key --tlog-upload=false $(D good)
cosign sign --key other.key  --tlog-upload=false $(D wrong)
cosign verify --key cosign.pub --insecure-ignore-tlog $(D good)
cosign verify --key cosign.pub --insecure-ignore-tlog $(D wrong)       # phải lỗi
```
(Tên cờ thay đổi giữa các bản cosign; xem `cosign sign --help`.)

## 3. Thay image dưới tag cũ
Đẩy một image khác lên tag `good`. `verify` theo *tag*: ______. Theo *digest cũ*: ______

## 4. Kyverno trên kind
Nối registry vào mạng kind (theo hướng dẫn "local registry" của kind), cài Kyverno bằng Helm, policy như [README §4.3](../README.md) nhưng `attestors.entries.keys.publicKeys` là nội dung `cosign.pub` và `failureAction: Enforce`.

| Image | Kỳ vọng | Kết quả | Thông báo |
| :--- | :--- | :--- | :--- |
| good | chạy | | |
| unsigned | từ chối | | |
| wrong | từ chối | | |
| `docker.io/library/nginx` | **chạy** (policy không khớp!) | | |

Dòng cuối là lỗ hổng: viết thêm policy chỉ cho registry của bạn.

## 5. Khi Kyverno chết
Scale Kyverno về 0, tạo pod. `failurePolicy` là gì, và bạn muốn nó là gì lúc 3 giờ sáng?

## Kỳ vọng
Bước 3 theo tag thất bại: chữ ký gắn với nội dung cũ.

## 🧹 Teardown
`kind delete cluster; docker rm -f reg; rm cosign.* other.*`

## Khi gặp lỗi
- `no matching signatures`: sai khóa hoặc ký nhầm digest (image nhiều kiến trúc có digest của index và của từng bản).
