# CTR-15 · Bài tập — Helm

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Giá trị cuối
```yaml
# values.yaml:       { replicas: 2, env: [{A: 1},{B: 2}], res: {cpu: 1, mem: 2} }
# values-prod.yaml:  { replicas: 4, env: [{C: 3}], res: {cpu: 3} }
```
`helm upgrade -f values-prod.yaml --set replicas=6` cho ra gì?

### E2. Tìm lỗi
```gotemplate
          env:
          {{ toYaml .Values.env | indent 10 }}
          version: {{ .Values.version }}        # values: version: "1.10"
```

### E3. Rollback
Bản 7 đổi image, ConfigMap, chạy Job migration thêm cột và gửi 200 email. `helm rollback 6` trả lại những gì?

### E4. Thêm giá trị hay không?
Người dùng xin mở: `terminationGracePeriodSeconds`; tên cổng; `dnsPolicy`; số bản. Cái nào nhận?

## 🟡 L2 — Apply
### E5. Chart microservice
Làm [lab/](./lab/README.md).
- [ ] Hai service × ba môi trường từ một chart; không có `if env`.

### E6. Schema
Viết `values.schema.json` bắt: thiếu `image.repository`, `replicas` là chuỗi, và khóa gõ sai `replica`.
- [ ] `helm lint` đỏ đúng ba trường hợp.

### E7. Hook migration
Thêm Job `pre-upgrade`; cho nó thất bại.
- [ ] Mô tả trạng thái release, app cũ còn chạy không, cách làm tiếp.

## 🔴 L3 — Deep
### E8. Upgrade lúc 11:00 làm rớt nửa hệ
```text
10:58 orders: HPA đang chạy 14 bản
11:00 CI: helm upgrade orders ./ms -f values-prod.yaml --set image.tag=1.5.0
11:01 14 → 2 pod; p99 0,2 → 11 s; 503
11:06 HPA đưa lên 14; ổn. Template: "replicas: {{ .Values.replicas }}" (2), HPA bật từ tháng trước bằng kubectl
Tháng trước cũng upgrade 3 lần, không sao
```
1. Nguyên nhân. 2. Vì sao tháng trước không ai thấy? 3. Sửa template, và chuyển đổi sao cho lần deploy *sửa lỗi* không gây lại đúng lỗi này. 4. Kiểm tra nào trong CI bắt được?
- [ ] Câu 3 nêu được bẫy khi bỏ trường `replicas`.

## 🏆 Challenge
Đẩy chart lên registry OCI tại máy, cho hai service dùng hai phiên bản khác nhau.

---
➡️ Đáp án: [solutions.md](./solutions.md)
