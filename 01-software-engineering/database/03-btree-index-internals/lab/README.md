# DB-03 · Lab — B-tree index internals & Scan Modes

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* Metapage B+Tree (`bt_metap`), sự chuyển pha của PostgreSQL Planner qua 3 chế độ **Index Scan → Bitmap Heap Scan → Seq Scan** theo selectivity, và chứng minh tận mắt **`Heap Fetches` giảm từ `500` về `0`** trên `Index Only Scan` sau khi `VACUUM` cập nhật Visibility Map (`relallvisible`).
> **Thời lượng:** ~30 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn nếu muốn tự chạy `psql`)* | 24+ | `docker compose version` |

> **Chạy được hoàn toàn offline trên Windows / Linux / macOS:** Lab tích hợp `io.zonky.test:embedded-postgres` (`PostgreSQL 14.15` đã cache trong `~/.m2/repository` sau lần tải đầu), nên bạn có thể chạy thẳng `mvn -o -B verify exec:java` **không cần cài Docker hay PostgreSQL cục bộ**. File `docker-compose.yml` + `scripts/scan-transitions.sql` được cung cấp thêm cho ai muốn mở `psql` tương tác (`postgres:16-alpine`, port `5434`).

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5434) chạy độc lập với psql
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── scan-transitions.sql                              # Script SQL gốc cho psql / Docker
├── solutions/
│   └── BtreeScanDecisionGuide.java                       # Trình ước lượng quy tắc Scan Mode & Index-Only Scan
└── src/
    ├── main/java/com/lab/db/
    │   ├── BtreeInternalsLab.java                        # Dựng schema 60k rows, gọi pageinspect & EXPLAIN (ANALYZE, BUFFERS)
    │   └── BtreeLabRunner.java                           # Runner in ra 4 scenario + Visibility Map trước/sau VACUUM
    └── test/java/com/lab/db/
        └── BtreeLabTest.java                             # Test tự động assert Index/Bitmap/Seq Scan & Heap Fetches: 500 -> 0
```

## 2. Chạy

### Cách 1 — Chạy trực tiếp với Java + Embedded PostgreSQL (khuyên dùng)

```powershell
# PowerShell (hoặc bash): đứng tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\BtreeScanDecisionGuide.java
```

*(Nếu là lần đầu chạy trên máy mới chưa có cache Maven, bỏ cờ `-o` ở lần đầu tiên để Maven tải dependency.)*

### Cách 2 — Chạy qua Docker + `psql` (tùy chọn)

```bash
docker compose up -d
docker exec -it db-03-postgres psql -U lab -d btree_lab
```

## 3. Các bước thí nghiệm

### Bước 1 — Kiểm tra Metapage và chiều cao cây (`bt_metap`)
- **Làm gì:** [`BtreeInternalsLab.setupDataset`](./src/main/java/com/lab/db/BtreeInternalsLab.java) tạo bảng `events_btree (id BIGINT PRIMARY KEY, category INT, region INT, payload TEXT)` với `60,000` dòng (`category = 999` cho 10 dòng đầu, phần còn lại `g % 5`), đánh index `idx_events_category(category)`, rồi chạy `ANALYZE`. Sau đó gọi `bt_metap('idx_events_category')` + `page_header(...)`.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: Cây B+Tree cho `60,000` số `INT` có `treeLevel` là mấy? `1`, `3`, hay `16`?
- **Quan sát:** Dòng `[1] B+Tree Metapage ...` cho thấy `rootBlock`, `treeLevel`, `fastRoot`, `pageSize`.

### Bước 2 — Theo dõi chuyển pha theo Selectivity (`[2a]`, `[2b]`, `[2c]`)
- **Làm gì:** Cùng bảng `events_btree` (`60,000` rows, `984` pages), chạy `EXPLAIN (ANALYZE, BUFFERS)` lần lượt cho 3 query:
  - `[2a]` `WHERE id = 42` (`1 / 60,000` rows)
  - `[2b]` `WHERE category = 1` (`~20%` rows)
  - `[2c]` `WHERE category IN (1, 2, 3)` (`~60%` rows)
- **Dự đoán trước khi chạy:** Tại mốc `20%`, planner sẽ dùng `Index Scan`, `Bitmap Heap Scan`, hay bỏ hoàn toàn index sang `Seq Scan`? Tại sao?
- **Quan sát:** So sánh node Scan, số `Heap Blocks: exact`, `Rows Removed by Filter`, và `Buffers: shared hit / read`.

### Bước 3 — Chứng minh vai trò của Visibility Map trên `Index-Only Scan` (`[3a]` vs `[3b]`)
- **Làm gì:** Chạy cùng câu `SELECT COUNT(*) FROM events_btree WHERE id <= 500` **2 lần**:
  - `[3a]` Ngay sau khi `setupDataset` vừa `INSERT` xong (`conn` vẫn mở).
  - `[3b]` Sau khi đóng `conn` (giải phóng snapshot/session), mở `conn2` chạy `VACUUM (FREEZE) events_btree; ANALYZE events_btree;`.
- **Dự đoán trước khi chạy:** Trước `VACUUM`, `Index Only Scan` có `Heap Fetches = 0` hay `500`? Tại sao?
- **Quan sát:** Giá trị `relpages`, `relallvisible`, `row1_infomask`, `Heap Fetches`, và `Buffers: shared hit`.

## 4. Kết quả của bạn

| Bước / Thí nghiệm | Plan Node thực tế | `relallvisible / relpages` | `Heap Fetches` | `Buffers` | Latency (`actual time`) |
| :--- | :--- | :---: | :---: | :--- | ---: |
| `[2a] id = 42` (`1 row`) | | — | — | | |
| `[2b] category = 1` (`~20%`) | | — | — | | |
| `[2c] category IN (1,2,3)` (`~60%`) | | — | — | | |
| `[3a] COUNT(*)` trước `VACUUM` | | | | | |
| `[3b] COUNT(*)` sau `VACUUM` | | | | | |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)* — số latency trên máy bạn có thể khác đôi chút, quan trọng là **node plan, `relallvisible` và `Heap Fetches` khớp xu hướng**:
> - `BtreeLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`8.570 s`)
> - `[1]` Metapage (`60,000` rows): `rootBlock=3, treeLevel=1, fastRoot=3, pageSize=8192`
> - `[2a]` (`1` row): `Index Scan` · `Buffers: shared hit=6` · `0.029..0.030 ms`
> - `[2b]` (`11,998` rows ≈ `20%`): `Bitmap Index Scan` → `Bitmap Heap Scan` (`Heap Blocks: exact=984`) · `Buffers: shared hit=984 read=12` · `0.471..2.140 ms`
> - `[2c]` (`35,994` rows ≈ `60%`): `Seq Scan` (`Rows Removed by Filter: 24006`) · `Buffers: shared hit=984` · `0.015..7.221 ms`
> - `[3a]` Trước `VACUUM`: `relpages=984, relallvisible=0, row1_infomask=0x902` → `Index Only Scan` · **`Heap Fetches: 500`** · `Buffers: shared hit=12` · `0.065 ms` (Aggregate `0.087 ms`)
> - `[3b]` Sau `VACUUM (FREEZE)`: `relpages=984, relallvisible=984, row1_infomask=0xb02` → `Index Only Scan` · **`Heap Fetches: 0`** · `Buffers: shared hit=4` · `0.031 ms` (Aggregate `0.050 ms`)
> - `BtreeScanDecisionGuide.java`:
>   - `0.02% rows -> Index Scan (few random page lookups)`
>   - `4.00% rows -> Bitmap Index Scan + Bitmap Heap Scan (sorted physical page order)`
>   - `20.0% rows -> Seq Scan (cheaper sequential I/O than random index jumps!)`
>   - `COUNT(*) pre-VACUUM  -> Index-Only Scan with Heap Fetches > 0 (needs VACUUM for Visibility Map!)`
>   - `COUNT(*) post-VACUUM -> Index-Only Scan (Heap Fetches: 0 -> optimal!)`

