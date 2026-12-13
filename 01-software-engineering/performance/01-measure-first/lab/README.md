# PERF-01 · Lab — Điều tra một endpoint chậm theo checklist

> **Mục tiêu:** sau lab này bạn *thấy tận mắt* (1) avg mô tả một request không tồn tại (avg 2,84ms trong khi p50 = 0,04ms, p99 = 47ms); (2) phân rã theo giai đoạn chỉ ra thủ phạm thật (`loadCustomer` 98,5%), không phải "nghi phạm" (render 0,1%); (3) sửa đúng chỗ cắt avg 70 lần, sửa sai chỗ không đổi gì.
> **Thời lượng:** ~45 phút · **Cấp:** L2

## 0. Yêu cầu môi trường

| Công cụ | Phiên bản | Kiểm tra |
| :--- | :--- | :--- |
| JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` |

> Không cần Docker. Lời gọi customer-service được mô phỏng bằng `parkNanos(40ms)`; cache dùng **đồng hồ ảo** (mỗi request cách nhau 1ms) để tỉ lệ cache miss ổn định trên mọi máy. Trên Windows nếu tiếng Việt thành `?`, chạy `chcp 65001` trước.

## 1. Cấu trúc

```text
lab/
├── README.md
├── pom.xml                                       # HdrHistogram 2.2.2, JUnit 5, AssertJ
├── src/main/java/lab/performance/measure/
│   ├── OrderQuoteEndpoint.java                   # endpoint 4 giai đoạn: validate → loadCustomer → price → render
│   ├── StageTimer.java                           # tổng thời gian theo giai đoạn + HdrHistogram toàn request
│   └── MeasureFirstRunner.java                   # baseline / tối ưu render / sửa cache
├── src/test/java/lab/performance/measure/
│   └── MeasureFirstTest.java                     # 2 test
└── solutions/lab/performance/measure/solutions/
    └── PriceDominatesSolutionTest.java           # E7
```

## 2. Chạy

```bash
mvn -B verify                              # 3 test (~1,5 phút: có lời gọi downstream 40ms thật)
mvn -B -q -DskipTests verify exec:java     # 3 cấu hình × 10.000 request (~1 phút)
```

## 3. Các bước thí nghiệm — theo checklist README §5

### Bước 1 — Mục tiêu và baseline
- Tự đặt mục tiêu có số trong `my-notes.md` (ví dụ: *p99 < 5ms ở tải lab, không lỗi*).
- **Dự đoán trước khi chạy:** endpoint có 4 giai đoạn; team nghi render JSON (`String.format`). Bạn đoán avg, p50, p99 bao nhiêu? Giai đoạn nào chiếm nhiều thời gian nhất?
- Chạy, đọc khối `== baseline`. So avg với p50 và p99: avg nằm ở đâu so với hai "đỉnh"?

### Bước 2 — Phân rã
- Đọc dòng `thời gian theo giai đoạn`. Giai đoạn nào thống trị? Có khớp dự đoán không?
- Đọc dòng `gọi customer-service`: bao nhiêu % request phải gọi downstream? Nhân với 47ms — ra bao nhiêu ms trên mỗi request trung bình? So với avg.

### Bước 3 — Thử "nghi phạm" (renderFast)
- **Dự đoán bằng Amdahl** trước khi đọc kết quả: render chiếm p = ?, nhanh hơn s ≈ 5–10 lần → speedup tổng?
- Đọc khối `tối ưu render`.

### Bước 4 — Sửa đúng chỗ (TTL)
- Đọc `MeasureFirstRunner.BUGGY_TTL_MS`: TTL `3000` — người cấu hình tưởng là giây, code hiểu là ms.
- **Dự đoán:** sau khi sửa TTL thành 10 phút, avg/p99 bao nhiêu? Giai đoạn nào sẽ thống trị tiếp theo?
- Đọc khối `sửa cache`.

## 4. Kết quả của bạn

| Cấu hình | avg | p50 | p99 | max | % gọi downstream | giai đoạn lớn nhất |
| :--- | ---: | ---: | ---: | ---: | ---: | :--- |
| baseline | | | | | | |
| tối ưu render | | | | | | |
| sửa cache | | | | | | |

> Số tham khảo của người soạn (JDK 21.0.10, Windows 11, 10.000 request mỗi cấu hình):
>
> ```text
> == baseline
>    n=10000  avg=2.84ms  p50=0.04ms  p90=0.07ms  p99=47.39ms  p99.9=48.19ms  max=52.26ms
>    thời gian theo giai đoạn: validate 0.0%  loadCustomer 98.5%  price 1.5%  render 0.1%
>    gọi customer-service: 600 lần (6.0% request)
> == tối ưu render (nghi phạm)
>    n=10000  avg=2.83ms  p50=0.04ms  p90=0.09ms  p99=47.33ms  p99.9=48.22ms  max=54.66ms
>    thời gian theo giai đoạn: validate 0.0%  loadCustomer 98.5%  price 1.5%  render 0.0%
>    gọi customer-service: 600 lần (6.0% request)
> == sửa cache (TTL 10 phút)
>    n=10000  avg=0.04ms  p50=0.04ms  p90=0.05ms  p99=0.10ms  p99.9=0.15ms  max=0.75ms
>    thời gian theo giai đoạn: validate 0.1%  loadCustomer 0.2%  price 98.1%  render 1.6%
>    gọi customer-service: 0 lần (0.0% request)
> ```
>
> Lời gọi 40ms đo ra ~47ms vì `parkNanos` trên Windows có độ trễ đánh thức vài ms — cũng là một bài học: đồng hồ và bộ lập lịch của OS có độ phân giải riêng.

## 5. Giải thích kết quả

- **Avg nói dối:** 94% request trúng cache (~0,04ms), 6% trượt (~47ms). `avg ≈ 0,06 × 47 ≈ 2,8ms` — không request nào mất 2,8ms (README §3.3). p90 vẫn ở đỉnh nhanh, p99 ở đỉnh chậm.
- **Phân rã:** `loadCustomer` có p50 ≈ 0 nhưng chiếm 98,5% *tổng* thời gian vì 6% request trả giá 47ms. Tỉ trọng theo tổng chọn *chỗ* sửa; phân phối cho biết sửa *kiểu gì* — ở đây là giảm tỉ lệ miss, không phải làm code nhanh hơn (README §3.6).
- **Amdahl:** render p ≈ 0,001 → nhanh vô hạn cũng chỉ cứu 0,1%. Sửa TTL loại gần như toàn bộ 98,5% → avg giảm ~70 lần.
- **Vòng lặp tiếp theo:** sau khi sửa, `price` chiếm 98% — nếu mục tiêu đã đạt thì **dừng**; nếu chưa, đây là chỗ đo tiếp (bài E7).

## 6. Biến thể để tự khám phá

- Đổi `CUSTOMERS` thành 2.000 (nhiều khách hơn, mỗi khách quay lại thưa hơn): tỉ lệ miss với TTL lỗi là bao nhiêu? Với TTL 10 phút trong 10.000 request?
- Thêm "refresh-ahead": nếu entry còn < 20% TTL thì làm mới ở background — p99 thay đổi thế nào?
- Đo bằng `System.currentTimeMillis()` thay vì `nanoTime()` cho giai đoạn `price` — chuyện gì xảy ra với tỉ trọng?

## 7. Dọn dẹp

```bash
mvn -q clean
```
