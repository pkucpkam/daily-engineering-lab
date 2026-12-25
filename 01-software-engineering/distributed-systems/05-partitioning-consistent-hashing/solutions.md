# DIST-05 · Đáp án — Partitioning & Consistent hashing

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

5 → A(10). 12 → B(30). 30 → B(30) (bằng thì tính là gặp). 50 → A(60). 95 → vòng lại A(10). Bỏ B: 12 và 30 → C(45). Các khóa khác không đổi. Khoảng 61–80 (nếu có khóa) chuyển sang A.
</details>

### E2
<details><summary>Xem đáp án</summary>

`% N`: 10/11 ≈ 91% khóa đổi chỗ; hit ≈ `0,96 × 0,09 ≈ 8,7%`; miss ≈ 45.600/s: DB chết. Consistent: 1/11 ≈ 9%; hit ≈ 87,3%; miss ≈ 6.400/s: vẫn vượt 4.000 trong lúc đầu! Cần thêm: làm ấm node mới, tăng dần trọng số, single-flight. Bình thường miss là 2.000/s.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Range theo ngày: xóa bằng drop partition; chấp nhận ghi dồn, hoặc ghép thêm hash. (b) Hash. (c) Ghép: hash theo phòng, sắp theo thời gian. (d) Không chia: chép cho mọi node.
</details>

### E4
<details><summary>Xem đáp án</summary>

`country`: ít giá trị, lệch nặng. `UUIDv4`: đều, nhưng không gom được truy vấn nào; locality của index kém. `auto_increment` + range: ghi dồn cuối. `tenant_id` lệch: khách 60% cần chia tiếp `(tenant_id, …)` hoặc cụm riêng. `order_status`: vài giá trị, và bản ghi *đổi* khóa khi đổi trạng thái, phải di chuyển.
</details>

### E5
<details><summary>Xem đáp án</summary>

Kỳ vọng: V=1 lệch rất lớn (max/trung bình có thể > 2); V=100 khoảng 1,1–1,3; V=1.000 dưới 1,1. Thêm node vào cụm N: di chuyển khoảng 1/(N+1). Nếu thấy khóa chuyển giữa hai node *cũ*, cài đặt sai: chỉ được chuyển *về node mới*.
</details>

### E6
<details><summary>Xem đáp án</summary>

Duyệt tiếp theo chiều vòng, thêm vào `LinkedHashSet` cho tới đủ 3 hoặc đi hết vòng. Thực tế còn yêu cầu ba *rack/AZ* khác nhau. Ít hơn 3 node vật lý thì trả ít hơn, đừng lặp vô hạn.
</details>

### E7
<details><summary>Xem đáp án</summary>

`get` = khóa gốc + tổng 16 mảnh, luôn luôn. Chuyển: bật cờ "nóng" cho id đó; từ lúc ấy `increment` ghi vào mảnh. Khóa gốc giữ nguyên giá trị cũ, không cần dời. Vì `get` luôn cộng cả hai nên instance chưa nhận cờ vẫn đúng. **Sai phổ biến:** chép giá trị gốc sang mảnh rồi xóa: mất các lượt tăng xen giữa.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Dữ liệu đều (104%, 101%), chỉ *truy cập* lệch vì một khóa. Một khóa luôn thuộc một node; thêm node hay điểm ảo chỉ chia lại các khóa *khác*.
2. (i) Cache tại chỗ trong app, TTL 5–10 s: 200 instance × 0,2 lần/giây = 40 QPS; cũ tối đa 10 s; vài dòng code. **Chọn cách này.** (ii) Nhân bản khóa: `config:global#0..15`, đọc ngẫu nhiên, ghi cả 16; mỗi khóa khoảng 2.900 QPS; ghi không nguyên tử. (iii) Đẩy cấu hình qua pub/sub: mới gần như ngay, nhiều công hơn.
   Sau (i): node-7 còn khoảng 14.500 QPS, ngang trung bình.
3. Mỗi lần đổi vòng là một phần khóa di chuyển: miss tăng, băng thông chép dữ liệu, rủi ro, và mất thời gian chẩn đoán.
4. QPS theo node (max/trung bình), top khóa theo node, tách "lệch dữ liệu" khỏi "lệch truy cập".
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. 7/8 = 87,5%.
2. Vài điểm ngẫu nhiên chia vòng không đều; và khi node chết cần rải tải cho nhiều node.
3. Dễ hiểu, dễ di chuyển từng phần, bảng ánh xạ nhỏ, điều khiển được bằng tay.
4. Một khóa băm ra một giá trị. Tách khóa; cache tại chỗ.
5. Local: đọc hỏi mọi node. Global: ghi hai nơi, trễ.
</details>
