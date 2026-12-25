---
id: DIST-07
title: "Thời gian, đồng hồ & thứ tự"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-07 · Thời gian, đồng hồ & thứ tự

> **TL;DR** — Không có "bây giờ" chung cho hai máy. Đồng hồ lệch nhau vài mili giây tới vài giây, và có thể **chạy lùi**.
> - **Wall clock** (`currentTimeMillis`): để hiển thị, để ghi ngày giờ. **Monotonic** (`nanoTime`): để đo khoảng thời gian, timeout.
> - "Bản ghi có timestamp lớn hơn là bản mới hơn" (LWW) **mất dữ liệu im lặng** khi đồng hồ lệch.
> - **Lamport clock:** nếu A gây ra B thì L(A) < L(B). Chiều ngược lại **không** đúng. **Vector clock** phát hiện được hai việc *đồng thời*.
> - Cần thứ tự thì để *một nơi* cấp số: version trong DB, offset của Kafka.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-06](../06-raft-consensus/README.md) |

**Phạm vi bắt buộc**
- clock skew, NTP
- wall clock vs monotonic clock
- Lamport clock
- vector clock
- hybrid logical clock
- last-write-wins nguy hiểm

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Dùng timestamp để quyết định bản ghi mới nhất sai khi nào? → §3.3
- Lamport clock đảm bảo gì và không đảm bảo gì? → §3.4

