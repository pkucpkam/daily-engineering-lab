---
id: DIST-14
title: "Distributed lock & fencing token"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-13]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-14 · Distributed lock & fencing token

> **TL;DR** — Khóa phân tán có **thời hạn**, nên người giữ khóa có thể *mất khóa mà không biết* (GC pause, mạng chậm). Vì vậy khóa một mình không bao giờ đủ để bảo vệ tính đúng.
> - Hỏi trước: khóa để **hiệu quả** (tránh làm trùng việc, trùng cũng không sao) hay để **đúng** (trùng là mất tiền)?
> - Hiệu quả → Redis `SET key token NX PX` là đủ.
> - Đúng → **fencing token**: số tăng dần đi cùng mọi lệnh ghi, và *nơi lưu trữ* từ chối số cũ.
> - Dữ liệu ở một DB thì dùng khóa/constraint của chính DB đó. Không cần khóa phân tán.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-13](../13-cqrs-event-sourcing/README.md) |

**Phạm vi bắt buộc**
- lock bằng Redis SET NX PX
- Redisson
- tranh luận Redlock (Kleppmann vs antirez)
- GC pause làm lock hết hạn
- fencing token
- lock bằng DB/etcd

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao distributed lock không có fencing token là không an toàn? → §3.3
- Khi nào nên dùng lock DB thay Redis? → §3.6

**Ý tưởng lab / demo**
- Mô phỏng GC pause làm 2 client cùng giữ lock, sửa bằng fencing token

