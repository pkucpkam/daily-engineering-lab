# CICD-06 · Đáp án — Supply chain

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) ②; (b) ③; (c) ⑤; (d) ④.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) không: ký hợp lệ thứ có gói độc. (b) không: hệ build ký luôn. (c), (d) có, với điều kiện cluster verify.
</details>

### E3
<details><summary>Xem đáp án</summary>

`syft <image> -o cyclonedx-json`; `grype sbom:sbom.json`; `cosign verify --certificate-identity… --certificate-oidc-issuer…`.
</details>

### E4
<details><summary>Xem đáp án</summary>

Mọi repo của tổ chức, mọi workflow, mọi nhánh, kể cả nhánh do thực tập sinh vừa đẩy.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trường hợp thứ ba quan trọng nhất và hay bị bỏ: "có chữ ký" khác "có chữ ký *của mình*".
</details>

### E6
<details><summary>Xem đáp án</summary>

`jq -r '.components[]|select(.name=="jackson-databind")|.version' *.json`. Chú ý jar lồng jar và bản shade: Syft thấy được phần lớn jar lồng, shade thì tùy metadata.
</details>

### E7
<details><summary>Xem đáp án</summary>

`grep -rnE 'uses: [^@]+@' .github | grep -vE '@[0-9a-f]{40}'`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Mã độc chạy *trong* job có quyền ký; danh tính là `release.yml@main` thật.
2. Job `lint` (`contents: read`, không id-token) → job `build` (packages: write), không action bên thứ ba ngoài loại đã ghim SHA → job `sign` (id-token: write) chỉ nhận *digest*. Mỗi job một máy riêng nên lint không sửa được thư mục build.
3. SBOM so giữa hai bản: thành phần lạ xuất hiện (nếu mã độc là gói nhận diện được). Provenance cho commit và *lần chạy* chính xác → log CI → bước nào làm. Nhật ký Rekor cho biết mọi thứ đã ký trong 3 ngày.
4. Mọi secret mà job đọc được, `GITHUB_TOKEN` (hết hạn nhưng xem đã đẩy gì), quyền AWS qua OIDC, mọi image build trong 3 ngày. Thứ tự: ngừng deploy → gỡ action → xoay secret → build lại sạch và triển khai → chặn các digest xấu bằng policy → rà log cloud.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Có gì bên trong/SBOM; từ đâu/chữ ký + provenance; ai chặn/policy.
2. CVE được công bố sau khi build.
3. Dependency độc, CI bị chiếm, lỗ hổng trong mã, CVE cũ (ba trong số này).
4. Token OIDC của workflow đổi lấy chứng thư ngắn hạn.
5. Tag đổi được, digest thì không.
</details>
