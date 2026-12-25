# AWS-03 · Lab — ASG tự hồi phục

> **Mục tiêu:** giết một máy và đo thời gian hồi phục.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí ước tính** (us-east-1, tham khảo): 2 × t3.micro $0,021/giờ + ALB $0,0225/giờ + 4 IPv4 công khai $0,02/giờ ≈ **$0,07/giờ**, 2 giờ ≈ **$0,15**. Quên một tháng: khoảng **$45–50**.

## 1. Chuẩn bị
VPC mặc định là đủ, đặt máy ở 2 AZ (public subnet để khỏi cần NAT; SG chỉ cho 8080 từ SG của ALB).

## 2. Launch template, user data
```bash
#!/bin/bash
dnf install -y java-21-amazon-corretto-headless
mkdir -p /opt/app && cat > /opt/app/App.java <<'JAVA'
import com.sun.net.httpserver.HttpServer;
import java.net.*;
public class App {
    public static void main(String[] args) throws Exception {
        String host = InetAddress.getLocalHost().getHostName();
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", exchange -> {
            byte[] body = (host + "\n").getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }
}
JAVA
dnf install -y java-21-amazon-corretto-devel
nohup java /opt/app/App.java > /var/log/app.log 2>&1 &
```
Cố ý thô sơ để thấy nhược điểm; ở E7 bạn sẽ thay bằng AMI + systemd.

## 3. ALB + ASG
Target group HTTP 8080, đường dẫn `/`, 10 giây, 2 lần đạt/3 lần hỏng, deregistration delay 30 giây. ASG min 2, desired 2, max 4, **ELB health check**, grace 180 giây.

## 4. Quan sát
Terminal 1:
```bash
while true; do printf '%s %s\n' "$(date +%T)" "$(curl -s -m 2 http://$ALB_DNS/ || echo LỖI)"; sleep 0.5; done | tee run.log
```
Dự đoán: bao nhiêu giây tới khi có 2 máy trở lại? Có dòng LỖI không? Rồi terminate một máy.

| Mốc | Giây |
| :--- | ---: |
| terminate | 0 |
| ngừng thấy hostname cũ | |
| ASG ghi "Launching" | |
| hostname mới xuất hiện | |

Lặp lại với `kill -STOP` tiến trình Java, một lần `ELB`, một lần `EC2` health check.

## 🧹 Teardown
1. ASG: đặt min/desired = 0, đợi máy tắt, xóa ASG. **Xóa máy trước mà không xóa ASG thì ASG tạo lại.**
2. Xóa ALB, target group, launch template, SG.
3. Kiểm tra không còn instance và không còn EBS `available`: `aws ec2 describe-volumes --filters Name=status,Values=available`.

## Khi gặp lỗi
- Máy bị thay liên tục: xem *Activity history*; thường là grace quá ngắn hoặc user data lỗi (`/var/log/cloud-init-output.log`).
- 503 từ ALB: chưa có target khỏe. 502: app đóng kết nối.
