---
id: SD-03
title: "Rate Limiter"
domain: 01-software-engineering/system-design
phase: Y1Q4
kind: design
status: draft
prerequisites: []
related_lessons: [PAT-20]
related_existing: []
last_updated: 2026-12-25
---

# SD-03 · Rate Limiter

> **TL;DR** — Rate limiter trả lời "cho qua hay không" cho *mỗi* request, nên nó phải nhanh hơn mọi thứ nó bảo vệ.
> - **Token bucket** là mặc định tốt: cho phép dồn nhẹ, giữ đúng tốc độ trung bình, chỉ 2 số mỗi khóa.
> - Phân tán: một **Lua script** trong Redis, để đọc–tính–ghi là nguyên tử.
> - Redis chết: quyết định trước cho qua (fail-open) hay chặn (fail-closed), theo từng loại API.
> - Trả `429` kèm `Retry-After`, và nói cho client biết còn bao nhiêu.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | System design |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | System Design |
| **Bài học liên quan** | [PAT-20](../patterns/rate-limiter.md) |

**Phạm vi bắt buộc**
- token bucket, leaky bucket, fixed/sliding window
- distributed bằng Redis + Lua
- multi-region
- header trả về

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Sliding window log vs counter? → §5.2
- Rate limit phân tán chính xác đến đâu? → §5.4

**Ý tưởng lab / demo**
- Rate limiter Redis + Lua, test bằng k6

**Tài liệu gốc gợi ý**
- System Design Interview (Alex Xu) vol 1-2
- DDIA
- ByteByteGo
- High Scalability blog

**Gói đầu ra**
- [x] Toàn bộ file này theo [system-design-template](templates/system-design-template.md)
- [x] Estimation có số, ≥ 1 sơ đồ Mermaid, mục trade-off
- [x] _(tùy chọn)_ prototype trong thư mục `<slug>-prototype/` nếu brief có ý tưởng

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Statement
Một khách viết vòng lặp sai, gửi 3.000 req/s, làm chậm 5.000 khách khác. Cần giới hạn theo khách, công bằng, không làm chậm người dùng đúng mực.

Ba mục đích khác nhau, đừng trộn: **công bằng/gói cước** (theo khách), **chống dò mật khẩu** (theo tài khoản + IP), **bảo vệ hệ thống khi quá tải** (load shedding, theo năng lực, không theo khách).

## 2. Requirements
**Chức năng:** luật theo API key, người dùng, IP, endpoint; nhiều luật cùng lúc (10/giây *và* 5.000/giờ); đổi luật không cần deploy; header cho client.
**Phi chức năng:** thêm < 2 ms ở p99; sai số ≤ 5% chấp nhận được; Redis chết không làm API chết.
**Không làm:** chống DDoS tầng mạng (việc của CDN/WAF).

## 3. Initial Thinking
| | Tính | Kết quả |
| :--- | :--- | ---: |
| Request | 500 triệu/ngày | ~5.800 QPS, đỉnh 25.000 |
| Kiểm tra Redis | 1 script mỗi request | 25.000/s: **một node đủ** |
| Khóa đang hoạt động | 2 triệu khách × 2 luật | 4 triệu |
| Bộ nhớ, token bucket | ~120 B mỗi khóa (gồm phần đệm của Redis) | ~500 MB |
| Bộ nhớ, sliding log | 5.000 timestamp × ~60 B mỗi khách nặng | 300 KB *mỗi khách* |

Kết luận: tài nguyên không phải vấn đề, trừ khi chọn sliding log. Vấn đề là tính nguyên tử, độ trễ thêm, và hành vi khi Redis hỏng.

