# AWS-01 · Lab — Quyền tối thiểu cho một bucket

> **Mục tiêu:** khóa tài khoản root, viết policy hẹp, chứng minh nó *từ chối* đúng.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính:** IAM và simulator miễn phí; S3 vài file nhỏ: dưới $0,01. **Teardown ở cuối.**

## 1. Khóa root (làm một lần, trước mọi lab AWS)
1. Đăng nhập root, bật MFA. Không tạo access key cho root.
2. Đặt **budget alert** $5 ở Billing → Budgets, trước khi tạo bất cứ tài nguyên nào ([AWS-09](../../09-cost-awareness/README.md)).
3. Bật IAM Identity Center, tạo người dùng cho mình, từ nay chỉ dùng tài khoản này. `aws configure sso`.

## 2. Bucket thử
```bash
export B=iam-lab-$(aws sts get-caller-identity --query Account --output text)
aws s3 mb s3://$B --region ap-southeast-1
echo a > a.txt; aws s3 cp a.txt s3://$B/products/a.txt; aws s3 cp a.txt s3://$B/invoices/1.txt
```

## 3. Role chỉ đọc `products/`
Viết `trust.json` (cho phép account của bạn, `:root`) và `read.json` (hai statement ở [README §4.2](../README.md), thay tên bucket).
```bash
aws iam create-role --role-name lab-reader --assume-role-policy-document file://trust.json
aws iam put-role-policy --role-name lab-reader --policy-name read-products --policy-document file://read.json
```
Thêm vào `~/.aws/config`: profile `reader` với `role_arn` và `source_profile`.

## 4. Kiểm chứng
| Phép thử (`--profile reader`) | Dự đoán | Thực tế |
| :--- | :--- | :--- |
| `aws s3 ls s3://$B/products/` | | |
| `aws s3 cp s3://$B/products/a.txt -` | | |
| `aws s3 ls s3://$B/` | | |
| `aws s3 cp s3://$B/invoices/1.txt -` | | |
| `aws s3 cp a.txt s3://$B/products/b.txt` | | |
| `aws s3 rm s3://$B/products/a.txt` | | |

Lặp lại bằng simulator:
```bash
aws iam simulate-principal-policy --policy-source-arn $(aws iam get-role --role-name lab-reader --query Role.Arn --output text) \
  --action-names s3:GetObject s3:DeleteObject --resource-arns arn:aws:s3:::$B/products/a.txt \
  --query 'EvaluationResults[].[EvalActionName,EvalDecision]' --output table
```
Phân biệt `implicitDeny` và `explicitDeny`. Thêm một statement Deny và xem kết quả đổi.

## 🧹 Teardown
```bash
aws iam delete-role-policy --role-name lab-reader --policy-name read-products
aws iam delete-role --role-name lab-reader
aws s3 rb s3://$B --force
```

## Khi gặp lỗi
- `AccessDenied` khi assume role ngay sau khi tạo: chờ 10–20 giây.
- Vẫn đọc được mọi thứ: quên `--profile reader`; kiểm tra bằng `aws sts get-caller-identity --profile reader`.
- Không muốn dùng tài khoản thật: LocalStack bản cộng đồng *không* thực thi IAM đầy đủ, nên phép thử "bị từ chối" có thể không đúng ở đó; dùng simulator.
