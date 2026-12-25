# CICD-04 · Lab — Bỏ access key khỏi GitHub Actions

> **Mục tiêu:** job ở `main` đóng vai được role AWS, mọi job khác bị từ chối.
> **Thời lượng:** 60 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** $0 (IAM và STS miễn phí).

## 1. Xem token của chính mình
Workflow `whoami.yml`, chạy được ở mọi nhánh và PR:
```yaml
name: whoami
on: [push, pull_request]
permissions: { id-token: write, contents: read }
jobs:
  show:
    runs-on: ubuntu-24.04
    steps:
      - run: |
          token=$(curl -s -H "Authorization: Bearer $ACTIONS_ID_TOKEN_REQUEST_TOKEN" \
            "$ACTIONS_ID_TOKEN_REQUEST_URL&audience=lab-only" | jq -r .value)
          payload=$(echo "$token" | cut -d. -f2 | tr '_-' '/+')
          while [ $(( ${#payload} % 4 )) -ne 0 ]; do payload="$payload="; done
          echo "$payload" | base64 -d | jq '{sub, aud, ref, event_name, workflow_ref}'
```
Chỉ in phần thân đã giải mã, *không* in cả token. Audience `lab-only` khiến token này vô dụng với AWS.

**Dự đoán** `sub` cho từng trường hợp trước khi xem:

| Trường hợp | Đoán | Thật |
| :--- | :--- | :--- |
| push main | | |
| push nhánh `x` | | |
| PR | | |
| thêm `environment: production` | | |

## 2. Dựng phía AWS
Áp dụng Terraform ở [README §4.2](../README.md), đổi `acme/orders` thành repo của bạn, *bắt đầu với* `sub` = `repo:<bạn>/<repo>:ref:refs/heads/main`. Gắn quyền tối thiểu:
```hcl
resource "aws_iam_role_policy" "lab" {
  role   = aws_iam_role.deployProd.id
  policy = jsonencode({ Version = "2012-10-17", Statement = [{ Effect = "Allow", Action = "ssm:GetParameter", Resource = "arn:aws:ssm:*:*:parameter/lab/*" }] })
}
```
Account đã có provider GitHub thì dùng `data "aws_iam_openid_connect_provider"`; mỗi account chỉ một cái cho mỗi URL.

## 3. Thử vào
Thêm job dùng `configure-aws-credentials` + `aws sts get-caller-identity`.

| Từ | Mong đợi | Kết quả |
| :--- | :--- | :--- |
| main | OK | |
| nhánh x | từ chối | |
| PR | từ chối | |
| main nhưng thêm `environment: production` | ? | |

Dòng cuối gây bất ngờ. Giải thích, rồi đổi trust policy sang `environment:production`.

## 4. Tự tấn công
Với trust theo environment, từ nhánh `x` chạy job có `environment: production`. Vào được không? Bật *Deployment branches = main*, thử lại.

## 5. Dọn khóa cũ
```bash
aws iam list-access-keys --user-name <user CI cũ>
aws iam update-access-key --user-name <user> --access-key-id AKIA… --status Inactive   # tắt, chờ một tuần, rồi mới xóa
```

## Kỳ vọng
Bước 3 dòng cuối bị từ chối; bước 4 lần đầu *vào được*: đó là lỗ hổng của E8.

## 🧹 Teardown
`terraform destroy`; xóa workflow lab.

## Khi gặp lỗi
- `Credentials could not be loaded`: thiếu `id-token: write`.
- `EntityAlreadyExists` khi tạo provider: đã có, dùng data source.
- `Not authorized…`: so từng ký tự `sub` ở bước 1 với policy.
