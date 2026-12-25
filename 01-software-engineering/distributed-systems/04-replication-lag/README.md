---
id: DIST-04
title: "Replication lag & read-your-writes"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-03]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-04 · Replication lag & read-your-writes

> **TL;DR** — Đọc từ replica nghĩa là đọc *quá khứ*. Ba hiện tượng khó chịu và ba bảo đảm tương ứng:
> - Lưu xong không thấy thay đổi của mình → cần **read-your-writes**.
> - F5 thấy dữ liệu lúc mới lúc cũ → cần **monotonic reads**.
> - Thấy câu trả lời trước câu hỏi → cần **consistent prefix**.
> - Cách sửa từ rẻ tới chắc: đọc primary cho dữ liệu của chính mình; đọc primary N giây sau khi ghi; **theo dõi LSN** và chỉ đọc replica đã bắt kịp.
> - Không bao giờ quyết định ghi dựa trên lần đọc từ replica.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-03](../03-replication-models/README.md) |

**Phạm vi bắt buộc**
- read-your-writes, monotonic reads, consistent prefix
- kỹ thuật: đọc từ primary sau ghi, LSN tracking

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- User vừa cập nhật profile xong refresh lại thấy dữ liệu cũ, sửa thế nào? → §3.3
- Định tuyến đọc sang replica an toàn ra sao? → §3.4

