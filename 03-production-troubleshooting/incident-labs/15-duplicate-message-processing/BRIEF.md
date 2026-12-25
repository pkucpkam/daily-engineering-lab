---
id: INC-15
title: "Xử lý trùng message (trừ tiền 2 lần)"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q4
kind: incident
status: draft
prerequisites: []
related_lessons: [DIST-10]
related_existing: []
last_updated: 2026-12-25
---

# INC-15 · Xử lý trùng message (trừ tiền 2 lần) — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md` (agent tạo).


## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [DIST-10](../../../01-software-engineering/distributed-systems/10-delivery-semantics/README.md) |

**Phạm vi bắt buộc**
- at-least-once
- thiếu idempotency

**Ý tưởng lab / demo**
- Consumer crash sau xử lý trước commit offset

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