**Tài liệu gốc gợi ý**
- Designing Data-Intensive Applications
- Kafka: The Definitive Guide
- Raft paper (raft.github.io)
- Jepsen analyses
- microservices.io

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | vẽ lại được kịch bản GC pause mà không nhìn bài |
| 2 (75') | §3.4–§4 | E3, E4 | tóm tắt được tranh luận Redlock theo cả hai phía |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | thay được một khóa Redis bằng một constraint |

**Hướng tiếp cận:** trước khi hỏi "khóa bằng gì", hãy hỏi "nếu *hai* người cùng vào thì mất gì?". Trả lời xong, thường bạn không cần khóa phân tán nữa.

## 1. Vấn đề: tại sao phải biết cái này?

Hai instance cùng chạy job trả lãi. Đội thêm khóa Redis TTL 30 giây. Chạy tốt 8 tháng. Một đêm, instance 1 lấy khóa, đọc danh sách, rồi GC dừng 40 giây. Khóa hết hạn. Instance 2 lấy khóa, trả lãi xong. Instance 1 tỉnh dậy *ở dòng kế tiếp*, trả lãi lần hai. Nó không hề biết mình đã mất khóa.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** thẻ phòng khách sạn hết hạn lúc 12 giờ. Bạn ngủ quên tới 14 giờ, phòng đã giao người khác. *Thẻ của bạn vẫn trong túi*; chỉ có **ổ khóa cửa** mới ngăn được bạn vào.

```mermaid
sequenceDiagram
    participant A as Client A
    participant L as Dịch vụ khóa
    participant B as Client B
    participant S as Kho dữ liệu
    A->>L: xin khóa → token 33
    Note over A: GC dừng 40 giây… khóa hết hạn
    B->>L: xin khóa → token 34
    B->>S: ghi (token 34) ✅
    Note over A: tỉnh dậy, tưởng còn giữ khóa
    A->>S: ghi (token 33) ❌ từ chối: đã thấy 34
```
**Chỗ ẩn dụ không còn đúng:** ổ khóa khách sạn tự biết giờ. Kho dữ liệu thì không, trừ khi bạn dạy nó so token.

## 3. Cơ chế bên trong

### 3.1 Khóa Redis đúng cách
```text
SET lock:payout <chuỗi ngẫu nhiên> NX PX 30000
```
- `NX`: chỉ đặt khi chưa có. `PX`: hết hạn, để người giữ chết thì khóa tự nhả.
- Giá trị ngẫu nhiên: để chỉ *chủ* mới xóa được. `DEL` trực tiếp có thể xóa khóa của người khác:
```lua
if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end
```
`SETNX` rồi `EXPIRE` là hai lệnh: chết ở giữa = khóa vĩnh viễn.

### 3.2 Gia hạn (watchdog)
Redisson `lock()` không truyền thời hạn: TTL 30 giây, tự gia hạn mỗi 10 giây. Giải quyết "việc lâu hơn TTL", **không** giải quyết GC pause: watchdog nằm trong cùng JVM, cũng bị dừng.

### 3.3 Vì sao khóa Redis không có fencing token là không an toàn?
Ba nguồn làm hai người cùng tin mình giữ khóa:
1. **Người giữ dừng lại:** GC, CPU throttling, VM bị di chuyển, máy tính ngủ. Kiểm tra "còn khóa không?" ngay trước khi ghi không giúp: có thể dừng *giữa kiểm tra và ghi*.
2. **Lệnh ghi bị trễ trên mạng**, tới nơi sau khi khóa đã sang người khác.
3. **Redis failover:** nhân bản bất đồng bộ; primary chết trước khi khóa được sao → replica lên thay không biết có khóa → cấp cho người khác.

Không thời hạn nào đủ dài để loại trừ 1 và 2, vì không có giới hạn trên cho việc bị dừng ([DIST-01](../01-fallacies/README.md)).

**Fencing token** chuyển việc kiểm tra tới nơi *cuối cùng*: kho dữ liệu nhớ token lớn nhất đã thấy và từ chối token nhỏ hơn. Người giữ cũ có tỉnh dậy lúc nào cũng vô hại.

### 3.4 Redlock và cuộc tranh luận
Redlock: xin khóa trên 5 Redis độc lập, đạt ≥ 3 trong thời gian ngắn hơn TTL thì coi là giữ.

| Martin Kleppmann | antirez (tác giả Redis) |
| :--- | :--- |
| Dựa vào giả định về thời gian: đồng hồ nhảy, GC, trễ mạng phá vỡ được | Chỉ cần đồng hồ chạy *gần đúng tốc độ*; GC trước khi có khóa đã được tính |
| Không sinh token tăng dần để fencing | Nếu kho đã so được token, giá trị ngẫu nhiên cũng dùng để kiểm tra-và-ghi được |
| Cho hiệu quả: một Redis là đủ. Cho đúng: dùng hệ consensus + fencing | Nhiều tài nguyên không có chỗ so token; Redlock hợp lý ở đó |

**Rút ra để dùng:** GC pause *sau* khi có khóa thì cả hai bên đồng ý là khóa nào cũng gặp. Vì vậy nếu cần đúng, vẫn phải có kiểm tra ở nơi ghi. Khi đã có kiểm tra ở nơi ghi, khóa chỉ còn vai trò tránh lãng phí, và một Redis là đủ.

### 3.5 Token lấy từ đâu?
Số tăng dần, không lùi khi failover: `revision` của etcd, `zxid`/số thứ tự znode của ZooKeeper, sequence hoặc cột `epoch` của PostgreSQL. `INCR` của Redis: được nếu chấp nhận nó có thể lùi sau failover.

### 3.6 Khi nào nên dùng khóa của DB thay cho Redis lock?
**Khi dữ liệu cần bảo vệ nằm trong chính DB đó**: gần như luôn luôn. Khóa và dữ liệu cùng một nơi thì không còn khe: mất kết nối = rollback = nhả khóa *và* bỏ mọi thay đổi.

| Nhu cầu | Dùng |
| :--- | :--- |
| Không tạo trùng | `UNIQUE` |
| Trừ kho, trừ tiền | `UPDATE … WHERE qty >= n` |
| Sửa qua nhiều màn hình | cột `version` |
| Nhiều bước trên một dòng | `SELECT … FOR UPDATE` |
| Chia việc cho worker | `FOR UPDATE SKIP LOCKED` |
| Chỉ một instance chạy job | `pg_try_advisory_lock`, hoặc ShedLock |

Redis lock hợp khi: tài nguyên *không* ở DB (gọi API ngoài đắt tiền), tần suất rất cao, và trùng thỉnh thoảng là chấp nhận được. Xem [CD-04](../../concept-decisions/redis-lock-vs-db-lock.md).

**Bẫy advisory lock:** gắn với *phiên*. Qua PgBouncer chế độ transaction, hoặc trả connection về pool, khóa còn lại ở connection đó. Dùng bản `_xact_`.

## 4. Code minh họa

### 4.1 Sai
```java
redis.setIfAbsent("lock:payout", "1");          // không hạn: chết là kẹt mãi
try { payInterest(); } finally { redis.delete("lock:payout"); }   // có thể xóa khóa của người khác
```

### 4.2 Fencing ở nơi ghi
```java
long token = lockService.acquire("payout", Duration.ofSeconds(30));    // từ PostgreSQL/etcd, tăng dần
for (Account account : accounts) {
    int updated = jdbc.update("""
        UPDATE account SET balance = balance + ?, last_token = ?
        WHERE id = ? AND last_token < ?""", interest(account), token, account.id(), token);
    if (updated == 0) throw new LostLeadership(token);                 // có người mới hơn: dừng ngay
}
```
`<` thay vì `<=`: mỗi token chỉ ghi mỗi dòng một lần, nên thử lại trong cùng lượt không cộng hai lần.

Nhưng để ý: B (token 34) chạy *lại từ đầu* thì cộng lãi lần hai cho những dòng A (token 33) đã làm xong trước khi dừng. Fencing chặn người cũ, **không** thay lũy đẳng.

### 4.3 Tốt hơn: không cần khóa để đúng
```sql
INSERT INTO interest_payment(account_id, period, amount) VALUES (:id, '2026-12', :amount)
ON CONFLICT (account_id, period) DO NOTHING;      -- mười instance cùng chạy vẫn đúng
```
Khóa giờ chỉ để khỏi phí công. Mất khóa thì hại duy nhất là tốn CPU.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Unique (tài khoản, kỳ) | mỗi kỳ trả đúng một lần, kể cả chạy lại tháng sau | đúng không phụ thuộc thời gian |
| Vẫn giữ khóa | không để 5 instance cùng quét 10 triệu dòng | khóa cho hiệu quả |

### 4.4 Legacy corner
Quartz clustered (`QRTZ_LOCKS`, `SELECT … FOR UPDATE`) là khóa DB và hoạt động tốt; `@DisallowConcurrentExecution` cần nó. "Cờ đang chạy" trong bảng (`IS_RUNNING = 'Y'`) không có thời hạn: server chết là phải sửa tay. Thêm `expires_at` và `owner`.

## 5. Quan sát & đo đạc
- Thời gian giữ khóa p99 so với TTL: vượt 50% là đáng lo.
- Số lần nhả khóa thất bại vì *không còn là chủ*: mỗi lần là một lần suýt tai nạn.
- Số lần ghi bị fencing từ chối.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Redis một node | Redlock | etcd/ZooKeeper | DB |
| :--- | :--- | :--- | :--- | :--- |
| Độ trễ | < 1 ms | vài ms | 5–20 ms | 1–5 ms |
| Failover an toàn | không | tùy giả định | có | theo HA của DB |
| Token tăng dần | không | không | có | có |
| Thêm hạ tầng | thường đã có | 5 Redis | có | không |

## 7. Cạm bẫy production
1. **TTL đặt theo trung bình** — p99.9 của công việc vượt TTL.
2. **Khóa bên trong transaction** — nhả khóa *trước* khi transaction commit → người sau đọc dữ liệu cũ. Nhả sau commit.
3. **Khóa quá rộng** (`lock:inventory`) thay vì theo id — thành nút cổ chai.
4. **Không có đường lui khi Redis chết** — quyết định trước: dừng hay chạy không khóa.
5. **Khóa để chống bấm hai lần** — idempotency key mới đúng.

## 8. Liên hệ thực tế công việc
- Liệt kê mọi khóa phân tán trong hệ thống. Với mỗi cái: để đúng hay để hiệu quả? Cái nào "để đúng" mà không có kiểm tra ở nơi ghi?

## 9. Self-check — Explain-back
1. Vẽ kịch bản GC pause và chỉ chỗ fencing chặn.
2. Vì sao kiểm tra lại khóa ngay trước khi ghi là chưa đủ?
3. Watchdog giải quyết gì và không giải quyết gì?
4. Tóm tắt hai phía của tranh luận Redlock trong bốn câu.
5. Vì sao fencing không thay được lũy đẳng?

## 10. Cheatsheet 1 trang
- Đúng hay hiệu quả? Trả lời trước.
- Dữ liệu trong DB → UNIQUE / điều kiện trong UPDATE / FOR UPDATE.
- Redis: `SET NX PX` + giá trị ngẫu nhiên + xóa bằng Lua.
- Cần đúng ngoài DB → etcd + fencing ở nơi ghi.
- Nhả khóa sau commit.

## 11. Tài liệu tham khảo
- Martin Kleppmann — [How to do distributed locking](https://martin.kleppmann.com/2016/02/08/how-to-do-distributed-locking.html).
- antirez — [Is Redlock safe?](http://antirez.com/news/101).
- [Redis — Distributed Locks](https://redis.io/docs/latest/develop/use/patterns/distributed-locks/).
- [PostgreSQL — Advisory Locks](https://www.postgresql.org/docs/current/explicit-locking.html#ADVISORY-LOCKS).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
