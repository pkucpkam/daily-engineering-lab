# CTR-08 · Đáp án — Pod lifecycle & probes

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) startup hoặc readiness. (b) liveness. (c) readiness. (d) Không probe nào: app chạy chế độ giảm chức năng, cảnh báo cho người.
</details>

### E2
<details><summary>Xem đáp án</summary>

Treo ngay trước một lần hỏi: 0 + 10 + 20 + 2 = **22 giây**. Treo ngay sau một lần hỏi: cộng thêm gần 10 → **~32 giây**. Sau đó còn thời gian tắt: app treo thường không phản ứng SIGTERM nên chờ hết grace period (30 giây) mới bị SIGKILL.
</details>

### E3
<details><summary>Xem đáp án</summary>

Hỏi ở 20, 30, 40 → giết khoảng giây 40 < 50. Cách 1: `initialDelay: 60`: mọi lần khởi động đều chậm nhận biết, và hỏng lại khi node chậm. Cách 2: startup probe rộng: tốt hơn.
</details>

### E4
<details><summary>Xem đáp án</summary>

Còn 20 giây cho app sau preStop; request 25 giây bị SIGKILL cắt ngang. Đặt grace period ≥ 10 + 25 + dư → 45. Và hỏi lại: vì sao có request 25 giây?
</details>

### E5
<details><summary>Xem đáp án</summary>

Chỉ có graceful shutdown mà không có preStop vẫn còn lỗi, vì app ngừng nhận kết nối *trước khi* các node biết.
</details>

### E6
<details><summary>Xem đáp án</summary>

Với liveness đúng: lỗi kéo dài đúng 30 giây. Với liveness sai: 30 giây + khởi động lại + backoff, và mọi pod cùng lúc.
</details>

### E7
<details><summary>Xem đáp án</summary>

Hay gặp nhất: liveness và readiness giống hệt nhau, `timeoutSeconds` để mặc định 1.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Traffic gấp 2,3 lần → CPU chạm limit → throttling → `/health` xếp hàng sau request thật, vượt 1 giây → 3 lần trượt (15 giây) → giết → 7 pod chịu phần của 8 → pod kế tiếp.
2. Mỗi lần restart mất sức chứa 45 giây, và lúc khởi động JVM dùng hết CPU (biên dịch JIT) nên pod vừa lên còn chậm hơn pod cũ.
3. Hết domino. Chưa có thêm sức chứa: p99 9 giây là tình trạng quá tải thật, trước đó bị che bởi restart.
4. (i) Tăng sức chứa: thêm pod/HPA, bỏ hoặc nâng CPU limit. (ii) Bỏ việc sớm: giới hạn hàng đợi, trả 503 nhanh ([PERF](../../../01-software-engineering/performance/README.md)). (iii) Liveness: timeout 5 giây, tách khỏi pool chính, hoặc bỏ. Thêm startup probe.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Khởi động xong/nhận được/kẹt; chờ/rút khỏi Service/giết.
2. DB chậm làm mọi pod chết cùng lúc, restart không chữa DB.
3. Rộng cho trường hợp chậm mà không phạt trường hợp nhanh.
4. SIGTERM và gỡ endpoint; preStop giữ app nhận request trong lúc luật mạng lan ra.
5. 137: SIGKILL; 143: SIGTERM.
</details>
