---
id: AI-06
title: "Reranking & đánh giá retrieval"
domain: 01-software-engineering/ai-engineering
phase: Y2Q1
kind: lesson
status: draft
prerequisites: [AI-05]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-06 · Reranking & đánh giá retrieval

> **TL;DR** — Không có bộ câu hỏi đánh giá thì mọi "cải tiến" RAG chỉ là cảm giác. Bắt đầu với **30–50 câu hỏi thật**, kèm tài liệu đúng, *trước* khi chỉnh bất cứ thứ gì.
> - Đo hai tầng riêng: **tìm** (recall@k, MRR, nDCG) và **trả lời** (đúng, có căn cứ).
> - **Reranker** đọc câu hỏi và đoạn văn *cùng lúc* nên chính xác hơn embedding, và chậm hơn nhiều: chỉ dùng cho 20–100 ứng viên.
> - **LLM chấm điểm** mở rộng được, nhưng phải kiểm tra bằng người và biết thiên lệch của nó.
> - Bộ 30 câu: một câu = 3,3%. Chênh 2% không có nghĩa gì.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q1 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-05](../05-hybrid-search-bm25/README.md) |

**Phạm vi bắt buộc**
- cross-encoder reranker
- bộ câu hỏi đánh giá
- recall@k, MRR, nDCG
- LLM-as-judge và hạn chế

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Không có bộ đánh giá thì cải tiến RAG có ý nghĩa không? → §3.1
- Reranker tốn chi phí gì? → §3.4

