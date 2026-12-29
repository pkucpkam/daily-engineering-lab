---
id: INC-21
title: "Chứng chỉ TLS hết hạn dù đã gia hạn"
domain: 03-production-troubleshooting/incident-labs
phase: Y1Q4
kind: incident
status: draft
prerequisites: []
related_lessons: [LNX-12, ARCH-15]
related_existing: []
last_updated: 2026-12-29
---

# INC-21 · Chứng chỉ TLS hết hạn dù đã gia hạn — BRIEF (dành cho người soạn)

> ⚠️ **SPOILER — người học đừng đọc file này trước khi làm lab.** BRIEF.md chứa hướng root cause, chỉ dành cho người soạn. Đề bài nằm ở `README.md`.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Incident lab |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Incident Labs (tái hiện sự cố có chủ đích) |
| **Bài học liên quan** | [LNX-12](../../../02-devops-and-cloud/linux-networking/12-tls-handshake/README.md), [ARCH-15](../../../01-software-engineering/backend-architecture/15-external-integration/README.md) |

**Phạm vi bắt buộc**
- chứng chỉ trên đĩa khác chứng chỉ đang phục vụ
- giám sát sai chỗ

**Ý tưởng lab / demo**
- Server nạp keystore một lần lúc khởi động; job gia hạn chỉ ghi file

**Gói đầu ra**
- [x] `README.md` — đề bài (ticket, tín hiệu, cách tái hiện) — **không lộ root cause**
- [x] `hints.md` — gợi ý 3 tầng
- [x] `solution.md` — root cause & phân tích
- [x] `evidence/` — log/dump/dashboard mẫu
- [x] `lab/` — tái hiện ổn định + bản đã sửa
- [ ] _(người học)_ bug-case của riêng mình trong `bug-cases/content/` — **agent không tạo**
