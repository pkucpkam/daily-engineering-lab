# Bộ thẻ ôn tập (Anki)

`daily-engineering-lab.txt` chứa mọi câu Self-check của các bài và câu hỏi tổng hợp của từng chủ đề, kèm đáp án. File được **sinh tự động**, đừng sửa tay: hãy sửa bài học rồi sinh lại.

## Nhập vào Anki

1. Cài [Anki](https://apps.ankiweb.net/) (miễn phí trên máy tính và Android).
2. **File → Import**, chọn `daily-engineering-lab.txt`. Dấu phân cách, bộ thẻ và nhãn đã khai báo sẵn trong file.
3. Kiểm tra ở màn hình nhập: loại ghi chú là **Basic**, cột 3 vào *Front*, cột 4 vào *Back*.
4. Trong **Browse**, chọn tất cả rồi **Suspend** (Ctrl+J). Nếu không, mọi thẻ sẽ đổ vào hàng chờ cùng lúc.

> ⚠️ Định dạng file đã được kiểm tra bằng script, nhưng chưa nhập thử trong Anki. Nếu cột lệch, chỉnh lại ở bước 3.

## Dùng hằng ngày

- Học xong bài nào thì mở thẻ bài đó: trong Browse tìm `tag:DB-10`, chọn hết, bấm Suspend lần nữa để bỏ treo.
- 5–10 phút mỗi ngày. **Nói câu trả lời thành tiếng trước khi lật thẻ**, rồi tự chấm nghiêm khắc.
- Đáp án là gợi ý ngắn. Trả lời khác lời nhưng đúng cơ chế thì tính là đúng.
- Một thẻ quên ba lần liên tiếp: đừng học thuộc nó, quay lại đọc mục đó trong bài.
- Thẻ hay nhất là thẻ **bạn tự viết** từ chỗ mình đoán sai ở lab. Để chúng trong bộ riêng.

## Sinh lại sau khi bài thay đổi

```bash
python tools/build_flashcards.py
```

Mỗi thẻ có mã cố định theo bài và số thứ tự câu (ví dụ `DB-10-3`), nên nhập lại chỉ cập nhật nội dung, giữ nguyên lịch ôn. Hệ quả: nên thêm câu hỏi mới vào **cuối** danh sách, đừng chèn vào giữa.

Nhãn dùng được: theo chủ đề (`DB`), theo bài (`DB-10`), theo giai đoạn (`Y1Q2`), và `tong-hop` cho câu hỏi cả chủ đề.
