---
id: CTR-04
title: "JVM trong container"
domain: 02-devops-and-cloud/containers-k8s
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [CTR-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-24
---

# CTR-04 · JVM trong container

> **TL;DR** — Bộ nhớ của tiến trình Java = heap **+ rất nhiều thứ khác**. Container limit tính tất cả.
> - Mặc định JVM lấy heap tối đa = **25%** giới hạn container. Đặt `-XX:MaxRAMPercentage` (thường 60–75) và chừa phần còn lại cho native.
> - **`OutOfMemoryError`** do JVM ném, có stack trace. **OOMKilled** do kernel giết, im lặng, exit 137. Hai bệnh, hai cách chữa.
> - Dưới 2 CPU *hoặc* dưới khoảng 1.792 MB, JVM chọn **Serial GC**. `limits.cpu: 500m` nghĩa là JVM nghĩ mình có 1 nhân.
> - Tìm phần native bằng **NMT** (`-XX:NativeMemoryTracking=summary`).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Containers & Kubernetes |
| **Tiên quyết** | [CTR-03](../03-dockerfile-best-practices/README.md) |

**Phạm vi bắt buộc**
- container awareness
- MaxRAMPercentage
- CPU quota và số GC thread
- OOMKilled vs OutOfMemoryError
- native memory ngoài heap

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Container OOMKilled dù heap chỉ dùng 60% vì sao? → §3.3
- Giới hạn CPU 0.5 ảnh hưởng JVM thế nào? → §3.4

**Ý tưởng lab / demo**
- Chạy JVM với memory limit, tái hiện OOMKilled do native memory

**Tài liệu gốc gợi ý**
- Docker docs
- Kubernetes docs
- Kubernetes in Action
- Kubernetes the Hard Way
- Learnk8s blog

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | lập được bảng ngân sách bộ nhớ cho một app |
| 2 (60') | §3.3–§3.5 | E3, E4 | phân biệt OOMKilled với OutOfMemoryError trong 1 phút |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8, rồi [INC-13](../../../03-production-troubleshooting/incident-labs/13-container-oomkilled/README.md) | đọc được báo cáo NMT |

**Hướng tiếp cận:** coi container limit là *lương tháng*. Heap là tiền nhà: khoản lớn nhất và cố định. Người ta vỡ nợ không phải vì tiền nhà, mà vì quên những khoản lặt vặt.

## 1. Vấn đề: tại sao phải biết cái này?

- Pod `limits.memory: 1Gi`, `-Xmx1g`. Chạy ổn 2 ngày rồi bị giết. Log sạch.
- Chuyển từ VM 8 nhân sang pod `cpu: 500m`: app khởi động từ 12 giây thành 70 giây, GC dừng lâu.
- Đội tăng heap để chữa OOMKilled. Chết còn nhanh hơn.

## 2. Mô hình tư duy (mental model)

```mermaid
flowchart TB
    subgraph L["Container limit: 1.024 MB"]
      H["Heap (Xmx) 640"]
      M["Metaspace + class space 110"]
      C["Code cache 60"]
      T["Thread stacks: 150 thread"]
      G["GC, symbol, compiler 70"]
      D["Direct buffer 64"]
      N["Thư viện native, malloc, phân mảnh"]
    end
```
**Ẩn dụ:** chiếc va li có giới hạn cân. `-Xmx` là quần áo; bạn quên cân cả va li, giày và sạc.

**Chỗ ẩn dụ không còn đúng:** quá cân thì sân bay nói trước. Kernel thì không.

## 3. Cơ chế bên trong

### 3.1 Container awareness: JVM biết giới hạn bằng cách nào?

Lúc khởi động, JVM đọc file cgroup (`memory.max`, `cpu.max`). Có từ JDK 10, backport về 8u191. cgroup **v2** cần JDK 15+, 11.0.16+ hoặc 8u372+. JDK cũ trên host v2 sẽ thấy RAM của cả máy: node 64 GB → heap tối đa mặc định 16 GB trong pod 1 GB.

Kiểm tra: `java -Xlog:os+container=info -version`, hoặc `java -XshowSettings:system -version` (Linux).

### 3.2 Heap mặc định

| Cờ | Mặc định | Ghi chú |
| :--- | ---: | :--- |
| `MaxRAMPercentage` | 25 | container nhỏ (dưới khoảng 256 MB) dùng `MinRAMPercentage` = 50 |
| `InitialRAMPercentage` | 1,5625 | heap ban đầu |

25% là lãng phí khi container chỉ chạy một app. Nhưng 90% là tự sát. `-Xmx` nếu có thì thắng mọi cờ phần trăm.

`MaxRAMPercentage` hay `-Xmx`? Phần trăm tự đi theo khi đổi limit; nhưng phần native **không** tỉ lệ với limit. Pod 512 MB ở 75% chỉ còn 128 MB cho native: không đủ cho Spring Boot. Container nhỏ nên tính bằng số tuyệt đối.

### 3.3 Container OOMKilled dù heap chỉ dùng 60% vì sao?

| Vùng | Cỡ điển hình với app Spring Boot | Trần mặc định |
| :--- | :--- | :--- |
| Heap | theo `Xmx` | có |
| Metaspace + compressed class space | 80–200 MB | **không** (class space 1 GB) |
| Code cache | 40–100 MB | 240 MB |
| Thread stack | 1 MB *địa chỉ* mỗi thread; thực chạm thường 50–200 KB | số thread |
| Cấu trúc của GC | vài % heap (G1), gần 0 (Serial) | theo heap |
| Direct buffer (Netty, NIO, Kafka client) | 10 MB tới hàng trăm MB | mặc định = `Xmx` |
| malloc của glibc: arena, phân mảnh | hàng chục tới hàng trăm MB | — |
| Thư viện native (nén, ảnh, TLS) | tùy | **không thấy trong NMT** |

"Heap chỉ dùng 60%" thường là số *used*. Kernel tính phần JVM **đã chạm** (gần với *committed*). Heap lớn lên 640 MB rồi GC dọn còn 380 MB, kernel vẫn thấy khoảng 640 MB.

Chú ý direct buffer: trần mặc định bằng `Xmx`. Heap 640 + direct tối đa 640 đã vượt 1 GB trước khi tính gì khác. Đặt `-XX:MaxDirectMemorySize` để *JVM* báo lỗi có stack trace thay vì kernel giết trong im lặng.

glibc tạo tới `8 × số nhân` arena cho malloc; tiến trình nhiều thread giữ nhiều bộ nhớ đã free. `MALLOC_ARENA_MAX=2` là mẹo phổ biến; hoặc dùng jemalloc. Đo trước và sau, đừng làm theo thói quen.

### 3.4 Giới hạn CPU 0.5 ảnh hưởng JVM thế nào?

JVM làm tròn *lên* `quota / period`: 0,5 → **1**. `availableProcessors() = 1` kéo theo:
- Máy không đạt chuẩn "server class" (≥ 2 CPU và ≥ 1.792 MB) → chọn **Serial GC**: một thread, dừng toàn bộ.
- `ForkJoinPool.commonPool` còn 1 thread (và `CompletableFuture.supplyAsync` không chỉ định executor sẽ tạo thread mới cho mỗi tác vụ khi song song là 1).
- Ít thread cho JIT; netty event loop, HikariCP, Tomcat có thể tự tính theo số nhân.
- Lúc khởi động, JVM biên dịch và nạp class rất tốn CPU: 0,5 CPU nghĩa là chạy 50 ms, đứng 50 ms. Khởi động dài gấp nhiều lần → liveness probe giết trước khi xong ([CTR-08](../08-pod-lifecycle-probes/README.md)).

Kubernetes `requests.cpu` thành `cpu.weight` (chia phần khi tranh chấp), `limits.cpu` thành `cpu.max` (trần cứng). JVM từ JDK 19 (backport 17.0.5, 11.0.17) **chỉ nhìn limit**, không nhìn request. Không đặt limit thì JVM thấy tất cả nhân của node: 64 nhân → hàng chục GC thread cho một pod được chia 0,5 CPU. Khi đó đặt `-XX:ActiveProcessorCount=2`.

### 3.5 OutOfMemoryError và OOMKilled

| | `OutOfMemoryError` | OOMKilled |
| :--- | :--- | :--- |
| Ai quyết định | JVM | kernel (cgroup) |
| Dấu vết | log, stack trace, heap dump nếu bật | `Reason: OOMKilled`, exit 137, `dmesg` |
| Nguyên nhân | heap/metaspace/direct chạm trần **của JVM** | tổng chạm trần **container** |
| Tăng `Xmx` | có thể giúp | **làm tệ hơn** |
| Hướng xử lý | heap dump, tìm rò rỉ | NMT, giảm native, tăng limit |

Bạn *muốn* lỗi thứ nhất: nó để lại bằng chứng. Nguyên tắc: đặt trần JVM cho từng vùng sao cho tổng < limit. Kèm `-XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/dumps` (volume đủ lớn) và `-XX:+ExitOnOutOfMemoryError`.

## 4. Code minh họa

### 4.1 Sai
```yaml
resources: { limits: { memory: 1Gi, cpu: 500m } }
env: [{ name: JAVA_TOOL_OPTIONS, value: "-Xmx1g" }]     # không chừa gì cho native
```

### 4.2 Lập ngân sách
```text
Limit                                1.024 MB
- Metaspace                           -130   (đo: jcmd VM.metaspace)
- Code cache                           -70
- Thread: 120 × ~0,2 MB                -25
- GC + compiler + symbol               -60
- Direct buffer (đặt trần)             -64
- Dự phòng 10–15%                     -125   (malloc, thư viện native)
= Heap                                ~550 → chọn 544 MB
```
```yaml
resources:
  requests: { memory: 1Gi, cpu: 500m }     # request = limit cho RAM: không bị đuổi vì node thiếu
  limits:   { memory: 1Gi, cpu: "2" }      # cho bùng lên lúc khởi động
env:
  - name: JAVA_TOOL_OPTIONS
    value: >-
      -Xms544m -Xmx544m -XX:MaxMetaspaceSize=192m -XX:MaxDirectMemorySize=64m
      -XX:NativeMemoryTracking=summary -XX:+ExitOnOutOfMemoryError
      -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=/dumps
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Trần cho metaspace, direct | lỗi có bằng chứng, sửa được trong ngày | JVM ném `OutOfMemoryError` thay vì bị SIGKILL |
| `Xms = Xmx` | lỗi thiếu RAM lộ ra lúc deploy, không phải 2 giờ sáng | committed ngay từ đầu (thêm `AlwaysPreTouch` nếu muốn chạm thật) |
| CPU limit cao hơn request | pod mới phục vụ khách sớm hơn | khởi động ngốn CPU |

### 4.3 NMT
```bash
jcmd 1 VM.native_memory baseline
sleep 1800
jcmd 1 VM.native_memory summary.diff     # cột +…KB cho biết vùng nào lớn lên
```
NMT tốn khoảng 5–10% hiệu năng theo tài liệu của Oracle; bật khi điều tra hoặc ở một pod. NMT không thấy bộ nhớ do thư viện native tự `malloc`: nếu RSS tăng mà NMT đứng yên, nghi chúng (dùng jemalloc profiling).

### 4.4 Legacy corner (Java 7/8 cũ)
Java 7 không biết container. Bắt buộc: `-Xmx`, `-XX:MaxPermSize`, `-XX:ParallelGCThreads`, `-XX:CICompilerCount`. PermGen nằm ngoài `Xmx`, phải cộng vào ngân sách. Java 7 không có NMT (có từ 7u40 ở mức cơ bản, dùng được tốt từ 8): đo bằng `pmap -x` và `/proc/<pid>/smaps`.

## 5. Quan sát & đo đạc
- So ba đường trên cùng biểu đồ: `jvm_memory_used`, `jvm_memory_committed`, `container_memory_working_set_bytes`. Khoảng cách giữa hai đường dưới là phần native.
- `container_cpu_cfs_throttled_periods_total / container_cpu_cfs_periods_total`: trên vài phần trăm là đáng xem.
- `kube_pod_container_status_last_terminated_reason{reason="OOMKilled"}`: alert.
- `jcmd 1 VM.info`: thấy GC nào, bao nhiêu nhân, limit JVM đọc được.

## 6. Trade-offs & khi nào KHÔNG dùng
| Lựa chọn | Được | Mất |
| :--- | :--- | :--- |
| Heap 75% | tận dụng RAM | ít chỗ cho native, chỉ hợp container ≥ 2 GB |
| Heap 50–60% | an toàn | trả tiền cho RAM trống |
| Không đặt CPU limit | không bị hãm | JVM tính sai số nhân, hàng xóm ồn ào |
| Nhiều pod nhỏ | co giãn mịn | mỗi pod trả lại 300 MB phần nền của JVM |

Một pod 4 GB thường tiết kiệm hơn bốn pod 1 GB, nếu bạn vẫn đủ số bản sao để chịu lỗi.

## 7. Cạm bẫy production
1. **Chữa OOMKilled bằng tăng `Xmx`** → giảm heap hoặc tăng limit, sau khi biết vùng nào lớn.
2. **`HeapDumpPath` trong layer của container** — mất khi pod khởi động lại → volume.
3. **`emptyDir` dạng `medium: Memory`** — tính vào RAM của pod.
4. **Đặt `-Xmx` trong image** — đổi limit mà quên heap → truyền từ manifest.
5. **`JAVA_OPTS` không ai đọc** — đó là quy ước của script; JVM chỉ đọc `JAVA_TOOL_OPTIONS`, `JDK_JAVA_OPTIONS`.
6. **0,5 CPU + readiness ngắn** — pod chết mãi không khởi động xong.

## 8. Liên hệ thực tế công việc
- Chọn một service, lập bảng ngân sách §4.2 bằng số đo thật. Tổng có vượt limit không?

## 9. Self-check — Explain-back
1. Kể năm vùng nhớ ngoài heap và cách giới hạn từng vùng.
2. Vì sao "heap used 60%" không loại trừ OOMKilled?
3. `cpu: 500m` làm JVM đổi những gì?
4. Exit 137, log sạch: bạn kiểm tra gì, theo thứ tự nào?
5. Vì sao muốn JVM tự ném lỗi trước khi kernel ra tay?

## 10. Cheatsheet 1 trang
- Limit = heap + metaspace + code cache + stack + GC + direct + dự phòng.
- Container ≤ 1 GB: tính số tuyệt đối. ≥ 2 GB: `MaxRAMPercentage` 65–75.
- 137 = kernel; `OutOfMemoryError` = JVM.
- `VM.native_memory summary.diff` để tìm vùng tăng.
- Luôn kiểm tra JVM *thấy* gì: `-Xlog:os+container`.

## 11. Tài liệu tham khảo
- [JDK 21 — java command](https://docs.oracle.com/en/java/javase/21/docs/specs/man/java.html).
- [Native Memory Tracking](https://docs.oracle.com/en/java/javase/21/vm/native-memory-tracking.html).
- [JDK-8230305: cgroups v2 container awareness](https://bugs.openjdk.org/browse/JDK-8230305).
- [Kubernetes — Resource Management](https://kubernetes.io/docs/concepts/configuration/manage-resources-containers/).
- Bài liên quan: [JVM-10 Metaspace](../../../01-software-engineering/java-jvm/10-metaspace-classloader-leak/README.md).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
