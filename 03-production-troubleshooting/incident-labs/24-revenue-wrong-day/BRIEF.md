---
id: INC-24
title: "Doanh thu lệch ngày do múi giờ mặc định"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q3
kind: incident
status: draft
prerequisites: []
related_lessons: [DIST-07, ARCH-14, CTR-04]
related_existing: []
last_updated: 2026-12-29
---

# INC-24 · Doanh thu lệch ngày do múi giờ mặc định — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [DIST-07](../../../01-software-engineering/distributed-systems/07-time-clocks-ordering/README.md), [ARCH-14](../../../01-software-engineering/backend-architecture/14-batch-reconciliation/README.md) |

**Phạm vi bắt buộc**
- ZoneId.systemDefault() phụ thuộc máy chạy
- ranh giới ngày nghiệp vụ

**Ý tưởng lab / demo**
- Chạy cùng một chương trình với hai múi giờ mặc định khác nhau

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
