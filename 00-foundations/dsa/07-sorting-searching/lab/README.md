# DSA-07 · Lab — Sorting & Binary search thực dụng

> **Mục tiêu:** đối chiếu tốc độ và tính **stability** giữa **TimSort** (`List.sort` / `Arrays.sort(Object[])`) vs **Dual-Pivot Quicksort** (`Arrays.sort(int[])`) trên dữ liệu ngẫu nhiên & gần sắp xếp, nắm vững **`lowerBound` / `upperBound` / Binary Search on Answer**, và thực nghiệm **External K-Way Merge Sort** sắp xếp file `300.000` dòng khi RAM bị giới hạn chỉ giữ tối đa `25.000` dòng mỗi lần!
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
│   ├── main/java/lab/dsa/sorting/
│   │   ├── ExternalMergeSorter.java               # External K-Way Merge Sort (chunk + Min-Heap size K)
│   │   ├── BinarySearchVariants.java              # lowerBound, upperBound, Binary Search on Answer
│   │   ├── StabilityAndSortDemo.java              # TimSort stability & Dual-Pivot vs TimSort benchmark
│   │   └── SortSearchLabRunner.java               # Runner thực nghiệm
│   └── test/java/lab/dsa/sorting/
│       └── SortSearchLabTest.java                 # JUnit 5 kiểm chứng
└── solutions/
    └── TimSortContractPitfallSolution.java        # Lời giải E7: tái hiện & sửa TimSort contract error
```

## 2. Chạy

Từ thư mục `lab/`:
```powershell
mvn -o -B verify
mvn -o -B compile exec:java
```

## 3. Các bước thí nghiệm

### Bước 1 — Dự đoán và chạy Benchmark Sort + External Merge Sort
- **Dự đoán trước khi chạy** (ghi vào `my-notes.md`):
  1. Với `300.000` phần tử **ngẫu nhiên**, `Dual-Pivot Quicksort (int[])` hay `TimSort (Integer[])` nhanh hơn? Thế còn với dữ liệu **gần sắp xếp (nearly-sorted)**?
  2. Trong `ExternalMergeSorter` khi trộn `300.000` dòng với `maxRecordsInMemory = 25.000`, Pha 1 tạo ra bao nhiêu chunk files, và ở Pha 2 `PriorityQueue` giữ tối đa bao nhiêu phần tử cùng lúc?
- Làm gì: chạy `mvn -o -B verify` và `mvn -o -B compile exec:java`.

### Bước 2 — Tái hiện lỗi TimSort Contract (E7)
```powershell
java solutions\TimSortContractPitfallSolution.java
```

## 4. Kết quả tham khảo khi chạy

> **Output thực tế trên máy soạn** *(Windows 11 Home · Intel Core i5-11400H 6C/12T · 15.8 GB RAM · JDK 21.0.10, ngày 2026-11-28)*:
> - `mvn -o -B verify`: **3/3 tests pass**, 0 failures, 0 errors (`0.334 s`).
> - Phần `[1]` TimSort Stability & Benchmark (`300.000` phần tử, sau warmup):
>   - `Stable sort by priority`: `[TaskItem[id=102, HIGH, 2], TaskItem[id=104, HIGH, 4], TaskItem[id=101, LOW, 1], TaskItem[id=103, LOW, 3]]` (giữ nguyên thứ tự `2->4` và `1->3`).
>   - `Random 300k`: Dual-Pivot Quicksort (`int[]`) = **`75 ms`** | TimSort (`Integer[]`) = **`261 ms`**.
>   - `Nearly-sorted 300k`: Dual-Pivot Quicksort (`int[]`) = **`5 ms`** | TimSort (`Integer[]`) = **`1 ms`**.
> - Phần `[2]` Binary Search Variants:
>   - `[10,20,20,20,35,50]` target=`20` $\to$ `lowerBound=1, upperBound=4, count=3`.
>   - `minBatchCapacityForDeadline(weights 1..10, 5 batches)` $\to$ `minCapacity=15`.
> - Phần `[3]` External K-Way Merge Sort (`300.000` dòng, `maxInMemory=25.000`):
>   - `Sorted 300,000 records across 12 chunks (maxInMemory=25,000) in 289 ms | verifiedSorted=true`.
> - `TimSortContractPitfallSolution.java`: `Caught TimSort contract error: Comparison method violates its general contract!`.

## 5. Giải thích kết quả
- Trên mảng ngẫu nhiên, `int[]` (Dual-Pivot Quicksort) không phải dereference object pointer và chạy in-place nên nhanh hơn `Integer[]` (`75 ms` vs `261 ms`); nhưng trên dữ liệu gần sắp xếp, TimSort phát hiện các natural runs nên kết thúc chỉ trong **`1 ms`** (chi tiết tại [README §3](../README.md)).
- `ExternalMergeSorter` chỉ giữ tối đa `25.000` phần tử lúc chia chunk và `12` cursor trong Min-Heap lúc trộn — mở rộng tuyến tính sang file hàng chục GB!

## 6. Dọn dẹp
```powershell
mvn -o -B -q clean
```

