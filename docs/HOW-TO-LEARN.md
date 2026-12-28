# Cách học với repo này

> Lịch: [STUDY-PLAN](../STUDY-PLAN.md) · Chiến lược: [ROADMAP](../ROADMAP.md) · Danh mục: [CURRICULUM](../CURRICULUM.md)

Repo có sẵn lý thuyết, bài tập và đáp án. Đó cũng là cái bẫy: đọc trơn tru tạo cảm giác *đã hiểu*. File này nói cách biến việc đọc thành năng lực.

## 1. Toàn cảnh các chủ đề

```mermaid
flowchart TB
    subgraph B["Nền tảng (base)"]
        GIT & READ & DSA & LNX
    end
    subgraph SE["Software Engineering"]
        JVM --> CONC --> PERF
        CQ --> ARCH
        DB --> ARCH --> DIST --> SD
        SEC
    end
    subgraph OPS["DevOps"]
        CTR --> CICD --> OBS
        AWS --> IAC --> CICD
    end
    DSA --> DB
    LNX --> CTR
    LNX --> AWS
    CONC --> DB
    ARCH --> CTR
    PERF --> OBS
    DIST --> OBS
    AI["AI Engineering"] -.- ARCH & OBS
```

| Trục | Trả lời câu hỏi | Bắt đầu tại |
| :-- | :-- | :-- |
| Nền tảng | máy tính và công cụ thật sự làm gì? | [00-foundations](../00-foundations/README.md), [linux-networking](../02-devops-and-cloud/linux-networking/README.md) |
| Software Engineering | viết phần mềm đúng, nhanh và dễ sửa thế nào? | [01-software-engineering](../01-software-engineering/README.md) |
| DevOps | đưa nó tới người dùng và giữ nó sống ra sao? | [02-devops-and-cloud](../02-devops-and-cloud/README.md) |
| Sự cố | khi nó hỏng thì tìm nguyên nhân thế nào? | [incident-labs](../03-production-troubleshooting/incident-labs/README.md) |

**Bốn ý lặp lại ở mọi chủ đề.** Nhận ra chúng thì học chủ đề mới nhanh hơn nhiều:

1. **Hàng đợi có giới hạn.** Thread pool, connection pool, TCP backlog, Kafka lag, Pod `Pending`: cùng một bài toán.
2. **Chuyện gì xảy ra nếu chết ở giữa?** Transaction, WAL, outbox, saga, expand-contract, Terraform state.
3. **Bản sao có thể cũ.** Cache CPU, persistence context, Redis, replica, DNS, trạng thái trong etcd.
4. **Trạng thái mong muốn và thực tế.** Kubernetes, Terraform, GitOps, đối soát thanh toán.

## 2. Học một bài: 5 bước

