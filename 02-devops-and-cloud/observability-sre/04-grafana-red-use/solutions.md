# OBS-04 · Đáp án — RED, USE và dashboard

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

USE; RED; RED (+lag); USE; RED từ phía gọi; USE.
</details>

### E2
<details><summary>Xem đáp án</summary>

U; S; U (100%); S; U; S.
</details>

### E3
<details><summary>Xem đáp án</summary>

Tỉ lệ thành công, p99 + SLO, phiên bản theo thời gian, pending.
</details>

### E4
<details><summary>Xem đáp án</summary>

Đáng nghi: có thể đang trả lỗi nhanh hoặc trả rỗng. Xem tỉ lệ lỗi, kích thước phản hồi, số đơn mỗi phút.
</details>

### E5
<details><summary>Xem đáp án</summary>

Lỗi hay gặp: JSON xuất từ giao diện chứa `uid` datasource ngẫu nhiên → "datasource not found".
</details>

### E6
<details><summary>Xem đáp án</summary>

Tomcat: `tomcat_threads_busy_threads / tomcat_threads_config_max_threads` (cần bật `server.tomcat.mbeanregistry.enabled`); saturation: `tomcat_connections_current_connections` so với số thread. Heap saturation: tỉ lệ `jvm_gc_pause_seconds_sum`.
</details>

### E7
<details><summary>Xem đáp án</summary>

Trước khi xóa: xuất JSON vào git một thư mục lưu trữ; rẻ và làm người ta bớt sợ xóa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Pending của Hikari; p99 của từng phụ thuộc.
2. fraud-check chậm → giao dịch giữ kết nối suốt 7,9 giây → 10 kết nối chỉ phục vụ ~1,3 request/giây → mọi request *khác* chờ pool → p99 toàn service. DB nhàn vì không có truy vấn nào.
3. (1) tỉ lệ thành công / SLO [khách]; (2) p50/p99 + ngưỡng + mốc deploy [khi nào, vừa đổi gì]; (3) rps theo outcome [khi nào]; (4) p99 theo endpoint [ở đâu]; (5) p99 và lỗi của phụ thuộc [do ai]; (6) pending pool + thread bận [do ai/vì sao].
4. CPU, DB nhàn + latency cao = đang *chờ* thứ gì đó. Loại ngay được giả thuyết quá tải tính toán.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ảnh hưởng, từ khi nào, vừa đổi gì, ở đâu, do mình hay phụ thuộc.
2. Khách; máy.
3. Đang dùng bao nhiêu; bao nhiêu đang phải chờ.
4. Review, dựng lại, giống nhau giữa môi trường.
5. Lỗi thường trả về nhanh hơn thành công.
</details>
