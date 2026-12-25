---
id: DIST-02
title: "CAP & PACELC"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-02 · CAP & PACELC

> **TL;DR** — CAP nói đúng một điều hẹp: **khi mạng bị chia cắt**, một hệ thống có bản sao phải chọn giữa *từ chối phục vụ* (giữ nhất quán) và *phục vụ dữ liệu có thể sai* (giữ sẵn sàng). Không phải "chọn 2 trong 3".
> - **PACELC** nói phần còn lại, quan trọng hơn hằng ngày: không có partition thì đánh đổi **độ trễ** với nhất quán.
> - "C" của CAP là **linearizability**, không phải "C" của ACID.
> - Lựa chọn làm theo *từng thao tác*, không theo cả hệ thống: đọc số dư để hiển thị khác với đọc để trừ tiền.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-01](../01-fallacies/README.md) |

**Phạm vi bắt buộc**
- CAP hiểu đúng (chỉ khi partition)
- PACELC
- consistency models: linearizable, sequential, causal, eventual

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- "Hệ thống CA" có tồn tại không? → §3.2
- Linearizability khác serializability ra sao? → §3.4

**Ý tưởng lab / demo**
- Thí nghiệm nhỏ: đọc từ replica khi partition, quan sát stale read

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
| 1 (60') | §1–§3.2 | E1, E2 | giải thích được vì sao "chọn 2 trong 3" là sai |
| 2 (75') | §3.3–§3.5 | E3, E4 | xếp được một chuỗi đọc/ghi vào đúng mức nhất quán |
| 3 | §4–§8 | [lab/](./lab/README.md), E5–E8 | chọn được mức nhất quán cho từng API và bảo vệ được |

**Hướng tiếp cận:** đừng học CAP như định lý để gắn nhãn sản phẩm ("Mongo là CP"). Hãy học nó như câu hỏi thiết kế: *"nếu hai bản sao mất liên lạc ngay lúc này, API này phải làm gì?"*.

## 1. Vấn đề: tại sao phải biết cái này?

Kho hàng có bản sao ở Hà Nội và TP.HCM. Còn **một** chiếc cuối. Cáp giữa hai nơi đứt. Khách ở cả hai đầu cùng bấm mua.
- Cho mua cả hai: bán vượt, phải gọi điện xin lỗi.
- Chặn một đầu: khách ở đó thấy lỗi dù máy chủ vẫn sống.

Không có lựa chọn thứ ba. Thêm tiền, thêm máy, thêm cache không thay đổi điều đó.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** hai thủ thư giữ hai cuốn sổ giống nhau, đồng bộ qua điện thoại. Đường dây đứt. Có người tới mượn cuốn sách cuối cùng.

```mermaid
flowchart TB
    P{"Có partition?"}
    P -->|"Có (PAC)"| Q{"Chọn"}
    Q --> A["A: vẫn trả lời<br/>có thể lệch nhau"]
    Q --> C["C: phía thiểu số<br/>từ chối phục vụ"]
    P -->|"Không (ELC)"| R{"Chọn"}
    R --> L["L: trả lời ngay<br/>từ bản gần nhất"]
    R --> C2["C: chờ các bản<br/>xác nhận, chậm hơn"]
```
**Chỗ ẩn dụ không còn đúng:** thủ thư biết điện thoại hỏng. Node không biết: im lặng có thể là partition, có thể là bên kia đã chết, có thể chỉ chậm.

## 3. Cơ chế bên trong

### 3.1 CAP hiểu đúng
- **C — Linearizability:** mọi thao tác trông như xảy ra tức thời tại một điểm, trên *một bản duy nhất*. Ghi xong thì mọi lần đọc bắt đầu sau đó đều thấy.
- **A — Availability:** *mọi* node còn sống phải trả lời được (không phải lỗi), dù chậm bao lâu. Đây là định nghĩa rất ngặt, khác "99,9% uptime".
- **P — Partition tolerance:** hệ vẫn hoạt động khi mạng bỏ gói tùy ý.

Chứng minh ngắn: hai node N1, N2 mất liên lạc. Ghi `x=1` vào N1. Đọc `x` ở N2. N2 hoặc trả giá trị cũ (mất C), hoặc không trả lời (mất A).

### 3.2 "Hệ thống CA" có tồn tại không?

Với hệ có **nhiều node qua mạng**: không. Partition không phải thứ bạn chọn; nó *xảy ra với bạn*. "Bỏ P" nghĩa là "không biết sẽ làm gì khi mạng đứt", tức hành vi không xác định.

PostgreSQL **một node** thì sao? Không có bản sao để lệch, nên CAP không áp dụng. Gọi nó là "CA" chỉ là cách nói. Đứt mạng giữa app và DB thì app không dùng được DB.

Vì thế câu hỏi đúng là: **khi có partition, CP hay AP?** Và nhiều hệ thực tế *không là cả hai*: PostgreSQL với một replica bất đồng bộ, đọc từ replica, vừa không linearizable, vừa không available theo nghĩa CAP khi ghi (primary chết là không ghi được). Nhãn dán hai chữ cái không đủ để mô tả.

### 3.3 PACELC
Đa số thời gian mạng vẫn tốt. Lúc đó đánh đổi vẫn tồn tại: muốn chắc chắn thì phải *hỏi* bản sao khác, tức chờ.

| Hệ (cấu hình thường gặp) | Khi partition | Bình thường | Ghi chú |
| :--- | :---: | :---: | :--- |
| etcd, ZooKeeper, Consul | C | C | cần đa số để ghi |
| PostgreSQL + replica đồng bộ | C | C | ghi chờ replica |
| PostgreSQL + replica bất đồng bộ, đọc replica | — | L | ghi nhanh, đọc có thể cũ |
| Cassandra, `ONE` | A | L | có thể chỉnh từng câu |
| Cassandra, `QUORUM` | gần C | C | vẫn không linearizable hoàn toàn |
| DynamoDB | tùy lời gọi | L mặc định | `ConsistentRead=true` để đọc mạnh |

Ví dụ bằng số: ba vùng cách nhau 70 ms một vòng. Ghi nhất quán mạnh qua đa số tốn ≥ 70 ms *mỗi lần ghi*, kể cả khi mạng hoàn hảo. Đó là "ELC", và là hóa đơn bạn trả hằng ngày.

### 3.4 Linearizability khác serializability ra sao?

| | Linearizability | Serializability |
| :--- | :--- | :--- |
| Nói về | **một** đối tượng, thao tác đơn | **transaction** nhiều đối tượng |
| Bảo đảm | thứ tự tôn trọng *thời gian thật* | tương đương *một* thứ tự tuần tự nào đó |
| Câu hỏi | "tôi có đọc được bản mới nhất?" | "các transaction có giẫm nhau?" |
| Thiếu nó | đọc từ replica thấy cũ | write skew |

Serializable **không** hứa bạn đọc bản mới nhất: DB được phép xếp transaction của bạn "trước" một transaction đã commit từ lâu. Có cả hai gọi là **strict serializability** (Spanner). Và "C" trong ACID là chuyện khác nữa: dữ liệu thỏa ràng buộc nghiệp vụ.

### 3.5 Các mức nhất quán, từ mạnh tới yếu
Ví dụ: Lan đổi ảnh đại diện, rồi bình luận "ảnh mới nè".

| Mức | Bảo đảm | Có thể thấy gì lạ |
| :--- | :--- | :--- |
| Linearizable | như chỉ có một bản | không |
| Sequential | mọi người thấy *cùng thứ tự*, có thể trễ so với thực tế | tất cả cùng thấy ảnh cũ thêm một lúc |
| Causal | nguyên nhân luôn thấy trước kết quả | hai việc *không liên quan* có thể thấy khác thứ tự |
| Read-your-writes, monotonic reads | bảo đảm cho *một phiên* | người khác thấy trễ ([DIST-04](../04-replication-lag/README.md)) |
| Eventual | ngừng ghi thì rồi sẽ giống nhau | bình luận hiện trước ảnh; F5 thấy ảnh cũ quay lại |

"Eventual" không nói **bao lâu**. Luôn hỏi: trung bình bao lâu, xấu nhất bao lâu, có đo không?

## 4. Code minh họa

### 4.1 Chọn theo từng thao tác
```java
// Hiển thị: chịu được cũ vài giây → replica
@Transactional(readOnly = true)
AccountView view(long id) { return accounts.findView(id); }

// Quyết định: kiểm tra và ghi trong MỘT câu trên primary
@Transactional
void withdraw(long id, long amount) {
    int updated = jdbc.update("UPDATE account SET balance = balance - ? WHERE id = ? AND balance >= ?", amount, id, amount);
    if (updated == 0) throw new InsufficientFunds(id);
}
```

### 4.2 Bảng quyết định cho sản phẩm
| Thao tác | Khi partition | Vì sao |
| :--- | :--- | :--- |
| Xem sản phẩm | trả bản cũ | mất doanh thu nặng hơn giá cũ 1 phút |
| Thêm vào giỏ | nhận, gộp sau | gộp giỏ hàng có quy tắc rõ |
| Giữ chiếc cuối cùng | từ chối ở phía không chắc | bán vượt tốn hơn một lỗi |
| Trừ tiền | từ chối | sai tiền không chấp nhận được |

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Không dùng một mức cho cả hệ | mỗi sai lệch có giá khác nhau | nhất quán mạnh trả bằng độ trễ mọi lúc |
| Điều kiện nằm trong `UPDATE` | không bao giờ âm tiền | không phụ thuộc lần đọc trước đó cũ hay mới |

### 4.3 Bù trừ thay vì ngăn chặn
Nhiều nghiệp vụ thật ra đã AP: máy ATM mất mạng vẫn cho rút tới một hạn mức; hãng bay bán vượt chỗ rồi bồi thường. Hỏi nghiệp vụ: *sai thì sửa được không, giá bao nhiêu?*

### 4.4 Legacy corner
Oracle Data Guard: *Maximum Protection* (đồng bộ, primary dừng nếu mất standby: nghiêng C) và *Maximum Performance* (bất đồng bộ: nghiêng L). *Maximum Availability* ở giữa: đồng bộ khi được, tự lùi về bất đồng bộ khi mất standby. Cấu hình một dòng này là quyết định CAP/PACELC mà đội DBA đã thay bạn chọn; hãy hỏi đang là mức nào.

## 5. Quan sát & đo đạc
- Độ trễ nhân bản theo giây (p50, max).
- Tỉ lệ request bị từ chối vì "không đủ quorum".
- Kiểm chứng: ghi giá trị tăng dần, đọc liên tục từ nhiều node; thấy giá trị *giảm* là vi phạm. [Jepsen](https://jepsen.io/analyses) làm việc này nghiêm túc cho nhiều DB.

## 6. Trade-offs & khi nào KHÔNG dùng
CAP không giúp chọn index, không nói về độ bền khi mất điện, không so tốc độ. Đa số hệ một vùng, một primary: vấn đề hằng ngày là replication lag và transaction, không phải CAP.

## 7. Cạm bẫy production
1. **Dán nhãn rồi yên tâm** — "DB này CP" nhưng driver đang đọc replica.
2. **Kiểm tra ở replica, ghi ở primary** — quyết định trên dữ liệu cũ.
3. **Cho rằng partition hiếm** — GC pause, VM bị treo, firewall sai đều là partition về mặt quan sát.
4. **Không định nghĩa cách gộp** khi chọn A — hai phía lệch và không ai biết bản nào đúng.
5. **Nhầm ba chữ C** — ACID, CAP, và "consistent hashing".

## 8. Liên hệ thực tế công việc
- Với 5 API chính, viết một câu: "nếu mất liên lạc với bản sao, API này sẽ …". Nếu không ai trả lời được, đó là phát hiện.

## 9. Self-check — Explain-back
1. Phát biểu CAP mà không dùng "chọn 2 trong 3".
2. "Hệ CA" sai ở đâu?
3. PACELC thêm gì so với CAP? Vì sao quan trọng hơn hằng ngày?
4. Cho một lịch sử serializable nhưng không linearizable.
5. Một thao tác nên chọn A và một thao tác nên chọn C trong cùng ứng dụng.

## 10. Cheatsheet 1 trang
- Partition → C hoặc A. Bình thường → L hoặc C.
- C của CAP = linearizable. C của ACID = ràng buộc.
- Linearizable: một đối tượng + thời gian thật. Serializable: transaction + một thứ tự nào đó.
- Chọn theo thao tác; hỏi "sai thì sửa giá bao nhiêu?".

## 11. Tài liệu tham khảo
- Gilbert & Lynch — *Brewer's Conjecture…* (2002).
- Martin Kleppmann — [Please stop calling databases CP or AP](https://martin.kleppmann.com/2015/05/11/please-stop-calling-databases-cp-or-ap.html).
- Daniel Abadi — [Consistency Tradeoffs in Modern Distributed Database System Design](https://www.cs.umd.edu/~abadi/papers/abadi-pacelc.pdf).
- [Jepsen — Consistency Models](https://jepsen.io/consistency).
- DDIA, chương 9.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
