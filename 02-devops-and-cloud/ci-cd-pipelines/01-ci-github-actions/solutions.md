# CICD-01 · Đáp án — CI với GitHub Actions

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`3 + max(6, 4) + 2 = 11` phút. Đường găng là a → b → d; rút `b` có lợi nhất, nhưng chỉ tới khi `b` = 4, sau đó `c` thành găng. `b` hỏng: `d` bị bỏ qua (skipped), trừ khi có `if: always()`.
</details>

### E2
<details><summary>Xem đáp án</summary>

Cache: `~/.m2`, layer Docker, `node_modules` (thường cache thư mục của npm và chạy `npm ci`). Artifact: jar, báo cáo, SBOM. Kiểm tra: "nếu nó biến mất, kết quả có sai không?".
</details>

### E3
<details><summary>Xem đáp án</summary>

`build` không checkout; không chọn JDK 21; `test` không có `needs` và không có jar vì ổ đĩa riêng; `push` + `pull_request` chạy hai lần cho mỗi commit của PR trong cùng repo; không timeout, không `permissions`, không cache; `ubuntu-latest` tự đổi phiên bản.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) `0,9995⁵⁰⁰ ≈ 78%`. (b) Mỗi test chỉ đỏ khi hỏng hai lần: `0,0005² = 2,5e-7`; cả bộ `≈ 99,99%`. (c) Nó che race *thật* trong code: lỗi xảy ra 1/2.000 ở CI sẽ xảy ra vài trăm lần mỗi ngày ở production.
</details>

### E5
<details><summary>Xem đáp án</summary>

So hash: `sha256sum target/app.jar` trong job build, và `docker run --rm --entrypoint sha256sum <image> /app.jar`. Khác nhau thường vì Dockerfile đang chạy `mvn package` lần nữa. Với layered jar, so trước khi tách.
</details>

### E6
<details><summary>Xem đáp án</summary>

| Thay đổi | Tiết kiệm ước tính |
| :--- | ---: |
| Dùng chung một PostgreSQL cho 12 class: bỏ 11 × 12 s | ~2:10 |
| Cache Maven: 3:10 → ~0:20 | ~2:50 |
| Bỏ `sleep`, chờ theo điều kiện | ~1:20 |
| Image chép jar có sẵn, cache layer | ~1:00 |
| Unit test song song | ~0:45 |

Tổng khoảng 8 phút: 14 → 6. Thứ tự: cache (một dòng YAML) → image → `sleep` → container dùng chung → song song (rủi ro nhất vì làm lộ test phụ thuộc nhau).
</details>

### E7
<details><summary>Xem đáp án</summary>

`strategy: matrix: { run: [1,…,10] }` với `fail-fast: false`, mỗi job tải báo cáo XML lên; job cuối gom, tìm test vừa có `<failure>` vừa có lần đạt. Test cố ý: `assertTrue(ThreadLocalRandom.current().nextInt(5) != 0)`; 10 lần thì xác suất thấy cả hai kết quả là khoảng 89%.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Giả sử mỗi người 4 lần chạy mỗi ngày: `12 × 4 × 5 × 38 phút ≈ 152 giờ` chờ mỗi tuần; dù chỉ mất tập trung một phần ba cũng là hơn một người làm toàn thời gian.
2. `45% × 30% = 13,5%` đỏ thật; 31,5% đỏ oan. Khi hai trên ba lần đỏ là oan, bấm qua là hành vi hợp lý: *hệ thống* đang dạy họ.
3. Tuần 1: đo và cách ly 10 test flaky nhất; mục tiêu đỏ oan < 10%. Tuần 2: tốc độ (cache, container dùng chung); < 20 phút. Tuần 3: bật bắt buộc check xanh trước khi gộp, chỉ sau khi hai mục tiêu trên đạt. Tuần 4: sửa/xóa nhóm cách ly, dashboard; < 10 phút.
4. Main đỏ thì việc đầu tiên là sửa hoặc revert trong 15 phút; test flaky có chủ và hạn; không ai bấm chạy lại mà không ghi lý do.
5. Bật bắt buộc check trước khi hết flaky (mọi người tìm đường vòng); không có người chịu trách nhiệm; nhóm cách ly thành nghĩa địa.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Job: máy riêng, song song. Step: chung máy, tuần tự.
2. Artifact.
3. Người ta gom thay đổi để giảm số lần chờ.
4. `1 − 0,999³⁰⁰ ≈ 26%`.
5. Trigger đó chạy với secret và token ghi của repo gốc.
</details>
