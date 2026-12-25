# DIST-09 · Đáp án — Consumer groups

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

6; 2-2-1-1; mỗi người 1; sáu người 1, ba người rảnh. Group khác độc lập, offset riêng: không ảnh hưởng (ngoài tải trên broker).
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) 100: làm lại 100–104. (b) 105 (nếu commit xong cho 104), hoặc 104. (c) 110: mất 105–109. (d) 100: commit xảy ra ở lần poll sau, nên làm lại.
</details>

### E3
<details><summary>Xem đáp án</summary>

`300 / 0,8 / 2 ≈ 187`. Giữ 500: `300 / 500 / 2 = 0,3 s`.
</details>

### E4
<details><summary>Xem đáp án</summary>

`1.200.000 / 200 = 6.000 s = 100 phút`. Gấp đôi: `1.200.000 / 1.200 ≈ 17 phút`. Chút năng lực dư làm thay đổi rất lớn.
</details>

### E5
<details><summary>Xem đáp án</summary>

Trước: tin đầu của lô được xử lý nhiều lần, offset không nhích. Sau khi giảm `max.poll.records`: mỗi tin một lần. Nếu chỉ thêm consumer: tổng số lần xử lý *tăng*, tiến độ không.
</details>

### E6
<details><summary>Xem đáp án</summary>

(a) Mỗi lần giết: chờ tới 45 giây mới phát hiện, cộng rebalance lúc vào lại. (b) Rời ngay: ngắn hơn nhiều, vẫn hai rebalance mỗi pod. (c) Restart nhanh hơn session timeout: 0 rebalance; nhưng partition của pod đó dừng trong lúc nó restart.
</details>

### E7
<details><summary>Xem đáp án</summary>

Nhóm theo `floorMod(key.hashCode(), 8)`, mỗi nhóm một task tuần tự, `invokeAll`. Có lỗi: chỉ commit tới *trước* offset nhỏ nhất chưa xong của partition đó, rồi `seek` về nó. Vẫn phải lũy đẳng vì các tin sau offset đó có thể đã làm.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. PSP chậm → lô 500 × 0,9 = **450 s > 300 s** → pod bị loại khi đang làm → partition giao cho pod khác, đọc lại từ offset cũ → cũng 450 s. Không commit nào thành công cho lô đầy. Lag tăng → KEDA scale → thêm rebalance → làm rơi cả những lô sắp xong.
2. Nút cổ chai là PSP và kích thước lô, không phải số pod. Mỗi pod mới = một rebalance.
3. Cùng một tin được gọi PSP nhiều lần, ở các pod kế tiếp nhau; pod "bị đuổi" vẫn chạy nốt lô cũ.
4. Tắt KEDA, giữ nguyên số pod; hạ `max.poll.records` xuống 100 (90 giây mỗi lô); nếu PSP quá tệ, tạm dừng consumer: lag tăng nhưng không ghi trùng. Không reset offset.
5. Consumer: timeout 2 s cho PSP + circuit breaker, commit theo lô nhỏ. KEDA: `cooldownPeriod` dài, trần = 24, scale-down chậm. Sổ cái: unique theo `payment_id`, idempotency key cho PSP. Đối soát và đảo 6.200 dòng.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Heartbeat ở luồng nền; luồng xử lý không gọi poll kịp thì bị loại theo đồng hồ khác.
2. Trước: mất. Sau: làm lại.
3. Khi giao tin cho luồng khác rồi poll tiếp.
4. Hai consumer rảnh.
5. Quá giờ → chuyển → cũng quá giờ. Phá bằng lô nhỏ hoặc xử lý nhanh hơn.
</details>
