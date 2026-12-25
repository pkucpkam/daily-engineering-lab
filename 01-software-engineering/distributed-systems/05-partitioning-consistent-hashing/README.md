---
id: DIST-05
title: "Partitioning & Consistent hashing"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-04]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-05 · Partitioning & Consistent hashing

> **TL;DR** — Partitioning chia dữ liệu ra nhiều node để vượt giới hạn một máy. Hai câu hỏi: *khóa này ở đâu?* và *thêm node thì phải chuyển bao nhiêu?*
> - **Range:** quét khoảng nhanh, dễ dồn cục vào một chỗ. **Hash:** rải đều, mất khả năng quét khoảng.
> - `hash % N`: thêm node thứ N+1 làm khoảng `N/(N+1)` số khóa đổi chỗ. **Consistent hashing** chỉ chuyển khoảng `1/(N+1)`.
> - **Virtual node** làm phần chia đều hơn. Cách khác, phổ biến trong hệ thật: chia sẵn số partition cố định lớn rồi *gán* cho node.
> - Hash không cứu được **hot key**: một khóa luôn nằm ở một chỗ.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-04](../04-replication-lag/README.md) |

**Phạm vi bắt buộc**
- range vs hash partitioning
- hot partition
- rebalancing
- consistent hashing & virtual nodes
- secondary index trên dữ liệu phân mảnh

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Thêm 1 node vào cluster hash mod N gây ra gì? → §3.2
- Xử lý hot partition (celebrity key)? → §3.5

