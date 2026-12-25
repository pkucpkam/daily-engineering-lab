# CTR-12 · Đáp án — NetworkPolicy

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`web` và `admin` vào được (hợp), `blog` không. `db`: tất cả, kể cả namespace khác.
</details>

### E2
<details><summary>Xem đáp án</summary>

Một phần tử có cả `namespaceSelector` và `podSelector`. Bản sai: hai phần tử → mở cho *mọi* pod của monitoring và mọi pod mang nhãn prometheus trong namespace *của bạn*.
</details>

### E3
<details><summary>Xem đáp án</summary>

8080.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) sai tên; hoặc DNS trả lời là không có. (b) không phải policy: sai cổng/app chưa nghe. (c) policy hoặc CNI. (d) DNS bị chặn.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi hay gặp: viết ingress cho `api` mà quên egress cho `web`.
</details>

### E6
<details><summary>Xem đáp án</summary>

Ba luật egress: DNS, `podSelector: db` cổng 5432, `ipBlock 203.0.113.0/24` cổng 443. Metadata bị chặn vì không được liệt kê. Thử: `curl -m2 http://169.254.169.254/` phải timeout.
</details>

### E7
<details><summary>Xem đáp án</summary>

Bảng mong đợi `web→db = chặn`; `nc` thành công thì *lỗi*. Test chỉ kiểm phần được phép sẽ xanh cả khi mọi policy bị xóa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Job chạy mỗi tháng một lần; quan sát 18 ngày không thấy kết nối đó.
2. Thêm một policy cho phép, không xóa:
```yaml
apiVersion: networking.k8s.io/v1
kind: NetworkPolicy
metadata: { name: tmp-batch-inc-1130, namespace: finance }
spec:
  podSelector: { matchLabels: { app: batch } }
  policyTypes: [Egress]
  egress:
    - to: [{ podSelector: { matchLabels: { app: api } } }]
      ports: [{ port: 8080 }]
    - to: [{ ipBlock: { cidr: 198.51.100.7/32 } }]
      ports: [{ port: 22 }]
```
và một policy *ingress* cho `api` nhận từ `batch`. DNS đã có ở nền.
3. Không có thứ gì giữ trạng thái mong muốn; GitOps với self-heal sẽ dựng lại trong vài giây ([CICD-11](../../ci-cd-pipelines/11-gitops-argocd/README.md)).
4. Liệt kê CronJob và chạy tay từng cái sau khi áp; quan sát đủ một tháng trước khi deny; test ma trận chạy hằng ngày để phát hiện "mở toang" sau 1 ngày thay vì 9.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Khi có policy chọn nó cho chiều đó.
2. HOẶC và VÀ.
3. Hai: egress của A, ingress của B (cộng DNS).
4. Timeout; sai cổng là refused.
5. Chặn rò dữ liệu, tải công cụ, và metadata sau khi pod đã bị chiếm.
</details>