## 4. Architecture Design + API
```mermaid
flowchart LR
    C[Client] --> G["API Gateway / Filter"]
    G --> L["Bộ đếm tại chỗ<br/>(chặn sớm kẻ đã vượt xa)"]
    L --> R[("Redis + Lua")]
    G -->|"được phép"| S[Service]
    G -->|"429"| C
    CF[(Luật)] -.->|"tải lại mỗi 30 s"| G
```
```http
HTTP/1.1 429 Too Many Requests
Retry-After: 3
RateLimit-Policy: "burst";q=10;w=1
RateLimit: "burst";r=0;t=3
Content-Type: application/problem+json
```
Dạng `RateLimit`/`RateLimit-Policy` là bản nháp IETF; nhiều API vẫn dùng `X-RateLimit-Limit/Remaining/Reset`. Chọn một, ghi vào tài liệu.

Đặt ở đâu: gateway cho luật chung theo khách; trong service cho luật nghiệp vụ ("5 lần OTP mỗi giờ").

## 5. Deep Dive

### 5.1 Năm thuật toán
| Thuật toán | Nhớ gì | Điểm yếu |
| :--- | :--- | :--- |
| Fixed window | 1 số | **gấp đôi ở ranh giới**: 100 ở 0:59 và 100 ở 1:00 |
| Sliding log | mọi timestamp | tốn bộ nhớ |
| Sliding counter | 2 số | gần đúng |
| **Token bucket** | số token, thời điểm | phải giải thích hai tham số |
| Leaky bucket (hàng đợi) | hàng đợi | thêm độ trễ; ra đều tuyệt đối |

**Token bucket:** xô chứa tối đa `B` token, nhỏ thêm `r` mỗi giây, mỗi request lấy một. `r` = tốc độ bền vững, `B` = mức dồn cho phép. r=10, B=20: khách rảnh lâu được bắn 20 cái liền, sau đó 10/giây. Trong khoảng t giây bất kỳ tối đa `B + r×t`.

### 5.2 Sliding window log hay counter?
**Log:** `ZSET` chứa timestamp; xóa cái cũ, đếm cái còn lại. Chính xác tuyệt đối; bộ nhớ và CPU tỉ lệ với giới hạn.
**Counter:** đếm cửa sổ hiện tại và cửa sổ trước: `ước lượng = hiện_tại + trước × (phần cửa sổ trước còn nằm trong khung)`. Ở giây 15 của phút, trước = 80, hiện tại = 30: `30 + 80 × 0,75 = 90`.
Nó giả định request ở cửa sổ trước rải đều. Dồn hết vào cuối phút trước thì ước lượng *thấp* hơn thật; dồn vào đầu thì cao hơn. Hai số cho mỗi khóa đổi lấy sai số nhỏ là món hời.

Chọn log khi giới hạn nhỏ và sai là đắt: "5 mã OTP mỗi giờ".

### 5.3 Nguyên tử bằng Lua
`GET` → tính → `SET` từ app là race: hai request cùng thấy còn 1 token.
```lua
-- KEYS[1]=khóa  ARGV: rate, capacity, cost
local rate, capacity, cost = tonumber(ARGV[1]), tonumber(ARGV[2]), tonumber(ARGV[3])
local t = redis.call('TIME')                         -- giờ của Redis: một đồng hồ duy nhất cho mọi instance
local now = t[1] + t[2] / 1000000
local state = redis.call('HMGET', KEYS[1], 'tokens', 'at')
local tokens = tonumber(state[1]) or capacity
local at = tonumber(state[2]) or now
tokens = math.min(capacity, tokens + math.max(0, now - at) * rate)
local allowed = tokens >= cost
if allowed then tokens = tokens - cost end
redis.call('HSET', KEYS[1], 'tokens', tokens, 'at', now)
redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / rate * 1000) + 1000)   -- xô đầy lại thì quên được
local retry = allowed and 0 or (cost - tokens) / rate
return { allowed and 1 or 0, math.floor(tokens), math.ceil(retry * 1000) }
```
Nhiều luật cho một request: kiểm tra *tất cả* trong một script rồi mới trừ, nếu không luật thứ hai chặn mà luật thứ nhất đã trừ token. Trên Redis Cluster các khóa phải chung hash tag: `rl:{client42}:burst`.

