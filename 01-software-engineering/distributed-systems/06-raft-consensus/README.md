---
id: DIST-06
title: "Consensus & Raft"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-06 · Consensus & Raft

> **TL;DR** — Consensus là làm cho nhiều node **đồng ý về một chuỗi quyết định**, dù một số node chết và mạng chập chờn.
> - **Raft:** bầu một leader; mọi thay đổi đi qua leader; một mục được *commit* khi **đa số** đã ghi xuống đĩa.
> - **Term** là số nhiệm kỳ tăng dần: leader cũ tỉnh dậy thấy term lớn hơn thì tự hạ mình.
> - Cụm `2f+1` node chịu được `f` node chết. 4 node không tốt hơn 3.
> - Mất đa số thì **ngừng ghi**. Đó là chủ ý, không phải lỗi.
> - Bạn hầu như không tự viết Raft; bạn dùng etcd/Consul/KRaft, và cần hiểu vì sao nó dừng.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-05](../05-partitioning-consistent-hashing/README.md) |

**Phạm vi bắt buộc**
- vấn đề consensus
- leader election, log replication, term
- safety
- etcd dùng Raft
- FLP (mức khái niệm)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao cluster Raft cần số node lẻ? → §3.6
- Điều gì xảy ra khi leader bị partition khỏi đa số? → §3.5

