# CONC-01 · Lab — Java Memory Model & happens-before

> **Mục tiêu:** tận mắt chứng kiến **visibility bug** khi `while (!plainStop)` treo vô tận dưới JIT C2 và được khắc phục tức thì bằng `volatile`, kiểm chứng thí nghiệm **StoreLoad Reordering**, và thực hành các mẫu **Safe Publication**.
> **Thời lượng:** ~25 phút · **Cấp:** L2

## 0. Yêu cầu môi trường
| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21+ | `java -version` |
| Maven | 3.9+ | `mvn -v` |

## 1. Cấu trúc
```text
lab/
├── README.md
├── pom.xml                                        # Maven project độc lập, Java 21
├── src/
│   ├── main/java/lab/concurrency/jmm/
│   │   ├── VisibilityStopLoopDemo.java            # Tái hiện while (!plainStop) treo vs volatileStop
│   │   ├── ReorderingDemo.java                    # Thí nghiệm StoreLoad Reordering (x=1;r1=y vs y=1;r2=x)
│   │   ├── SafePublicationPatterns.java           # Safe DCL (volatile) & Holder Idiom
│   │   └── JmmLabRunner.java                      # Runner thực nghiệm
│   └── test/java/lab/concurrency/jmm/
│       └── JmmLabTest.java                        # JUnit 5 kiểm chứng
└── solutions/
    └── SafeConfigSnapshotPublisher.java           # Lời giải E7: Snapshot bất biến + volatile reference
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Tái hiện Visibility Bug & Đối chứng bằng `-Xint`
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Ở chế độ mặc định (JIT bật), `VisibilityStopLoopDemo plain` có thoát vòng `while (!plainStop)` sau khi `plainStop = true` không?
  2. Nếu chạy cùng đoạn code `plain` đó nhưng truyền thêm cờ **`-Xint`** (tắt JIT, chỉ thông dịch), kết quả có đổi thành `true` không? Tại sao?
- Làm gì:
  ```powershell
  mvn -o -B verify
  mvn -o -B compile exec:java
  java -Xint -cp target\classes lab.concurrency.jmm.VisibilityStopLoopDemo plain
  ```

### Bước 2 — Chạy lời giải `SafeConfigSnapshotPublisher` (E7)
```powershell
java solutions\SafeConfigSnapshotPublisher.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **3/3 tests pass**, 0 failures, 0 errors (`1.057 s`).
> - Phần `[1]` Visibility Bug (`while (!stop)` dưới JIT mặc định):
>   - `Non-volatile stop`: **`PLAIN_STOP_EXITED=false`** (treo kẹt không thoát sau `350 ms` chờ!)
>   - `Volatile stop`: **`VOLATILE_STOP_EXITED=true`** (thoát ngay lập tức!)
> - Phần `[2]` StoreLoad Reordering (`CyclicBarrier`, `20.000` runs):
>   - `Plain int`: `0` / `20.000` · `Volatile int`: `0` / `10.000` *(do `CyclicBarrier` dùng OS lock/park nên hai thread ít chạm đúng cửa sổ nanosecond Store Buffer như spin-loop `jcstress`)*.
> - Phần `[3]` Safe Publication: `SafeDCL=https://payments.internal (2000 ms) | Holder=ap-southeast-1`.
> - `SafeConfigSnapshotPublisher.java`: `Initial VIP rate: 80 | Reloaded VIP rate: 75 (version=2)`.

## 5. Giải thích kết quả
- Dưới trình biên dịch JIT C2, `while (!plainStop)` không có rào cản `happens-before` bị hoist ra ngoài thành vòng lặp vô tận trên thanh ghi CPU; chỉ cần gắn `volatile` là tạo cạnh *volatile write $\to$ volatile read*, triệt tiêu hoàn toàn bug visibility (xem [README §3](../README.md)).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```
