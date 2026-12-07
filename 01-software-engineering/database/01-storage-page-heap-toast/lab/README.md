# DB-01 · Lab — Storage: page, heap tuple, TOAST

> **Mục tiêu:** Dùng extension **`pageinspect`** trên **PostgreSQL 14.15 thật** để soi trực tiếp tọa độ `ctid`, `t_xmin`, `t_xmax`, `t_infomask2` trước và sau `UPDATE`, chứng minh sự khác biệt **`0%` vs `100%` HOT Update** giữa `fillfactor = 100` và `fillfactor = 70`, và đo sự tách cột lớn sang bảng **TOAST**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| PostgreSQL | Chạy tự động qua **EmbeddedPostgres (`14.15`)** (kèm `docker-compose.yml` cho Docker PG 16) | Tự động khi chạy `mvn verify` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                  # Maven độc lập (Java 21 + EmbeddedPostgres + PG JDBC + JUnit 5)
├── docker-compose.yml                       # Tùy chọn chạy PostgreSQL 16 riêng để thực hành psql
├── scripts/
│   └── inspect-storage.sql                  # Script SQL pageinspect thực hành trực tiếp trên psql
├── src/
│   ├── main/java/com/lab/db/
│   │   ├── StoragePageLab.java              # pageinspect UPDATE versions + fillfactor HOT + TOAST query
│   │   └── StorageLabRunner.java            # Runner boot PostgreSQL thật & in báo cáo đo đạc
│   └── test/java/com/lab/db/
│       └── StorageLabTest.java              # JUnit 5 kiểm chứng ctid/xmax, HOT 100% ở ff=70, TOAST size
└── solutions/
    └── PgStorageInspector.java              # Lời giải E8: Mẫu kiểm tra page_header lower/upper/freeBytes
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy file lời giải E8 độc lập:
java .\solutions\PgStorageInspector.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test kiểm chứng (`StorageLabTest`)
- Đảm bảo **3/3 test pass** trên PostgreSQL 14.15 thật:
  - `UPDATE` giữ nguyên bản ghi `(0,1)`, gán `tXmax > 0`, đổi `tCtid -> (0,2)` và tạo `lp=2` (`tXmin` mới, `tXmax=0`).
  - `fillfactor=70` đạt `125 / 125` physical `HEAP_ONLY_TUPLE` (`0x8000`) lớn hơn hẳn `fillfactor=100`.
  - Dòng payload `38,400` ký tự giữ bảng chính đúng `8,192 bytes` (`1` trang), phần nặng nằm trong `pg_toast_*`.

### Bước 2 — Soi Tuple Header trước/sau `UPDATE` (`[1a]`, `[1b]`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H · PostgreSQL 14.15 · JDK 21.0.10**):
  - `[1a]` Trước `UPDATE`: `HeapItemView[lp=1, lpFlags=1, lpLen=40, tXmin=735, tXmax=0, tCtid=(0,1), tInfomask=2050, tInfomask2=3]`
  - `[1b]` Sau `UPDATE`:
    `lp=1: tXmin=735, tXmax=736, tCtid=(0,2), tInfomask=2, tInfomask2=16387` (`16384 = HEAP_HOT_UPDATED`)
    `lp=2: tXmin=736, tXmax=0, tCtid=(0,2), tInfomask=10242, tInfomask2=32771` (`32768 = HEAP_ONLY_TUPLE`)

### Bước 3 — Đo `fillfactor = 100` vs `70` và TOAST (`[2]`, `[3]`)
- `[2] HOT Update Impact (125 updates)`:
  - `fillfactor=100 -> HOT=0 | non-HOT(new page + index write)=125`
  - `fillfactor=70  -> HOT=125 | non-HOT(new page + index write)=0`
- `[3] TOAST`: `payloadChars=38,400 | mainHeapBytes=8,192 | toastBytes=81,920 | toastRel=pg_toast.pg_toast_16443`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Giải thích được tại sao `lp=1` vẫn tồn tại sau `UPDATE` và khi nào `VACUUM` mới dọn được nó.
- [ ] Giải thích được 2 bit cờ `16384` (`0x4000`) và `32768` (`0x8000`) trong `t_infomask2`.
- [ ] Tính nhẩm được ngưỡng dòng/trang và lý do bảng `INSERT-only` không cần chỉnh `fillfactor`.
