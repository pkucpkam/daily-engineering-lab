# DSA-05 · Lab — Graph, BFS, DFS, Topological sort

> **Mục tiêu:** thực nghiệm thuật toán Kahn (Topological Sort kèm các Wave build song song), bắt chính xác chuỗi **circular dependency** bằng DFS 3 màu (không báo nhầm trên DAG kim cương), và kiểm chứng **Wait-For Graph** + **`ThreadMXBean.findDeadlockedThreads()`** trên deadlock thật của JVM.
> **Thời lượng:** ~30 phút · **Cấp:** L2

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
│   ├── main/java/lab/dsa/graph/
│   │   ├── DirectedGraph.java                     # Adjacency List, BFS shortestPath, 3-color DFS cycle
│   │   ├── ModuleBuildPlanner.java                # Kahn Topological Sort + parallel waves + cycle trace
│   │   ├── WaitForDeadlockDetector.java           # Wait-For Graph & JVM ThreadMXBean deadlock demo
│   │   └── GraphLabRunner.java                    # Runner thực nghiệm
│   └── test/java/lab/dsa/graph/
│       └── GraphLabTest.java                      # JUnit 5 kiểm chứng
└── solutions/
    └── CriticalPathBuildEstimator.java            # Lời giải E8: Critical Path trên DAG module build
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và chạy Build Planner & Deadlock Detector
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Trong 7 module ở `GraphLabRunner`, những module nào chạy song song được ở Wave 2 và Wave 3?
  2. Khi cho `common-security` phụ thuộc ngược `order-service`, `ModuleBuildPlanner` in ra vòng lặp gồm những module nào?
  3. Tại sao `WaitForDeadlockDetector` dùng `ReentrantLock.lockInterruptibly()` thay vì `synchronized` để kiểm chứng `ThreadMXBean`?
- Làm gì: chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.

### Bước 2 — Chạy lời giải `CriticalPathBuildEstimator` (E8)
```powershell
java solutions\CriticalPathBuildEstimator.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **3/3 tests pass**, 0 failures, 0 errors (`0.155 s`).
> - Phần `[1]` Kahn Topological Sort:
>   ```text
>   Wave 1 (build song song): [common-model]
>   Wave 2 (build song song): [common-security, db-migration]
>   Wave 3 (build song song): [payment-service, inventory-service]
>   Wave 4 (build song song): [order-service]
>   Wave 5 (build song song): [api-gateway]
>   ```
> - Phần `[2]` Circular Dependency: `Build plan valid=false | Cycle detected: [common-security, payment-service, order-service, common-security]`.
> - Phần `[3]` Deadlock Detection:
>   - `DB Wait-For Graph cycle: [TX-101, TX-102, TX-103, TX-101]`
>   - `JVM ThreadMXBean.findDeadlockedThreads() count: 2`
> - `CriticalPathBuildEstimator.java`: `Min parallel build time = 48s | Critical path: [common-model, common-security, payment, order-service, api-gateway]`.

## 5. Giải thích kết quả
- Khi `inDegree` của các module cùng về `0` sau khi xong `common-model`, `common-security` và `db-migration` có thể build song song ngay ở Wave 2.
- `ThreadMXBean.findDeadlockedThreads()` phát hiện chính xác chu trình chờ giữa 2 thread đang kẹt `ReentrantLock`, và `lockInterruptibly()` cho phép ngắt dọn thread an toàn sau khi test xong (xem [README §3](../README.md)).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```

