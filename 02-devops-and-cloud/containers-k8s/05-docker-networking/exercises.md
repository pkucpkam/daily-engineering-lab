# CTR-05 · Bài tập — Docker networking

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall
### E1. Có kết nối được không?
Compose: `api` (nghe 8080, publish `9090:8080`), `db` (PostgreSQL, publish `5433:5432`). Mỗi lời gọi chạy được không? (a) từ `api`: `localhost:5432`; (b) từ `api`: `db:5433`; (c) từ `api`: `db:5432`; (d) từ host: `db:5432`; (e) từ host: `localhost:5433`; (f) từ `db`: `api:9090`; (g) trình duyệt máy khác trong LAN: `IP-host:9090`.

### E2. Đọc lỗi
`UnknownHostException: db` · `Connection refused` · `connect timed out` · kết nối được nhưng treo khi tải file 5 MB. Mỗi lỗi nghi gì trước?

### E3. Chọn driver
(a) app + DB trên laptop; (b) cụm 3 máy Swarm; (c) job xử lý dữ liệu nhạy cảm không được gửi gì ra ngoài; (d) agent giám sát cần thấy mọi card mạng của host; (e) máy in cũ chỉ nhận kết nối từ IP trong LAN.

### E4. Đường đi của gói tin
Vẽ từng chặng: trình duyệt trên host → `localhost:9090` → `api` → `db`. Chỗ nào có NAT?

## 🟡 L2 — Apply
### E5. Ba lỗi cài sẵn
Làm [lab/](./lab/README.md): tìm và sửa ba lỗi mạng theo quy trình §5.
- [ ] Với mỗi lỗi: bước nào trong quy trình phát hiện ra, bằng chứng, cách sửa.

### E6. Chia vùng
Thiết kế network cho `proxy`, `web`, `api`, `db`, `redis`, `prometheus`. Prometheus phải lấy metric của mọi service nhưng không được chạm PostgreSQL. DB không được ra internet.
- [ ] Kiểm chứng bằng ≥ 4 lệnh `nc`: hai cái phải được, hai cái phải hỏng.

### E7. Hai dự án
Dự án `shop` và `billing` đều có service `db`. `billing` cần gọi API của `shop`. Nối chúng mà không lẫn DB.
- [ ] Chứng minh `getent hosts db` trong mỗi dự án chỉ ra đúng một IP.

## 🔴 L3 — Deep
### E8. Chỉ hỏng khi bật VPN
```text
Từ container api gọi https://partner.example:
  VPN tắt: ổn
  VPN bật: TLS handshake treo 60 s rồi timeout; `nc -vz partner 443` báo open
  Từ host, VPN bật: ổn
ip link (host): eth0 mtu 1500, tun0 mtu 1380 · trong container: eth0 mtu 1500
Ngoài ra: với VPN bật, máy nội bộ 172.18.5.20 không truy cập được từ host nữa
docker network ls: shop_default 172.18.0.0/16
```
1. Giải thích lỗi TLS: vì sao `nc` được mà handshake treo? 2. Vì sao chỉ container bị? 3. Lỗi thứ hai là gì? 4. Sửa cả hai, nêu cấu hình cụ thể. 5. Kiểm chứng giả thuyết MTU bằng một lệnh `ping`.
- [ ] Giải thích được vai trò của ICMP "fragmentation needed".

## 🏆 Challenge
Tự dựng một bridge với hai namespace bằng `ip netns`, `ip link add type veth`, `ip link add type bridge`, và cho chúng ping nhau, không dùng Docker.

---
➡️ Đáp án: [solutions.md](./solutions.md)