**Ý tưởng lab / demo**
- Chạy cluster etcd 3 node, kill leader và quan sát bầu lại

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

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 + xem mô phỏng ở [raft.github.io](https://raft.github.io) | E1, E2 | tự kể được một cuộc bầu cử |
| 2 (75') | §3.4–§3.7 | E3, E4 | giải thích được vì sao mục đã commit không bao giờ mất |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md) etcd 3 node, E5–E8 | dự đoán đúng khi giết 1 rồi 2 node |

**Hướng tiếp cận:** mở mô phỏng Raft, bấm dừng từng bước. Với mỗi quy tắc, hỏi: "bỏ quy tắc này thì hỏng kiểu gì?". Hiểu lý do thì không cần thuộc lòng.

## 1. Vấn đề: tại sao phải biết cái này?

Ba bản sao DB, primary chết. Ai làm primary mới? Nếu mỗi replica tự quyết, có thể có hai primary. Nếu có một "người giám sát" quyết, người giám sát chết thì sao? Mọi câu hỏi "ai là leader", "ai giữ khóa", "cấu hình nào mới nhất" đều là cùng một bài toán: *đồng ý về một giá trị*, trong khi không ai biết chắc ai còn sống.

Kubernetes lưu toàn bộ trạng thái trong etcd. etcd mất đa số thì cụm không nhận thay đổi nào nữa: không scale, không deploy, không lên lịch lại pod.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** một hội đồng ghi biên bản. Phải có chủ tọa (leader). Một nghị quyết chỉ có hiệu lực khi *quá nửa* thành viên đã chép vào sổ của mình. Chủ tọa vắng thì bầu lại, mỗi nhiệm kỳ một số.

```mermaid
stateDiagram-v2
    [*] --> Follower
    Follower --> Candidate: không nghe leader trong election timeout
    Candidate --> Candidate: không ai đủ phiếu, thử lại với term mới
    Candidate --> Leader: đa số phiếu
    Candidate --> Follower: thấy leader hợp lệ hoặc term lớn hơn
    Leader --> Follower: thấy term lớn hơn
```
Mấu chốt toán học: **hai đa số bất kỳ luôn có chung ít nhất một thành viên.** Người đó mang ký ức của nhiệm kỳ trước sang nhiệm kỳ sau.

**Chỗ ẩn dụ không còn đúng:** người vắng họp biết mình vắng. Node bị tách mạng thì không; nó có thể vẫn tưởng mình là chủ tọa.

## 3. Cơ chế bên trong

### 3.1 Bài toán và giới hạn FLP
Consensus đòi: **agreement** (không ai quyết khác nhau), **validity** (giá trị được chọn phải do ai đó đề xuất), **termination** (cuối cùng cũng quyết). Kết quả FLP (1985): trong hệ hoàn toàn bất đồng bộ, chỉ cần *một* node có thể chết thì không thuật toán tất định nào bảo đảm cả ba.

Raft né bằng cách: **an toàn luôn đúng**, bất kể thời gian; còn *tiến triển* chỉ bảo đảm khi mạng đủ ổn. Nghĩa là: mạng tệ thì Raft *dừng*, không *sai*.

### 3.2 Bầu leader
1. Follower không nhận heartbeat trong **election timeout** (ngẫu nhiên, vd 150–300 ms) → tăng term, bầu cho mình, xin phiếu.
2. Mỗi node bỏ **một phiếu mỗi term**, ghi xuống đĩa trước khi trả lời.
3. Chỉ bầu cho ứng viên có log **không cũ hơn** mình (so term của mục cuối, rồi độ dài).
4. Đủ đa số → leader, gửi heartbeat ngay.

Vì sao ngẫu nhiên? Để hai ứng viên ít khi cùng ra tranh cử và chia phiếu.

### 3.3 Sao chép log
```mermaid
sequenceDiagram
    participant C as Client
    participant L as Leader
    participant F1 as Follower 1
    participant F2 as Follower 2
    C->>L: SET x=5
    L->>L: ghi log [index 8, term 3]
    par
      L->>F1: AppendEntries
      L->>F2: AppendEntries
    end
    F1-->>L: đã ghi đĩa
    Note over L: 2/3 = đa số → commit index 8
    L-->>C: OK
    F2-->>L: đến muộn, không sao
```
`AppendEntries` kèm (index, term) của mục *ngay trước*. Follower không khớp thì từ chối; leader lùi lại cho tới chỗ giống nhau rồi ghi đè phần khác. Vì vậy log của follower có thể bị **cắt**; chỉ mục *đã commit* mới bất biến.

### 3.4 Vì sao mục đã commit không bao giờ mất?
Commit = đa số đã có. Leader mới cần phiếu của đa số. Hai đa số giao nhau → ít nhất một cử tri có mục đó → cử tri đó từ chối ứng viên có log cũ hơn mình → người thắng phải có mục đó. Đây là lý do quy tắc 3 ở §3.2 tồn tại.

Chi tiết tinh tế: leader chỉ commit theo đa số các mục thuộc **term hiện tại**; mục của term cũ được commit kèm theo. Vì thế leader mới thường ghi ngay một mục rỗng.

### 3.5 Điều gì xảy ra khi leader bị partition khỏi đa số?
Cụm 5 node, tách {A, B} và {C, D, E}. A là leader, term 3.
- **Phía thiểu số:** A vẫn tưởng mình là leader, nhận ghi, nhưng không đủ đa số → *không commit được*, client chờ rồi timeout.
- **Phía đa số:** hết election timeout → bầu C, term 4, tiếp tục phục vụ.
- **Nối lại:** A thấy term 4 > 3 → tự hạ xuống follower, các mục chưa commit bị ghi đè.

Có lúc tồn tại *hai node tự nhận là leader*, nhưng chỉ một node commit được. An toàn.

**Bẫy: đọc.** A trả lời đọc từ bộ nhớ của nó thì có thể trả bản cũ. Đọc linearizable phải xác nhận với đa số rằng mình còn là leader (ReadIndex), hoặc dùng lease dựa trên đồng hồ. etcd đọc linearizable theo mặc định; `--consistency=s` (serializable) nhanh hơn nhưng có thể cũ.

### 3.6 Vì sao cluster Raft cần số node lẻ?
| Node | Đa số | Chịu mất |
| ---: | ---: | ---: |
| 3 | 2 | 1 |
| 4 | 3 | **1** |
| 5 | 3 | 2 |
| 7 | 4 | 3 |

Số chẵn vẫn *chạy được*; chỉ là thêm node thứ 4 không chịu thêm lỗi nào mà lại thêm một máy có thể hỏng và một người phải chờ. 4 node chia 2–2 thì cả hai phía đều dừng.

Nhiều node hơn **không** nhanh hơn: mọi ghi vẫn qua một leader. 5 node là đủ cho hầu hết; hơn 7 hiếm khi có lý do.

Ba node ở **hai** trung tâm dữ liệu: trung tâm có 2 node chết là mất đa số. Muốn chịu mất cả một nơi thì cần ba nơi.

### 3.7 Paxos, ZAB, và những gì Raft không giải
Paxos cùng bảo đảm, khó hiểu và khó cài hơn. ZooKeeper dùng ZAB, tương tự Raft. Cả ba giả định node *thật thà*: chết thì im, không nói dối. Node độc hại cần thuật toán Byzantine (`3f+1` node).

## 4. Code minh họa

### 4.1 Dùng etcd cho bầu leader của ứng dụng
```java
// io.etcd:jetcd-core. Rút gọn, bỏ xử lý lỗi.
long leaseId = client.getLeaseClient().grant(10).get().getID();            // lease 10 giây
client.getLeaseClient().keepAlive(leaseId, observer);                      // gia hạn nền; mất liên lạc thì hết hạn
var leader = client.getElectionClient()
        .campaign(bytes("report-job"), leaseId, bytes(instanceId)).get()   // chờ tới lượt
        .getLeader();
long fencingToken = leader.getRevision();                                  // tăng dần: đưa vào mọi lệnh ghi
runJob(fencingToken);
```
Vì sao vẫn cần fencing token? Tiến trình bị GC pause 15 giây, lease hết hạn, người khác làm leader, rồi nó tỉnh dậy *vẫn tưởng mình giữ quyền*. Xem [DIST-14](../14-distributed-lock-fencing/README.md).

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Lease có hạn | máy chết thì job được người khác làm tiếp sau 10 giây | không thể phân biệt chết và chậm |
| Fencing token | không gửi báo cáo hai lần | lease một mình không đủ an toàn |

### 4.2 Khi nào *không* cần etcd
Đã có PostgreSQL: `pg_try_advisory_lock` hoặc bảng `leader(name, holder, expires_at)` là đủ cho "chỉ một instance chạy job". Đừng dựng cụm etcd cho một job.

### 4.3 Legacy corner
JBoss: HA Singleton dựa trên JGroups, mặc định bầu theo *danh sách thành viên nhìn thấy*, nên khi mạng tách có thể có hai singleton. Có tùy chọn `quorum`: hãy đặt nó. Quartz clustered dùng khóa DB: chắc chắn hơn vì DB là một trọng tài duy nhất.

## 5. Quan sát & đo đạc
Với etcd:
- `etcd_disk_wal_fsync_duration_seconds` p99: khuyến nghị dưới 10 ms. **Đĩa chậm là nguyên nhân số một** khiến cụm bầu đi bầu lại.
- `etcd_server_leader_changes_seen_total`: tăng đều là có vấn đề.
- `etcd_server_has_leader`; dung lượng DB so với quota (mặc định 2 GB; đầy là chuyển sang chỉ đọc).

## 6. Trade-offs & khi nào KHÔNG dùng
Consensus cho *siêu dữ liệu*: cấu hình, leader, khóa. Mỗi ghi tốn một vòng mạng + fsync ở đa số, và không chia tải ghi được. Dữ liệu lớn dùng *nhiều nhóm Raft* (CockroachDB, TiKV: mỗi range một nhóm).

## 7. Cạm bẫy production
1. **etcd chung đĩa với thứ khác** — fsync chậm → mất heartbeat → bầu lại → API server chập chờn.
2. **Thay node chết sai thứ tự** — thêm node mới *trước* khi xóa node cũ: 3 → 4, đa số thành 3 trong khi chỉ còn 2 sống → dừng. Xóa trước, thêm sau.
3. **Hai trung tâm dữ liệu, tưởng là an toàn** — xem §3.6.
4. **Không sao lưu** — đa số hỏng đĩa thì consensus không cứu được → `etcdctl snapshot save` định kỳ.
5. **Election timeout quá nhỏ qua WAN** — mặc định 1.000 ms của etcd cho mạng nội bộ.

## 8. Liên hệ thực tế công việc
- Trong hệ thống của bạn, thứ gì dùng consensus? (Kubernetes/etcd, Kafka/KRaft, Vault, Consul.) Mỗi cụm mấy node, ở mấy nơi?

## 9. Self-check — Explain-back
1. Vì sao hai đa số luôn giao nhau, và điều đó bảo vệ cái gì?
2. Leader bị tách khỏi đa số: ghi, đọc, và lúc nối lại thì sao?
3. Term dùng để làm gì?
4. Vì sao 4 node không hơn 3?
5. FLP nói gì, và Raft chọn hy sinh điều gì?

## 10. Cheatsheet 1 trang
- `2f+1` node chịu `f` lỗi. 3 hoặc 5, ba nơi khác nhau.
- Commit = đa số fsync. Leader mới phải có log mới nhất.
- An toàn luôn đúng; tiến triển cần đa số sống và mạng ổn.
- Dừng khi mất đa số là đúng thiết kế.
- Đĩa nhanh cho etcd; sao lưu; lease + fencing.

## 11. Tài liệu tham khảo
- Ongaro & Ousterhout — [In Search of an Understandable Consensus Algorithm](https://raft.github.io/raft.pdf).
- [raft.github.io](https://raft.github.io) và [The Secret Lives of Data](https://thesecretlivesofdata.com/raft/) (mô phỏng).
- [etcd — FAQ](https://etcd.io/docs/latest/faq/), [Tuning](https://etcd.io/docs/latest/tuning/).
- Fischer, Lynch, Paterson (1985). DDIA, chương 9.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
