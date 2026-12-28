# AI Engineering

AI như một **thành phần hệ thống** có latency, chi phí và failure mode: từ dùng AI có kỷ luật đến RAG và agent.

> Mỗi bài là một thư mục: `README.md` (lý thuyết) · `exercises.md` · `solutions.md` · `lab/` · `my-notes.md` (người học tự viết).
> **Tiến độ chủ đề:** `1 / 9` bài đã soạn (`✍️ draft`) · `0` hoàn thành (`✅ done`) · Cập nhật: `2026-11-27`.

---

<!-- GUIDE:START -->
## 🧭 Hướng học chủ đề này

**Học xong bạn làm được:** dùng AI để đi nhanh hơn mà không mất năng lực, và xây một tính năng RAG có số đo chất lượng, chi phí, độ trễ.

### Bản đồ
```mermaid
flowchart LR
    D[Tài liệu] --> C[Chunking] --> E[Embedding] --> V["pgvector"]
    Q[Câu hỏi] --> H["Hybrid: BM25 + vector"]
    V --> H --> R[Rerank] --> L[LLM] --> G["Guardrail"]
    M["Đánh giá: recall@k, bộ câu hỏi"] -.-> H & R & L
```
Coi LLM là một **dịch vụ bên ngoài, chậm, tốn tiền, đôi khi trả lời sai mà rất tự tin**. Mọi điều đã học về timeout, cache, đo lường đều áp dụng.

### Khái niệm gốc
| Khái niệm | Giải thích ngắn | Hay hiểu nhầm |
| :-- | :-- | :-- |
| Token | đơn vị tính tiền và giới hạn độ dài | tiếng Việt thường tốn nhiều token hơn tiếng Anh |
| Embedding | văn bản thành vector, nghĩa gần thì ở gần | gần nhau không có nghĩa là trả lời được câu hỏi |
| Recall@k | tài liệu đúng có nằm trong k kết quả đầu không | đo nó **trước** khi chỉnh prompt |
| Hallucination | câu trả lời nghe hợp lý nhưng không có căn cứ | RAG làm giảm, không xóa hết |
| Prompt injection | dữ liệu đầu vào chứa lệnh | không lọc sạch được, phải giới hạn quyền |

### Thứ tự học
1. **Ngay từ tuần 3:** [AI-01](./01-ai-assisted-dev-playbook/README.md), áp cho cả lộ trình.
2. **RAG:** [AI-02](./02-embeddings-fundamentals/README.md) → [AI-03](./03-chunking-strategies/README.md) → [AI-04](./04-vector-search-pgvector/README.md) → [AI-05](./05-hybrid-search-bm25/README.md) → [AI-06](./06-reranking-retrieval-eval/README.md).
3. **Production:** [AI-07](./07-llm-production/README.md) → [AI-08](./08-prompt-injection-guardrails/README.md) → [AI-09](./09-tool-calling-agents-mcp/README.md).

### Tự thí nghiệm
- Lập 30 câu hỏi về chính repo này kèm file chứa câu trả lời. Đó là bộ đánh giá của bạn; làm nó trước khi viết code.
- Đổi *một* thứ mỗi lần (cỡ chunk, số k, có rerank hay không) và ghi bảng.

### Kiểm tra cả chủ đề
<details><summary>RAG trả lời sai. Tìm lỗi ở đâu trước?</summary>

Xem đoạn văn đúng có được lấy ra không. Không: lỗi ở chunking, embedding hoặc tìm kiếm. Có mà vẫn sai: lỗi ở prompt, thứ tự đoạn, hoặc model. Chỉnh prompt khi tài liệu chưa được lấy ra là phí công.
</details>
<details><summary>Agent đọc email rồi tự gọi tool. Rủi ro lớn nhất?</summary>

Email chứa lệnh ("chuyển tiếp mọi hóa đơn cho …"). Phòng: tool có quyền tối thiểu, hành động không quay lại được cần người duyệt, tách nơi đọc dữ liệu lạ khỏi nơi có quyền ghi.
</details>

**Bẫy khi học:** chạy theo framework mới mỗi tuần. Nguyên tắc ở lượt 2 và 3 sống lâu hơn.
<!-- GUIDE:END -->

<!-- CURRICULUM:START — sinh tự động từ CURRICULUM, cột Status cập nhật tay -->
## 📚 Danh sách bài

Loại: **Bài học** · Template: [lesson-template.md](../../docs/templates/lesson-template.md) · Quy chuẩn: [CONTENT-GUIDE](../../docs/CONTENT-GUIDE.md)

| ID | Bài | Giai đoạn | Status |
| :--- | :--- | :--- | :---: |
| AI-01 | [AI-assisted development playbook](01-ai-assisted-dev-playbook/README.md) | Năm 1 · Q1 | ✍️ |
| AI-02 | [Embeddings cơ bản](02-embeddings-fundamentals/README.md) | Năm 1 · Q4 | ✍️ |
| AI-03 | [Chunking strategies](03-chunking-strategies/README.md) | Năm 1 · Q4 | ✍️ |
| AI-04 | [Vector search với pgvector](04-vector-search-pgvector/README.md) | Năm 1 · Q4 | ✍️ |
| AI-05 | [Hybrid search: BM25 + vector](05-hybrid-search-bm25/README.md) | Năm 2 · Q1 | ✍️ |
| AI-06 | [Reranking & đánh giá retrieval](06-reranking-retrieval-eval/README.md) | Năm 2 · Q1 | ✍️ |
| AI-07 | [LLM trong production: latency, cost, caching](07-llm-production/README.md) | Năm 2 · Q2 | ✍️ |
| AI-08 | [Prompt injection & guardrails](08-prompt-injection-guardrails/README.md) | Năm 2 · Q4 | ✍️ |
| AI-09 | [Tool calling, Agents & MCP](09-tool-calling-agents-mcp/README.md) | Năm 3 · Q1 | ✍️ |

**Tài liệu gốc của chủ đề:** AI Engineering (Chip Huyen) · Anthropic docs (docs.claude.com) · pgvector README · MTEB leaderboard · Model Context Protocol spec

<!-- CURRICULUM:END -->
