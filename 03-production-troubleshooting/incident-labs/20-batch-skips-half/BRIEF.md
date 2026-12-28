---
id: INC-20
title: "Job đêm bỏ sót một nửa dữ liệu"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q3
kind: incident
status: draft
prerequisites: []
related_lessons: [ARCH-14]
related_existing: []
last_updated: 2026-12-28
---

# INC-20 · Job đêm bỏ sót một nửa dữ liệu — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [ARCH-14](../../../01-software-engineering/backend-architecture/14-batch-reconciliation/README.md) |

**Phạm vi bắt buộc**
- OFFSET trên tập đang co lại
- thiếu đối soát

**Ý tưởng lab / demo**
- Job đổi trạng thái trong lúc lật trang theo trạng thái đó

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
