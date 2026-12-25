---
id: AI-03
title: "Chunking strategies"
domain: 01-software-engineering/ai-engineering
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AI-02]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-03 · Chunking strategies

> **TL;DR** — Chunk là đơn vị mà hệ thống *tìm* và *đưa cho LLM đọc*. Hai việc đó muốn hai kích thước khác nhau.
> - Quá nhỏ: tìm trúng nhưng thiếu ngữ cảnh. Quá lớn: vector loãng nghĩa, tốn token, bị model cắt cụt.
> - Tài liệu có cấu trúc → cắt theo **heading** trước, theo kích thước sau. Không cắt giữa bảng hay khối code.
> - Bảng: lặp lại dòng tiêu đề, hoặc biến mỗi dòng thành một câu.
> - **Đo**, đừng tin mẹo. Trên chính repo này, "thêm đường dẫn heading" *không* giúp gì.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-02](../02-embeddings-fundamentals/README.md) |

**Phạm vi bắt buộc**
- fixed-size, recursive, semantic chunking
- overlap
- metadata
- chunk theo cấu trúc tài liệu (heading, bảng)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Chunk quá nhỏ và quá lớn gây vấn đề gì? → §3.1
- Chunk tài liệu có bảng biểu thế nào? → §3.4

**Ý tưởng lab / demo**
- So sánh 3 cách chunk trên chính repo này, đo recall

