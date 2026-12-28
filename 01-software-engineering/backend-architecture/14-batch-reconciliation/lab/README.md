# ARCH-14 · Lab — Giết job giữa chừng

> **Mục tiêu:** thấy điều gì mất, điều gì trùng khi job chết; và thấy một job "thành công" bỏ sót dữ liệu.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ✅ Đã chạy ngày 28/12/2026: 10/10 test xanh (JDK 21, Spring Boot 3.5.4, H2, Windows 11).

## 0. Yêu cầu môi trường
JDK 21, Maven 3.9+. Không cần Docker: dữ liệu nằm trong H2.

## 1. Cấu trúc
```text
lab/src/main/java/lab/architecture/batch/
├── HandmadeFeeJob.java          # chunk + checkpoint viết tay, có chế độ SAI
├── PendingContractReader.java   # OFFSET (sai) và keyset (đúng)
├── SpringFeeJobConfig.java      # cùng bài toán bằng Spring Batch
└── Reconciliation.java          # so kết quả với nguồn
lab/src/test/java/…/BatchTest.java
```
Bài toán: 100 hợp đồng, mỗi hợp đồng thu phí đúng một lần cho mỗi ngày nghiệp vụ. Bảng `fee` **cố ý thiếu** khóa duy nhất.

## 2. Chạy
```bash
mvn -B verify
```
Log có hai khối `ERROR` kèm stack trace: đó là hai test cố ý làm job thất bại.

## 3. Các bước thí nghiệm

### Bước 1 — Job viết tay
Đọc `HandmadeFeeJob.run`. Với ba test đầu, **ghi dự đoán** `count(*)` của bảng `fee`.

### Bước 2 — Lật trang
Vẽ ra giấy tập PENDING sau mỗi trang của `processWithOffset(10)`. Dự đoán tổng số dòng được xử lý. Đổi cỡ trang thành 100 rồi 30: kết quả thay đổi thế nào, vì sao?

### Bước 3 — Spring Batch
Chạy `springBatchRestartsFromTheFailedChunk`, rồi xem bảng `BATCH_STEP_EXECUTION`: `READ_COUNT`, `COMMIT_COUNT`, `STATUS` của hai lần chạy.

### Bước 4 — Thành công nhưng thiếu
Đọc `completedJobMayStillHaveSkippedRows`. Trong hệ của bạn, ai sẽ biết hợp đồng 13, 14, 77 bị bỏ qua?

## 4. Kết quả tham khảo

| Kịch bản | Số khoản phí (đúng là 100) |
| :--- | ---: |
| Một transaction lớn, chết ở 95 | 0 |
| Chunk 10, chết ở 95 | 90, chạy lại thành 100 |
| Checkpoint ngoài transaction, chết sau chunk 41–50 | **110** |
| OFFSET trên tập co lại | **50** dòng được xử lý |
| Keyset | 100 |
| Spring Batch, chết ở 57, chạy lại | 50, rồi 100 |
| Spring Batch, thêm timestamp vào tham số, chạy hai lần | **200** |
| Spring Batch, 3 dòng hỏng được skip | 97, trạng thái `COMPLETED` |

Kết quả không phụ thuộc tốc độ máy: "chết" được giả lập bằng exception ở một id cố định.

Bước 2, đổi cỡ trang: trang 100 cho 100 dòng (mọi thứ nằm trong một trang, **lỗi biến mất trong test nhỏ**); trang 30 cho 60 dòng.

## 5. Giải thích kết quả
README §3.2 (checkpoint), §3.4 (OFFSET), §3.5 (tham số định danh), §3.7 (đối soát).

## 6. Biến thể để tự khám phá
- E6: thêm khóa duy nhất, xem 110 và 200 biến thành 100.
- Thay `JdbcPagingItemReader` bằng `JpaPagingItemReader` trên điều kiện `status='PENDING'` và gặp lại bẫy OFFSET bên trong framework.

## 7. Dọn dẹp
Không cần.