**Ý tưởng lab / demo**
- Cài consistent hashing với virtual nodes, đo phân phối key khi thêm/bớt node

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
| 1 (60') | §1–§3.2 | E1, E2 | tính được bao nhiêu khóa phải chuyển khi thêm node |
| 2 (75') | §3.3–§3.6 | E3, E4, [lab/](./lab/README.md) | tự cài được vòng băm trong khoảng 30 dòng |
| 3 | §4–§8 | E5–E8 | chọn được partition key cho một nghiệp vụ và nói được nó hỏng khi nào |

**Hướng tiếp cận:** luôn hỏi hai chiều cùng lúc: dữ liệu có *đều* không, và *truy vấn* có phải hỏi mọi node không. Tối ưu một chiều thì dễ; bài toán nằm ở cả hai.

## 1. Vấn đề: tại sao phải biết cái này?

Cụm cache 4 node, `node = hash(key) % 4`, hit-rate 95%. Cuối tuần sale, thêm node thứ 5. Ngay lập tức 80% khóa trỏ sang node khác, nơi chưa có dữ liệu. Hit-rate rơi còn khoảng 19%. DB nhận gấp 16 lần tải bình thường và sập. Việc *thêm* máy đã giết hệ thống.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tủ hồ sơ. Chia theo vần (range): tìm cả họ Nguyễn dễ, nhưng ngăn N đầy tràn. Chia theo số ngẫu nhiên (hash): ngăn nào cũng vừa, nhưng muốn xem cả họ Nguyễn phải mở mọi ngăn.

```mermaid
flowchart LR
    subgraph ring["Vòng băm 0 … 2⁶⁴"]
      direction LR
      A1["A"] --> k1(("khóa x")) --> B1["B"] --> C1["C"] --> A2["A'"] --> k2(("khóa y")) --> B2["B'"]
    end
```
Khóa thuộc về node **đầu tiên gặp theo chiều kim đồng hồ**: x thuộc B, y thuộc B'. Thêm D vào giữa A và x: chỉ những khóa nằm giữa A và D đổi chủ.

**Chỗ ẩn dụ không còn đúng:** tủ hồ sơ không có ngăn *nóng*. Ở đây hai ngăn cùng số hồ sơ, nhưng một ngăn có hồ sơ của ca sĩ nổi tiếng thì vẫn quá tải.

## 3. Cơ chế bên trong

### 3.1 Range và hash
| | Range | Hash |
| :--- | :--- | :--- |
| Quét khoảng (`tháng 5`) | một, hai partition | mọi partition |
| Phân bố | tùy dữ liệu, dễ lệch | đều nếu nhiều khóa khác nhau |
| Khóa tăng dần (thời gian, sequence) | **mọi ghi dồn vào partition cuối** | rải đều |
| Ví dụ | HBase, CockroachDB, partition theo ngày của PostgreSQL | Cassandra, Redis Cluster, Kafka |

Kết hợp: khóa ghép `(user_id, created_at)`: hash theo `user_id`, sắp theo thời gian *bên trong* partition. Trả lời được "50 đơn gần nhất của khách X" từ một node.

### 3.2 Thêm 1 node vào cluster hash mod N gây ra gì?

Khóa giữ nguyên chỗ chỉ khi `h % N == h % (N+1)`, đúng cho khoảng `1/(N+1)` số khóa.

| N → N+1 | Phải chuyển với `% N` | Với consistent hashing |
| :--- | ---: | ---: |
| 4 → 5 | 80% | 20% |
| 9 → 10 | 90% | 10% |
| 99 → 100 | 99% | 1% |

Cụm càng lớn, `% N` càng tệ. Với cache: chuyển = miss. Với DB: chuyển = chép dữ liệu qua mạng trong khi đang phục vụ.

### 3.3 Consistent hashing và virtual node
Đặt node lên vòng tại `hash(tên node)`. Vấn đề của bản đơn giản: vài điểm ngẫu nhiên chia vòng rất **lệch**, node này gấp nhiều lần node kia; và khi một node chết, *toàn bộ* tải của nó đổ vào đúng một hàng xóm.

**Virtual node:** mỗi node chiếm V điểm (`hash("A#0")`, `hash("A#1")`, …). Độ lệch chuẩn của tải giảm khoảng `1/√V`: V = 100 → ~10%, V = 1.000 → ~3%. Node chết thì tải chia cho *mọi* node còn lại. Máy khỏe hơn thì cho nhiều điểm hơn.

Tìm node: `TreeMap.ceilingEntry(hash(key))`, `O(log(N×V))`; vượt cuối vòng thì quay về `firstEntry()`.

Hàm băm phải ổn định giữa các máy và phân tán tốt: MurmurHash, xxHash, hoặc vài byte của MD5/SHA. `String.hashCode()` phân tán kém cho các chuỗi gần giống nhau.

### 3.4 Số partition cố định: cách hệ thật hay dùng
Tạo sẵn nhiều partition hơn node rất nhiều; khóa → partition **không bao giờ đổi**; chỉ bảng *partition → node* thay đổi.

| Hệ | Số partition |
| :--- | :--- |
| Redis Cluster | 16.384 slot, `CRC16(key) mod 16384` |
| Elasticsearch | số shard chọn lúc tạo index |
| Kafka | số partition của topic, `murmur2(key) % P` |

Thêm node: dời một số partition nguyên vẹn sang. Dễ hiểu, dễ vận hành hơn vòng băm. Nhược: phải đoán số partition lúc đầu. **Kafka:** tăng số partition làm khóa cũ ánh xạ sang chỗ khác, mất thứ tự theo khóa. Vì vậy nên cấp dư ngay từ đầu.

Partition động: tự tách khi quá lớn, tự gộp khi nhỏ (HBase, CockroachDB, DynamoDB).

### 3.5 Xử lý hot partition (celebrity key)?
Hash rải *các khóa*, không chia được *một* khóa. Các cách:

1. **Tách khóa khi ghi:** `views:42#0 … views:42#9`, chọn ngẫu nhiên. Ghi giảm 10 lần mỗi khóa; đọc phải gộp 10. Chỉ làm cho khóa nóng, cần danh sách khóa nóng.
2. **Cache trước partition**, cả cache tại chỗ: tốt cho đọc nóng.
3. **Đổi partition key:** từ `event_id` sang `(event_id, seat_section)`.
4. **Tách riêng khách khổng lồ** ra partition/cụm của họ.
5. **Gộp trước khi ghi** ([write-behind](../../patterns/write-behind-cache.md)).

Phát hiện: đo theo *partition*, không theo trung bình cụm. "CPU cụm 35%" có thể là một node 100% và chín node 28%.

### 3.6 Secondary index trên dữ liệu phân mảnh
Dữ liệu chia theo `user_id`, cần tìm theo `email`:

| | Local index (theo document) | Global index (theo giá trị) |
| :--- | :--- | :--- |
| Index nằm ở | cùng partition với dữ liệu | chia riêng theo `email` |
| Ghi | một node, có thể nguyên tử | hai node, thường bất đồng bộ |
| Đọc theo `email` | **hỏi mọi node**, chậm bằng node chậm nhất | một node |
| Ví dụ | Cassandra 2i, Elasticsearch | DynamoDB GSI |

## 4. Code minh họa

### 4.1 Vòng băm
```java
public final class HashRing {
    private final TreeMap<Long, String> ring = new TreeMap<>();
    private final int virtualNodes;

    public HashRing(int virtualNodes) { this.virtualNodes = virtualNodes; }

    public void add(String node)    { for (int i = 0; i < virtualNodes; i++) ring.put(hash(node + "#" + i), node); }
    public void remove(String node) { for (int i = 0; i < virtualNodes; i++) ring.remove(hash(node + "#" + i)); }

    public String nodeFor(String key) {
        if (ring.isEmpty()) throw new IllegalStateException("Vòng băm chưa có node nào");
        Map.Entry<Long, String> next = ring.ceilingEntry(hash(key));
        return (next != null ? next : ring.firstEntry()).getValue();
    }

    static long hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(digest).getLong();          // chỉ để phân tán, không phải để bảo mật
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```
Đa luồng: đừng sửa `TreeMap` khi người khác đang đọc; tạo bản mới rồi thay tham chiếu `volatile`.

### 4.2 Chọn khóa cho bảng đơn hàng
| Khóa | "Đơn của khách X" | "Đơn trong ngày" | Lệch |
| :--- | :--- | :--- | :--- |
| `created_at` (range) | mọi node | một node | ghi dồn node cuối |
| `order_id` (hash) | mọi node | mọi node | đều |
| **`customer_id` (hash)** | **một node** | mọi node → dùng kho phân tích | khách lớn |

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `customer_id` | màn hình khách xem nhiều nhất phải nhanh | transaction trong một khách ở một node |
| Báo cáo theo ngày chạy ở kho khác | báo cáo không làm chậm bán hàng | tránh hỏi mọi node trên hệ giao dịch |

### 4.3 Legacy corner
Oracle/PostgreSQL trên một máy: partition theo tháng đã giúp nhiều: xóa dữ liệu cũ bằng `DROP PARTITION`, quét ít hơn. Đa số hệ nội bộ dừng ở đây. "Phân mảnh bằng tay" theo chi nhánh (mỗi chi nhánh một schema) là range partitioning; điểm đau là báo cáo toàn quốc và chi nhánh lớn nhất.

## 5. Quan sát & đo đạc
- Theo từng partition: dung lượng, QPS, p99. Chỉ số *max / trung bình*; trên 1,5 là đáng xem.
- Top 20 khóa theo tần suất (`redis-cli --hotkeys` cần chính sách LFU).
- Khi rebalance: tốc độ chép, ảnh hưởng tới p99 của người dùng.

## 6. Trade-offs & khi nào KHÔNG dùng
Chỉ chia khi một máy không đủ: một PostgreSQL tốt phục vụ hàng TB và hàng chục nghìn transaction mỗi giây. Chia rồi thì mất join, unique toàn cục, transaction đơn giản. Thứ tự nên thử: index → cache → replica → partition trong một máy → tách theo chức năng → sharding ([PAT-09](../../patterns/sharding.md)).

## 7. Cạm bẫy production
1. **Khóa tăng dần với range** — một node gánh mọi ghi.
2. **Rebalance tự động lúc quá tải** — node chậm bị coi là chết → chuyển dữ liệu → thêm tải → node khác chậm. Nên để người bấm nút.
3. **Client giữ bảng định tuyến cũ** — ghi vào node không còn là chủ → node phải từ chối và chỉ đường (Redis `MOVED`).
4. **Ít giá trị khác nhau** — chia theo `status` có 4 giá trị thì tối đa 4 partition.
5. **Tăng partition Kafka giữa chừng** — mất thứ tự theo khóa.

## 8. Liên hệ thực tế công việc
- Lấy phân phối số bản ghi theo khách hàng: khách lớn nhất gấp bao nhiêu lần trung vị? Con số đó quyết định `customer_id` có dùng được không.

## 9. Self-check — Explain-back
1. 7 node lên 8 với `% N`: bao nhiêu phần trăm khóa đổi chỗ?
2. Vì sao cần virtual node, kể cả khi hàm băm hoàn hảo?
3. Vì sao Redis Cluster dùng slot cố định thay cho vòng băm?
4. Vì sao hash không cứu được celebrity key? Hai cách chữa.
5. Local index và global index trả giá ở đâu?

## 10. Cheatsheet 1 trang
- Range = quét được, dễ nóng. Hash = đều, không quét được. Ghép = `(hash, sort)`.
- `% N`: chuyển N/(N+1). Vòng băm: 1/(N+1).
- V = 100–1.000 điểm mỗi node.
- Hot key: tách khóa, cache, đổi khóa, cô lập.
- Đo max/trung bình theo partition.

## 11. Tài liệu tham khảo
- Karger et al. — *Consistent Hashing and Random Trees* (1997).
- DDIA, chương 6 — Partitioning.
- [Dynamo paper](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf), mục 4.2 và 6.2.
- [Redis Cluster specification](https://redis.io/docs/latest/operate/oss_and_stack/reference/cluster-spec/).
- [PostgreSQL — Table Partitioning](https://www.postgresql.org/docs/current/ddl-partitioning.html).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