**Tài liệu gốc gợi ý**
- AI Engineering (Chip Huyen)
- Anthropic docs (docs.claude.com)
- pgvector README
- MTEB leaderboard
- Model Context Protocol spec

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.3 | E1, E2 | đoán được chunk nào sẽ hỏng bằng cách đọc nó |
| 2 (60') | §3.4–§4 | E3, E4 | cắt được một tài liệu có bảng mà không mất nghĩa |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | có bảng số so sánh các cách chunk trên repo này |

**Hướng tiếp cận:** in 20 chunk ngẫu nhiên và *đọc*. Với mỗi chunk hỏi: "nếu tôi chỉ có đoạn này, tôi hiểu nó nói về cái gì không?". Việc này rẻ hơn và dạy nhiều hơn mọi thuật toán.

## 1. Vấn đề: tại sao phải biết cái này?

Trợ lý nội bộ trả lời: "Thời hạn là 30 ngày". Đúng câu chữ trong tài liệu, sai hoàn toàn: đó là hạn đổi hàng, người ta hỏi hạn *bảo hành*. Chunk được tìm thấy bắt đầu bằng "Thời hạn là 30 ngày kể từ…"; tiêu đề "Chính sách đổi hàng" nằm ở chunk trước. LLM không sai: nó được đưa một mảnh giấy xé.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** cắt sách thành thẻ ghi nhớ. Thẻ một câu thì tìm nhanh nhưng đọc không hiểu. Thẻ cả chương thì hiểu nhưng không biết câu trả lời nằm đâu.

```mermaid
flowchart LR
    D[Tài liệu] --> C["Cắt theo cấu trúc"] --> M["Gắn metadata:<br/>nguồn, đường dẫn heading, ngày, quyền"]
    M --> S["Chunk nhỏ → embedding (để TÌM)"]
    M --> P["Đoạn cha → đưa cho LLM (để ĐỌC)"]
    S -.->|"parent_id"| P
```
**Chỗ ẩn dụ không còn đúng:** người đọc thẻ nhớ thẻ trước. LLM chỉ thấy đúng những thẻ bạn đưa.

## 3. Cơ chế bên trong

### 3.1 Chunk quá nhỏ và quá lớn gây vấn đề gì?
| | Quá nhỏ (< 100 token) | Quá lớn (> 1.000 token) |
| :--- | :--- | :--- |
| Tìm | khớp vụn vặt, nhiều đoạn na ná | một vector phải đại diện 5 chủ đề → loãng |
| Đọc | "nó", "điều này" không rõ chỉ gì | LLM phải lọc, tốn token |
| Kỹ thuật | nhiều vector, chỉ mục lớn | vượt giới hạn model → **bị cắt im lặng** |

Điểm bắt đầu hợp lý: 200–500 token, chồng 10–15%, rồi đo. Kích thước tính bằng **token** của chính model embedding, không bằng ký tự.

### 3.2 Các cách cắt
| Cách | Làm gì | Hợp với |
| :--- | :--- | :--- |
| Cố định | mỗi N token, chồng M | văn bản không cấu trúc, mốc so sánh |
| Recursive | thử cắt ở `\n\n`, rồi `\n`, rồi `. `, rồi khoảng trắng | mặc định tốt cho văn xuôi |
| **Theo cấu trúc** | theo heading, điều khoản, hàm | Markdown, luật, code |
| Semantic | cắt ở chỗ embedding hai câu liền nhau khác nhau nhiều | bản ghi hội thoại; đắt, lợi ích phải tự đo |

### 3.3 Overlap
Để câu trả lời nằm vắt qua ranh giới vẫn trọn trong ít nhất một chunk. Giá: nhiều vector hơn, và kết quả hay trả *hai chunk gần giống nhau* → khử trùng theo nguồn trước khi đưa cho LLM. Cắt theo heading thì hầu như không cần overlap.

### 3.4 Chunk tài liệu có bảng biểu thế nào?
Cắt giữa bảng là mất tiêu đề cột: `| 99,9 | 43 phút |` không còn nghĩa.
1. **Bảng nhỏ:** giữ nguyên cả bảng kèm câu dẫn trước nó.
2. **Bảng lớn:** cắt theo dòng, *lặp lại dòng tiêu đề* ở mỗi chunk.
3. **Bảng tra cứu:** mỗi dòng thành một câu: "SLO 99,9%: thời gian lỗi cho phép mỗi tháng là 43 phút". Embedding hiểu câu tốt hơn dấu `|`.
4. **Bảng số liệu để tính toán:** đừng nhét vào RAG; đưa vào DB và để LLM gọi công cụ ([AI-09](../09-tool-calling-agents-mcp/README.md)).

Tương tự: không cắt giữa khối ``` ; giữ đoạn giải thích cùng khối code của nó. PDF: phải trích bảng đúng *trước*; rác vào thì chunk kiểu gì cũng là rác.

### 3.5 Metadata
Tối thiểu: `source`, `heading_path`, `chunk_index`, `updated_at`, `content_hash`, và **quyền truy cập**. Dùng để lọc, trích nguồn, cập nhật từng phần, và để người dùng không đọc được qua chatbot thứ họ không được đọc trực tiếp.

### 3.6 Tách "tìm" khỏi "đọc"
**Small-to-big / parent document:** embedding chunk 150 token, nhưng khi trúng thì đưa LLM cả mục chứa nó. Giải quyết trực tiếp mâu thuẫn ở §3.1.

**Contextual chunk:** thêm vào đầu mỗi chunk một câu cho biết nó thuộc đâu, bằng mẫu ("Chính sách đổi hàng > Thời hạn") hoặc nhờ LLM viết. Nghe hiển nhiên là tốt; xem §5 trước khi tin.

## 4. Code minh họa

### 4.1 Sai
```java
for (int i = 0; i < text.length(); i += 1000) chunks.add(text.substring(i, Math.min(text.length(), i + 1000)));
```
Cắt giữa từ, giữa bảng, giữa code; không có nguồn; tính bằng ký tự.

### 4.2 Cắt Markdown theo cấu trúc
```java
record Chunk(String source, String headingPath, int index, String text) {}

List<Chunk> split(String source, String markdown, int maxTokens) {
    List<Chunk> chunks = new ArrayList<>();
    for (Section section : MarkdownSections.parse(markdown)) {              // biết heading cha, không tách khối ``` hay bảng
        for (List<Block> group : packUnder(section.blocks(), maxTokens)) {  // gộp khối liền nhau tới khi gần đầy
            chunks.add(new Chunk(source, section.path(), chunks.size(), render(group)));
        }
    }
    return chunks;
}
```
`Block` là đơn vị không cắt được: đoạn văn, danh sách, bảng, khối code. Một khối lớn hơn `maxTokens` mới phải cắt tiếp theo luật riêng của loại đó.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| `headingPath` là cột riêng | trích dẫn "Chính sách đổi hàng, mục 2" | lọc và hiển thị được, dù có đưa vào embedding hay không |
| Khối không cắt được | không trả lời sai vì bảng bị xé | đơn vị nghĩa nhỏ nhất còn đọc được |

### 4.3 Legacy corner
Tài liệu nghiệp vụ cũ là Word/PDF scan/Excel. 80% công sức nằm ở *trích xuất*: Apache Tika/POI, OCR. Bắt đầu với 20 tài liệu được hỏi nhiều nhất và sửa tay; đừng đổ cả 10.000 file vào ngay.

## 5. Quan sát & đo đạc
Số đo thật trên repo này ([lab/](./lab/README.md), 130 tài liệu, 20 câu hỏi, đo xem đúng *file* có được tìm thấy; "mờ" là cụm 3 ký tự, **không phải** embedding thật):

| Cách chunk | Số chunk | BM25 R@1 | mờ R@1 | RRF R@1 | RRF R@5 |
| :--- | ---: | ---: | ---: | ---: | ---: |
| cả tài liệu | 130 | 0,95 | 0,55 | 0,85 | 1,00 |
| cố định 200 ký tự | 10.143 | 0,70 | 0,90 | 0,85 | 1,00 |
| cố định 1.000, chồng 150 | 2.438 | 0,90 | 0,90 | 0,95 | 1,00 |
| theo heading | 2.755 | 0,85 | 0,90 | 0,90 | 1,00 |
| theo heading + đường dẫn | 2.755 | 0,80 | 0,85 | 0,90 | 1,00 |

Đọc bảng cẩn thận:
- Kích thước ảnh hưởng *ngược chiều* tới hai cách tìm: so khớp mờ cần đoạn ngắn, BM25 chịu được đoạn dài.
- "Cả tài liệu + BM25" tốt nhất ở R@1, nhưng chỉ vì ta đo *đúng file*. Đưa cả file ~3.500 từ cho LLM là một chuyện khác.
- Thêm đường dẫn heading không giúp, có vẻ còn hại: tên bài lặp lại ở mọi chunk làm các chunk giống nhau hơn.
- **20 câu hỏi: một câu = 0,05.** Phần lớn chênh lệch trong bảng nằm trong mức nhiễu. Người viết câu hỏi cũng là người viết tài liệu, nên điểm bị thổi cao.

## 6. Trade-offs & khi nào KHÔNG dùng
Kho nhỏ hơn cửa sổ ngữ cảnh và ít đổi: đưa thẳng tất cả, dùng prompt caching, khỏi chunk. FAQ: mỗi câu hỏi–đáp là một chunk sẵn có. Semantic chunking và chunk do LLM viết tốn tiền mỗi lần đánh chỉ mục: chỉ dùng khi đo được lợi ích.

## 7. Cạm bẫy production
1. **Vượt giới hạn token** mà không biết → đếm, báo lỗi.
2. **Chunk rác:** mục lục, chân trang lặp lại đứng đầu mọi kết quả → lọc.
3. **Sửa tài liệu mà chunk cũ còn lại** → xóa theo `source` rồi ghi lại trong một transaction.
4. **Đổi cách chunk không đánh lại chỉ mục toàn bộ** → lẫn hai kiểu.
5. **Mất quyền truy cập khi chunk** → lưu ACL cùng chunk, lọc *trong* truy vấn.

## 8. Liên hệ thực tế công việc
- Lấy một tài liệu nghiệp vụ, cắt 1.000 ký tự, đọc 10 chunk. Đếm bao nhiêu chunk tự nó hiểu được.

## 9. Self-check — Explain-back
1. Vì sao "tìm" và "đọc" muốn hai kích thước?
2. Bốn cách xử lý bảng, khi nào dùng cách nào?
3. Overlap giải quyết gì, gây gì?
4. Vì sao R@1 của "cả tài liệu" không chứng minh nên dùng cả tài liệu?
5. Metadata nào liên quan tới bảo mật?

## 10. Cheatsheet 1 trang
- Đọc 20 chunk ngẫu nhiên trước khi chỉnh gì.
- Heading → khối → kích thước. 200–500 token.
- Bảng: nguyên khối / lặp tiêu đề / câu hóa / đưa vào DB.
- Tìm nhỏ, đọc lớn. Metadata có quyền.
- Đo trước và sau; bộ nhỏ thì đừng tin chênh lệch nhỏ.

## 11. Tài liệu tham khảo
- Anthropic — [Contextual Retrieval](https://www.anthropic.com/news/contextual-retrieval).
- [LangChain — Text splitters](https://docs.langchain.com/oss/python/integrations/splitters).
- Chroma — [Evaluating Chunking Strategies for Retrieval](https://research.trychroma.com/evaluating-chunking).
- Chip Huyen — *AI Engineering*, chương 6.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
