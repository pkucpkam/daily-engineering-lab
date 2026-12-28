---
id: INC-19
title: "Backup không khôi phục được"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q2
kind: incident
status: draft
prerequisites: []
related_lessons: [DB-16]
related_existing: []
last_updated: 2026-12-28
---

# INC-19 · Backup không khôi phục được — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [DB-16](../../../01-software-engineering/database/16-backup-pitr/README.md) |

**Phạm vi bắt buộc**
- pipe che mã lỗi
- dọn bản cũ khi bản mới chưa được kiểm chứng

**Ý tưởng lab / demo**
- Script backup báo OK mỗi đêm trong khi file chỉ có phần đầu

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
