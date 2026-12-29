---
id: INC-23
title: "Migration 2 ms làm cả bảng đứng hình"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q3
kind: incident
status: draft
prerequisites: []
related_lessons: [CICD-10, DB-12, DB-15]
related_existing: []
last_updated: 2026-12-29
---

# INC-23 · Migration 2 ms làm cả bảng đứng hình — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md), [DB-12](../../../01-software-engineering/database/12-row-locks-skip-locked/README.md) |

**Phạm vi bắt buộc**
- hàng đợi khóa ACCESS EXCLUSIVE
- transaction bị bỏ quên (idle in transaction)

**Ý tưởng lab / demo**
- Một phiên đọc xong không commit, ALTER chờ, mọi SELECT sau xếp hàng

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
