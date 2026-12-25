# CTR-02 · Lab — Mổ xẻ image, sửa cache

> **Mục tiêu:** thấy layer bằng mắt, đo thời gian build trước/sau khi sắp lại thứ tự, đo số byte mỗi lần deploy.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker và một dự án Spring Boot bất kỳ (Project 1, hoặc tạo từ start.spring.io với web + actuator).

## 1. Overlay bằng tay (Linux/WSL2)
```bash
mkdir -p /tmp/ov/{lower1,lower2,upper,work,merged} && cd /tmp/ov
echo base > lower1/a; echo base > lower1/b; echo tren > lower2/a
sudo mount -t overlay overlay -o lowerdir=lower2:lower1,upperdir=upper,workdir=work merged
cat merged/a merged/b          # dự đoán trước!
echo sua >> merged/b; rm merged/a
ls -la upper; cat lower1/b
sudo umount merged
```
Câu hỏi: file `upper/a` là loại gì (`ls -l` hiện chữ cái đầu dòng)? Bên trái hay bên phải của `lowerdir` nằm trên?

## 2. Cache
Viết hai Dockerfile: `Dockerfile.slow` (`COPY . .` rồi `mvn package`) và `Dockerfile.fast` (README §3.4). Mỗi bản: build lần đầu; build lại không đổi gì; sửa một dòng Java rồi build; thêm một thư viện rồi build. Dùng `docker build --progress=plain`.

| Tình huống | slow (s) | fast (s) | Bước nào chạy lại ở fast? |
| :--- | ---: | ---: | :--- |
| lần đầu | | | |
| không đổi | | | |
| sửa một dòng Java | | | |
| thêm thư viện | | | |

Thêm `--mount=type=cache,target=/root/.m2` vào bản fast và đo lại dòng cuối.

## 3. Số byte mỗi lần deploy
Chạy registry cục bộ: `docker run -d -p 5000:5000 --name reg registry:2`. Với mỗi kiểu đóng gói (fat jar; layered jar ở [CTR-03 §4](../../03-dockerfile-best-practices/README.md)): đẩy lần đầu, sửa một dòng, đẩy lần hai, ghi lại layer nào `Pushed`, layer nào `Layer already exists`.

| Kiểu | Đẩy lần 1 (MB) | Đẩy lần 2 (MB) |
| :--- | ---: | ---: |
| fat jar | | |
| layered jar | | |

**Kỳ vọng:** lần 2 của layered jar nhỏ hơn hàng chục đến hàng trăm lần.

## 4. dive
Chạy `dive` cho image fat jar. Ghi lại *efficiency score* và ba file lãng phí nhất.

## 5. Dọn dẹp
`docker rm -f reg`; `docker image rm` các image đã tạo. **Đừng** chạy `docker system prune -a --volumes` nếu máy còn dữ liệu của dự án khác.

## 6. Khi gặp lỗi
- `mount: wrong fs type` khi thử overlay trong container: overlay chồng overlay không được; dùng thư mục trên `/tmp` của host hoặc tmpfs.
- `go-offline` vẫn tải thêm ở bước `package`: một số plugin không được giải quyết trước. Dùng cache mount thay vì `-o`.
