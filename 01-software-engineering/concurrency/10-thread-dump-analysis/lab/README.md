# CONC-10 · Lab — Đọc Thread dump

> **Mục tiêu:** Tự tay chụp **3 bản Thread Dump thật bằng `jcmd <pid> Thread.print`** cách nhau 400 ms từ một JVM giả lập sự cố hỗn hợp (cạn pool `Semaphore`/Hikari + `order-lock-owner` gây `BLOCKED` dây chuyền + `regex-cpu-spinner` `RUNNABLE`), và tự động truy vết ra **Lock Owner `<0x...>`** + **18 thread đứng hình qua 3 snapshot**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ (có `jcmd`) | `jcmd -h` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven độc lập (Java 21 + JUnit 5 + AssertJ)
├── src/
│   ├── main/java/com/lab/conc/
│   │   ├── StarvationIncidentSimulator.java       # JVM sự cố: 12 HTTP WAITING (Hikari) + 4 BLOCKED + 1 CPU spinner
│   │   ├── ThreadDumpAnalyzer.java                # Parser jcmd Thread.print + Lock Owner resolver + 3-dump diff
│   │   └── ThreadDumpLabRunner.java               # Chụp 3x jcmd Thread.print từ forked JVM & chạy chẩn đoán
│   └── test/java/com/lab/conc/
│       └── ThreadDumpLabTest.java                 # JUnit 5 kiểm chứng parser & 3-snapshot stuck detection
└── solutions/
    └── ThreadDumpTriageChecklist.java             # Lời giải E7: Script đọc nhanh state & lock culprit (áp dụng được cho cả JBoss Java 7)
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B exec:java

# Chạy công cụ Triage độc lập:
java .\solutions\ThreadDumpTriageChecklist.java
```

## 3. Các bước thí nghiệm

### Bước 1 — Chạy test parser (`ThreadDumpLabTest`)
- Đảm bảo **2/2 test pass** xác nhận `ThreadDumpAnalyzer` đếm chuẩn 4 trạng thái, nối chuẩn `waiting to lock <0x...>` tới `locked <0x...>` (`order-lock-owner`), và gắn cờ chính xác các thread đứng yên qua cả 3 snapshot.

### Bước 2 — Chụp & Đọc 3x `jcmd Thread.print` thật (`ThreadDumpLabRunner`)
- Kết quả tham chiếu trên máy lab (**Windows 11 · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10**):
  - Qua 3 mốc `t+0ms`, `t+400ms`, `t+800ms`:
    `states={RUNNABLE=9, BLOCKED=4, WAITING=13, TIMED_WAITING=5} | blocked=4 | hikariWaiters=14`
  - Truy vết Lock Owner:
    `payment-blocked-1..4 [BLOCKED] waiting to lock <0x00000007137ed7b8> -> held by 'order-lock-owner'`
  - Tương quan 3 snapshot: tìm ra đủ **18 thread đứng bất động** (`12` `http-nio` + `4` `payment-blocked` + `order-lock-owner` + `regex-cpu-spinner`).

### Bước 3 — Đối chiếu raw excerpt của `jcmd`
- Nhìn trực tiếp chuỗi stack `- parking to wait for <0x...> (a java.util.concurrent.Semaphore$FairSync)` ở `http-nio-8080-exec-1` so với `- locked <0x...>` của `order-lock-owner` (`TIMED_WAITING (sleeping)`).

### Bước 4 — Chạy Triage Script cho mẫu JBoss / Java 7 (`solutions/`)
- Chạy `java .\solutions\ThreadDumpTriageChecklist.java`:
  `Triage state summary: {WAITING=1, RUNNABLE=1, BLOCKED=1}`
  `Blocked culprit: 'http-executor-19' waits on <0x00000006c020b110> owned by 'batch-job-1'`

## 4. Tự kiểm tra trước khi chuyển bài
- [ ] Tìm được trong chưa đầy 10 giây Lock Owner `<0x...>` từ một thread `BLOCKED`.
- [ ] Giải thích được tại sao `200 WAITING trên HikariPool / JBoss Semaphore` chỉ là nạn nhân và biết cần tìm tiếp gì.
- [ ] Ghi nhớ quy trình chạy 3x `jcmd <pid> Thread.print` / `kill -3` **TRƯỚC KHI** restart production.
