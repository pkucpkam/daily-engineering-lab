# ARCH-14 · Đáp án — Xử lý theo lô và đối soát

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

Chunk đang làm là dòng 457.001–458.000, chưa commit. Đã lưu 457.000 dòng.

- **Cùng transaction:** checkpoint = 457.000. Còn 543.000 dòng. Đúng.
- **Checkpoint trước:** checkpoint = 458.000. Còn 542.000 dòng, **mất** 1.000.
- **Dữ liệu trước, checkpoint sau:** chết *trong* transaction thì checkpoint = 457.000, vẫn đúng. Chỉ **trùng** khi chết đúng ở khe giữa hai lần commit. Khe rất hẹp nên test không thấy, production thì sớm muộn sẽ gặp.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) Không. Ghi bút toán có khóa duy nhất, số dư là tổng bút toán. (b) Có. (c) Có. (d) Không, và không thu hồi được: ghi `sms_outbox` có khóa `(contract, ngày, loại)`, gửi kèm mã chống trùng nếu nhà mạng hỗ trợ; nếu không, chấp nhận hiếm khi trùng. (e) Có, *nếu* ghi ra file tạm rồi đổi tên; ghi thẳng thì người đọc có thể thấy nửa file.
</details>

### E3
<details><summary>Xem đáp án</summary>

Deadlock: retry. Ngày sinh sai: skip và ghi lại. Thiếu tỷ giá: **dừng**; mọi dòng đều sẽ sai, skip là bỏ hết. Hết connection: retry ngắn, vẫn thế thì dừng. File trống: dừng và hỏi; "0 dòng, thành công" là kiểu hỏng tệ nhất, trừ khi nghiệp vụ xác nhận có ngày không phát sinh.
</details>

### E4
<details><summary>Xem đáp án</summary>

Một instance, ba execution (FAILED, FAILED, COMPLETED). Lần bấm cuối bị từ chối với `JobInstanceAlreadyCompleteException`, không có dòng nào được ghi.
</details>

### E5
<details><summary>Xem đáp án</summary>

0; 90 rồi 100; 110; 50; 100; 50 rồi 100; 100; 200; 97 (thiếu 13, 14, 77); job FAILED khi có 6 dòng hỏng với hạn mức 5.

Trùng 41–50: đơn vị commit là cả chunk. Dữ liệu của 41–50 đã commit, checkpoint vẫn là 40, nên lần sau làm lại *cả chunk*. Con số 45 chỉ xác định chunk nào.
</details>

### E6
<details><summary>Xem đáp án</summary>

Chạy lại chunk 41–50 gặp khóa đã có nên không thêm dòng. Kết quả đúng dù checkpoint sai chỗ, dù chạy hai lần với timestamp khác nhau. Hai test đối soát trùng cũng phải đổi mong đợi thành rỗng.

Vẫn nên có checkpoint, vì **hiệu năng**: thiếu nó, chết ở 99% là làm lại 99%. Phân vai: khóa duy nhất cho *tính đúng*, checkpoint cho *tốc độ*. Khi hai thứ mâu thuẫn, tin khóa.

Lưu ý khác biệt: `ON CONFLICT DO NOTHING` giữ kết quả cũ, `MERGE` ghi đè. Nếu số tiền tính lại có thể khác (số dư đã đổi), hãy hỏi nghiệp vụ muốn giữ lần nào.
</details>

### E7
<details><summary>Xem đáp án</summary>

```sql
SELECT coalesce(p.gateway_id, g.gateway_id) AS gateway_id,
       CASE WHEN g.gateway_id IS NULL THEN 'ONLY_OURS'
            WHEN p.gateway_id IS NULL THEN 'ONLY_GATEWAY'
            WHEN p.amount <> g.amount THEN 'AMOUNT'
            ELSE 'STATUS' END AS kind,
       p.amount AS ours, g.amount AS theirs
FROM (SELECT * FROM payment WHERE paid_date = :day) p
FULL OUTER JOIN (SELECT * FROM gateway_file WHERE file_date = :day) g USING (gateway_id)
WHERE g.gateway_id IS NULL OR p.gateway_id IS NULL
   OR p.amount <> g.amount OR p.status <> g.status;
```

