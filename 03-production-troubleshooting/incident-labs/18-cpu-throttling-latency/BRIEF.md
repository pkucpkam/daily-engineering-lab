---
id: INC-18
title: "p99 latency cao do CPU throttling"
domain: 03-production-troubleshooting/incident-labs
phase: Y2Q3
kind: incident
status: draft
prerequisites: []
related_lessons: [CTR-10]
related_existing: []
last_updated: 2026-12-25
---

# INC-18 · p99 latency cao do CPU throttling — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md` (agent tạo).


## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 2 · Q3 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [CTR-10](../../../02-devops-and-cloud/containers-k8s/10-requests-limits-qos/README.md) |

**Phạm vi bắt buộc**
- CFS quota
- GC threads
- limit thấp

**Ý tưởng lab / demo**
- JVM với CPU limit 0.5 dưới tải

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
