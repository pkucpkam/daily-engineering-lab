# AI-05 · Đáp án — Hybrid search

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) BM25. (b) Vector. (c) BM25. (d) Vector đa ngôn ngữ. (e) Cả hai; một từ kỹ thuật hiếm thì BM25 rất tốt.
</details>

### E2
<details><summary>Xem đáp án</summary>

idf(kafka) = ln(1 + 20,5/80,5) ≈ 0,227; idf(tombstone) = ln(1 + 98,5/2,5) ≈ 3,70. Độ dài bằng trung bình nên hệ số = `tf×2,2/(tf+1,2)`: tf 1 → 1; 2 → 1,375; 10 → 1,964.
X = 0,227×1,964 + 3,70×1 ≈ 4,14. Y = 0,227×1 + 3,70×1,375 ≈ 5,31. **Y** thắng: từ hiếm quyết định.
</details>

### E3
<details><summary>Xem đáp án</summary>

k=60: A = 1/61+1/63 = 0,03227; C = 1/63+1/61 = 0,03227 (hòa); B = 1/62 và E = 1/62 (hòa, 0,01613); D = F = 1/64. k=1: A = C = 1/2 + 1/4 = 0,75; B = E = 1/3. Thứ tự giống nhau ở đây, nhưng với k nhỏ, một hạng 1 đơn lẻ (0,5) có thể thắng hai hạng trung bình (hạng 4 và 4: 0,4); với k=60 thì ngược lại. Hòa: cần quy tắc phụ ổn định.
</details>

### E4
<details><summary>Xem đáp án</summary>

Lộ tài liệu chi nhánh khác qua nhánh từ khóa; 5 ứng viên quá ít; cộng hai thang điểm khác nhau nên BM25 át; cosine nhiều model dồn quanh 0,8 nên gần như không phân biệt; tài liệu thiếu ở một nhánh được tính 0 hay null?
</details>

### E5
<details><summary>Xem đáp án</summary>

Tùy phiên bản repo. Mẫu thường gặp: BM25 thua khi từ của câu hỏi ("sập", "chết") xuất hiện nhiều bài; so khớp mờ thua khi câu ngắn hoặc nhiều hư từ. In top 3 kèm từ đóng góp điểm nhiều nhất để giải thích.
</details>

### E6
<details><summary>Xem đáp án</summary>

Thiếu `unaccent` ở một phía → không dấu không ra. `mật khẩu` với `plainto_tsquery` là AND hai từ, khớp cả "khẩu trang … bí mật". `max.poll.interval.ms` thường được nhận là một token loại host, nên gõ `max.poll` không ra: dùng `pg_trgm` cho chuỗi con.
</details>

### E7
<details><summary>Xem đáp án</summary>

Luật mẫu: có `\d{3,}` hoặc `[A-Z]+-\d+` hoặc `a.b.c` → mã, trọng số từ khóa 3; ≤ 3 từ → 1,5; còn lại 1. Điều quan trọng là chia đôi bộ câu hỏi: chỉnh và đo trên cùng tập luôn "cải thiện".
</details>

### E8
<details><summary>Xem đáp án</summary>

1. `plainto_tsquery` nối AND 14 từ; cấu hình `english` không xử lý tiếng Việt và xóa nhầm một số từ trùng stopword tiếng Anh ("to", "do", "an").
2. Khi có kết quả: đúng hạng 1 ở 24/27 = 89%.
3. Tính: hạng 1 một nhánh = 1/61 = 0,0164. Tài liệu chỉ có ở nhánh vector hạng 1 cũng 0,0164, hạng 2 thấp hơn. Vậy tài liệu đúng phải đứng **ít nhất đồng hạng 1–2**, chắc chắn trong top 5, trừ khi ≥ 4 tài liệu khác có ở *cả hai* nhánh (điểm ≥ 1/110×2 = 0,018). Với câu mà từ khóa trả ít dòng, khó có 4 tài liệu như vậy ở *cả 9 câu*. → Nghi lỗi cài đặt: `JOIN` thay vì `FULL JOIN` (tài liệu chỉ có ở một nhánh bị loại), id chunk không khớp giữa hai nhánh, hoặc `coalesce` thiếu làm điểm thành `NULL` và `ORDER BY … DESC` xếp lệch. hybrid = vector đúng từng câu (0,78 = 0,78) càng củng cố giả thuyết này.
4. Sửa join, test bằng dữ liệu 3 dòng. Đổi sang `simple` + `unaccent` + OR. Đo lại từng nhánh riêng, rồi gộp.
5. Vector đúng 78; cộng 9 câu chỉ từ khóa đúng → ≥ 0,87; phần của 73 câu được mở khóa có thể thêm vài câu nữa. Vector sai 22 câu nên trần cuối cùng là 22 câu đó được cứu bao nhiêu.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Vector: mã, tên riêng. BM25: đồng nghĩa, khác ngôn ngữ.
2. Khác thang; một bên át.
3. 1/62 + 1/65 = 0,0315; 1/61 + 1/100 = 0,0264. Cặp (2, 5) thắng.
4. Khi nhánh kia yếu và đưa rác có vẻ đồng thuận.
5. Nối AND mọi từ.
</details>