**Ý tưởng lab / demo**
- Tái hiện read-your-writes vi phạm và sửa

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

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | gọi đúng tên ba hiện tượng từ mô tả của khách |
| 2 (75') | §3.3–§4 | E3, E4 | so được bốn cách sửa và chọn cho từng màn hình |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | tái hiện và sửa được "lưu rồi mà vẫn cũ" |

**Hướng tiếp cận:** bắt đầu từ *lời phàn nàn của khách*, không từ kỹ thuật. Mỗi bảo đảm trong bài là câu trả lời cho một câu phàn nàn.

## 1. Vấn đề: tại sao phải biết cái này?

Khách đổi số điện thoại, bấm Lưu, thấy "Thành công". Trang tải lại: số cũ. Bấm Lưu lần nữa. Gọi tổng đài. Nhân viên mở lên thấy số mới. Ticket ghi "không tái hiện được".

Nguyên nhân: ghi vào primary, trang sau đọc từ replica trễ 400 ms. Máy dev chỉ có một DB nên không ai thấy.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** ánh sáng từ các vì sao. Nhìn lên là thấy quá khứ; mỗi ngôi sao (replica) một quá khứ khác nhau.

```mermaid
sequenceDiagram
    participant U as Người dùng
    participant P as Primary
    participant R as Replica (trễ 400 ms)
    U->>P: UPDATE phone = mới
    P-->>U: OK
    U->>R: SELECT phone
    R-->>U: số CŨ ❌
    P-->>R: WAL tới
```
**Chỗ ẩn dụ không còn đúng:** khoảng cách tới sao gần như cố định. Lag thì không: bình thường 5 ms, lúc chạy job đêm có thể 5 phút.

## 3. Cơ chế bên trong

### 3.1 Lag đến từ đâu?
Gửi WAL qua mạng → ghi đĩa ở replica → **replay**. Ba nguồn tăng đột biến:
- Ghi dồn dập trên primary: nhiều tiến trình ghi song song, replay phần lớn tuần tự.
- Truy vấn dài trên replica xung đột với WAL cần áp (vacuum, `ALTER TABLE`).
- Transaction khổng lồ, tạo index, `VACUUM FULL`: sinh nhiều WAL.

### 3.2 Ba bảo đảm theo phiên
| Bảo đảm | Vi phạm nhìn thế nào | Nguyên nhân |
| :--- | :--- | :--- |
| **Read-your-writes** | lưu rồi vẫn thấy cũ | đọc replica chưa có bản ghi của mình |
| **Monotonic reads** | F5: có bình luận, F5 nữa: biến mất | hai lần đọc vào hai replica trễ khác nhau |
| **Consistent prefix** | thấy câu trả lời trước câu hỏi | hai phân mảnh trễ khác nhau |

Chúng yếu hơn linearizability rất nhiều, và đủ cho đa số người dùng: con người so dữ liệu với *những gì họ vừa làm*, không so với đồng hồ toàn cục.

### 3.3 User vừa cập nhật profile xong refresh lại thấy dữ liệu cũ, sửa thế nào?

| Cách | Làm gì | Ưu | Nhược |
| :--- | :--- | :--- | :--- |
| A. Dữ liệu của mình thì đọc primary | màn hình "hồ sơ của tôi" → primary | một dòng, dễ hiểu | vô dụng nếu phần lớn dữ liệu là "của mình" |
| B. Ghi xong thì N giây đọc primary | cookie/Redis: `lastWriteAt` | không đụng từng màn hình | N là đoán; lag > N thì vẫn lỗi |
| C. Trả luôn dữ liệu mới từ lệnh ghi | `UPDATE … RETURNING`, giao diện dùng kết quả đó | không cần đọc lại | tải lại trang thì mất tác dụng |
| D. **Theo dõi LSN** | nhớ LSN lúc commit, chỉ đọc replica đã replay qua nó | chính xác | phải truyền LSN theo phiên |

Khuyên dùng: C cho ngay sau khi lưu, A cho trang cá nhân, D khi replica gánh phần lớn tải đọc và cần chắc. B là bản vá tạm được.

Nhiều thiết bị: người dùng lưu ở điện thoại rồi mở máy tính. Cookie không đi theo; `lastWrite` phải lưu theo *user* ở server.

### 3.4 Định tuyến đọc sang replica an toàn ra sao?
1. **Mặc định là primary.** Chuyển sang replica là *lựa chọn có chủ đích* cho từng truy vấn đã được xem xét, không phải ngược lại.
2. Đọc để **quyết định ghi** thì luôn primary, cùng transaction với lệnh ghi.
3. Loại replica có lag vượt ngưỡng; hết replica tốt thì về primary, *có giới hạn* để primary không chết theo.
4. **Monotonic:** gắn phiên với một replica (`hash(userId) % n`), đổi khi nó chết.
5. Trong Spring: `@Transactional(readOnly = true)` → `AbstractRoutingDataSource` → replica, và nhớ `LazyConnectionDataSourceProxy` vì connection được lấy *trước* khi cờ read-only được đặt.

### 3.5 Theo dõi LSN
```sql
-- sau khi commit, trên primary
SELECT pg_current_wal_lsn();                          -- ví dụ 0/3A1B2C8
-- trước khi đọc, trên replica
SELECT pg_last_wal_replay_lsn() >= '0/3A1B2C8'::pg_lsn;
```
Lấy LSN **sau** commit: lấy trước thì chưa gồm bản ghi commit. Replica chưa tới: chờ tối đa vài chục ms, rồi về primary.

Hỏi LSN trước mỗi lần đọc tốn thêm một vòng. Giảm bằng cách một tiến trình nền đọc LSN của từng replica mỗi 50–100 ms và lưu trong bộ nhớ app; con số hơi cũ chỉ làm bạn *thận trọng hơn*, không bao giờ sai.

`synchronous_commit = remote_apply` cũng cho read-your-writes, trả bằng độ trễ ở mọi COMMIT.

## 4. Code minh họa

### 4.1 Sai
```java
@Transactional
public void transfer(long from, long to, long amount) {
    long balance = replicaAccounts.balanceOf(from);     // ❌ quyết định trên quá khứ
    if (balance >= amount) primaryAccounts.debit(from, amount);
}
```

### 4.2 Bộ định tuyến theo LSN
```java
public final class ReplicaRouter {
    private final Map<String, Long> lastWriteLsn = new ConcurrentHashMap<>();   // thực tế: Redis, TTL 5 phút
    private volatile Map<String, Long> replayedLsn = Map.of();                  // tiến trình nền cập nhật mỗi 100 ms

    public void recordWrite(String userId, long commitLsn) {
        lastWriteLsn.merge(userId, commitLsn, Math::max);
    }

    /** Trả về replica đã có mọi thay đổi của người dùng này, hoặc "primary". */
    public String sourceFor(String userId) {
        long required = lastWriteLsn.getOrDefault(userId, 0L);
        List<String> candidates = replayedLsn.entrySet().stream()
                .filter(replica -> replica.getValue() >= required)
                .map(Map.Entry::getKey).sorted().toList();
        if (candidates.isEmpty()) return "primary";
        return candidates.get(Math.floorMod(userId.hashCode(), candidates.size()));   // cùng user → cùng replica
    }
}
```
LSN dạng `0/3A1B2C8` đổi thành số: `(phần trước << 32) + phần sau`, hoặc để PostgreSQL tính `lsn - '0/0'`.

Gắn phiên bằng hash không đủ cho monotonic khi danh sách ứng viên thay đổi. Muốn chắc: sau mỗi lần đọc, nâng `required` của phiên lên LSN của replica vừa dùng.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Theo LSN, không theo giây | khách không bao giờ thấy thay đổi của mình biến mất | đúng bất kể lag bao nhiêu |
| Không có replica tốt thì về primary | thà chậm hơn chút còn hơn sai | cần giới hạn để primary không quá tải |

### 4.3 Che ở giao diện
Giao diện hiển thị ngay giá trị vừa gửi, đồng bộ ngầm. Rẻ và dễ chịu, nhưng là *mỹ phẩm*: mở tab khác vẫn thấy cũ.

### 4.4 Legacy corner
Ứng dụng JDBC thuần với hai datasource JNDI (`jdbc/main`, `jdbc/report`): kiểm tra màn hình nào dùng `report` để *quyết định* chứ không chỉ hiển thị. Đó là danh sách lỗi tiềm ẩn. Cách sửa rẻ nhất: chuyển riêng những truy vấn đó về `main`.

## 5. Quan sát & đo đạc
- Lag theo *từng* replica, p99 và max, không phải trung bình.
- Dòng canary: mỗi giây ghi `now()` vào primary, đọc ở replica: hiệu số là lag mà *người dùng* cảm nhận.
- `pg_last_xact_replay_timestamp()` tăng cả khi primary rảnh: đừng alert chỉ dựa vào nó.
- Tỉ lệ đọc phải lùi về primary.

## 6. Trade-offs & khi nào KHÔNG dùng
Trước khi thêm replica để giảm tải đọc: index, cache, rồi mới replica. Nếu mọi màn hình đều cần bản mới nhất, replica chỉ còn giá trị dự phòng và báo cáo: hoàn toàn ổn.

## 7. Cạm bẫy production
1. **Kiểm tra trùng trên replica** — "email này chưa có" → tạo hai tài khoản. Dùng unique constraint.
2. **Đọc replica rồi ghi vào cache** — bản cũ được cache thêm 10 phút, *dài hơn* cả lag.
3. **Job nhận sự kiện rồi đọc replica** — sự kiện tới nhanh hơn WAL, job báo "không tìm thấy đơn" → đọc primary, hoặc đưa đủ dữ liệu vào sự kiện.
4. **`readOnly = true` nhưng gọi hàm có ghi** — `cannot execute UPDATE in a read-only transaction`.
5. **ORM giữ bản cũ** trong cache cấp 1/2, cộng thêm vào lag.

## 8. Liên hệ thực tế công việc
- Tìm các ticket "không tái hiện được" có chữ *lưu rồi*, *tải lại*, *lúc có lúc không*. Kiểm tra màn hình đó đọc từ đâu.

## 9. Self-check — Explain-back
1. Ba bảo đảm theo phiên và lời phàn nàn tương ứng.
2. Vì sao "đọc primary trong 5 giây sau khi ghi" chưa chắc đúng?
3. Lấy LSN trước hay sau COMMIT? Vì sao?
4. Vì sao không được kiểm tra trùng trên replica?
5. Vì sao đọc replica rồi cache làm vấn đề nặng thêm?

## 10. Cheatsheet 1 trang
- Mặc định primary; replica là lựa chọn có chủ đích.
- Quyết định ghi → primary, cùng transaction.
- Của mình → `RETURNING` / primary / LSN.
- Monotonic → gắn phiên với một replica.
- Đo lag bằng canary; loại replica quá trễ.

## 11. Tài liệu tham khảo
- DDIA, chương 5 — Problems with Replication Lag.
- [PostgreSQL — Hot Standby](https://www.postgresql.org/docs/current/hot-standby.html), [hàm LSN](https://www.postgresql.org/docs/current/functions-admin.html#FUNCTIONS-RECOVERY-INFO).
- Terry et al. — *Session Guarantees for Weakly Consistent Replicated Data* (1994).
- Spring — [AbstractRoutingDataSource](https://docs.spring.io/spring-framework/docs/current/javadoc-api/org/springframework/jdbc/datasource/lookup/AbstractRoutingDataSource.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
