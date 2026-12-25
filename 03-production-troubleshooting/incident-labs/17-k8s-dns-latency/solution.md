# INC-17 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Hai thứ nhân với nhau:
1. **`ndots:5` nhân số câu hỏi lên 5 lần.** Tên có ít hơn 5 dấu chấm thì resolver thử ghép từng hậu tố trong `search` *trước*. `api.partner-pay.com` có 2 dấu chấm: 4 tên vô ích + 1 tên thật, mỗi tên hỏi cả `A` và `AAAA` → **10 gói**, 8 gói chỉ để nhận NXDOMAIN.
2. **Mỗi gói UDP có xác suất nhỏ bị rơi.** DNS qua UDP không báo mất gói; resolver chờ hết timeout, mặc định của glibc là **5 giây**, rồi hỏi lại.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| `queries_per_lookup=10.0` | 5 tên × 2 loại bản ghi |
| 5 cặp tên trong `dns-queries.txt`, 4 cặp có đuôi `cluster.local`/`compute.internal` | 80% câu hỏi vô ích |
| `resolver_timeouts=43`, `over_5s=43` | mỗi lần chậm ứng đúng một gói rơi |
| p90 = 157 ms, p99 = 5.164 ms | không có gì ở giữa: chờ timeout, không phải xếp hàng |

Kiểm bằng phép tính: xác suất ít nhất một gói rơi = `1 − 0,998¹⁰ ≈ 2,0%` → 40 trên 2.000. Đo được 43.

**Vì sao nội bộ không bị?** `billing` + hậu tố đầu tiên trong `search` đã đúng ngay: 2 gói, 0,4%. Vẫn có, chỉ ít hơn 5 lần và lẫn vào nhiễu.

**Vì sao gói rơi?** Trong cluster thật, nguyên nhân kinh điển là tranh chấp conntrack: `A` và `AAAA` gửi cùng lúc từ một socket, cả hai cùng qua DNAT tới ClusterIP của CoreDNS, và một gói bị kernel bỏ. Dấu vết: `conntrack -S` có `insert_failed` tăng. CoreDNS quá tải cũng gây rơi gói, mà `ndots` nhân tải của nó lên 5. Lab này *giả lập* tỉ lệ rơi, không tái hiện cơ chế conntrack.

## 3. Xử lý
**Trong 5 phút** ([lab/fixed/DnsLab.java](./lab/fixed/DnsLab.java)): thêm dấu chấm cuối `api.partner-pay.com.` cho biết tên đã đầy đủ. (Một số client TLS/HTTP đưa nguyên dấu chấm vào SNI/`Host` và server từ chối: thử trước.) Hoặc không đụng code:
```yaml
spec:
  dnsConfig:
    options: [{ name: ndots, value: "2" }]
```
`ndots:2` vẫn cho gọi `billing` và `billing.finance`; `a.b.svc` thì có 2 chấm nên được thử nguyên trạng trước, rồi mới tới hậu tố.

| 2.000 lần phân giải | Bản lỗi | Dấu chấm cuối |
| :--- | ---: | ---: |
| Câu hỏi DNS | 20.043 | **4.014** |
| p50 | 154 ms | 27 ms |
| p99 | 5.164 ms | **78 ms** |
| Quá 5 giây | 43 | 14 |

(p50 cao vì `Thread.sleep(1)` trên Windows ngủ khoảng 15 ms; tỉ lệ giữa hai bản mới có ý nghĩa.)

**Vẫn còn 14 lần quá 5 giây.** Giảm số gói chỉ giảm *xác suất*. Muốn hết phải xử lý tầng dưới:
- **NodeLocal DNSCache:** bộ nhớ đệm trên mỗi node, pod hỏi không qua DNAT, và nó hỏi CoreDNS bằng TCP.
- **Dùng lại kết nối HTTP:** kết nối sống thì không phân giải lại. Có pool với keep-alive thì từ mỗi request một lần còn vài phút một lần. JVM cũng giữ kết quả DNS (30 giây mặc định).
- `options: single-request-reopen` (glibc): hỏi A và AAAA bằng hai socket. Image Alpine (musl) không hỗ trợ.

## 4. Phòng ngừa
- Tách metric: thời gian phân giải tên, nối TCP, TLS, chờ phản hồi. Có tách thì vụ này mất 5 phút, không phải 2 ngày.
- Cảnh báo tỉ lệ NXDOMAIN của CoreDNS (`coredns_dns_responses_total{rcode="NXDOMAIN"}`): cao hơn 50% là dấu hiệu `ndots`.
- Mẫu Deployment chung của công ty đặt sẵn `ndots: 2`.

## 5. Kiến thức liên quan
[CTR-11 · DNS nội bộ](../../../02-devops-and-cloud/containers-k8s/11-services-ingress-cni/README.md) · [ARCH-08 · Timeout](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md)
</details>
