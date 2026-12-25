# IAC-07 · Lab — Build image bằng Packer

> **Mục tiêu:** cùng một playbook build ra image; so thời gian sẵn sàng; thay và lùi bản.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**
> 💰 **Chi phí:** phần A (Docker) **$0**. Phần B (AMI): t3.small tạm ~10 phút < $0,01; snapshot 8 GB × ~$0,05 = tối đa $0,40/tháng mỗi AMI nếu quên xóa.

## Phần A — Packer với Docker, miễn phí
Trong WSL. `app.pkr.hcl`:
```hcl
packer {
  required_plugins {
    docker = { source = "github.com/hashicorp/docker", version = "~> 1.0" }
  }
}

variable "appVersion" { default = "v1" }

source "docker" "app" {
  image   = "amazonlinux:2023"
  commit  = true
  changes = ["CMD [\"/opt/app/run.sh\"]", "EXPOSE 8080"]
}

build {
  sources = ["source.docker.app"]
  provisioner "shell" {
    inline = [
      "dnf install -y java-21-amazon-corretto-devel && dnf clean all",
      "mkdir -p /opt/app"
    ]
  }
  provisioner "file" {
    source      = "Server.java"
    destination = "/opt/app/Server.java"
  }
  provisioner "shell" {
    inline = [
      "echo 'exec java -Dversion=${var.appVersion} /opt/app/Server.java' > /opt/app/body",
      "(echo '#!/bin/sh'; cat /opt/app/body) > /opt/app/run.sh && chmod +x /opt/app/run.sh && rm /opt/app/body",
      "java -version"
    ]
  }
  post-processor "docker-tag" {
    repository = "lab-app"
    tags       = [var.appVersion]
  }
}
```
`Server.java`:
```java
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;

public class Server {
    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", exchange -> {
            byte[] body = (System.getProperty("version") + " env=" + System.getenv("APP_ENV") + "\n").getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }
}
```
```bash
packer init . && packer build -var appVersion=v1 . && packer build -var appVersion=v2 .
docker run -d --name app -p 8080:8080 -e APP_ENV=staging lab-app:v2
curl localhost:8080
```
Lùi: `docker rm -f app` rồi chạy `lab-app:v1`. Thử đổi `APP_ENV`: có phải build lại không?

## Phần B — So "cài lúc boot" với "nấu sẵn"
**Dự đoán:** chênh nhau bao nhiêu giây?
```bash
cat > ready.sh <<'EOF'
start=$(date +%s%N)
"$@" > /dev/null
until curl -fs localhost:8080 > /dev/null; do sleep 0.2; done
echo "$(( ($(date +%s%N) - start) / 1000000 )) ms"
docker rm -f app > /dev/null
EOF
bash ready.sh docker run -d --name app -p 8080:8080 lab-app:v1
bash ready.sh docker run -d --name app -p 8080:8080 -v "$PWD/Server.java:/s/Server.java" amazonlinux:2023 \
  sh -c 'dnf install -y java-21-amazon-corretto-devel && java -Dversion=boot /s/Server.java'
```
| Cách | Lần 1 | Lần 2 | Lần 3 |
| :--- | ---: | ---: | ---: |
| Nấu sẵn | | | |
| Cài lúc boot | | | |

Rút mạng (`--network none` không map cổng được; thay vào đó tắt Wi-Fi) rồi chạy lại cả hai. Cách nào còn sống?

## Phần C — AMI thật (tùy chọn)
Dùng file ở [README §4.2](../README.md) với playbook của [IAC-06](../../06-ansible-fundamentals/lab/README.md). `packer build -var gitSha=$(git rev-parse --short HEAD) .` rồi tạo máy từ AMI, đo như trên bằng IP của máy.

## Kỳ vọng
Bản nấu sẵn nhanh hơn đúng bằng thời gian cài gói, và chạy được khi không có mạng.

## 🧹 Teardown
```bash
docker rm -f app; docker rmi lab-app:v1 lab-app:v2
aws ec2 describe-images --owners self --query 'Images[].[ImageId,Name,BlockDeviceMappings[0].Ebs.SnapshotId]' --output table
aws ec2 deregister-image --image-id ami-…  &&  aws ec2 delete-snapshot --snapshot-id snap-…
```

## Khi gặp lỗi
- Packer không thấy Docker trong WSL: bật WSL integration trong Docker Desktop.
- Packer AMI chờ SSH mãi: subnet không có IP công khai, hoặc không có default VPC. Chỉ định `subnet_id` và `associate_public_ip_address = true`.
