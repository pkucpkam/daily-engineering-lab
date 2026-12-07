# DB-08 · Lab — MVCC: xmin, xmax, snapshot

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* một câu `UPDATE` tạo ra 2 phiên bản tuple vật lý `(t_xmin, t_xmax, t_ctid, t_infomask)` trên cùng heap page 0 qua `pageinspect`, quan sát sự khác biệt snapshot giữa `READ COMMITTED` và `REPEATABLE READ`, và tái hiện ngoại lệ `AccessShareLock` của reader chặn đứng `ALTER TABLE` (`AccessExclusiveLock`).
> **Thời lượng:** ~30 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn cho `psql`)* | 24+ | `docker compose version` |

> Chạy tự động và offline trên Windows / Linux / macOS qua `EmbeddedPostgres` (`PostgreSQL 14.15`) + extension `pageinspect`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5439) cho 2 cửa sổ psql
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── mvcc-sessions.sql                                 # Kịch bản 2 phiên psql soi heap_page_items
├── solutions/
│   └── MvccVisibilityDecoder.java                        # Bộ mô phỏng quy tắc kiểm tra visibility của tuple
└── src/
    ├── main/java/com/lab/db/
    │   ├── MvccSnapshotLab.java                          # Đọc heap_page_items, pg_current_snapshot(), pg_current_xact_id()
    │   └── MvccLabRunner.java                            # Runner 3 connections đồng thời + tái hiện DDL lock timeout
    └── test/java/com/lab/db/
        └── MvccLabTest.java                              # Assert 2 phiên bản vật lý, snapshot RC vs RR, DDL lock timeout
```

## 2. Chạy

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\MvccVisibilityDecoder.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chốt snapshot trước khi Writer sửa dữ liệu (`[1]`, `[2]`)
- **Làm gì:** Insert dòng `(1, 'Alice', 1000)` (`tXmin=735`), mở `readerRr` (`REPEATABLE READ`) và `readerRc` (`READ COMMITTED`) đọc trước giá trị `1000`. Tiếp đó `writer` (`xid=736`) chạy `UPDATE mvcc_accounts SET balance = 1500 WHERE id = 1` **nhưng chưa `COMMIT`**.
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: `heap_page_items` lúc này có mấy dòng, giá trị `t_xmax` của dòng 1 và `t_xmin` của dòng 2 là bao nhiêu? `readerRc` đọc lại có bị treo chờ `writer` không?
- **Quan sát:** Output `[2]` từ `inspectPageZero` và giá trị đọc được ở 2 reader.

### Bước 2 — Sau khi Writer `COMMIT` (`[3]`) & Bẫy DDL Lock (`[4]`)
- **Làm gì:** `writer.commit()`, cho cả `readerRc` và `readerRr` đọc lại số dư + kiểm tra `pg_current_snapshot()` và `infomaskHex`. Cuối cùng để `writer` chạy `ALTER TABLE ...` với `lock_timeout = '80ms'` trong khi `readerRr` vẫn đang giữ giao dịch.
- **Quan sát:** Sự đổi snapshot của `readerRc` (`1500`) vs giữ nguyên snapshot của `readerRr` (`1000`), sự đổi cờ hint bit `2 -> 102`, và lỗi `lock timeout` ở `[4]`.

## 4. Kết quả của bạn

| Thời điểm | `lp=1` (`xmin, xmax, ctid, infomask`) | `lp=2` (`xmin, xmax, infomask`) | `READ COMMITTED` sees | `REPEATABLE READ` sees |
| :--- | :--- | :--- | :---: | :---: |
| Ban đầu `[1]` | | — | `1000` | `1000` |
| Writer chưa commit `[2]` | | | | |
| Sau khi Writer commit `[3]` | | | | |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)*:
> - `MvccLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`7.523 s`)
> - `[1]` Ban đầu: `[lp=1, tXmin=735, tXmax=0, tCtid=(0,1), infomaskHex=802]`
> - `[2]` Writer (`xid=736`) UNCOMMITTED:
>   - `lp=1`: `tXmin=735, tXmax=736, tCtid=(0,2), infomaskHex=2`
>   - `lp=2`: `tXmin=736, tXmax=0, tCtid=(0,2), infomaskHex=2802`
>   - Cả 2 reader đọc ngay **`balance=1000`** (`snap=736:736:`, **không block!**)
> - `[3]` Writer COMMITS:
>   - `READ COMMITTED`: snapshot `736:736: -> 737:737:` → **`balance=1500`**
>   - `REPEATABLE READ`: giữ nguyên `736:736:` → **`balance=1000`**
>   - `lp=1` sau khi được reader đọc qua: `infomaskHex` chuyển `2 -> 102` (hint bit `HEAP_XMIN_COMMITTED`)
> - `[4]` DDL bị Reader (`AccessShareLock`) chặn: `ERROR: canceling statement due to lock timeout`

## 5. Giải thích kết quả

- Giải thích cơ chế in-heap tuple version, hint bit (`0x802 / 0x2 / 0x102 / 0x2802`), quy tắc chụp snapshot `READ COMMITTED` vs `REPEATABLE READ` và ngoại lệ DDL lock tại [README §3](../README.md#3-cơ-chế-bên-trong-trọng-tâm-của-bài).

## 6. Biến thể để tự khám phá

1. Giải bài **E6** trong [exercises.md](../exercises.md): thêm connection 3 để thấy `newSelect` cũng bị treo xếp hàng phía sau `ALTER TABLE` trong `pg_locks`.
2. Giải bài **E7**: `UPDATE` lặp 4 lần để xem chuỗi 5 dòng `lp=1 -> ... -> lp=5` trên heap page 0.

## 7. Dọn dẹp

```powershell
mvn clean
```

```bash
# Nếu dùng Docker Compose:
docker compose down -v
```
