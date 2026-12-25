# DIST-06 · Đáp án — Consensus & Raft

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

3 → đa số 2, chết 1. 5 → 3, chết 2. 6 → 4, chết 2 (như 5). Tách 3–2: phía 3. Tách 3–3: không phía nào.
</details>

### E2
<details><summary>Xem đáp án</summary>

So term của mục cuối trước, rồi độ dài. D (term 3, dài 5) mới nhất: nhận được mọi phiếu. A và E (term 3, dài 4) nhận phiếu của A, B, C, E: thắng được. B (term cuối 2) chỉ được B, C: 2 phiếu, không thắng. C: không.

Mục index 4 term 3 có ở A, D, E = 3/5; đã commit *nếu* leader term 3 đã đếm đa số trong term của mình. Ba mục đầu có ở cả năm node và chắc chắn sống sót.
</details>

### E3
<details><summary>Xem đáp án</summary>

1. Sai: có thể có hai node *nghĩ vậy*, khác term; chỉ một commit được. 2. Sai. 3. Sai: *không biết*; có thể đã hoặc sẽ commit. 4. Sai: cần đa số. 5. Sai: có thể trễ.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) PostgreSQL advisory lock hoặc bảng lease. (b) etcd/Consul, hoặc ConfigMap nếu đã ở Kubernetes. (c) Không phải etcd: DB. (d) Patroni + etcd (hoặc API của Kubernetes).
</details>

### E5
<details><summary>Xem đáp án</summary>

Giết leader: mất ghi khoảng một tới vài giây (election timeout mặc định 1 s cộng thời gian bầu). Giết follower: không gián đoạn. Mất hai node: ghi dừng *mãi* tới khi có lại một node; `get --consistency=s` vẫn trả lời.
</details>

### E6
<details><summary>Xem đáp án</summary>

Cố định: cả năm thành ứng viên gần cùng lúc, mỗi người bầu cho mình, lặp lại mãi. Ngẫu nhiên 150 ms biên: thường xong ở vòng đầu. Kết luận: biên ngẫu nhiên phải lớn hơn hẳn độ trễ mạng.
</details>

### E7
<details><summary>Xem đáp án</summary>

```sql
INSERT INTO leader(name, holder, epoch, expires_at) VALUES ('job', :me, 1, now() + interval '10 seconds')
ON CONFLICT (name) DO UPDATE
SET holder = excluded.holder, expires_at = excluded.expires_at,
    epoch = CASE WHEN leader.holder = excluded.holder THEN leader.epoch ELSE leader.epoch + 1 END
WHERE leader.holder = excluded.holder OR leader.expires_at < now()
RETURNING epoch;
```
Không có dòng trả về: người khác đang giữ. Gia hạn mỗi 3 giây; không gia hạn được trong 8 giây (theo đồng hồ *monotonic* của mình) thì tự dừng trước khi hết hạn. Một chỗ chưa kín: cùng holder tự giành lại sau khi lease hết hạn thì epoch không tăng. Nếu trong lúc đó không ai khác giữ thì vẫn an toàn.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Leader phải fsync và gửi heartbeat đều; đĩa treo 1,8 giây > election timeout 1 giây → follower tưởng leader chết → bầu lại. Leader mới cũng ở đĩa đó. Lặp.
2. Trước: 3 thành viên, đa số 2. Sau `member add`: **4** thành viên, đa số **3**, nhưng node-4 chưa bật và node-2 chập chờn → chỉ 2 node khỏe.
3. kubelet và container chạy độc lập với etcd; kube-proxy giữ luật mạng hiện có. Không hoạt động: tạo/xóa pod, deploy, autoscale, thay pod chết, cập nhật endpoint.
4. Dừng job sao lưu để đĩa hồi. Bật etcd node-4 đúng cấu hình (`initial-cluster-state=existing`), hoặc chờ node-2 khỏe lại để đủ 3/4. Có đa số rồi thì `member remove` node thừa. Không lấy lại được: khôi phục từ snapshot, `--force-new-cluster` là biện pháp cuối, có thể mất dữ liệu.
5. Đĩa riêng SSD cho etcd; alert fsync p99 > 10 ms; quy trình "xóa trước, thêm sau", hoặc thêm node dạng **learner** (không tính vào đa số cho tới khi bắt kịp); snapshot hằng ngày + diễn tập.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Tổng hai đa số lớn hơn số node. Bảo vệ mục đã commit khi đổi leader.
2. Ghi treo; đọc phải kiểm tra lại với đa số, nếu không có thể cũ; nối lại thì hạ xuống, bỏ mục chưa commit.
3. Phân biệt nhiệm kỳ, làm leader cũ lộ ra.
4. Cùng chịu một lỗi, thêm một máy có thể hỏng.
5. Không thể vừa an toàn vừa chắc chắn kết thúc trong hệ bất đồng bộ có lỗi. Raft hy sinh việc chắc chắn kết thúc.
</details>