- **Chỉ ở cổng:** khách đã trả, mình timeout nên không ghi. Nặng nhất: cập nhật đơn hoặc hoàn tiền.
- **Chỉ ở mình:** ghi thành công trước khi có xác nhận, hoặc giao dịch sát nửa đêm nằm ở file hôm sau. Chờ một ngày rồi mới kết luận.
- **Lệch tiền:** phí, làm tròn, hoàn một phần.
- **Lệch trạng thái:** thiếu webhook. Hỏi lại cổng theo mã.

Lọc ngày phải nằm trong subquery. Đặt ở `WHERE` ngoài cùng sẽ biến FULL JOIN thành INNER JOIN và giấu đúng những dòng cần tìm. Đây là lỗi phổ biến nhất của câu đối soát.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** 3.000.000 × 4 = 12 triệu câu lệnh. Riêng mạng: 12.000.000 × 0,5 ms = 6.000 giây = **100 phút** trong tổng 340 phút (01:00–06:40). Phần còn lại là thực thi từng câu, 30.000 lần commit và xử lý trong app. Nút thắt là *một luồng làm tuần tự, chờ từng câu*; bằng chứng là CPU của DB chỉ 15%: DB đang rảnh.

(Con số 3 triệu là ở thời điểm ra đề; tháng 1 ít hơn.)

**2.** Tháng 6 chạy 340 phút, giới hạn 390 phút: còn 15%. Với 6%/tháng: 1,06² = 1,124; 1,06³ = 1,191. Vượt vào **tháng 9**. Thực tế có thể sớm hơn, vì từ tháng 1 (210 phút) tới tháng 6 thời gian tăng 62% trong khi 1,06⁵ chỉ là 34%: job đang chậm đi nhanh hơn dữ liệu, đáng tìm nguyên nhân (`OFFSET`? bloat? thiếu index?).

**3.**
| Thay đổi | Công sức | Ước tính |
| :--- | :--- | :--- |
| Nạp bảng lãi suất một lần vào bộ nhớ; ghi bằng JDBC batch; đọc cả chunk bằng một câu | thấp | từ 4 lượt đi về mỗi dòng xuống khoảng 3 lượt mỗi *chunk*: gần hết 100 phút mạng biến mất, phần thực thi cũng giảm. Có thể còn 1–2 giờ, phải đo |
| Chunk 100 → 1.000 | rất thấp | giảm 30.000 commit còn 3.000 |
| Chia 8 phần theo id | vừa | gần tuyến tính cho tới khi DB bận; đừng kỳ vọng đủ 8 lần |

Hoặc `INSERT … SELECT` theo từng khoảng id nếu công thức viết được bằng SQL: thường nhanh nhất.

**4.** (a) Deadlock hoặc chờ khóa khi hai phần đụng cùng dòng (tài khoản tổng). (b) Một phần chết, bảy phần xong: "job xong" phải nghĩa là *cả tám* xong. Thêm: cần 8 connection, dễ chiếm hết pool.

**5.** Trước đó: chạy bản mới ghi vào bảng `interest_shadow` vài đêm, so từng khóa với bản cũ, yêu cầu lệch = 0. Đêm chuyển: chụp số dư trước khi chạy; 01:00 chạy bản mới; đối soát ngay khi xong (số hợp đồng, tổng tiền, từng khóa). Tiêu chí quay lại: lệch khác 0, hoặc 03:00 chưa xong. Bản cũ cần 340 phút nên quay lại sau 01:50 là không kịp: phương án dự phòng phải là *xóa theo `business_date` rồi chạy lại bản mới đã sửa*, hoặc mở cửa với lãi ghi muộn và đã báo trước. Nói ra điều này là phần quan trọng nhất của câu trả lời.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Để hai việc cùng xảy ra hoặc cùng không. Checkpoint trước: mất một chunk. Checkpoint sau: trùng một chunk.
2. Làm xong trang 0 thì cả tập dồn lên một trang; OFFSET của trang 1 nhảy qua đúng phần vừa dồn lên. Cứ làm một trang, sót một trang.
3. Instance là *việc cần làm* (job + tham số định danh); execution là *một lần thử*. Thêm timestamp thì mỗi lần là việc mới: mất cả chạy tiếp lẫn chống trùng.
4. Retry lỗi tạm thời; skip lỗi của riêng một dòng, có hạn mức và ghi lại; dừng khi lỗi ảnh hưởng mọi dòng.
5. COMPLETED chỉ nói vòng lặp đã kết thúc; dòng bị skip hoặc bị bỏ sót không làm nó đỏ. So kết quả với nguồn theo từng khóa, hai chiều, bằng truy vấn không dùng bộ đếm của job.
</details>