### 5.4 Rate limit phân tán chính xác đến đâu?
- **Một Redis, một script:** chính xác, trừ khi failover (nhân bản bất đồng bộ nên mất vài giây đếm).
- **Đếm tại chỗ, đồng bộ định kỳ:** N instance, đồng bộ mỗi 1 giây: vượt tối đa khoảng *lượng một giây trên toàn cụm*. Nhanh nhất, lỏng nhất.
- **Chia hạn mức tĩnh** (giới hạn/N): sai khi tải lệch giữa các instance.
- **Xin theo lô:** mỗi instance lấy 20 token một lần từ Redis: giảm 20 lần số lệnh, sai số ≤ 20 × N.
- **Nhiều vùng:** đếm chung nghĩa là mỗi request chờ 100+ ms. Thực tế: mỗi vùng một hạn mức, hoặc đồng bộ bất đồng bộ và chấp nhận vượt trong vài giây.

Câu hỏi phải hỏi nghiệp vụ: *vượt 5% trong 2 giây có hại gì không?* Với gói cước: không, đối soát theo log cuối tháng. Với OTP: có, dùng bản chính xác.

### 5.5 Chọn khóa
IP: cả công ty hoặc cả nhà mạng di động (CGNAT) chung một IP; IPv6 thì một người có cả dải /64. API key/người dùng tốt hơn. Đăng nhập: giới hạn theo *cả* tài khoản lẫn IP, và đừng khóa cứng tài khoản (kẻ xấu khóa được người khác). Lấy IP từ `X-Forwarded-For` chỉ khi do proxy *của mình* ghi.

## 6. Bottlenecks
1. **Một khách khổng lồ** = một khóa nóng → chặn sớm ở bộ đếm tại chỗ khi đã biết họ vượt.
2. **Độ trễ Redis** cộng vào mọi request → cùng AZ, timeout 20 ms, pipelining.
3. **×10 (250.000/s):** Redis Cluster theo khách, hoặc xin theo lô.

## 7. Failure Handling
| Hỏng | Cách |
| :--- | :--- |
| Redis chậm/chết, API đọc thường | **fail-open** + giới hạn tại chỗ thô + alert |
| Redis chết, OTP/đăng nhập | **fail-closed**, hoặc bộ đếm DB |
| Luật sai (0 req/s) | giá trị được kiểm tra khi nạp; giữ luật cũ; chế độ *chỉ ghi log* cho luật mới |
| Client bị 429 thử lại ngay | `Retry-After` + jitter; tài liệu mẫu cho client |
| Đồng hồ Redis lùi sau failover | `math.max(0, now - at)` |

## 8. Trade-offs
- Token bucket thay sliding log: mất độ chính xác tuyệt đối, được bộ nhớ và cho phép dồn.
- Tập trung (Redis) thay tại chỗ: thêm ~1 ms, được độ chính xác.
- Fail-open: ưu tiên phục vụ, chấp nhận vài phút không giới hạn.
- *Không cần tự viết* nếu gateway (Envoy, Kong, nginx `limit_req`, AWS API Gateway) đã đủ. Tự viết khi luật phụ thuộc nghiệp vụ.

## 9. Final Summary
Token bucket + Lua + giờ của Redis; khóa theo khách; 429 có `Retry-After`; quyết trước fail-open hay closed. Độ chính xác là một *lựa chọn có giá*.

**Lab (tự làm, khoảng 2 giờ):** cài script trên với Spring `RedisTemplate`, r=10, B=20. k6: (a) 1 khách 50 req/s trong 10 s → kỳ vọng khoảng `20 + 10×10 = 120` được phép; (b) hai instance app, cùng khách → vẫn ~120; (c) thay bằng GET/SET từ app → đo mức vượt; (d) tắt Redis giữa chừng.

**Câu hỏi mở rộng:** (1) Tính chi phí theo *trọng số* (`cost`) cho API báo cáo nặng gấp 50 lần. (2) Một khách trả tiền gói cao hơn giữa tháng: đổi luật thế nào mà không reset xô? (3) Vì sao rate limit không thay được [load shedding](../backend-architecture/09-circuit-breaker-bulkhead/README.md)?
