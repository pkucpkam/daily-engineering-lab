# DSA-03 · Lab — Cây, BST, B-tree

> **Mục tiêu:** quan sát trực tiếp cách `SimpleBTree` tự tách node (split) khi đầy, thấy tận mắt sự suy thoái `height = 20.000` của BST thường khi nhận khóa tăng dần so với `height = 3` của B-tree, và kiểm chứng mô hình chiều cao `4` tầng của B+tree PostgreSQL trên `100 triệu` dòng.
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
│   ├── main/java/lab/dsa/trees/
│   │   ├── SimpleBTree.java                       # B-tree chuẩn CLRS (proactive split, prettyPrint)
│   │   ├── NaiveUnbalancedBst.java                # BST không cân bằng để tái hiện suy thoái O(N)
│   │   ├── TreeDepthModel.java                    # Tính fan-out & chiều cao B+tree PostgreSQL 8 KB
│   │   └── TreeLabRunner.java                     # Runner thực nghiệm 3 phần
│   └── test/java/lab/dsa/trees/
│       └── TreeLabTest.java                       # JUnit 5 kiểm chứng
└── solutions/
    └── MiniBPlusTree.java                         # Lời giải E8: B+tree có leaf linked-list rangeScan
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và kiểm chứng B-tree vs BST suy thoái
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Với `SimpleBTree(t = 2)` chèn lần lượt `{10, 20, 5, 6, 12, 30, 7, 17}`, những key nào sẽ bị đẩy lên `L0` (Root)?
  2. Khi nạp `20.000` khóa tăng dần `0..19999`, chiều cao của `NaiveUnbalancedBst` và `SimpleBTree(t = 64)` chênh nhau bao nhiêu?
  3. Với bảng `100 triệu` dòng khóa `BIGINT` trên PostgreSQL `8 KB` (`fillFactor = 70%`), B+tree cao mấy tầng?
- Làm gì: chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.

### Bước 2 — Chạy lời giải `MiniBPlusTree` (E8)
```powershell
java solutions\MiniBPlusTree.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **4/4 tests pass**, 0 failures, 0 errors.
> - Phần `[1]` (`SimpleBTree(t=2)`):
>   ```text
>   L0 [INT ] [10, 20]
>     L1 [LEAF] [5, 6, 7]
>     L1 [LEAF] [12, 17]
>     L1 [LEAF] [30]
>   Search 17 -> found=true, nodesVisited=2, height=2
>   ```
> - Phần `[2]` (`20.000` keys tăng dần):
>   - `Naive BST (sorted insert)`: `height=20000 | hops(last key)=20000 | insert=684.38 ms`
>   - `TreeMap (Red-Black Tree)`: `theoretical height<=28 | insert=16.29 ms`
>   - `SimpleBTree (t=64, max 127)`: `height=3 | nodesVisited(last key)=3 | totalNodes=317 | insert=14.69 ms`
> - Phần `[3]` (PostgreSQL `8 KB`, `100M` dòng `BIGINT`):
>   - `fillFactor=70% -> fanOut=237 | B+Tree height=4 tang | Red-Black depth=27..54 tang`
>   - `fillFactor=90% -> fanOut=305 | B+Tree height=4 tang | Red-Black depth=27..54 tang`
> - `MiniBPlusTree.java`: `Range [55..115]: [Entry[key=60, value=order-60], ..., Entry[key=110, value=order-110]]`.

## 5. Giải thích kết quả
- `NaiveUnbalancedBst` bị dồn hết sang nhánh phải (`height = 20000`), mất `20.000` bước nhảy cho phần tử cuối và `684.38 ms` chỉ để chèn `20.000` số.
- `SimpleBTree(t=64)` giữ tối đa `127` keys mỗi node nên chỉ cần **3 tầng (`totalNodes=317`)** cho `20.000` keys — chứng minh cơ chế fan-out giảm mạnh chiều cao cây (chi tiết tại [README §3](../README.md)).

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```

