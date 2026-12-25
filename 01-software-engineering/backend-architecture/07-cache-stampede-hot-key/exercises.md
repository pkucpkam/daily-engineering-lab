# ARCH-07 · Bài tập — Cache stampede, hot key, penetration, avalanche

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Tính cỡ sự cố
Một key có 3.000 req/s, nạp mất 400 ms, app chạy 12 instance, mỗi instance pool 20 connection.
1. Bao nhiêu request miss trong lúc nạp? Bao nhiêu query *chạy cùng lúc* tối đa? Phần còn lại ở đâu?
2. Có single-flight cục bộ thì DB nhận mấy query?
3. Tối ưu query xuống 40 ms mà không làm gì khác thì sao?

### E2. Chẩn đoán từ tín hiệu
Ghép mỗi tín hiệu với một trong bốn sự cố và nêu cách chữa đầu tiên:
1. Mỗi ngày 03:00, DB tăng tải trong 1 phút với hàng nghìn sản phẩm khác nhau.
2. `pg_stat_activity` có 80 dòng cùng một câu, cùng tham số.
3. Tỉ lệ 404 từ 0,1% lên 40%; id trong log tăng dần đều.
4. DB rảnh, một trong 6 node Redis 100% CPU, `SLOWLOG` trống.

### E3. Đúng hay sai, giải thích
1. Bloom filter có thể khiến khách không xem được sản phẩm có thật.
2. TTL jitter chống được stampede trên một key.
3. Tăng TTL từ 1 phút lên 1 giờ làm stampede nhẹ đi mỗi lần xảy ra.
4. Khóa phân tán có TTL 5 giây, nạp mất 8 giây: dữ liệu trong cache có thể sai vĩnh viễn.

### E4. Kích thước Bloom filter
Có 50 triệu id. Tính bộ nhớ và số hàm băm cho tỉ lệ nhầm 1% và 0,1%. Mỗi giây có 10.000 request id lạ: mỗi phương án để lọt bao nhiêu xuống DB?

## 🟡 L2 — Apply

### E5. Viết và kiểm thử `SingleFlight`
**Làm từng bước:** (1) viết test trước: 50 thread cùng gọi `load("k")`, loader ngủ 100 ms và đếm số lần chạy; (2) dùng `CountDownLatch` cho 50 thread xuất phát cùng lúc; (3) viết code; (4) thêm test loader ném lỗi.
- [ ] Loader chạy đúng 1 lần; 50 thread nhận cùng giá trị.
- [ ] Loader lỗi: mọi thread nhận lỗi, và lần gọi *sau đó* chạy lại loader.
- [ ] Xóa thử dòng `finally`: test nào đỏ?

<details><summary>💡 Hint</summary>Nếu loader chạy 2–3 lần, kiểm tra xem bạn dùng `get` rồi `put` hay `putIfAbsent`.</details>

### E6. Hạn mềm
Thiết kế lớp `SoftTtlCache`: value lưu `{data, softExpireAt}`, TTL Redis = 5 lần hạn mềm. Quá hạn mềm thì trả bản cũ và nạp ở nền.
- [ ] Vẽ sơ đồ cho ba trường hợp: còn hạn mềm, quá hạn mềm, quá hạn cứng.
- [ ] 100 request cùng gặp key quá hạn mềm chỉ sinh 1 lần nạp nền.
- [ ] Trả lời: nạp nền thất bại liên tục thì khách thấy gì, trong bao lâu? Metric nào báo cho bạn biết?

### E7. Tự viết Bloom filter
Viết `BloomFilter` với `BitSet`, tính `m` và `k` từ `n` và `p`. Thêm 100.000 chuỗi, kiểm tra 100.000 chuỗi *khác*.
- [ ] Không có báo thiếu nào.
- [ ] Tỉ lệ báo nhầm đo được nằm gần `p` đã chọn.
- [ ] Thêm gấp đôi số phần tử dự kiến: tỉ lệ nhầm thành bao nhiêu?

<details><summary>💡 Hint</summary>Không cần k hàm băm khác nhau: lấy hai số băm h1, h2 rồi dùng `h1 + i*h2` cho i = 0..k-1 (Kirsch–Mitzenmacher). `String.hashCode()` đơn thuần phân bố chưa đủ tốt; trộn thêm hoặc dùng SHA-256 rồi cắt ra hai số.</details>

## 🔴 L3 — Deep

### E8. Sự cố mở bán 12:00
**Tình huống:** 12:00:00 mở bán. Số liệu:
```text
11:59  8.000 req/s, hit 99,8%, DB 16 query/s, p99 25 ms
12:00  30.000 req/s, hit 71%, DB pool 100% (240/240), p99 9 s
12:02  35.000 req/s (client tự retry), lỗi 62%
Redis: evicted_keys không đổi, CPU 35%
Log:   lúc 11:58 marketing bấm "Publish campaign" → job xóa key category:* (4.100 key) và home:*
Query: 58% là câu dựng trang chủ (650 ms), 40% là câu danh mục
```
**Yêu cầu:** (1) có mấy loại sự cố cùng lúc? bằng chứng cho từng loại; (2) vì sao không tự hồi; (3) ba hành động trong 10 phút, theo thứ tự; (4) thiết kế lại nút "Publish campaign".
- [ ] Phân tích có con số cho riêng trang chủ.
- [ ] Hành động đầu tiên làm *giảm tải*, không phải thêm tài nguyên.

## 🏆 Challenge
Thêm single-flight và jitter vào cache của Project 1, rồi viết script k6 chứng minh số query DB lúc key hết hạn.

---
➡️ Đáp án: [solutions.md](./solutions.md)
