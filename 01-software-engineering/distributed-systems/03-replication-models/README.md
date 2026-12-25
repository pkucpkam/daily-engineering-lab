---
id: DIST-03
title: "Replication: leader-follower, multi-leader, leaderless"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# DIST-03 · Replication: leader-follower, multi-leader, leaderless

> **TL;DR** — Ba cách giữ nhiều bản sao:
> - **Leader-follower:** ghi vào một nơi, sao đi. Đơn giản, là mặc định. Điểm khó là *failover*.
> - **Multi-leader:** ghi ở nhiều nơi. Nhanh ở mỗi vùng, phải giải *xung đột*.
> - **Leaderless:** ghi/đọc nhiều node cùng lúc, dùng quorum `R + W > N`. Không cần failover, nhất quán yếu hơn người ta tưởng.
> - Bất đồng bộ: failover có thể **mất giao dịch đã báo thành công**. Đồng bộ: replica chậm làm ghi chậm.
> - Ác mộng là **split brain**: hai node cùng tin mình là leader. Chống bằng quorum + fencing.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-02](../02-cap-pacelc/README.md) |

**Phạm vi bắt buộc**
- sync vs async replication
- failover và split brain
- multi-leader conflict
- quorum (N, R, W)
- sloppy quorum

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- R+W>N có đảm bảo đọc mới nhất mọi lúc không? → §3.5
- Failover tự động có rủi ro gì? → §3.3

