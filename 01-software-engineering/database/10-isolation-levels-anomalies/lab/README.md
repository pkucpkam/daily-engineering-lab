# DB-10 · Lab — Isolation Levels & Anomalies

> **Mục tiêu:** sau lab này bạn *nhìn thấy tận mắt* trên PostgreSQL thật: (1) `READ_UNCOMMITTED` tự nâng thành `READ COMMITTED` (Dirty Read = `0`), (2) Non-Repeatable Read & Phantom Read xảy ra ở `READ COMMITTED` nhưng bị **Snapshot Isolation của `REPEATABLE READ` chặn cả hai**, và (3) cùng một bài toán cộng tiền `+100` & `+200` trên số dư `1000`, `READ COMMITTED` bị mất tiền (`1200`), `REPEATABLE READ` báo **`SQLSTATE 40001`**, còn **`FOR UPDATE`** và **Atomic SQL (`EPQ`)** bảo toàn đúng **`1300`**.
> **Thời lượng:** ~30 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |
| Docker + Compose *(tùy chọn cho `psql`)* | 24+ | `docker compose version` |

> Chạy tự động và offline trên Windows / Linux / macOS qua `EmbeddedPostgres` (`PostgreSQL 14.15`). Tùy chọn chạy tương tác với `psql` bằng `docker-compose.yml` (port `5441`) và `scripts/anomalies-demo.sql`.

## 1. Cấu trúc

```text
lab/
├── README.md
├── docker-compose.yml                                    # PostgreSQL 16 (port 5441)
├── pom.xml                                               # Java 21 + embedded-postgres 2.1.0 + pgjdbc + JUnit 5
├── scripts/
│   └── anomalies-demo.sql                                # Script thực hành 2 cửa sổ psql
├── solutions/
│   └── IsolationPatternFixes.java                        # Bảng đánh giá an toàn các pattern cập nhật theo mức isolation
└── src/
    ├── main/java/com/lab/db/
    │   ├── IsolationAnomaliesLab.java                    # Tái hiện đa luồng với CountDownLatch & ExecutorService
    │   └── IsolationLabRunner.java                       # Runner chạy trọn 7 scenario (Dirty, RC, RR, RMW, FOR UPDATE, EPQ)
    └── test/java/com/lab/db/
        └── IsolationLabTest.java                         # Assert đầy đủ tất cả anomaly & mã lỗi SQLSTATE 40001
```

## 2. Chạy

```powershell
# PowerShell — tại thư mục lab/
mvn -o -B verify exec:java
java .\solutions\IsolationPatternFixes.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dirty Read & Non-Repeatable / Phantom Read (`[1]`, `[2a]`, `[2b]`)
- **Làm gì:** Kiểm tra `writer` sửa `1000 -> 9999` chưa commit khi `reader` chạy ở `READ_UNCOMMITTED` (`[1]`). Sau đó chạy kịch bản Session B vừa sửa dòng `1` (`1000 -> 2000`) vừa chèn dòng `5` (`'PENDING'`) và commit trong khi Session A mở dưới `READ COMMITTED` (`[2a]`) vs `REPEATABLE READ` (`[2b]`).
- **Dự đoán trước khi chạy** *(ghi vào `my-notes.md`)*: Ở `REPEATABLE READ` (`[2b]`), `secondCount` có bị Phantom Read thành `4` không?

### Bước 2 — Tái hiện Lost Update và 3 cách giải quyết (`[3a]`..`[3d]`)
- **Làm gì:** Hai thread đồng thời cộng `+100` và `+200` vào số dư `1000` qua 4 cấu hình:
  - `[3a]` App Read-Modify-Write dưới `READ COMMITTED`
  - `[3b]` App Read-Modify-Write dưới `REPEATABLE READ`
  - `[3c]` `READ COMMITTED` + `SELECT ... FOR UPDATE`
  - `[3d]` `READ COMMITTED` + `UPDATE iso_contracts SET amount = amount + 200` (Atomic SQL / EPQ)
- **Dự đoán trước khi chạy:** Giữa `[3a]..[3d]`, kịch bản nào ra `1200`, kịch bản nào bắn lỗi `40001`, và kịch bản nào ra đúng `1300`?

## 4. Kết quả của bạn

| Scenario | Kết quả đọc / Giá trị cuối | `tx2SqlState` | Kết luận |
| :--- | :--- | :---: | :--- |
| `[1]` `READ_UNCOMMITTED` | | — | |
| `[2a]` `READ COMMITTED` (`first -> second`) | | — | |
| `[2b]` `REPEATABLE READ` (`first -> second`) | | — | |
| `[3a]` RMW `@ READ COMMITTED` | | | |
| `[3b]` RMW `@ REPEATABLE READ` | | | |
| `[3c]` `FOR UPDATE` `@ READ COMMITTED` | | | |
| `[3d]` Atomic SQL `@ READ COMMITTED` (`EPQ`) | | — | |

> **Số tham khảo thực đo của người soạn** *(Windows + JDK 21.0.10 + EmbeddedPostgres PostgreSQL 14.15, `mvn -o -B verify exec:java`)*:
> - `IsolationLabTest`: `Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` (`8.359 s`)
> - `[1]` `READ_UNCOMMITTED`: `observed=1000` (PG nâng thành `READ COMMITTED`, **không Dirty Read**)
> - `[2a]` `READ COMMITTED`: `firstRead=1000, secondRead=2000, firstCount=3, secondCount=4`
> - `[2b]` `REPEATABLE READ`: **`firstRead=1000, secondRead=1000, firstCount=3, secondCount=3`**
> - `[3a]` RMW `@ READ COMMITTED`: **`finalAmount=1200, tx2SqlState=OK`** (**mất `+100`!**)
> - `[3b]` RMW `@ REPEATABLE READ`: **`finalAmount=1100, tx2SqlState=40001`** (`could not serialize access due to concurrent update`)
> - `[3c]` `FOR UPDATE` `@ READ COMMITTED`: **`finalAmount=1300, tx2SqlState=OK`**
> - `[3d]` Atomic SQL `@ READ COMMITTED` (`EPQ`): **`finalAmount=1300`**

## 5. Giải thích kết quả

- Giải thích cơ chế Snapshot Isolation, First-Committer-Wins (`40001`), và `EvalPlanQual` (`EPQ`) nằm tại [README §3](../README.md#3-cơ-chế-bên-trong-trọng-tâm-của-bài).

## 6. Biến thể để tự khám phá

1. Giải bài **E6** trong [exercises.md](../exercises.md): kiểm chứng `EPQ` trả về `0 rows updated` khi `WHERE status = 'PENDING'` không còn khớp sau lock.
2. Giải bài **E7**: hiện thực thêm test Optimistic Lock dùng cột `version` với vòng lặp retry.

## 7. Dọn dẹp

```powershell
mvn clean
```

```bash
# Nếu dùng Docker Compose:
docker compose down -v
```
