---
id: INC-07
title: "Memory leak trên heap"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q1
kind: incident
status: draft
prerequisites: []
related_lessons: [JVM-09]
related_existing: []
last_updated: 2026-11-28
---

# INC-07 · Memory leak trên heap — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md` (agent tạo).

> ✍️ **Đã soạn (`draft`)** — xem [CONTENT-GUIDE](../../../docs/CONTENT-GUIDE.md) · Danh mục: [CURRICULUM](../../../CURRICULUM.md).

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [JVM-09](../../../01-software-engineering/java-jvm/09-heap-dump-mat-jfr/README.md) |

**Phạm vi bắt buộc**
- cache không giới hạn
- listener không gỡ
- heap dump

**Ý tưởng lab / demo**
- Static map tăng mãi, OOM sau N request

**Tài liệu gốc gợi ý**
- Release It!
- Google SRE book
- danluu/post-mortems (GitHub)

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->