**Ý tưởng lab / demo**
- PostgreSQL primary + replica bằng Docker Compose, quan sát replication lag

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
| 1 (60') | §1–§3.2 | E1, E2 | nói được mất gì khi primary chết ở mỗi chế độ đồng bộ |
| 2 (75') | §3.3–§3.5 | E3, E4 | kể được kịch bản split brain và cách chặn |
| 3 (cuối tuần) | §4–§8 | [lab/](./lab/README.md), E5–E8 | tự dựng primary + replica, đo lag, promote |

**Hướng tiếp cận:** với mỗi mô hình hỏi ba câu: ghi vào đâu? khi node đó chết thì sao? hai người ghi cùng lúc thì ai thắng?

## 1. Vấn đề: tại sao phải biết cái này?

Bốn lý do để có bản sao: còn sống khi máy chết, đọc nhiều hơn, gần người dùng hơn, chạy báo cáo riêng. Sao chép dữ liệu *không đổi* thì dễ. Khó khăn đều đến từ việc dữ liệu thay đổi: 02:13 primary chết, hệ tự chuyển sang replica, 02:14 chạy lại bình thường. 09:00 bộ phận kế toán báo thiếu 37 giao dịch của phút cuối cùng.

## 2. Mô hình tư duy (mental model)

```mermaid
flowchart LR
    subgraph LF["Leader-follower"]
      L1((L)) --> F1((F))
      L1 --> F2((F))
    end
    subgraph ML["Multi-leader"]
      M1((L)) <--> M2((L))
    end
    subgraph LL["Leaderless"]
      C[client] --> N1((N))
      C --> N2((N))
      C --> N3((N))
    end
```
**Ẩn dụ:** một thư ký ghi biên bản, người khác chép lại (leader-follower). Hai chi nhánh mỗi nơi một biên bản, cuối ngày gộp (multi-leader). Hỏi ba nhân chứng, tin số đông (leaderless).

**Chỗ ẩn dụ không còn đúng:** nhân chứng nhớ được mình thấy lúc nào. Node không có đồng hồ đáng tin ([DIST-07](../07-time-clocks-ordering/README.md)), nên "số đông" vẫn có thể không biết bản nào mới hơn.

## 3. Cơ chế bên trong

### 3.1 Leader-follower trong PostgreSQL
Primary ghi mọi thay đổi vào **WAL** ([DB-02](../../database/02-wal-durability/README.md)). `walsender` gửi WAL tới `walreceiver` của replica; replica ghi xuống đĩa rồi áp dụng (replay). Vị trí trong WAL gọi là **LSN**. Lag = LSN của primary − LSN đã replay.

**Physical:** chép từng byte, cùng phiên bản lớn, cả cụm. **Logical:** chép thay đổi theo dòng, chọn bảng, khác phiên bản được; là nền của CDC ([DIST-11](../11-outbox-pattern/README.md)).

**Replication slot** giữ WAL lại cho tới khi replica nhận đủ. Replica chết lâu ngày → WAL tích lại → **đầy đĩa primary**. Đặt `max_slot_wal_keep_size`.

### 3.2 Đồng bộ và bất đồng bộ
`synchronous_commit` với `synchronous_standby_names`:

| Mức | COMMIT chờ | Primary cháy ngay sau khi báo OK |
| :--- | :--- | :--- |
| `off` | không chờ cả đĩa mình | có thể mất khoảng vài trăm ms cuối |
| `local` / không có standby đồng bộ | đĩa primary | mất phần replica chưa nhận |
| `remote_write` | replica nhận, chưa chắc xuống đĩa | an toàn trừ khi cả hai cùng mất điện |
| `on` | replica ghi xuống đĩa | không mất |
| `remote_apply` | replica *áp dụng* xong | không mất, và đọc replica thấy ngay |

Đồng bộ với **một** replica duy nhất: replica chết là ghi dừng. Thực tế dùng `ANY 1 (r1, r2)`: cần một trong hai.

### 3.3 Failover tự động có rủi ro gì?
Các bước: phát hiện primary chết (timeout) → chọn replica mới nhất → promote → chuyển client sang → biến primary cũ thành replica. Rủi ro ở mỗi bước:

1. **Phát hiện nhầm:** primary chỉ bị GC, treo đĩa, hoặc mất mạng với *bộ giám sát*. Failover không cần thiết.
2. **Mất dữ liệu:** bất đồng bộ, phần chưa sao đi biến mất, dù khách đã thấy "thành công". Tệ hơn: sequence cấp lại các id đã dùng; hệ khác (cache, Kafka) đang giữ id cũ trỏ tới dữ liệu khác.
3. **Split brain:** primary cũ tỉnh dậy, vẫn nhận ghi từ client chưa chuyển. Hai lịch sử khác nhau, không gộp tự động được.
4. **Dây chuyền:** DB chậm vì quá tải → failover → replica với cache lạnh nhận toàn bộ tải → cũng chết.

**Chống split brain:** quyết định bằng *đa số* (Patroni dùng etcd giữ khóa leader có TTL); primary không gia hạn được khóa thì **tự hạ mình**; và *fencing*: chặn hẳn primary cũ ở tầng dưới (tắt VM, watchdog). Không có một trong hai thì đừng tự động hóa failover: để người bấm nút.

### 3.4 Multi-leader và xung đột
Dùng khi: nhiều vùng cần ghi nhanh tại chỗ; thiết bị ngoại tuyến (mỗi điện thoại là một leader); soạn thảo chung.

Hai nơi cùng sửa một dòng, cả hai đã báo thành công:

| Cách giải | Giá phải trả |
| :--- | :--- |
| **Tránh:** mỗi bản ghi có một vùng chủ | vùng chủ chết thì sao? |
| Last-write-wins | mất dữ liệu im lặng |
| Gộp theo trường | có thể tạo tổ hợp vô nghĩa |
| CRDT | chỉ cho kiểu dữ liệu phù hợp (bộ đếm, tập hợp) |
| Giữ cả hai, hỏi người dùng | phải có giao diện |

Unique constraint và "số dư ≥ 0" **không** giữ được qua nhiều leader. Vì vậy tránh multi-leader cho tiền và tồn kho.

### 3.5 R+W>N có đảm bảo đọc mới nhất mọi lúc không?

N = 3 bản, ghi chờ W = 2, đọc hỏi R = 2. Tập đọc và tập ghi giao nhau ít nhất một node, nên *lẽ ra* thấy bản mới. Các trường hợp vẫn sai:

1. **Ghi đang dở:** ghi tới 1 trong 3 node. Người đọc thứ nhất hỏi {1,2} thấy mới; người thứ hai hỏi {2,3} thấy cũ. Vi phạm linearizability.
2. **Ghi thất bại một phần:** đạt 1/2, báo lỗi, nhưng *không rollback*. Bản "thất bại" có thể xuất hiện sau.
3. **Sloppy quorum:** khi node "nhà" không liên lạc được, ghi tạm vào node khác (hinted handoff) để vẫn nhận ghi. Tập ghi và tập đọc có thể **không** giao nhau.
4. **Hai người ghi đồng thời:** phân định bằng timestamp → LWW, lệch đồng hồ làm mất bản mới hơn.
5. **Node khôi phục từ bản cũ** làm số node có bản mới tụt xuống dưới W.

Vậy quorum là *xác suất cao*, không phải bảo đảm. Cần bảo đảm thì dùng consensus ([DIST-06](../06-raft-consensus/README.md)).

Sửa lệch: **read repair** (đọc thấy lệch thì ghi lại bản mới) và **anti-entropy** (so Merkle tree định kỳ).

## 4. Code minh họa

### 4.1 Xem trạng thái
```sql
-- Trên primary
SELECT application_name, state, sync_state,
       pg_wal_lsn_diff(sent_lsn, replay_lsn) AS bytes_behind, write_lag, flush_lag, replay_lag
FROM pg_stat_replication;
SELECT slot_name, active, pg_size_pretty(pg_wal_lsn_diff(pg_current_wal_lsn(), restart_lsn)) AS retained FROM pg_replication_slots;
```

### 4.2 Cấu hình nên cân nhắc
```ini
synchronous_standby_names = 'ANY 1 (replica1, replica2)'
synchronous_commit = on
max_slot_wal_keep_size = 20GB     # thà mất replica còn hơn đầy đĩa primary
```
Hạ mức cho giao dịch ít quan trọng: `SET LOCAL synchronous_commit = off` trong transaction ghi log truy cập.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `ANY 1 (r1, r2)` | không mất giao dịch, vẫn bán được khi một replica bảo trì | chịu được một lỗi mà không đổi bảo đảm |
| Mức đồng bộ theo transaction | trả độ trễ chỉ cho thứ đáng tiền | tham số đặt được trong phiên |

### 4.3 Client khi failover
JDBC: `jdbc:postgresql://db1,db2/shop?targetServerType=primary`; pool `maxLifetime` ngắn; DNS TTL thấp. App phải coi lỗi kết nối lúc failover là *không biết* (COMMIT có thể đã xong).

### 4.4 Legacy corner
Oracle Data Guard, SQL Server Always On, MySQL binlog: cùng các câu hỏi. Active/passive kiểu "bấm tay" nhiều nơi vẫn dùng là lựa chọn hợp lý, miễn runbook được diễn tập. Hỏi DBA hai con số: **RPO** (mất tối đa bao nhiêu giây dữ liệu) và **RTO** (bao lâu chạy lại).

## 5. Quan sát & đo đạc
- `replay_lag` theo giây và theo byte; dung lượng WAL bị slot giữ.
- Diễn tập failover mỗi quý: đo RTO thật, đếm giao dịch mất.
- Alert khi `sync_state` không còn `sync`/`quorum`: bạn đang âm thầm chạy không bảo vệ.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Leader-follower | Multi-leader | Leaderless |
| :--- | :--- | :--- | :--- |
| Xung đột ghi | không | có | có |
| Khi một node chết | failover | leader khác nhận | không cần làm gì |
| Ràng buộc, transaction | đủ | khó | rất hạn chế |
| Hợp với | đa số ứng dụng | nhiều vùng, ngoại tuyến | ghi rất nhiều, chịu được lệch |

Replica **không phải sao lưu**: `DELETE` nhầm được sao sang replica trong vài mili giây.

## 7. Cạm bẫy production
1. **Slot của replica đã bỏ** làm đầy đĩa primary.
2. **Truy vấn dài trên replica bị hủy** (`canceling statement due to conflict with recovery`) → `hot_standby_feedback` (đổi lại primary bloat) hoặc `max_standby_streaming_delay`.
3. **Promote xong quên fencing** primary cũ.
4. **Replica yếu hơn primary** — bình thường không sao, lúc failover thì sập.
5. **Tự động failover chưa từng thử** — lần đầu tiên là lúc 3 giờ sáng.

## 8. Liên hệ thực tế công việc
- Primary DB của bạn chết ngay bây giờ: ai làm gì, mất bao lâu, mất bao nhiêu dữ liệu? Có ba câu trả lời khác nhau từ ba người là chuyện thường gặp.

## 9. Self-check — Explain-back
1. Primary chết ngay sau COMMIT: mỗi mức `synchronous_commit` mất gì?
2. Kể diễn biến một split brain và hai cách chặn.
3. Cho phản ví dụ R+W>N vẫn đọc cũ.
4. Vì sao multi-leader không giữ được "số dư ≥ 0"?
5. Vì sao replica không thay được sao lưu?

## 10. Cheatsheet 1 trang
- Mặc định: một primary, 2 replica, `ANY 1`.
- Failover tự động = quorum + fencing + diễn tập.
- Bất đồng bộ = RPO > 0. Đồng bộ một replica = điểm chết mới.
- R+W>N: tốt, không tuyệt đối.
- Theo dõi: lag, slot, `sync_state`.

## 11. Tài liệu tham khảo
- DDIA, chương 5 — Replication.
- [PostgreSQL — High Availability, Load Balancing, and Replication](https://www.postgresql.org/docs/current/high-availability.html).
- [Patroni](https://patroni.readthedocs.io/en/latest/).
- DeCandia et al. — [Dynamo: Amazon's Highly Available Key-value Store](https://www.allthingsdistributed.com/files/amazon-dynamo-sosp2007.pdf).
- GitHub — [October 21 post-incident analysis](https://github.blog/2018-10-30-oct21-post-incident-analysis/) (failover giữa hai vùng).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
