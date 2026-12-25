---
id: CD-04
title: "Distributed lock: Redis vs Database vs etcd"
domain: 01-software-engineering/concept-decisions
phase: Y1Q4
kind: decision
status: draft
prerequisites: []
related_lessons: [DIST-14]
related_existing: []
last_updated: 2026-12-25
---

# CD-04 · Distributed lock: Redis vs Database vs etcd

> **TL;DR** — Hỏi trước: khóa để **đúng** hay để **khỏi làm thừa**?
> - Dữ liệu nằm trong một DB → dùng chính DB đó (constraint, `UPDATE` có điều kiện, row lock). Gần như luôn đúng.
> - Chỉ để tránh làm thừa, tần suất cao → Redis.
> - Cần đúng, tài nguyên ở *ngoài* DB → etcd/ZooKeeper + **fencing token** ở nơi ghi.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Concept decision |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Concept Decisions |
| **Bài học liên quan** | [DIST-14](../distributed-systems/14-distributed-lock-fencing/README.md) |

**Phạm vi bắt buộc**
- an toàn, độ trễ, vận hành, fencing

**Tài liệu gốc gợi ý**
- DDIA
- PostgreSQL docs
- HikariCP wiki "About Pool Sizing"

**Gói đầu ra**
- [x] Toàn bộ file này theo [concept-decision-template](templates/concept-decision-template.md)
- [x] Bảng so sánh + Final Decision Rule; ưu tiên số đo từ lab liên quan

---

<!-- Nội dung bắt đầu từ đây -->

## 1. Problem Context
Nhiều instance, một việc chỉ nên có một người làm. Phản xạ phổ biến là "thêm Redis lock". Phần lớn trường hợp đó là câu trả lời sai: hoặc không cần khóa, hoặc khóa đó không đủ an toàn cho việc nó bảo vệ. Lý thuyết: [DIST-14](../distributed-systems/14-distributed-lock-fencing/README.md).

## 2. Options
- **0. Không khóa:** `UNIQUE`, `UPDATE … WHERE điều_kiện`, cột `version`, thao tác lũy đẳng.
- **A. Khóa trong DB:** `SELECT … FOR UPDATE`, `SKIP LOCKED`, `pg_advisory_xact_lock`, bảng lease.
- **B. Redis:** `SET NX PX` + xóa bằng Lua; Redisson; Redlock.
- **C. etcd / ZooKeeper / Consul:** lease dựa trên consensus, có số phiên bản tăng dần.

## 3. Key Differences
| Tiêu chí | 0. Không khóa | A. DB | B. Redis | C. etcd |
| :--- | :--- | :--- | :--- | :--- |
| An toàn khi người giữ bị dừng (GC) | không liên quan | có, nếu dữ liệu *cùng transaction* | **không** | không, trừ khi có fencing |
| An toàn khi kho khóa failover | — | theo HA của DB | **không** (sao chép bất đồng bộ) | có |
| Token tăng dần cho fencing | — | sequence/cột epoch | `INCR`, có thể lùi sau failover | revision |
| Độ trễ (cỡ) | 0 thêm | 1–5 ms | < 1–2 ms | 5–20 ms (fsync đa số) |
| Tự nhả khi chủ chết | — | ngay khi mất kết nối | hết TTL | hết lease |
| Tốn gì khi giữ lâu | — | **một connection** (row/advisory lock) | không | không |
| Hạ tầng thêm | không | không | thường đã có | có, nếu chưa chạy |

## 4. Real-world Trade-offs
**Khóa DB và dữ liệu cùng chỗ là lợi thế lớn nhất:** mất kết nối = rollback = nhả khóa, ba việc là một. Không còn khoảng "mất khóa mà vẫn ghi".

**Giá của khóa DB** là connection và thời gian transaction. Giữ `FOR UPDATE` trong lúc gọi API ngoài 3 giây là cách làm cạn pool. Việc dài thì dùng *bảng lease*: transaction ngắn để lấy, gia hạn, trả.

**PgBouncer transaction mode** làm hỏng advisory lock mức phiên; dùng `_xact_`.

**Redlock** thêm 5 Redis để chống failover, không giải quyết GC pause. Nếu đã cần tới mức đó, C hợp lý hơn.

**Watchdog của Redisson** giải quyết việc lâu hơn TTL; không giải quyết JVM bị dừng.

**Số đo từ lab:** mô phỏng ở [DIST-14](../distributed-systems/14-distributed-lock-fencing/lab/README.md), 1% số lần bị dừng 0–5 giây, TTL 1 giây, 50.000 lượt ghi: không kiểm tra → 776 lần ghi đè sai; kiểm tra khóa ngay trước khi ghi → còn 374; fencing → 0. (Tỉ lệ dừng được thổi lên để dễ thấy; đừng dùng làm xác suất thật.)

## 5. Production Scenarios
| Tình huống | Chọn | Vì sao |
| :--- | :--- | :--- |
| Trừ tồn kho | 0 | `UPDATE … WHERE qty >= n` |
| Không tạo hai giỏ hàng đang mở | 0 | unique index một phần |
| 10 worker chia nhau bảng việc | A | `FOR UPDATE SKIP LOCKED` |
| Job đêm chỉ một instance chạy | A + 0 | lease/ShedLock để khỏi thừa; unique theo kỳ để đúng |
| Một người làm nóng cache khi miss | B | trùng cũng không sao |
| Không gọi quá 1 lần đồng thời tới API đắt tiền | B | sai thỉnh thoảng chấp nhận được |
| Bầu primary cho cụm DB | C | sai là mất dữ liệu; Patroni đã làm sẵn |
| Ghi file lớn lên kho chung, một người ghi | C + fencing | tài nguyên ngoài DB, cần đúng |

## 6. Common Mistakes
1. Redis lock quanh một `UPDATE` vốn đã nguyên tử: thêm độ trễ, thêm chỗ hỏng, không thêm gì.
2. Bỏ unique constraint "vì đã có khóa".
3. Nhả khóa trước khi transaction commit.
4. `SETNX` rồi `EXPIRE` thành hai lệnh; `DEL` không kiểm tra chủ.
5. TTL theo trung bình thay vì p99.9.
6. Dựng etcd chỉ cho một job.

## 7. Final Decision Rule
```text
1. Viết được bằng UNIQUE / UPDATE có điều kiện / version? → làm vậy, dừng.
2. Dữ liệu cần bảo vệ ở trong một DB?                     → row lock / SKIP LOCKED / lease trong DB đó.
3. Hai người cùng làm chỉ tốn công, không sai?            → Redis SET NX PX (một node là đủ).
4. Hai người cùng làm là sai, tài nguyên ngoài DB?        → etcd/ZooKeeper + fencing token được kiểm tra ở nơi ghi.
5. Nơi ghi không kiểm tra được token?                     → thiết kế lại để ghi lũy đẳng; không khóa nào cứu được.
```

## 8. Lesson Learned
Khóa phân tán là *tối ưu hóa*, hiếm khi là *bảo đảm*. Bảo đảm nằm ở nơi dữ liệu được ghi.

**Tự kiểm tra:** hệ của bạn có những khóa phân tán nào? Xếp từng cái vào năm dòng ở mục 7. Cái nào rơi vào dòng 1?
