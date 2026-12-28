# INC-20 · Lab

> ✅ Đã chạy ngày 28/12/2026 (JDK 21, Windows 11). Không cần DB: bảng được mô phỏng bằng `TreeMap`, câu SQL tương ứng ghi trong comment.

```bash
java -Dstdout.encoding=UTF-8 InterestJob.java          # tái hiện
java -Dstdout.encoding=UTF-8 fixed/InterestJob.java    # chỉ chạy sau khi tự sửa xong
```

**Tự làm:** sửa `run()` để đêm 1 xử lý đủ 1.000. Rồi đổi số hợp đồng thành 950 và cỡ trang thành 70: vẫn phải đủ. Bản lỗi với hai số đó xử lý bao nhiêu? Tính trước khi chạy.
