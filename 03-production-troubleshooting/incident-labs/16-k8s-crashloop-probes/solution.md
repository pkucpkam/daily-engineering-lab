# INC-16 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
App nạp cả bảng sản phẩm vào bộ nhớ **trước khi** mở cổng HTTP. Thời gian đó tỉ lệ với số dòng: `3.000.000 ÷ 50.000 = 60 giây`. Liveness probe chỉ cho `30 + 2 × 5 = 40` giây, tính tới lần trượt thứ ba. Kubelet giết app khi nó mới nạp được một nửa, rồi lần sau lại bắt đầu từ đầu. App hoàn toàn khỏe.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| Mọi lần chạy đều dừng sau `loaded 1000000 rows`, không exception | bị giết từ ngoài, không tự chết |
| `exitCode=143` | SIGTERM: có ai *yêu cầu* dừng. Không phải 137/OOMKilled, nên tăng RAM vô ích |
| Từ Started tới lần trượt thứ 3 luôn khoảng 41–43 giây | hằng số của cấu hình, không phải lỗi ngẫu nhiên |
| Probe báo `connection refused` | cổng *chưa mở*, không phải trả lời chậm |

**Vì sao hôm nay?** Hai điều kiện độc lập. (i) Dữ liệu lớn dần: ngày nào đó vượt ngưỡng `40 × 50.000 = 2 triệu` dòng thì app không còn khởi động nổi, nhưng *không ai biết* vì pod cũ vẫn chạy. (ii) Thay node buộc mọi pod khởi động lại. Quả bom được đặt từ hôm dữ liệu vượt ngưỡng; hôm nay chỉ là ngày kích nổ.

**Vì sao cả ba cùng chết?** Rolling update có readiness để giữ bản cũ; thay node thì *di dời* pod, chỉ PodDisruptionBudget mới giữ lại được. Có `minAvailable: 2` thì lần thay node thứ hai đã bị chặn, và 2 pod cũ còn phục vụ.

**Backoff làm tệ hơn:** 10, 20, 40, 80, 160 giây… sửa xong rồi vẫn có thể phải chờ tới 5 phút; xóa pod để thử ngay.

## 3. Xử lý
**Trong 2 phút:** nới probe, không cần build:
```bash
kubectl patch deploy catalog-service --type=json \
  -p '[{"op":"replace","path":"/spec/template/spec/containers/0/livenessProbe/initialDelaySeconds","value":180}]'
```

**Sửa probe** ([lab/fixed/ProbeLab.java](./lab/fixed/ProbeLab.java)): startup probe `5s × 36 = 180 giây`, liveness chậm và rộng.

| | Bản lỗi | Bản sửa |
| :--- | :--- | :--- |
| Restart | 4, rồi bỏ cuộc | **0** |
| Sẵn sàng sau | không bao giờ | 94 giây mô phỏng |

(60 giây danh nghĩa thành 94 vì `Thread.sleep(20)` trên Windows ngủ dài hơn yêu cầu. Đó cũng là bài học: node chậm hơn dự tính là chuyện thường, nên đặt ngưỡng rộng.)

**Sửa gốc:** thời gian khởi động không được tăng theo dữ liệu. Mở cổng trước, nạp ở nền, readiness chỉ xanh khi nạp xong; hoặc nạp theo nhu cầu (cache-aside); hoặc tải bản chụp đã dựng sẵn.

## 4. Phòng ngừa
- Đo `startup_seconds` ở mỗi lần khởi động, cảnh báo khi vượt 50% ngân sách startup probe.
- Khởi động lại định kỳ một pod (hoặc deploy thường xuyên): hệ không được khởi động trong 6 tuần là hệ *không biết có khởi động được không*.
- PDB cho mọi service nhiều bản.
- Không dùng `initialDelaySeconds` để đoán thời gian khởi động.

## 5. Kiến thức liên quan
[CTR-08 · Pod lifecycle & probes](../../../02-devops-and-cloud/containers-k8s/08-pod-lifecycle-probes/README.md) · [CTR-09 · PodDisruptionBudget](../../../02-devops-and-cloud/containers-k8s/09-workloads/README.md) · [CTR-18 · Debug](../../../02-devops-and-cloud/containers-k8s/18-debugging-k8s/README.md)
</details>
