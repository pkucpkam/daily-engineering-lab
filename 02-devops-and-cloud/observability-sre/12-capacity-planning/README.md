---
id: OBS-12
title: "Capacity planning & load test quy mô lớn"
domain: 02-devops-and-cloud/observability-sre
phase: Y2Q4
kind: lesson
status: draft
prerequisites: [OBS-11]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# OBS-12 · Capacity planning & load test quy mô lớn

> **TL;DR** — Số pod = tải đỉnh ÷ *(sức một pod ở SLO × mức dùng mục tiêu)*, rồi cộng phần dự phòng khi mất một vùng.
> - "Sức một pod" là số **đo**, tại điểm p99 còn đạt SLO, không phải lúc nó chết.
> - **Little's Law** `L = λ × W` đổi giữa rps, latency, và số thứ đang bận (thread, kết nối).
> - Thêm pod chỉ có ích tới khi *phụ thuộc chung* cạn, thường là DB.
> - Dự báo sai là chuyện chắc chắn; mục tiêu là biết *cái gì gãy trước* và cần bao lâu để thêm.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q4 |
| **Chủ đề** | Observability & SRE |
| **Tiên quyết** | [OBS-11](../11-chaos-engineering/README.md) |

**Phạm vi bắt buộc**
- dự báo tải
- headroom
- load test trên môi trường giống prod
- kết hợp Little's Law

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Cần bao nhiêu pod cho 5.000 req/s? → §3.3
- Load test trên staging nhỏ hơn prod có ý nghĩa không? → §3.5

**Ý tưởng lab / demo**
- Kế hoạch capacity cho Project 1 dựa trên số đo

