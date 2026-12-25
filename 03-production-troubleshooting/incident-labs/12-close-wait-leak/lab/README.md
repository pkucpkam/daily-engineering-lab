# INC-12 · Lab

> **Thời lượng:** 30 phút · **Cấp:** L2 · Cần JDK 21, cổng 18080 trống.
> ✅ Đã chạy cả hai bản: Windows 11 · Intel Core i5-11400H 6C/12T · 15,8 GB RAM · JDK 21.0.10, ngày 2026-12-25.

```bash
java PartnerPolling.java 60000        # tham số: giữ tiến trình bao nhiêu ms sau khi xong
java fixed/PartnerPolling.java 60000  # chỉ mở sau khi điều tra
```
Đếm theo trạng thái:
```powershell
netstat -ano | findstr 18080 | ForEach-Object { ($_ -split '\s+')[4] } | Group-Object | Select Name,Count
```
```bash
ss -tan '( sport = :18080 or dport = :18080 )' | awk 'NR>1{print $1}' | sort | uniq -c
```

**Làm nó chết thật (Linux):** `ulimit -n 256; java PartnerPolling.java`. Dự đoán lần gọi thứ mấy bắt đầu lỗi, rồi xem log. Để ý: khi hết fd, lỗi hiện ở những chỗ *không liên quan*, như không mở được file log.

`TIME_WAIT` rất nhiều vì lab mở kết nối mới cho mỗi lần gọi. Không phải lỗi, nhưng là lý do nên dùng client có connection pool.
