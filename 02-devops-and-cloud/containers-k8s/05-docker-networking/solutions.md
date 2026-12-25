# CTR-05 · Đáp án — Docker networking

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Không: localhost là chính `api`. (b) Không: 5433 chỉ tồn tại trên host. (c) **Được.** (d) Không: host không dùng DNS của Docker. (e) **Được.** (f) Không: phải là `api:8080`. (g) **Được**, vì publish vào `0.0.0.0`; đây có thể là điều bạn không muốn.
</details>

### E2
<details><summary>Xem đáp án</summary>

Unknown host: khác network, sai tên, hoặc bridge mặc định. Refused: sai cổng, app chưa lên, app nghe `127.0.0.1`. Timed out: tường lửa hoặc không có đường. Treo khi tải lớn: MTU.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) bridge riêng. (b) overlay. (c) `none`, hoặc network `internal` nếu cần nói chuyện với DB. (d) `host`. (e) macvlan.
</details>

### E4
<details><summary>Xem đáp án</summary>

Trình duyệt → `lo` của host:9090 → DNAT (hoặc docker-proxy) → bridge → veth → `api:8080`. Rồi `api` hỏi DNS `127.0.0.11` → IP của `db` → veth → bridge → veth → `db:5432`, **không NAT**. NAT chỉ ở chặng vào từ host và chặng ra internet.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi 1: `web` trỏ `localhost` → lộ ở bước 3 (refused) → dùng tên service. Lỗi 2: `api` nghe `127.0.0.1` → bước 4, `ss -ltn` hiện `127.0.0.1:8080` → nghe `0.0.0.0`. Lỗi 3: `cache` ở network khác → bước 2, unknown host → thêm network. Thứ tự gặp có thể khác vì lỗi này che lỗi kia.
</details>

### E6
<details><summary>Xem đáp án</summary>

`front`: proxy, web, api. `data` (internal): api, db, redis. `metrics`: prometheus + web + api + redis-exporter + postgres-exporter. Prometheus không vào `data`; exporter đứng ở cả hai mạng và là cầu nối *duy nhất*, chỉ lộ số liệu.

Kiểm chứng: `api → db:5432` được; `prometheus → api:8080` được; `prometheus → db:5432` hỏng (unknown host); `db → 1.1.1.1:443` hỏng.
</details>

### E7
<details><summary>Xem đáp án</summary>

Network ngoài `shop-public`; chỉ `shop.api` và `billing.api` tham gia, `db` của cả hai ở network mặc định riêng. Đặt alias `shop-api` cho rõ. **Sai phổ biến:** cho *mọi* service vào network chung; tên `db` trả hai IP và connection pool chia đôi sang DB của dự án khác.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Bắt tay TCP dùng gói nhỏ nên `nc` báo open. Server gửi chứng chỉ TLS trong gói đầy (tới 1.500 byte), không lọt qua đường hầm 1.380 và cờ *Don't Fragment* đang bật. Đáng lẽ router trả ICMP "fragmentation needed" để bên gửi hạ kích thước (Path MTU Discovery); ICMP bị chặn ở đâu đó thì gói biến mất im lặng: *PMTU black hole*.
2. Host biết card `tun0` có MTU 1.380 nên quảng bá MSS phù hợp ngay từ SYN. Container thấy `eth0` MTU 1.500 nên quảng bá MSS 1.460.
3. Dải `172.18.0.0/16` của Docker trùng với mạng công ty: route của bridge cụ thể hơn, gói tới 172.18.5.20 đi vào bridge.
4. Trong compose: `networks.default.driver_opts: { com.docker.network.driver.mtu: "1380" }` (hoặc `"mtu": 1380` trong `daemon.json` cho bridge mặc định). Trong `daemon.json`: `"default-address-pools": [{"base":"10.201.0.0/16","size":24}]`, rồi tạo lại network.
5. `ping -M do -s 1472 partner.example` (1472 + 28 = 1500) hỏng; `-s 1352` (= 1380) được.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Chính container đó. Trong Pod: mọi container cùng Pod.
2. 5433 là cổng trên host; trong network vẫn là 5432.
3. Không ai nghe / gói bị bỏ / không phân giải được tên.
4. Docker xử lý ở bảng nat/FORWARD trước luật INPUT của ufw.
5. Nối container ở nhiều máy. Kết nối được, dữ liệu lớn treo.
</details>