**Ý tưởng lab / demo**
- Mô phỏng LWW mất dữ liệu do clock skew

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
| 1 (60') | §1–§3.2 | E1, E2 | tìm được một chỗ dùng sai đồng hồ trong code của mình |
| 2 (75') | §3.3–§3.6 | E3, E4 | tính tay được Lamport và vector clock cho một sơ đồ |
| 3 | §4–§8 | [lab/](./lab/README.md), E5–E8 | thay được mọi "mới nhất theo giờ" bằng version |

**Hướng tiếp cận:** mỗi lần thấy so sánh hai timestamp, hỏi: *hai con số này do cùng một đồng hồ sinh ra không?* Không thì phép so sánh đó là phỏng đoán.

## 1. Vấn đề: tại sao phải biết cái này?

Hai server đồng bộ thông tin khách, giữ bản có `updated_at` lớn hơn. Server 1 chạy nhanh 3 giây. 10:00:00 khách sửa địa chỉ qua server 1 (ghi 10:00:03). 10:00:02 khách sửa lại cho đúng qua server 2 (ghi 10:00:02). Đồng bộ: bản *sai* thắng, bản sửa biến mất. Không lỗi, không log. Hàng giao nhầm chỗ.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhiều người viết nhật ký, mỗi người một đồng hồ đeo tay. Ghép nhật ký theo giờ ghi thì sai; ghép theo *"tôi trả lời thư của anh"* thì chắc chắn.

```mermaid
sequenceDiagram
    participant A as Node A
    participant B as Node B
    Note over A: a1 (L=1)
    A->>B: tin nhắn (L=2)
    Note over B: b1 (L=1), rồi nhận: L = max(1,2)+1 = 3
    Note over A: a2 (L=3) — đồng thời với b2
    Note over B: b2 (L=4)
```
**Chỗ ẩn dụ không còn đúng:** đồng hồ đeo tay chỉ lệch. Đồng hồ máy tính còn *nhảy*: NTP kéo lùi, VM bị đóng băng rồi tỉnh dậy.

## 3. Cơ chế bên trong

### 3.1 Vì sao đồng hồ lệch?
Thạch anh trôi khoảng vài chục ppm: 50 ppm ≈ 4,3 giây mỗi ngày. NTP kéo lại; trong mạng nội bộ tốt còn dưới vài mili giây, qua internet hàng chục mili giây. Khi hỏng thì *rất* tệ: NTP bị firewall chặn nhiều tháng, VM khôi phục từ snapshot, máy cấu hình sai múi giờ. Giây nhuận từng làm sập nhiều hệ thống năm 2012; ngày nay các nhà cung cấp thường "bôi đều" giây đó.

### 3.2 Wall clock và monotonic
| | `System.currentTimeMillis()`, `Instant.now()` | `System.nanoTime()` |
| :--- | :--- | :--- |
| Nghĩa | giờ trong ngày | khoảng cách từ một mốc bất kỳ |
| Chạy lùi? | **có** | không |
| So giữa hai máy | gần đúng | **vô nghĩa** |
| Dùng cho | hiển thị, lưu ngày giờ | đo thời gian, timeout, lease nội bộ |

Lỗi hay gặp: đo thời lượng bằng wall clock → thời lượng âm khi NTP chỉnh; hết hạn token/lease tính bằng wall clock của máy khác.

### 3.3 Dùng timestamp để quyết định bản ghi mới nhất sai khi nào?
**Last-write-wins** sai khi:
1. Đồng hồ các node lệch nhiều hơn khoảng cách giữa hai lần ghi.
2. Hai lần ghi trùng mili giây: phân định tùy tiện.
3. Đồng hồ chạy lùi: node *tự* ghi đè bản mới của chính nó.
4. Hai lần ghi **đồng thời**: không cái nào "mới hơn". LWW vẫn vứt một cái.
5. Một node có đồng hồ ở *tương lai*: bản ghi của nó bất tử cho tới khi thời gian thật đuổi kịp.

LWW chấp nhận được khi mất một bản cập nhật không sao: vị trí tài xế, trạng thái online, cache.

### 3.4 Lamport clock đảm bảo gì và không đảm bảo gì?
Mỗi node giữ số đếm `L`:
- Trước mỗi sự kiện: `L = L + 1`.
- Gửi tin: kèm `L`.
- Nhận tin có `t`: `L = max(L, t) + 1`.

**Bảo đảm:** A *xảy ra trước* B (`A → B`: cùng node và trước, hoặc gửi trước nhận, hoặc bắc cầu) thì `L(A) < L(B)`.
**Không bảo đảm:** `L(A) < L(B)` **không** suy ra A trước B. Có thể chúng đồng thời, không ai biết gì về ai.

Thêm id node để phá hòa: `(L, nodeId)` cho một **thứ tự toàn phần** mà mọi người đồng ý. Thứ tự đó *nhất quán với nhân quả* nhưng không phải thứ tự thời gian thật.

### 3.5 Vector clock
Mỗi node giữ một vector, mỗi phần tử là "tôi đã biết tới sự kiện thứ mấy của node đó".
- `V(A) ≤ V(B)` ở mọi vị trí và khác nhau → A trước B.
- Mỗi bên có chỗ lớn hơn → **đồng thời** → xung đột thật, phải gộp.

Ví dụ giỏ hàng, hai thiết bị: điện thoại `[2,0]`, máy tính `[1,1]` → không so được → giữ cả hai, gộp thành hợp của hai giỏ, vector mới `[2,2]` (hoặc tăng thêm ở node gộp).

Giá: kích thước theo số node tham gia. DB thường theo *replica*, không theo client.

### 3.6 Hybrid logical clock và TrueTime
**HLC** ghép wall clock với bộ đếm logic: gần với giờ thật, vẫn giữ nhân quả, vừa trong 64 bit. CockroachDB, YugabyteDB dùng. Nó cần giới hạn độ lệch: node lệch quá mức (CockroachDB mặc định 500 ms) sẽ tự dừng.

**TrueTime** (Spanner) trả về *khoảng* `[sớm nhất, muộn nhất]` nhờ GPS và đồng hồ nguyên tử, rồi *chờ hết khoảng bất định* trước khi báo commit.

## 4. Code minh họa

### 4.1 Sai
```java
long start = System.currentTimeMillis();
work();
metrics.record(System.currentTimeMillis() - start);          // ❌ có thể âm

if (incoming.updatedAt().isAfter(current.updatedAt())) save(incoming);   // ❌ hai đồng hồ
```

### 4.2 Version do một nơi cấp
```sql
UPDATE customer SET address = :address, version = version + 1, updated_at = now()
WHERE id = :id AND version = :expectedVersion;        -- 0 dòng = có người sửa trước, báo cho người dùng
```
```java
/** Áp dụng sự kiện đồng bộ: so version của DB nguồn, không so giờ. */
void apply(CustomerChanged event) {
    jdbc.update("""
        INSERT INTO customer_copy(id, address, version) VALUES (?, ?, ?)
        ON CONFLICT (id) DO UPDATE SET address = excluded.address, version = excluded.version
        WHERE customer_copy.version < excluded.version""", event.id(), event.address(), event.version());
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Version thay cho `updated_at` | không âm thầm mất lần sửa của khách | một row lock là một trọng tài duy nhất |
| Vẫn giữ `updated_at` | người đọc cần giờ | chỉ để hiển thị, không để quyết định |
| `Clock` tiêm vào | test được "cuối tháng", "hết hạn" | không phụ thuộc giờ máy |

### 4.3 Khi buộc phải so giờ giữa hai máy
Chừa biên: token hết hạn lúc T, coi là hợp lệ tới `T + 60 s` (clock skew cho JWT). Lấy giờ từ **một** nguồn: `now()` của DB thay vì giờ của từng app.

Trong PostgreSQL, `now()` là giờ **bắt đầu transaction**; `clock_timestamp()` là giờ thật lúc gọi. Transaction dài commit muộn mang `now()` cũ: job "lấy bản ghi mới từ lần trước theo `updated_at`" sẽ **bỏ sót** chúng.

### 4.4 Legacy corner
JBoss và Oracle ở hai máy: `new Date()` và `SYSDATE` là hai đồng hồ. Chọn một, thường là DB. Java 7 không có `java.time`: dùng Joda-Time hoặc lớp `TimeSource` tự viết để test được. Lưu `TIMESTAMP WITH TIME ZONE` hoặc UTC; đừng lưu giờ địa phương không kèm múi giờ.

## 5. Quan sát & đo đạc
- `chronyc tracking` / `ntpq -p`: độ lệch hiện tại. Trên Windows: `w32tm /query /status`.
- Metric `node_timex_offset_seconds` (node_exporter); alert khi > 100 ms.
- Đếm số lần "bản cũ tới sau" bị version từ chối.

## 6. Trade-offs & khi nào KHÔNG dùng
| Cần gì | Dùng |
| :--- | :--- |
| Hiển thị, báo cáo | wall clock, UTC |
| Đo thời lượng | monotonic |
| Thứ tự trong một bản ghi | version của DB |
| Thứ tự trong một luồng | offset, sequence |
| Phát hiện sửa đồng thời ở nhiều nơi | vector clock hoặc CRDT |

Vector clock hiếm khi cần trong ứng dụng doanh nghiệp có một DB chính. Đừng dựng nó chỉ vì đọc được.

## 7. Cạm bẫy production
1. **Đồng bộ tăng dần theo `updated_at`** — bỏ sót transaction commit muộn → chồng khoảng thời gian, hoặc dùng CDC.
2. **Lease/khóa tính bằng wall clock của client** → [DIST-14](../14-distributed-lock-fencing/README.md).
3. **UUIDv7/Snowflake coi là thứ tự tuyệt đối** — chỉ *gần* đúng theo thời gian; Snowflake phải xử lý đồng hồ lùi.
4. **Sắp log của nhiều máy theo timestamp rồi kết luận nhân quả** → dùng trace id.
5. **Cron theo giờ địa phương** — đổi giờ mùa hè: chạy hai lần hoặc không chạy.

## 8. Liên hệ thực tế công việc
- Tìm `updated_at >`, `isAfter(`, `currentTimeMillis() -` trong code. Mỗi chỗ: hai đồng hồ hay một?

## 9. Self-check — Explain-back
1. Khi nào dùng `nanoTime`, khi nào `currentTimeMillis`?
2. Cho kịch bản LWW mất dữ liệu.
3. L(A)=5, L(B)=9: kết luận được gì?
4. Vector `[3,1,0]` và `[2,2,0]`: quan hệ gì?
5. Vì sao đồng bộ theo `updated_at` bỏ sót bản ghi?

## 10. Cheatsheet 1 trang
- Hai máy = hai đồng hồ = không so.
- Đo → `nanoTime`. Hiển thị → UTC. Thứ tự → version/offset.
- A→B ⟹ L(A)<L(B); không có chiều ngược.
- Vector không so được = đồng thời = phải gộp.
- Token/lease: chừa biên lệch đồng hồ.

## 11. Tài liệu tham khảo
- Leslie Lamport — [Time, Clocks, and the Ordering of Events](https://lamport.azurewebsites.net/pubs/time-clocks.pdf) (1978).
- DDIA, chương 8 — Unreliable Clocks.
- Kulkarni et al. — *Logical Physical Clocks* (HLC, 2014).
- Corbett et al. — *Spanner* (2012), mục TrueTime.
- Justin Sheehy — [There is No Now](https://queue.acm.org/detail.cfm?id=2745385).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