**Ý tưởng lab / demo**
- Tạo bộ 30 câu hỏi vàng cho repo, đo trước/sau reranking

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

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | E1, E2, viết 30 câu hỏi | tính tay được recall@5, MRR, nDCG |
| 2 (60') | §3.4–§4 | E3, E4 | giải thích được bi-encoder và cross-encoder |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | có một bảng trước/sau kèm khoảng tin cậy |

**Hướng tiếp cận:** viết câu hỏi *trước khi* nhìn hệ thống trả lời gì. Bộ đánh giá là tài sản bền nhất của dự án RAG: model đổi mỗi quý, bộ câu hỏi ở lại nhiều năm.

## 1. Vấn đề: tại sao phải biết cái này?

Sprint review: "đã đổi sang chunk 300, thêm reranker, câu trả lời *có vẻ* tốt hơn". Demo 5 câu, đều đẹp. Tháng sau người dùng nói tệ hơn trước. Không ai chứng minh được bên nào đúng, và không ai biết thay đổi nào gây ra. Đây là lập trình không có test.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** tuyển dụng. Embedding là vòng lọc hồ sơ: nhanh, xem hàng nghìn, sai lặt vặt. Reranker là phỏng vấn: kỹ, đắt, chỉ gặp 20 người. Không ai phỏng vấn 10.000 người, cũng không ai tuyển thẳng từ hồ sơ.

```mermaid
flowchart LR
    Q[Câu hỏi] --> R1["Tìm: 1 triệu → 50<br/>(vài chục ms)"] --> R2["Rerank: 50 → 5<br/>(hàng trăm ms)"] --> L[LLM trả lời]
    E[("Bộ câu hỏi vàng")] -.->|"recall@50"| R1
    E -.->|"MRR, nDCG@5"| R2
    E -.->|"đúng, có căn cứ"| L
```
**Chỗ ẩn dụ không còn đúng:** người bị loại ở vòng hồ sơ còn nộp lại được. Tài liệu không lọt top 50 thì reranker giỏi mấy cũng không cứu: recall của vòng một là *trần* của cả hệ.

## 3. Cơ chế bên trong

### 3.1 Không có bộ đánh giá thì cải tiến RAG có ý nghĩa không?
Không kiểm chứng được, nên không biết. RAG có hàng chục núm vặn tương tác nhau (chunk, model, k, prompt). Nhìn 5 câu, mắt người thấy cái muốn thấy.

**Dựng bộ câu hỏi:**
1. Lấy từ *câu hỏi thật*: log tìm kiếm, ticket, chat nội bộ. Chưa có thì nhờ người *chưa đọc* tài liệu đặt câu.
2. Đủ loại: tra mã, câu tự nhiên, cần ghép hai tài liệu, và **câu không có đáp án** (hệ phải nói "không biết").
3. Mỗi câu ghi: tài liệu/đoạn đúng, ý chính phải có trong câu trả lời, loại.
4. Chia hai phần: tập để chỉnh và tập **khóa lại**, chỉ chạy khi chốt.
5. Thêm mỗi câu sai ở production vào bộ, như viết test hồi quy.

LLM sinh câu hỏi từ tài liệu: nhanh, nhưng dùng lại từ ngữ của tài liệu nên *dễ giả tạo*. Bộ 20 câu ở [AI-03](../03-chunking-strategies/README.md) cũng mắc lỗi này: người viết tài liệu viết luôn câu hỏi, nên recall@5 gần như luôn bằng 1 và không còn phân biệt được phương pháp nào tốt hơn.

### 3.2 Các chỉ số
| Chỉ số | Trả lời | Dùng khi |
| :--- | :--- | :--- |
| recall@k | bao nhiêu % tài liệu đúng nằm trong top k | vòng tìm; k = số đoạn đưa cho bước sau |
| precision@k | trong top k bao nhiêu % là đúng | tốn token cho rác |
| MRR | trung bình `1/hạng` của kết quả đúng *đầu tiên* | một đáp án đúng |
| nDCG@k | xếp hạng tốt tới đâu khi có *nhiều mức* liên quan | nhiều tài liệu, mức 0–3 |

`DCG = Σ (2^mức − 1) / log2(vị trí + 1)`, `nDCG = DCG / DCG lý tưởng`.

### 3.3 Bộ nhỏ và nhiễu
50 câu, đúng 40 (80%): khoảng tin cậy 95% là khoảng **67–89%**. Vậy "từ 80% lên 84%" không nói lên gì.

So hai hệ trên *cùng bộ câu hỏi* thì đếm **câu thay đổi**: A đúng B sai: 3; A sai B đúng: 9. Chỉ 12 câu đó mang thông tin (kiểm định dấu/McNemar: p ≈ 0,15, chưa đủ mạnh). Và *đọc* 12 câu ấy đáng giá hơn mọi con số.

### 3.4 Reranker tốn chi phí gì?
**Bi-encoder** (embedding): câu hỏi và đoạn được mã hóa *riêng*; tính sẵn được; so bằng một phép nhân.
**Cross-encoder** (reranker): đưa *cả cặp* vào model; từng từ của câu hỏi "nhìn" từng từ của đoạn; phân biệt được "được hoàn tiền" với "không được hoàn tiền". Nhưng:

1. **Độ trễ:** không tính sẵn được. 50 ứng viên = 50 lượt chạy model mỗi câu hỏi. Trên CPU với model nhỏ, mỗi cặp khoảng 10–50 ms → 0,5–2,5 giây nếu tuần tự; theo lô trên GPU thì vài chục ms. Đo trên máy mình.
2. **Tiền/hạ tầng:** GPU hoặc API tính theo lượt.
3. **Thêm một phụ thuộc** có thể chết: hết thời gian thì dùng thứ tự ban đầu.
4. **Giới hạn độ dài** (thường 512 token cho cả cặp).
5. Phải *đo* có lợi thật không: nếu vòng một đã đúng hạng 1 ở 95% câu, reranker chỉ thêm độ trễ.

LLM cũng rerank được: chính xác, đắt và chậm hơn nữa.

### 3.5 LLM-as-judge và hạn chế
Chấm hàng nghìn câu trả lời theo tiêu chí: *đúng so với đáp án mẫu*, *có căn cứ trong đoạn được cấp* (faithfulness), *trả lời đúng câu hỏi*.

Thiên lệch đã biết: thích câu **dài**; thích lựa chọn **đứng trước** khi so hai bên; dễ tính với văn phong giống mình; không biết chuyên môn nội bộ.

Cách dùng đáng tin:
- Hỏi **đúng/sai theo từng ý**, tránh "chấm 1–10".
- Bắt trích dẫn bằng chứng trước khi kết luận.
- So hai bên thì đổi thứ tự và chấm hai lần.
- **Hiệu chuẩn:** người chấm 50 câu, đo mức đồng ý. Dưới 85% thì sửa tiêu chí trước.
- Ghim phiên bản model và prompt chấm; đổi một trong hai là đổi thước đo.

## 4. Code minh họa

### 4.1 Chỉ số
```java
static double recallAt(int k, List<String> ranked, Set<String> relevant) {
    return (double) ranked.stream().limit(k).distinct().filter(relevant::contains).count() / relevant.size();
}

static double ndcgAt(int k, List<String> ranked, Map<String, Integer> grades) {
    double dcg = 0, ideal = 0;
    for (int i = 0; i < Math.min(k, ranked.size()); i++) dcg += gain(grades.getOrDefault(ranked.get(i), 0), i);
    List<Integer> best = grades.values().stream().sorted(Comparator.reverseOrder()).limit(k).toList();
    for (int i = 0; i < best.size(); i++) ideal += gain(best.get(i), i);
    return ideal == 0 ? 0 : dcg / ideal;
}

static double gain(int grade, int index) { return (Math.pow(2, grade) - 1) / (Math.log(index + 2) / Math.log(2)); }
```

### 4.2 Rerank có đường lui
```java
List<Chunk> rerank(String question, List<Chunk> candidates, int limit) {
    try {
        double[] scores = reranker.score(question, candidates, Duration.ofMillis(400));
        return IntStream.range(0, candidates.size()).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> -scores[i]))
                .limit(limit).map(candidates::get).toList();
    } catch (RerankerUnavailable e) {
        metrics.counter("rerank.fallback").increment();
        return candidates.stream().limit(limit).toList();       // thứ tự của vòng một vẫn dùng được
    }
}
```

### 4.3 Đánh giá trong CI
Chạy bộ câu hỏi mỗi khi đổi prompt, model, cách chunk. Đỏ khi recall@5 giảm quá mức nhiễu *hoặc* một câu "bắt buộc đúng" bị sai. In danh sách câu đổi trạng thái vào pull request.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Đo vòng tìm riêng | biết sửa ở đâu | LLM giỏi có thể che lỗi tìm, và ngược lại |
| Timeout cho reranker | người dùng không chờ | chất lượng giảm nhẹ thay vì lỗi |
| Câu không có đáp án trong bộ | bịa còn tệ hơn nói không biết | chỉ số recall không đo được việc này |

### 4.4 Legacy corner
Ô tìm kiếm cũ của hệ nội bộ cũng đánh giá được y như vậy, không cần AI: 30 câu, hạng của kết quả đúng. Nhiều khi bài tập này cho thấy chỉ cần sửa tiêu đề tài liệu.

## 5. Quan sát & đo đạc
Bộ vàng đo *offline*. Production đo: tỉ lệ bấm vào nguồn, gõ lại câu hỏi, 👍/👎 (ít và lệch), chuyển sang người. Lấy mẫu 20 câu mỗi tuần để người đọc. Tốn 30 phút, phát hiện nhiều hơn dashboard.

## 6. Trade-offs & khi nào KHÔNG dùng
Bỏ reranker khi vòng một đã tốt, hoặc độ trễ là yêu cầu số một. Đừng xây khung đánh giá 3 tuần trước khi có người dùng: 30 câu trong một file CSV là đủ để bắt đầu *hôm nay*.

## 7. Cạm bẫy production
1. **Chỉnh trên chính bộ dùng để báo cáo** → số đẹp, thật thì không.
2. **Chỉ đo câu trả lời cuối** → không biết lỗi ở tìm hay ở sinh.
3. **recall@5 trong khi LLM nhận 3 đoạn** → đo sai chỗ.
4. **Đáp án cũ đi** khi tài liệu đổi → gắn bộ câu hỏi với phiên bản tài liệu.
5. **Đổi model chấm giữa chừng** → chuỗi số không so được.

## 8. Liên hệ thực tế công việc
- Hôm nay, hỏi ba đồng nghiệp: "tuần này bạn tìm gì trong tài liệu mà không ra?". Đó là ba câu đầu tiên của bộ vàng.

## 9. Self-check — Explain-back
1. Vì sao recall vòng một là trần của hệ?
2. MRR và nDCG: khi nào dùng cái nào?
3. Bi-encoder và cross-encoder khác nhau ở đâu, hệ quả?
4. Ba thiên lệch của LLM-as-judge và cách giảm.
5. 80% → 84% trên 50 câu có nghĩa gì?

## 10. Cheatsheet 1 trang
- 30–50 câu thật, có câu không đáp án, có tập khóa.
- Tìm: recall@k. Xếp hạng: MRR/nDCG. Trả lời: đúng + có căn cứ.
- 50–100 → rerank → 5; có timeout và đường lui.
- LLM chấm: đúng/sai từng ý, hiệu chuẩn với người.
- Đọc các câu *đổi trạng thái*.

## 11. Tài liệu tham khảo
- Chip Huyen — *AI Engineering*, chương 3, 4 (Evaluation).
- [BEIR benchmark](https://github.com/beir-cellar/beir).
- Zheng et al. — [Judging LLM-as-a-Judge](https://arxiv.org/abs/2306.05685).
- [Sentence Transformers — Retrieve & Re-Rank](https://www.sbert.net/examples/sentence_transformer/applications/retrieve_rerank/README.html).
- [BGE reranker v2 m3](https://huggingface.co/BAAI/bge-reranker-v2-m3) (đa ngôn ngữ).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