| Bước | Làm gì | Vì sao |
| :-- | :-- | :-- |
| 1. Đoán (5') | Đọc tiêu đề và "Câu hỏi sâu", **viết câu trả lời đoán** | đoán sai rồi sửa thì nhớ lâu hơn đọc luôn |
| 2. Đọc (40') | Đọc §1–§3. Sau mỗi mục, nhìn đi chỗ khác và nói lại một câu | phát hiện chỗ tưởng là hiểu |
| 3. Làm (60–90') | Lab: ghi dự đoán **trước khi** bấm Enter. Rồi đổi một biến | chênh lệch giữa dự đoán và kết quả là chỗ học được |
| 4. Bài tập | L1 không mở sách, L2 có tiêu chí hoàn thành, L3 cho cuối tuần | đáp án chỉ mở sau khi đã viết câu trả lời |
| 5. Dạy lại (5') | Trả lời Self-check thành tiếng, viết `my-notes.md` | không nói được bằng lời đơn giản thì chưa hiểu |

Bài "đọc nhanh": bước 1, TL;DR và §3, rồi Self-check. Khoảng một giờ.

**Ôn lại** bằng [bộ thẻ Anki](./flashcards/README.md): 5–10 phút mỗi ngày, chỉ mở thẻ của bài đã học. Không dùng Anki thì làm lại Self-check sau 1 tuần và 1 tháng. Trượt câu nào đọc lại đúng mục đó.

## 3. Viết `my-notes.md` thế nào cho có ích

Đừng tóm tắt bài. Chỉ viết những gì bài *không* có:

```markdown
## Tôi từng nghĩ … nhưng thật ra …
## Giải thích cho người mới, 3 câu, không thuật ngữ
## Dự đoán sai ở lab: đoán … ra … vì …
## Trong hệ tôi đang làm, chỗ này là …
## Còn chưa hiểu
```

## 4. Tự tìm hiểu một thứ mới

1. **Vấn đề trước.** Trước khi có nó người ta làm thế nào, và khổ ở đâu?
2. **Tài liệu gốc trước blog.** Thứ tự tin cậy: đặc tả, tài liệu chính thức, mã nguồn → sách → blog có số đo và ngày tháng → câu trả lời trên mạng, AI.
3. **Ví dụ nhỏ nhất chạy được**, dưới 30 dòng.
4. **Làm nó hỏng.** Tắt mạng, hết bộ nhớ, gọi hai lần. Tài liệu nói về lúc chạy, sự cố nói về lúc hỏng.
5. **Khi nào không dùng?** Không trả lời được thì chưa hiểu đủ để chọn nó.
6. **Ghi phiên bản.** Nhiều lời khuyên đúng ở bản cũ và sai ở bản mới.

## 5. Khi bí

| Thời gian | Làm gì |
| :-- | :-- |
| 0–15' | đọc **toàn bộ** thông báo lỗi, từ `Caused by` cuối cùng; viết lại vấn đề bằng một câu |
| 15–30' | thu nhỏ: bỏ bớt tới khi hết lỗi, thêm lại từng phần |
| 30–45' | tìm kiếm; hỏi AI kèm điều đã thử và giả thuyết của mình |
| sau 45' | ghi câu hỏi vào weekly-log, đi tiếp phần khác |

Lab lỗi vì bản mới của thư viện hay vì bài sai? Cả hai đều có thể. Nhiều lab ghi "chưa chạy kiểm chứng". Tìm ra lỗi của bài và sửa nó cũng là một bài học: hãy commit.

## 6. Dùng AI mà không yếu đi

| Nên | Không nên |
| :-- | :-- |
| "Đây là cách tôi hiểu X. Chỗ nào sai?" | "Giải thích X" khi chưa tự đọc |
| "Hỏi tôi 5 câu khó dần về X, đợi tôi trả lời từng câu" | "Tóm tắt bài này" |
| "Thiết kế này hỏng khi nào?" | "Thiết kế hộ tôi" |
| "Gợi ý bước tiếp theo, đừng đưa code" | dán code không giải thích được |

Kiểm lại mọi con số, tên API và phiên bản mà AI đưa ra. Bài đầy đủ: [AI-01](../01-software-engineering/ai-engineering/01-ai-assisted-dev-playbook/README.md).

## 7. Biết mình đang ở đâu

| Mức | Bạn làm được | Kiểm tra bằng |
| :-- | :-- | :-- |
| Biết | nhận ra khi nghe nhắc tới | L1 |
| Dùng | làm được khi có tài liệu bên cạnh | L2, lab |
| Hiểu | giải thích cơ chế, đoán đúng khi đổi điều kiện | L3, Self-check |
| Chọn | nói được khi nào *không* dùng, bảo vệ bằng số | concept decision, ADR |

Không cần đạt "Chọn" ở mọi thứ. Mức mục tiêu theo năm nằm ở Skill Matrix trong ROADMAP §4.

## 8. Giữ nhịp

- Ngày bận: 15 phút, một câu Self-check. Giữ chuỗi quan trọng hơn khối lượng.
- Trễ: dời ngày, **không** học bù dồn.
- Hai tuần không học: quay lại bằng một lab, không bằng lý thuyết.
- Chán một chủ đề: làm một incident lab của nó. Có vấn đề thật thì lý thuyết có lý do để tồn tại.
