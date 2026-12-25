# CTR-08 · Lab — Rolling update 0 lỗi

> **Mục tiêu:** đo số request rơi với bốn cấu hình; tái hiện dây chuyền do liveness sai.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.**

## 1. App
Spring Boot 3.4+ (web, actuator), thêm:
```java
@RestController
class LabController {
    private volatile Instant dependencySlowUntil = Instant.EPOCH;

    @GetMapping("/work")
    String work() throws InterruptedException {
        Thread.sleep(200);                                    // request 200 ms để lộ việc cắt ngang
        return "ok";
    }

    @PostMapping("/slow-dependency")
    void slow(@RequestParam long seconds) { dependencySlowUntil = Instant.now().plusSeconds(seconds); }

    /** Health kiểu SAI: kiểm luôn phụ thuộc. */
    @GetMapping("/health-bad")
    String bad() throws InterruptedException {
        if (Instant.now().isBefore(dependencySlowUntil)) Thread.sleep(10_000);
        return "ok";
    }
}
```
Cluster ở [CTR-07](../../07-k8s-architecture/lab/README.md). `docker build -t lab-probe:1 .`, `kind load docker-image lab-probe:1 --name lab`. `imagePullPolicy: IfNotPresent`.

## 2. Tạo tải *trong* cluster
```bash
kubectl run load --image=grafana/k6:0.54.0 --restart=Never -i --rm -- run - <<'JS'
import http from 'k6/http';
import { check } from 'k6';
export const options = { vus: 20, duration: '90s', noConnectionReuse: true };
export default function () { check(http.get('http://lab-probe/work'), { ok: r => r.status === 200 }); }
JS
```
Trong lúc đó, terminal khác: `kubectl rollout restart deploy/lab-probe`.

Không dùng `kubectl port-forward`: nó nối vào *một* pod, bỏ qua Service, kết quả vô nghĩa.

## 3. Bốn cấu hình (3 bản, `maxUnavailable: 0`)
| # | readiness | graceful | preStop | Đoán | Lỗi / tổng |
| :---: | :---: | :---: | :---: | ---: | ---: |
| 1 | ✘ | `immediate` | ✘ | | |
| 2 | ✔ | `immediate` | ✘ | | |
| 3 | ✔ | `graceful` | ✘ | | |
| 4 | ✔ | `graceful` | 8s | | |

Chạy mỗi dòng ba lần. `server.shutdown` đổi qua biến môi trường `SERVER_SHUTDOWN`.

## 4. Dây chuyền
Đặt liveness = `/health-bad`, timeout 1, period 5, failure 3. Với *từng* pod: `kubectl exec <pod> -- wget -qO- --post-data='' 'localhost:8080/slow-dependency?seconds=30'` (hoặc curl, tùy image). Đếm restart. Lặp lại với `/actuator/health/liveness`.

| | Restart | Thời gian có lỗi |
| :--- | ---: | ---: |
| `/health-bad` | | |
| `/actuator/health/liveness` | | |

## Kỳ vọng
Dòng 1 nhiều lỗi nhất, dòng 4 bằng 0. Trong kind mọi thứ ở một máy nên luật mạng lan rất nhanh; dòng 3 có thể chỉ có vài lỗi. Ở cluster nhiều node nó rõ hơn.

## 🧹 Teardown
`kubectl delete deploy,svc lab-probe`

## Khi gặp lỗi
- `ErrImagePull`: quên `kind load`, hoặc tag `latest` làm K8s luôn đi kéo.
- `unknown field "lifecycle.preStop.sleep"`: cluster cũ hơn 1.30, dùng `exec`.
