# CTR-12 · Lab — Default deny rồi mở dần

> **Mục tiêu:** ba service, ma trận kết nối đúng từng ô.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. Cluster có thực thi policy
```bash
kind create cluster --name np
kubectl create ns shop; kubectl create ns other
for a in web api db; do
  kubectl -n shop run $a --image=nicolaka/netshoot --labels=app=$a --port=8080 -- sh -c 'while true; do printf "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok" | nc -l -p 8080 -q1; done'
  kubectl -n shop expose pod $a --port=80 --target-port=8080
done
kubectl -n other run blog --image=nicolaka/netshoot -- sleep 1d
```
(Mọi service nghe 8080 cho gọn, kể cả `db`.)

## 2. Hàm thử
```bash
try() { # ns pod đích
  kubectl -n $1 exec $2 -- curl -s -o /dev/null -m 2 -w '%{http_code}' http://$3.shop && echo " ok" || echo " CHẶN"; }
matrix() { for t in web api db; do for s in "shop web" "shop api" "shop db" "other blog"; do printf '%-12s -> %-4s' "$s" $t; try $s $t; done; done; }
matrix
```
Bước 0: tất cả `200`. Ghi lại.

## 3. Từng bước
**Dự đoán trước mỗi bước.**

| Bước | Áp | web→api | web→db | api→db | blog→api |
| :---: | :--- | :---: | :---: | :---: | :---: |
| 1 | default-deny Ingress | | | | |
| 2 | + api nhận từ web | | | | |
| 3 | + db nhận từ api | | | | |
| 4 | default-deny Egress | | | | |
| 5 | + allow-dns | | | | |
| 6 | + egress web→api, api→db | | | | |

Nếu bước 1 *không chặn gì*: CNI không thực thi. Tạo lại kind với `networking.disableDefaultCNI: true` và cài Calico.

## 4. Sai có chủ đích
- Tách `podSelector` và `namespaceSelector` thành hai phần tử: `blog` vào được không?
- Đổi cổng luật thành 80. Triệu chứng? Giống lỗi gì khác?
- Xóa phần TCP của allow-dns. Có hỏng ngay không? Khi nào mới hỏng?

## Kỳ vọng
Bước 4 làm *mọi ô* hỏng cùng lúc; sau bước 5 vẫn hỏng, nhưng nguyên nhân đã khác: phân giải tên được rồi mới bị chặn kết nối.

## 🧹 Teardown
`kind delete cluster --name np`

## Khi gặp lỗi
- `curl` ra `000` ngay ở bước 0: vòng `nc` chưa kịp nghe lại; thử lại, hoặc thay bằng `hashicorp/http-echo` cho phía nhận.
