---
id: INC-22
title: "Ổ đĩa đầy do replication slot bị bỏ quên"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q2
kind: incident
status: draft
prerequisites: []
related_lessons: [DB-02, DIST-11, DB-16]
related_existing: []
last_updated: 2026-12-29
---

# INC-22 · Ổ đĩa đầy do replication slot bị bỏ quên — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [DB-02](../../../01-software-engineering/database/02-wal-durability/README.md), [DIST-11](../../../01-software-engineering/distributed-systems/11-outbox-pattern/README.md) |

**Phạm vi bắt buộc**
- replication slot không còn người đọc giữ WAL vô hạn
- xóa tay trong pg_wal là sai

**Ý tưởng lab / demo**
- Tạo logical slot rồi bỏ mặc, ghi nhiều WAL, đo pg_wal trước và sau khi bỏ slot

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
