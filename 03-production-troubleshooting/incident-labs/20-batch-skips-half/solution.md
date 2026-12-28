# INC-20 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
Job lật trang bằng `OFFSET` trên điều kiện `status = 'PENDING'`, và chính nó đổi trạng thái thành `DONE` sau mỗi trang. Tập kết quả co lại từ phía đầu, nên `OFFSET` nhảy qua đúng một trang chưa làm.

```text
Trước trang 0: [1–100][101–200][201–300]…   OFFSET 0   → làm 1–100
Trước trang 1: [101–200][201–300][301–400]… OFFSET 100 → bỏ 101–200, làm 201–300
Trước trang 2: [101–200][301–400][401–500]… OFFSET 200 → bỏ hai khối, làm 401–500
```

## 2. Bằng chứng
- `queries.txt`: các khối bị sót là 101–200, 301–400, 501–600…: xen kẽ, mỗi khối *đúng bằng cỡ trang*. Lỗi ngẫu nhiên hay lỗi dữ liệu không tạo ra hình này.
- Thời gian giảm một nửa: làm một nửa việc. **Nhanh bất thường cũng là triệu chứng.**
- Thay đổi 28/01 chuyển sang đọc theo trang.

## 3. Phép tính
Đêm có N dòng PENDING, trang P. Trang thứ k (từ 0) có dữ liệu khi N − k·P > k·P, tức k < N/(2P).

| Đêm | PENDING | Số trang | Xử lý |
| :--- | ---: | ---: | ---: |
| 1 | 1.000 | 5 | 500 |
| 2 | 500 | 3 (k < 2,5) | 300 |
| 3 | 200 | 1 | 100 |
| 4 | 100 | 1 | 100 |

Bài tự làm trong lab (950 dòng, trang 70): k < 6,79 nên có 7 trang, xử lý 490.

Khớp với log. Hệ quả: cứ mỗi đêm còn lại khoảng một nửa, nên "tự khỏi" sau vài đêm. Sự cố tự khỏi rất dễ bị đóng ticket mà không ai hiểu.

## 4. Vì sao không ai thấy trước?
- **Bản cũ** lấy danh sách id một lần rồi lặp, nên tập không đổi. Bản vá OOM đúng mục tiêu nhưng đổi *ngữ nghĩa đọc*.
- **Test 50 hợp đồng** nằm gọn trong một trang. Lỗi chỉ xuất hiện khi có từ hai trang trở lên. Test cho code phân trang phải có ít nhất ba trang.
- Job so `processed` với không gì cả. `errors=0` là thật: không có lỗi nào, chỉ có việc không được làm.

## 5. "Chạy bốn lần mỗi đêm"?
Không. Số lần cần thiết tăng theo log₂ của dữ liệu, nên sớm muộn sẽ thiếu. Nó cũng che dấu vết. Làm *cầm máu* cho đêm nay thì được, với điều kiện job lũy đẳng: chạy cho tới khi `count(PENDING) = 0`.

## 6. Sửa
[lab/fixed/InterestJob.java](./lab/fixed/InterestJob.java): keyset `id > :lastId`, và so `processed` với số đếm **trước khi chạy**, lệch thì ném lỗi.

Các cách khác:
- Luôn đọc `OFFSET 0` cho tới khi trống. Đúng, nhưng nếu một dòng lỗi và ở lại `PENDING` thì job lặp vô hạn trên nó.
- Chốt danh sách id vào bảng tạm lúc bắt đầu. Tốt khi trong lúc chạy có dòng mới chen vào.

**Sửa hậu quả:** lãi ghi muộn phải mang **ngày giá trị 31/01**, không phải ngày chạy. Hỏi nghiệp vụ: trong ba ngày đó có khách nào tất toán không? Với họ phải chi trả bù.

## 7. Phòng ngừa
- Đối soát ngay sau job: hợp đồng đủ điều kiện mà không có bút toán của ngày 31/01 phải bằng 0.
- Cảnh báo khi thời gian chạy hoặc `processed` lệch quá 20% so với trung bình.
- Quy tắc review: thấy `OFFSET` hoặc `Pageable` trong một vòng lặp có `UPDATE` thì dừng lại hỏi. `JpaPagingItemReader` của Spring Batch có cùng bẫy.

## 8. Kiến thức liên quan
[ARCH-14 · Xử lý theo lô](../../../01-software-engineering/backend-architecture/14-batch-reconciliation/README.md) · [DB-05 · Composite index](../../../01-software-engineering/database/05-composite-covering-index/README.md)
</details>
