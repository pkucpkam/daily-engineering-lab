# CTR-15 · Đáp án — Helm

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`replicas: 6`, `env: [{C: 3}]` (mất A và B), `res: {cpu: 3, mem: 2}`.
</details>

### E2
<details><summary>Xem đáp án</summary>

`indent` thêm 10 dấu cách vào dòng đầu *sau* 10 dấu cách có sẵn → dòng đầu 20, các dòng sau 10: vỡ. Dùng `{{- toYaml … | nindent 12 }}`. `1.10` không nháy thành số 1.1: cần `quote`.
</details>

### E3
<details><summary>Xem đáp án</summary>

Image và ConfigMap. Cột vẫn còn (và điều đó tốt), email không thu lại được.
</details>

### E4
<details><summary>Xem đáp án</summary>

Số bản và grace period: có, khác nhau thật giữa service. Tên cổng: không, giữ quy ước. `dnsPolicy`: chỉ khi có trường hợp cụ thể; nếu nhiều đòi hỏi lẻ, cho phép vá bằng Kustomize sau render.
</details>

### E5
<details><summary>Xem đáp án</summary>

Dấu hiệu làm quá: file values của một service dài hơn YAML thuần của nó.
</details>

### E6
<details><summary>Xem đáp án</summary>

Bắt khóa gõ sai cần `"additionalProperties": false` ở *từng* cấp; chỉ đặt ở gốc thì `image.tagg` vẫn lọt.
</details>

### E7
<details><summary>Xem đáp án</summary>

Release `failed`, Deployment chưa bị đụng nên bản cũ vẫn chạy: đó là lợi ích của `pre-upgrade`. Sửa migration rồi upgrade lại; Job cũ phải được xóa theo `hook-delete-policy`.
</details>

### E8
<details><summary>Xem đáp án</summary>

1. Upgrade ghi `replicas: 2` lên 14. HPA mất vài phút (thu metric, khởi động JVM) mới kéo lại.
2. Có thể các lần đó ít tải nên HPA cũng đang ở gần 2; hoặc so ba bên của Helm thấy trường không đổi giữa hai manifest nên không ghi. Lần này có thay đổi trường đó, hoặc dùng cờ/chế độ ghi khác. Phải xem `helm get manifest --revision` hai bản để kết luận, đừng đoán.
3. Bọc `if not autoscaling.enabled` và đưa HPA vào chart. Bẫy: *bỏ* trường `replicas` khỏi manifest thì phép so ba bên coi là "xóa trường" → về mặc định **1**. Chuyển đổi: làm ngoài giờ cao điểm; hoặc bỏ quyền sở hữu trường trước (`kubectl apply edit-last-applied`/server-side apply tùy công cụ); hoặc một bản trung gian ghi số bản bằng hiện tại; và thử trên staging có HPA ở mức cao.
4. Chính sách: Deployment có HPA trỏ tới mà manifest còn `replicas` → đỏ.
</details>

## Self-check (README §9)
<details><summary>Xem</summary>

1. Gói mẫu; tham số; một lần cài có lịch sử.
2. mặc định < -f < --set; danh sách bị thay cả.
3. Manifest; không trả dữ liệu, migration, tác dụng phụ.
4. Đổi ConfigMap mà pod không khởi động lại.
5. Cấu hình ẩn trong mã; môi trường mới phải sửa chart.
</details>