**Tài liệu gốc gợi ý**
- Site Reliability Engineering & SRE Workbook (sre.google)
- Observability Engineering
- Prometheus docs
- OpenTelemetry docs

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.4 | E1, E2, E3 | tính số pod trên giấy từ bốn con số |
| 2 (45') | §3.5–§6 | E4, E5 | nói được kết quả staging suy ra được gì và không suy ra được gì |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | một trang kế hoạch: tới mức tải nào thì gãy ở đâu |

**Hướng tiếp cận:** vẽ chuỗi tài nguyên từ khách tới DB. Với *mỗi* mắt xích, viết sức tối đa. Mắt nhỏ nhất là câu trả lời; mọi mắt khác tạm thời không quan trọng.

## 1. Vấn đề: tại sao phải biết cái này?

Marketing: "Tuần sau lên TV, dự kiến gấp 10". Kỹ thuật tăng từ 6 lên 60 pod. Phút đầu tiên: 60 × 10 kết nối gõ cửa PostgreSQL có `max_connections = 300`. Hệ sập *vì* đã thêm pod.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhà hàng. Thêm bàn không ích gì khi bếp chỉ có hai lò. Và bếp chạy 100% công suất nghĩa là một đĩa bị rơi cũng khiến cả tối trễ dây chuyền: cần chỗ thở.

```mermaid
flowchart LR
    U["khách<br/>đỉnh 5.000 rps"] --> LB["LB<br/>50.000"]
    LB --> A["app: N pod × 220"]
    A --> P["pool: N × 10"]
    P --> D[("DB<br/>300 kết nối<br/>9.000 qps")]
    A --> X["đối tác<br/>hạn mức 800 rps ⚠️"]
```
**Chỗ ẩn dụ không còn đúng:** khách nhà hàng thấy đông thì về. Client của bạn thấy chậm thì *thử lại*, nên tải tăng đúng lúc sức giảm.

## 3. Cơ chế bên trong

### 3.1 Dự báo tải
Bốn thành phần: **nền** (tăng trưởng hằng tháng) × **mùa** (giờ, ngày, lễ) × **sự kiện** (marketing) + **biên sai số**.

Đổi từ nghiệp vụ sang kỹ thuật: 1 triệu người dùng ngày × 20 request = 20 triệu/ngày → trung bình 231 rps. Đỉnh thường gấp 3–10 lần trung bình: đo tỉ lệ *của bạn*. Nhìn đỉnh theo *giây*, không theo giờ: trung bình một giờ giấu đợt bùng nổ 30 giây lúc 12:00.

### 3.2 Little's Law
```text
L = λ × W        (đang bận = tốc độ đến × thời gian ở lại)
```
- 5.000 rps × 0,08 giây = **400 request đang xử lý** cùng lúc.
- Mỗi request giữ kết nối DB 12 ms: 5.000 × 0,012 = **60 kết nối** bận trung bình.
- Ngược lại: 20 thread, mỗi request 0,1 giây → tối đa 200 rps.

Đúng cho mọi hệ *ổn định*, bất kể phân bố. Nhưng là *trung bình*: phải chừa chỗ cho dao động.

### 3.3 Cần bao nhiêu pod cho 5.000 req/s?
Không trả lời được nếu chưa đo. Công thức:
```text
N = tải đỉnh ÷ (sức một pod tại SLO × mức dùng mục tiêu)
```
1. **Đo một pod**, đúng cấu hình production: tăng tải dần, tìm điểm p99 vượt SLO. Giả sử **350 rps**.
2. **Mức dùng mục tiêu 65%**: 350 × 0,65 ≈ 227 rps.
3. N = 5.000 ÷ 227 = **22 pod**.
4. **Chịu mất một AZ** trong ba: phần còn lại phải đủ *ở mức không vượt sức đo được*. 22 pod chia 8/7/7; mất 8 còn 14 × 350 = 4.900 < 5.000: thiếu. Lấy **24** (8/8/8): còn 16 × 350 = 5.600 ✓, ở 89% sức: chịu được tạm thời, không thoải mái.
5. **Kiểm phụ thuộc:** 24 × 10 = 240 kết nối. DB cho 300, trừ phần quản trị và job: sát. Lúc rolling update có thêm `maxSurge` 25% → 300: **chạm trần**. Giảm pool còn 6 (cần 60 bận trung bình, 144 tổng) hoặc PgBouncer.

Bước 5 là chỗ kế hoạch thường gãy.

Vì sao không dùng 90%? Theo lý thuyết hàng đợi, thời gian chờ tỉ lệ với `ρ/(1−ρ)`: 50% → 1; 80% → 4; 90% → 9; 95% → 19. Từ 80 lên 90% là chờ hơn gấp đôi.

### 3.4 Headroom cho cái gì?
Dao động ngắn; thời gian phản ứng của autoscaler (1,5–5 phút, [CTR-17](../../containers-k8s/17-hpa-autoscaling/README.md)); mất node/AZ; deploy; dự báo sai. Autoscaling *giảm* headroom cần có, không xóa được nó.

Mỗi tài nguyên có **lead time** khác nhau: pod 1 phút; node 3 phút; nâng cỡ RDS một lần gián đoạn ngắn và phải hẹn; hạn mức AWS vài ngày; hợp đồng đối tác vài tuần. Lead time càng dài thì phải nhìn càng xa.

### 3.5 Load test trên staging nhỏ hơn prod có ý nghĩa không?
**Có, nếu hỏi đúng câu.**

| Suy ra được | Không suy ra được |
| :--- | :--- |
| Sức của *một pod* cùng cấu hình | tổng sức = N lần (phụ thuộc chung không tuyến tính) |
| So bản mới với bản cũ (hồi quy) | latency tuyệt đối ở production |
| Thứ gì gãy *trước* ở tỉ lệ đó | thứ gì gãy ở quy mô lớn: khóa nóng, giới hạn kết nối, hạn mức API |
| Rò bộ nhớ, hành vi lúc quá tải | hành vi với dữ liệu 500 GB nếu staging có 2 GB |

Dữ liệu quan trọng hơn số máy: bảng 10.000 dòng thì seq scan cũng nhanh, cache hit 100%. Tối thiểu: DB cùng *kích thước dữ liệu* và phân bố lệch giống thật.

**USL** (Universal Scalability Law) cho cách ngoại suy cẩn thận: đo ở 1, 2, 4, 8 pod, khớp đường cong có hai hệ số *tranh chấp* và *đồng bộ*. Nếu 8 pod chỉ cho 5,5 lần, đừng hứa 24 pod cho 24 lần.

Muốn chắc: test **trên production**. Giờ thấp điểm, tăng dần, có nút dừng, đánh dấu traffic giả để không vào báo cáo; hoặc dồn traffic thật vào ít pod hơn (rút dần pod khỏi LB) để đo sức một pod với tải thật.

### 3.6 Load test đúng cách
- **Open model** (tốc độ đến cố định), không phải số người dùng cố định: closed model tự giảm tải khi hệ chậm và giấu điểm gãy ([performance](../../../01-software-engineering/performance/README.md)).
- Bốn bài: *load* (đỉnh dự kiến, 30 phút), *stress* (tăng tới gãy), *spike* (×5 trong 10 giây), *soak* (70% trong 8 giờ, tìm rò).
- Trộn endpoint và tham số theo tỉ lệ thật; khóa ngẫu nhiên phân bố lệch, không phải một ID.
- Máy tạo tải không được là nút thắt.
- Làm nóng JVM trước khi đo.

## 4. Code minh họa

### 4.1 Sai
```js
export const options = { vus: 100, duration: '1m' };   // hệ chậm gấp 10 → tải tự giảm 10 lần, "không lỗi gì"
```

### 4.2 Đúng: tìm sức một pod
```js
import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    staircase: {
      executor: 'ramping-arrival-rate',
      startRate: 50, timeUnit: '1s', preAllocatedVUs: 200, maxVUs: 2000,
      stages: [100, 150, 200, 250, 300, 350, 400, 450].flatMap((rate) => [
        { target: rate, duration: '15s' },
        { target: rate, duration: '105s' },
      ]),
    },
  },
  thresholds: {
    http_req_failed: [{ threshold: 'rate<0.01', abortOnFail: true, delayAbortEval: '30s' }],
    http_req_duration: ['p(99)<300'],
    dropped_iterations: ['count==0'],           // khác 0: máy tạo tải không đẩy kịp
  },
};

export default function () {
  const productId = Math.floor(Math.pow(Math.random(), 3) * 100000);   // lệch: vài sản phẩm rất hot
  const response = http.get(`${__ENV.BASE_URL}/products/${productId}`, { tags: { name: '/products/{id}' } });
  check(response, { ok: (r) => r.status === 200 });
}
```

Bảng kế hoạch, sống trong git:

| Tài nguyên | Sức (đo ngày) | Đang dùng đỉnh | % | Hết ở mức tải | Lead time |
| :--- | ---: | ---: | ---: | ---: | :--- |
| App (24 pod) | 8.400 rps (12/12) | 3.100 | 37% | ×2,7 | 1–3 phút |
| Kết nối DB | 270 | 180 | 67% | ×1,5 ⚠️ | giảm pool: 1 ngày |
| DB CPU | 100% | 41% | 41% | ×2,0 | nâng cỡ: hẹn 1 tuần |
| Đối tác X | 800 rps | 390 | 49% | ×2,0 | hợp đồng: 3 tuần |

(Số minh họa.) Đọc cột "hết ở mức tải": nhỏ nhất là việc phải làm trước.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Sức đo *tại SLO* | hứa đúng thứ khách nhận | sau điểm gãy, thông lượng vẫn tăng nhưng p99 đã vỡ |
| Có cột lead time | biết phải quyết định *khi nào* | hợp đồng không autoscale được |
| Ghi ngày đo | mã đổi thì sức đổi | số cũ quá 3 tháng phải đo lại |

### 4.3 Legacy corner
Monolith một máy, không test được: dùng số thật. Vẽ rps theo CPU qua hai tuần, kéo đường thẳng tới 70%. Thô nhưng tốt hơn đoán; dừng ở vùng tuyến tính, đừng kéo tới 100%.

## 5. Quan sát & đo đạc
```promql
max_over_time(sum(rate(http_server_requests_seconds_count{application="orders"}[1m]))[7d:1m])       # đỉnh tuần
predict_linear(node_filesystem_avail_bytes{mountpoint="/data"}[14d], 90*86400) < 0                  # đĩa hết trong 90 ngày
```
Mỗi tháng: so dự báo với thật, ghi sai số. Mỗi bản lớn: chạy lại bài đo một pod, đỏ khi sức giảm > 10%.

## 6. Trade-offs & khi nào KHÔNG dùng
Đang dùng 5% sức và tăng 10% mỗi tháng: đừng lập kế hoạch cầu kỳ; đặt cảnh báo ở 50%. Dư quá nhiều cũng là lỗi: headroom 80% là tiền ([AWS-09](../../aws-cloud/09-cost-awareness/README.md)).

Không đoán được đỉnh thì chuẩn bị *giảm tải có trật tự*: rate limit, hàng đợi, trang chờ, tắt tính năng phụ. Thường rẻ hơn mua đủ sức cho đỉnh 5 phút mỗi năm.

## 7. Cạm bẫy production
1. **Nhân tuyến tính** từ 1 pod lên 50.
2. **Quên phụ thuộc:** đối tác, hạn mức API của cloud, NAT gateway, IP trong subnet.
3. **Test cache nóng, production lạnh** sau deploy.
4. **Test vào đối tác thật** → bị khóa tài khoản, hoặc gửi 50.000 SMS.
5. **Dùng p99 trung bình của các pod.**
6. **Retry của client** không có trong kịch bản.

## 8. Liên hệ thực tế công việc
- Nếu tải tăng gấp đôi sáng mai, thứ gì trong hệ của bạn gãy đầu tiên? Bạn *biết* hay *đoán*?

## 9. Self-check — Explain-back
1. Bốn con số để tính số pod?
2. Dùng Little's Law tính số kết nối DB cần.
3. Vì sao mục tiêu 65% chứ không phải 90%?
4. Staging nhỏ trả lời được câu gì?
5. Vì sao cột lead time quan trọng?

## 10. Cheatsheet 1 trang
- `N = đỉnh ÷ (sức@SLO × 0,65)`, cộng mất-một-AZ, kiểm kết nối DB lúc rolling.
- `L = λW`.
- Chờ ∝ ρ/(1−ρ).
- Open model; load, stress, spike, soak.
- Bảng: sức, dùng, hết ở ×?, lead time, ngày đo.

## 11. Tài liệu tham khảo
- Google *SRE Book*: [Software engineering in SRE (capacity planning)](https://sre.google/sre-book/software-engineering-in-sre/) · [Handling overload](https://sre.google/sre-book/handling-overload/).
- Neil Gunther, *Guerrilla Capacity Planning* (USL) · Brendan Gregg, *Systems Performance*, ch. 2 · [k6: arrival-rate executors](https://grafana.com/docs/k6/latest/using-k6/scenarios/executors/ramping-arrival-rate/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