## 5. Giải thích kết quả

- Tại sao `60,000` rows chỉ cần `treeLevel=1`? Vì page 8 KB chứa hàng trăm key/downlink và PostgreSQL 13+ bật mặc định deduplication cho key `category` lặp lại ([README §3.1](../README.md#31-cấu-trúc-btree-trong-postgresql-lehman-yao-nbtree)).
- Tại sao `20%` chọn `Bitmap` còn `60%` chuyển hẳn về `Seq Scan`? Ở `20%`, số page phải chạm gần như toàn bộ `984` blocks nên gom page theo bitmap + bỏ qua CPU filter 48k dòng thắng `Index Scan` nhảy ngẫu nhiên; tới `60%`, phần filter giảm đi không đủ bù chi phí quét thêm B-tree và dựng bitmap, nên `Seq Scan` thắng ([README §3.2](../README.md#32-index-scan-vs-bitmap-scan-vs-seq-scan)).
- Tại sao phải đóng `conn` trước khi `conn2` gọi `VACUUM`? Vì giữ transaction/snapshot cũ làm `OldestXmin` không tiến qua được `xmin` của `60,000` rows mới insert; sau khi đóng `conn` và chạy `VACUUM (FREEZE)`, toàn bộ `984/984` pages được bật `all-visible` trên `_vm` và hint bit nhảy từ `0x902` lên `0xb02` (`FROZEN`), xóa sạch `500` lượt `Heap Fetches` về `0` ([README §3.4](../README.md#34-index-only-scan--visibility-map-_vm)).

## 6. Biến thể để tự khám phá

1. Thực hiện bài **E6** trong [exercises.md](../exercises.md): giữ `BEGIN ISOLATION LEVEL REPEATABLE READ; SELECT COUNT(*) FROM events_btree;` mở trên connection 1 rồi chạy `VACUUM` trên connection 2 để tận mắt thấy `relallvisible` bị kẹt ở `0`.
2. Thực hiện bài **E7**: kiểm thử truy vấn trên cột `region` (`~1%`, `~5%`, `~30%`) và đổi `random_page_cost = 1.1` vs `4.0` để tìm đúng điểm gãy trên phần cứng SSD.
3. Chạy thử `SELECT * FROM bt_page_stats('idx_events_category', 3);` bằng `psql` (Docker Compose) để xem số lượng `live_items`, `dead_items`, `free_size`, và `btpo_level` bên trong root page.

## 7. Dọn dẹp

```powershell
# Xóa thư mục build target/
mvn clean
```

```bash
# Nếu đã bật Docker Compose:
docker compose down -v
```
