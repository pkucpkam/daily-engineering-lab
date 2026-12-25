---
id: INC-10
title: "Cache stampede làm sập DB"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q3
kind: incident
status: draft
prerequisites: []
related_lessons: [ARCH-07]
related_existing: []
last_updated: 2026-12-25
---

# INC-10 · Cache stampede làm sập DB — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md` (agent tạo).


## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [ARCH-07](../../../01-software-engineering/backend-architecture/07-cache-stampede-hot-key/README.md) |

**Phạm vi bắt buộc**
- key hot hết hạn
- thundering herd

**Ý tưởng lab / demo**
- k6 5.000 req/s vào key hết hạn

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
