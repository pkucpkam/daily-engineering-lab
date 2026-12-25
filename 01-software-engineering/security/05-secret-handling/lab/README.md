# SEC-05 · Lab — gitleaks ba chốt

> **Mục tiêu:** chặn secret ở pre-commit và CI, thấy secret "đã xóa" vẫn còn trong lịch sử.
> **Thời lượng:** 45 phút · **Cấp:** L1–L2
> ⚠️ **Chưa chạy kiểm chứng.** Làm trong một repo *mới, tạm*, với secret giả.

## 1. Repo thử
```bash
mkdir /tmp/leak-lab && cd /tmp/leak-lab && git init
FAKE="$(openssl rand -hex 32)"
printf 'db:\n  password: demo\npayment:\n  api_key: "%s"\n' "$FAKE" > application.yml
git add . && git commit -m "add config"
git rm -q application.yml && git commit -m "remove config"
```
Gitleaks bỏ qua các key ví dụ nổi tiếng (như key mẫu trong tài liệu AWS), nên phải tự sinh chuỗi ngẫu nhiên.

## 2. Quét lịch sử
```bash
docker run --rm -v "$PWD:/repo" ghcr.io/gitleaks/gitleaks:v8.21.2 git /repo -v
```
**Dự đoán:** file đã xóa, có bị phát hiện không? Mật khẩu `demo` có bị phát hiện không, vì sao? (Gợi ý: entropy.)

## 3. Pre-commit
```bash
pip install pre-commit
cat > .pre-commit-config.yaml <<'YAML'
repos:
  - repo: https://github.com/gitleaks/gitleaks
    rev: v8.21.2
    hooks: [{ id: gitleaks }]
YAML
pre-commit install
```
Thử commit một secret giả mới. Rồi thử `git commit --no-verify`.

## 4. CI
```yaml
name: secrets
on: [push, pull_request]
permissions: { contents: read }
jobs:
  gitleaks:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with: { fetch-depth: 0 }
      - run: docker run --rm -v "$PWD:/repo" ghcr.io/gitleaks/gitleaks:v8.21.2 git /repo --redact --exit-code 1
```

| Tình huống | Hook | CI | Dự đoán đúng? |
| :--- | :---: | :---: | :---: |
| secret ngẫu nhiên 64 ký tự | | | |
| `password: demo` | | | |
| secret trong commit cũ đã xóa | | | |
| `--no-verify` | | | |

## 5. Báo giả
Tạo `.gitleaks.toml` với `[extend] useDefault = true` và allowlist theo *đường dẫn cụ thể* (dữ liệu test). Vì sao allowlist theo cả thư mục `config/` là nguy hiểm?

## 6. Dọn dẹp
Xóa thư mục `/tmp/leak-lab` bạn vừa tạo.

## Khi gặp lỗi
- Docker trên Git Bash đổi đường dẫn: thêm `MSYS_NO_PATHCONV=1`, dùng `$(pwd -W)`.
- `fatal: detected dubious ownership`: chạy container với user hiện tại, hoặc cài gitleaks trực tiếp.
