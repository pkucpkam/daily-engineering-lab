# CICD-11 · Đáp án — GitOps

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) `OutOfSync`, không sửa cho tới lần git đổi. (b) `OutOfSync`, Service vẫn còn, được đánh dấu cần prune. (c) Tự áp. (d) Không gì cả: ngoài phạm vi.
</details>

### E2
<details><summary>Xem đáp án</summary>

Bình thường; đã áp image tag không tồn tại; ai đó sửa tay hoặc commit mới chưa áp mà bản cũ vẫn chạy tốt.
</details>

### E3
<details><summary>Xem đáp án</summary>

CI: khóa quản trị nằm ngoài cluster / không thấy lệch / phải chạy lại mọi pipeline đúng thứ tự. Argo CD: khóa ở trong / liên tục / áp app-of-apps.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) ESO. (b) Sealed Secrets, hoặc SOPS với age. (c) SOPS: tên khóa để rõ, giá trị mã hóa.
</details>

### E5
<details><summary>Xem đáp án</summary>

Phản ứng với sửa tay gần như ngay vì Argo CD *watch* cluster; phản ứng với git chậm hơn (mặc định hỏi khoảng 3 phút một lần) nếu không có webhook.
</details>

### E6
<details><summary>Xem đáp án</summary>

Build lại image cho từng môi trường là sai phổ biến: digest khác nhau, thứ đã thử không phải thứ chạy.
</details>

### E7
<details><summary>Xem đáp án</summary>

`rollout undo` đổi Deployment trong cluster, git vẫn nói bản hỏng, self-heal đưa bản hỏng trở lại.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Nó chỉ chặn khi kết quả render **rỗng hoàn toàn**. Còn một tài nguyên là qua.
2. Cứu được: mọi thứ có trong git (Deployment, Service, Ingress). Mất hẳn: dữ liệu trong PVC, vì PV bị xóa theo `Delete`; chỉ còn snapshot/backup.
3. Tắt auto-sync app đó → revert PR hoặc sửa đường dẫn → tạo lại PVC từ snapshot *trước* → sync → kiểm dữ liệu → bật lại. Sync trước thì PVC trống được tạo và app bắt đầu ghi vào đó.
4. PR: CI render *trước và sau* của mọi Application, đỏ khi có tài nguyên biến mất mà không có nhãn xác nhận. Git: CODEOWNERS cho thư mục prod. Argo CD: `Prune=false` (hoặc `Prune=confirm`) cho PVC/namespace. Lưu trữ: `reclaimPolicy: Retain` + snapshot. 
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Kéo từ trong và điều hòa liên tục.
2. Auto-sync phản ứng khi git đổi; self-heal khi cluster đổi.
3. Đã áp đúng git, nhưng thứ trong git không chạy tốt.
4. ESO: tham chiếu; Sealed: bản mã cho một cluster; SOPS: file mã hóa giá trị.
5. Nhánh lệch nhau, merge kéo theo thay đổi ngoài ý muốn; thư mục diff được trực tiếp.
</details>
