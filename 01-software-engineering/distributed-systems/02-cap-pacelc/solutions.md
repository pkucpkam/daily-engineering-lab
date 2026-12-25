# DIST-02 · Đáp án — CAP & PACELC

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

1. Sai: chỉ khi partition mới phải chọn C hay A, theo từng thao tác. 2. Sai/vô nghĩa: không có bản sao thì CAP không áp dụng. 3. Sai: A của CAP đòi *mọi* node sống phải trả lời. 4. Sai: đó là linearizability. 5. Sai: đó là phần ELC của PACELC.
</details>

### E2
<details><summary>Xem đáp án</summary>

CP: chỉ phía có đa số (hoặc có leader) bán; phía kia lỗi 20 đơn. AP: bán 40 cho 25 chiếc, thiếu 15, phải bồi thường. Ở giữa: **chia hạn mức trước** (escrow): mỗi kho được giao 12–13 chiếc, tự do bán trong phần của mình khi mất liên lạc. Không bán vượt, vẫn phục vụ; đổi lại một bên có thể hết trong khi bên kia còn.
</details>

### E3
<details><summary>Xem đáp án</summary>

(a) Vi phạm: đọc bắt đầu sau khi ghi kết thúc phải thấy mới. (b) Vi phạm: đã có người thấy bản mới thì người đọc sau không được thấy cũ. (c) Hợp lệ: điểm có hiệu lực nằm giữa 5 và 7.
</details>

### E4
<details><summary>Xem đáp án</summary>

Client ở A: leader + B = **30 ms**. Client ở C: đi tới A và về 80 ms + 30 ms chờ B = **110 ms**. Cần cả 3: 80 ms ở A, và một node chết là không ghi được.
</details>

### E5
<details><summary>Xem đáp án</summary>

Khi tách replica khỏi mạng: đọc từ replica *vẫn trả lời*, giá trị đứng yên (chọn A cho đọc). Ghi trên primary vẫn được (bất đồng bộ). Bật đồng bộ (`synchronous_standby_names`): lệnh COMMIT treo khi replica mất: chọn C.
</details>

### E6
<details><summary>Xem đáp án</summary>

Tham khảo §4.2. Dấu hiệu bảng tốt: cột "giá của sai lệch" có số tiền hoặc công sức cụ thể, không phải "nghiêm trọng".
</details>

### E7
<details><summary>Xem đáp án</summary>

Writer: sau khi COMMIT xong giá trị n, đặt `committed = n` (volatile). Reader: lưu `floor = committed` *trước* khi đọc; đọc được `v < floor` là vi phạm linearizability; `v < lastSeen` của chính reader là vi phạm monotonic. Lấy `floor` sau khi đọc sẽ báo oan.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. (a) Đọc rồi ghi là hai thao tác; quorum cho từng thao tác không làm chúng nguyên tử. (b) R+W>N không đủ cho linearizability ([DIST-03](../03-replication-models/README.md)). (c) "CP nên không bán vượt": CAP không nói gì về race giữa hai client. (d) LWW theo timestamp: hai lần ghi cùng giá trị, một lần mất.
2. Còn 1. t1: A đọc quorum = 1. t2: B đọc quorum = 1. t3: A ghi 0, đạt quorum. t4: B ghi 0, đạt quorum. Bán hai chiếc.
3. (i) Lightweight transaction: `UPDATE … SET qty = 0 WHERE id = ? IF qty = 1`: dùng Paxos, khoảng 4 vòng mạng, tranh chấp cao thì chậm. (ii) Tồn kho ở PostgreSQL, `UPDATE … WHERE qty >= 1`: một vòng, nhưng một primary. Cách khác: chia hạn mức theo vùng.
4. Phía 1 node: LWT và QUORUM đều không ghi được. Phía 2 node: hoạt động. PostgreSQL: phía có primary hoạt động.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Khi các bản sao mất liên lạc, hoặc một số node phải từ chối, hoặc chúng có thể trả lời khác nhau.
2. Partition không phải lựa chọn.
3. Đánh đổi độ trễ/nhất quán lúc bình thường, tức hầu hết thời gian.
4. T1 ghi x=1 và commit; sau đó T2 đọc x=0. Tương đương thứ tự T2, T1: serializable, nhưng sai thời gian thật.
5. Xem sản phẩm; trừ tiền.
</details>
