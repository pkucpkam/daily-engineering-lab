# AI-04 · Đáp án — pgvector

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Có. (b) Không: khác toán tử. (c) Không: bọc trong biểu thức, giảm dần. (d) Không: lọc theo khoảng cách không dùng ANN; thêm `ORDER BY … LIMIT` rồi lọc ngoài. (e) Không: phải có `LIMIT`.
</details>

### E2
<details><summary>Xem đáp án</summary>

`800.000 × (4×1.024 + 8) ≈ 3,3 GB`; ~1,65 GB. Chỉ mục lưu bản sao vector cộng tới `2m` hàng xóm ở tầng 0 và phần tầng trên, cộng khoảng trống trong trang 8 KB.
</details>

### E3
<details><summary>Xem đáp án</summary>

~4 dòng; ~0,4 (thường là 0). Tenant 900 dòng: B-tree `tenant_id` rồi sắp exact, dưới vài ms, recall 100%.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Không chỉ mục, hoặc trong bộ nhớ app. (b) HNSW. (c) IVFFlat hoặc halfvec + HNSW; đo thời gian xây. (d) B-tree theo tenant, exact.
</details>

### E5
<details><summary>Xem đáp án</summary>

Hình dạng: recall tăng nhanh rồi phẳng, p95 tăng gần tuyến tính. Chọn ở "khuỷu": điểm mà gấp đôi `ef_search` chỉ thêm < 1% recall. Dữ liệu ngẫu nhiên đều là trường hợp *khó nhất* cho ANN; embedding thật có cụm nên recall tốt hơn.
</details>

### E6
<details><summary>Xem đáp án</summary>

Partial index: nhanh nhất, chỉ cho giá trị biết trước. Iterative scan: đủ dòng, độ trễ tăng khi bộ lọc hẹp, có trần `hnsw.max_scan_tuples`. Tăng `ef_search`: tạm được với bộ lọc rộng.
</details>

### E7
<details><summary>Xem đáp án</summary>

(1) Thêm cột `embedding_v2 vector(1024)` null được. (2) Ghi cả hai cột cho chunk mới. (3) Tính bù theo lô. (4) `CREATE INDEX CONCURRENTLY` cho v2. (5) Đo recall@5 trên bộ câu hỏi; so p95. (6) Chuyển đọc bằng cờ cho 5% rồi 100%. (7) Sau 2 tuần xóa v1. Quay lại: đổi cờ, vì v1 vẫn được ghi tới bước 7.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. IVFFlat 200 cụm: tháng 1: 1.000 dòng/cụm; tháng 6: 9.500 dòng/cụm → mỗi probe quét gấp 9,5 lần. Chỉ mục 7,8 GB > shared_buffers 4 GB và cạnh tranh phần cache còn lại của 16 GB: đọc đĩa. Recall giảm: tâm cụm tính từ dữ liệu tháng 1, dữ liệu mới phân bố khác; `probes=1` chỉ xem một cụm nên điểm gần ranh giới bị sót.
2. Hash tính cả footer có ngày. Loại footer trước khi hash. Bớt 30% churn mỗi đêm: ít dead tuple, ít tiền tính embedding.
3. (a) Đặt `probes` = 15 và đo (vài phút): recall lên, p95 cũng tăng. (b) Sửa hash. (c) Xây lại với lists ≈ 1.900 hoặc chuyển HNSW. (d) `halfvec`. (e) Thêm RAM.
4. HNSW: có, recall tốt hơn và không phụ thuộc tâm cụm cũ; cần chỉ mục nằm gọn trong RAM: ước lượng ≥ 8 GB với `vector`, khoảng một nửa phần vector nếu `halfvec`; máy 32 GB thoải mái. Xây bằng `CONCURRENTLY`, `maintenance_work_mem` lớn ngoài giờ.
5. Recall@10 so exact trên 100 truy vấn mẫu, p95, kích thước chỉ mục/RAM, tỉ lệ dead tuple, số chunk tính lại mỗi đêm.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Ít dòng, hoặc bộ lọc còn ít dòng.
2. Số ứng viên giữ khi tìm: càng nhiều càng đúng và chậm.
3. Tâm cụm lấy từ dữ liệu có sẵn.
4. Lọc sau khi lấy ứng viên; lọc trước, partial index, partition, iterative scan.
5. Một bên so với láng giềng thật trong không gian vector; bên kia so với đáp án đúng của câu hỏi.
</details>
