# INC-17 · Lab

> **Thời lượng:** 40 phút · **Cấp:** L3 · Chỉ cần JDK 21, mỗi lần chạy dưới 30 giây.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.
> DNS server và resolver là bản giả đơn giản trên UDP loopback; gói rơi theo xác suất đặt sẵn. Phần Kubernetes **chưa chạy kiểm chứng**.

```bash
java DnsLab.java
java fixed/DnsLab.java        # sau khi điều tra
```

## Thử nghiệm
1. Trên bản lỗi, đổi `NDOTS` thành 2. Kết quả khác bản `fixed` ở điểm nào?
2. `TARGET = "billing.shop.svc.cluster.local"` (4 chấm), `NDOTS = 5`, và sửa server để tên đó là tên đúng. Bao nhiêu câu hỏi? Vì sao "tên đầy đủ" vẫn tốn thêm?
3. Thêm bộ nhớ đệm 30 giây vào `resolve`. Còn bao nhiêu câu hỏi, bao nhiêu lần quá 5 giây?
4. `RESOLVER_TIMEOUT_MS = 1_000`: p99 đổi ra sao? Rủi ro của timeout ngắn?

## Trong cluster
```bash
kubectl run d --rm -it --restart=Never --image=nicolaka/netshoot -- bash
  cat /etc/resolv.conf
  tcpdump -ni any udp port 53 &           # đếm câu hỏi
  curl -so /dev/null -w 'dns=%{time_namelookup}\n' https://example.com
  curl -so /dev/null -w 'dns=%{time_namelookup}\n' https://example.com.
```
`dig` *không* dùng `search` mặc định, nên sẽ không thấy hiện tượng; dùng `curl`, `getent hosts`, hoặc `dig +search`.
