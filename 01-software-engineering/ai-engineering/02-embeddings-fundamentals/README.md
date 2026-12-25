---
id: AI-02
title: "Embeddings cơ bản"
domain: 01-software-engineering/ai-engineering
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [AI-01]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-02 · Embeddings cơ bản

> **TL;DR** — Embedding biến một đoạn văn thành một dãy số, sao cho **nghĩa gần nhau thì vector gần nhau**. Nhờ đó "xe hơi" tìm ra "ô tô".
> - So bằng **cosine** (góc). Chuẩn hóa độ dài về 1 thì cosine = dot product, rẻ hơn.
> - Điểm số chỉ để **xếp hạng**. "0,82" không có nghĩa tuyệt đối và không so được giữa hai model.
> - Chọn model cho tiếng Việt bằng *bộ câu hỏi của chính bạn*, không bằng bảng xếp hạng.
> - Đổi model = **tính lại toàn bộ** vector. Hai model là hai không gian khác nhau.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-01](../01-ai-assisted-dev-playbook/README.md) |

**Phạm vi bắt buộc**
- embedding là gì
- cosine vs dot product
- model nhỏ chạy local (ONNX trong Java thuần)
- chiều vector và chi phí
- đa ngôn ngữ (tiếng Việt)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao normalize vector trước khi so cosine? → §3.3
- Chọn embedding model cho tài liệu tiếng Việt thế nào? → §3.6

**Ý tưởng lab / demo**
- Tính embedding bằng Java thuần (ONNX Runtime/DJL), tìm câu gần nghĩa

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
| 1 (60') | §1–§3.3 | E1, E2 | tính tay được cosine của hai vector 3 chiều |
| 2 (75') | §3.4–§4 | E3, E4 | ước lượng được dung lượng và thời gian cho 1 triệu đoạn |
| 3 | §5–§8 | [lab/](./lab/README.md), E5–E8 | tính được embedding trong Java và giải thích một kết quả sai |

**Hướng tiếp cận:** bạn không cần biết cách huấn luyện model. Hãy coi nó là một hàm thuần `String → float[384]`, rồi học *cách dùng đúng* và *chỗ nó sai*.

## 1. Vấn đề: tại sao phải biết cái này?

Người dùng gõ "không vào được tài khoản". Bài hướng dẫn tên là "Đặt lại mật khẩu khi quên". Không có từ nào chung. Tìm kiếm theo từ khóa trả về 0 kết quả. Thêm từ đồng nghĩa bằng tay thì không bao giờ hết. Embedding giải đúng bài toán này, và là nửa đầu của mọi hệ RAG.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** thư viện xếp sách theo *chủ đề* thay vì theo tên. Không cần biết tên sách, đi tới đúng khu là thấy những cuốn liên quan nằm cạnh nhau.

```mermaid
flowchart LR
    T["'quên mật khẩu'"] --> M["Model<br/>tokenize → transformer → pooling"]
    M --> V["[0,02; −0,11; … ]<br/>384 số"]
    V --> S{"So góc với<br/>các vector đã lưu"}
    S --> R["1. Đặt lại mật khẩu<br/>2. Không đăng nhập được<br/>3. …"]
```
**Chỗ ẩn dụ không còn đúng:** thư viện có 2 chiều và nhãn từng khu. Ở đây hàng trăm chiều, không chiều nào có tên, và *mọi* câu hỏi đều có "cuốn gần nhất", kể cả khi thư viện không có sách nào liên quan.

## 3. Cơ chế bên trong

### 3.1 Từ chữ tới vector
1. **Tokenize:** cắt thành mảnh từ (subword). "không" có thể là 1 token, "Kubernetes" là 3.
2. **Transformer:** mỗi token thành một vector phụ thuộc ngữ cảnh ("đường" trong *đường phố* khác *đường kính*).
3. **Pooling:** gộp thành một vector cho cả đoạn: trung bình (bỏ phần đệm) hoặc token đầu. Phải dùng *đúng* cách model được huấn luyện.
4. **Chuẩn hóa** độ dài về 1.

Model có **giới hạn độ dài** (128, 512, 8.192 token). Vượt quá thì phần sau bị *cắt im lặng*. Đây là lỗi hay gặp nhất và không có thông báo nào.

### 3.2 Cosine, dot product, khoảng cách
`cos(a,b) = (a·b) / (|a| × |b|)`: từ −1 tới 1, chỉ xét hướng.
Dot product `a·b` bị ảnh hưởng bởi độ dài. Khoảng cách Euclid với vector đã chuẩn hóa cho **cùng thứ hạng** với cosine: `|a−b|² = 2 − 2cos`.

### 3.3 Vì sao normalize vector trước khi so cosine?
Cosine tự chia cho độ dài, nên chuẩn hóa *không đổi kết quả*. Lý do là:
1. **Nhanh:** chuẩn hóa một lần khi lưu, sau đó mỗi phép so chỉ còn nhân và cộng.
2. **Dùng được chỉ mục dot product**, thường là loại nhanh nhất.
3. **Tránh sai âm thầm:** nếu kho dùng dot product mà vector chưa chuẩn hóa, đoạn có vector dài được lợi thế dù không liên quan hơn.

Quy tắc: chuẩn hóa ở *một chỗ duy nhất* trong code, cho cả tài liệu lẫn câu hỏi. Không cần khi model đã trả vector chuẩn hóa sẵn (kiểm tra: độ dài ≈ 1).

### 3.4 Điểm số nghĩa là gì?
Với nhiều model, hai câu *không liên quan* vẫn có cosine 0,7–0,8, vì các vector dồn vào một vùng hẹp. Vì vậy:
- Dùng để **xếp hạng**, đừng hiển thị "82% khớp".
- Ngưỡng "không có câu trả lời" phải đo trên dữ liệu của mình, từng model.
- Phủ định gần nhau: "được hoàn tiền" và "không được hoàn tiền" có cosine rất cao. Embedding bắt *chủ đề*, không bắt *đúng sai*.
- Mã số, tên riêng: kém ([AI-05](../05-hybrid-search-bm25/README.md)).

### 3.5 Số chiều và chi phí
Mỗi số `float32` là 4 byte. 1 triệu đoạn:

| Chiều | Vector thô | Ví dụ model |
| ---: | ---: | :--- |
| 384 | 1,5 GB | multilingual-e5-small, MiniLM |
| 768 | 3,1 GB | multilingual-e5-base |
| 1.024 | 4,1 GB | BGE-M3, e5-large |
| 1.536–3.072 | 6–12 GB | một số API thương mại |

Cộng chỉ mục và metadata. Nhiều chiều hơn không mặc nhiên tốt hơn cho dữ liệu của bạn. Giảm: `halfvec` (2 byte), lượng tử hóa int8, hoặc cắt chiều với model hỗ trợ (Matryoshka).

Thời gian tính lần đầu cũng là chi phí: 1 triệu đoạn ở 50 đoạn/giây trên CPU = 5,5 giờ. Đo trên máy bạn trước khi hứa.

### 3.6 Chọn embedding model cho tài liệu tiếng Việt thế nào?
1. **Loại sớm** model chỉ tiếng Anh: tokenizer cắt tiếng Việt thành từng mảnh vụn. Dấu hiệu: số token gấp 3–4 lần số từ.
2. **Ứng viên:** đa ngôn ngữ (multilingual-e5, BGE-M3) hoặc riêng cho tiếng Việt (một số cần *tách từ* trước: "mật_khẩu"; quên bước này là chất lượng tụt). Tài liệu trộn Việt–Anh như repo này nghiêng về đa ngôn ngữ.
3. **Xét ràng buộc:** giấy phép, độ dài tối đa, chiều, có bản ONNX, chạy được trên CPU, dữ liệu có được phép gửi ra API ngoài không.
4. **Đo trên 30–50 câu hỏi thật** ([AI-06](../06-reranking-retrieval-eval/README.md)). [MTEB](https://huggingface.co/spaces/mteb/leaderboard) chỉ để lập danh sách ngắn: điểm trung bình trên các bộ dữ liệu không phải của bạn.

Đọc *model card*: dòng E5 đòi tiền tố `query: ` và `passage: `. Bỏ đi vẫn chạy, chỉ kém đi, không báo lỗi.

Chuẩn hóa Unicode về **NFC** trước khi tính: "hòa" gõ theo hai cách cho hai chuỗi byte khác nhau.

## 4. Code minh họa

### 4.1 Java với ONNX Runtime
```java
/** Phụ thuộc: com.microsoft.onnxruntime:onnxruntime, ai.djl.huggingface:tokenizers */
public final class LocalEmbedder implements AutoCloseable {
    private static final int MAX_TOKENS = 512;
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final HuggingFaceTokenizer tokenizer;

    public LocalEmbedder(Path model, Path tokenizerFile) throws OrtException, IOException {
        session = environment.createSession(model.toString(), new OrtSession.SessionOptions());
        tokenizer = HuggingFaceTokenizer.newInstance(tokenizerFile);
    }

    public float[] embedQuery(String text)   throws OrtException { return embed("query: " + text); }
    public float[] embedPassage(String text) throws OrtException { return embed("passage: " + text); }

    private float[] embed(String text) throws OrtException {
        Encoding encoding = tokenizer.encode(Normalizer.normalize(text, Normalizer.Form.NFC));
        if (encoding.getIds().length > MAX_TOKENS)
            throw new IllegalArgumentException("Đoạn dài " + encoding.getIds().length + " token, tối đa " + MAX_TOKENS);
        Map<String, OnnxTensor> inputs = new HashMap<>();
        inputs.put("input_ids", tensor(encoding.getIds()));
        inputs.put("attention_mask", tensor(encoding.getAttentionMask()));
        if (session.getInputNames().contains("token_type_ids")) inputs.put("token_type_ids", tensor(encoding.getTypeIds()));
        try (OrtSession.Result result = session.run(inputs)) {
            float[][][] hidden = (float[][][]) result.get(0).getValue();      // [1][số token][số chiều]
            return normalize(meanPool(hidden[0], encoding.getAttentionMask()));
        } finally {
            inputs.values().forEach(OnnxTensor::close);                       // bộ nhớ native, GC không lo hộ
        }
    }

    private OnnxTensor tensor(long[] values) throws OrtException {
        return OnnxTensor.createTensor(environment, new long[][]{values});
    }

    static float[] meanPool(float[][] tokens, long[] mask) {
        float[] sum = new float[tokens[0].length];
        int count = 0;
        for (int t = 0; t < tokens.length; t++) {
            if (mask[t] == 0) continue;
            count++;
            for (int d = 0; d < sum.length; d++) sum[d] += tokens[t][d];
        }
        for (int d = 0; d < sum.length; d++) sum[d] /= count;
        return sum;
    }

    static float[] normalize(float[] v) {
        double length = 0;
        for (float x : v) length += x * x;
        length = Math.sqrt(length);
        for (int i = 0; i < v.length; i++) v[i] /= (float) length;
        return v;
    }

    @Override public void close() throws OrtException { tokenizer.close(); session.close(); }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Hai hàm query/passage | tìm đúng hơn | model yêu cầu hai tiền tố khác nhau |
| Ném lỗi khi quá dài | không mất nửa sau tài liệu mà không ai biết | mặc định là cắt im lặng |
| Chạy tại chỗ | tài liệu nội bộ không ra ngoài | 100% Java, không cần dịch vụ Python |

### 4.2 Lưu kèm phiên bản
Mỗi vector lưu cùng `model`, `model_version`, `text_hash`. Đổi model: cột mới, tính nền, chuyển đọc, xóa cột cũ ([expand-contract](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md)). `text_hash` để chỉ tính lại đoạn đã đổi.

### 4.3 Legacy corner
Hệ Java 7: không chạy ONNX Runtime trong app. Tách một service Java 21 nhỏ `POST /embed`, hệ cũ gọi HTTP. Tìm kiếm cũ bằng `LIKE '%…%'`: hãy thử full-text search có bỏ dấu trước; nhiều khi thế là đủ.

## 5. Quan sát & đo đạc
- Thời gian mỗi đoạn, p95; đoạn/giây khi xử lý theo lô.
- Phân bố số token; tỉ lệ đoạn chạm giới hạn (phải bằng 0).
- Phân bố cosine của cặp *ngẫu nhiên*: đó là "mức nền" của model.
- Chất lượng: recall@k trên bộ câu hỏi, không phải cảm giác.

## 6. Trade-offs & khi nào KHÔNG dùng
| | Chạy tại chỗ | API |
| :--- | :--- | :--- |
| Dữ liệu | ở trong nhà | gửi ra ngoài |
| Chi phí | CPU/RAM (model nhỏ vài trăm MB tới vài GB) | theo token |
| Vận hành | bạn lo | họ lo; đổi/ngừng model theo lịch của họ |

Không cần embedding khi: tra theo mã; dữ liệu có cấu trúc (SQL); vài chục tài liệu (đưa hết vào ngữ cảnh LLM).

## 7. Cạm bẫy production
1. **Tính lại một nửa bằng model mới** — hai không gian lẫn nhau, kết quả ngẫu nhiên.
2. **Quên tiền tố / sai pooling** — chạy tốt, kém âm thầm.
3. **Rò bộ nhớ native** vì không đóng `OnnxTensor` ([INC-13](../../../03-production-troubleshooting/incident-labs/13-container-oomkilled/README.md)).
4. **Bỏ dấu tiếng Việt** trước khi đưa vào model — mất nghĩa.
5. **Coi vector là dữ liệu ẩn danh** — có thể suy ngược phần nào nội dung; bảo vệ như văn bản gốc.

## 8. Liên hệ thực tế công việc
- Lấy 20 câu tìm kiếm *không có kết quả* từ log hệ của bạn. Bao nhiêu câu là khác từ cùng nghĩa (embedding giúp), bao nhiêu là gõ sai mã (embedding không giúp)?

## 9. Self-check — Explain-back
1. Embedding là gì, giải thích cho người không làm kỹ thuật trong 3 câu.
2. Vì sao chuẩn hóa nếu cosine đã chia độ dài?
3. Vì sao không nên đặt ngưỡng 0,8 chép từ blog?
4. Đổi model thì phải làm gì?
5. Bốn bước chọn model cho tiếng Việt.

## 10. Cheatsheet 1 trang
- NFC → tiền tố đúng → tokenize (kiểm tra độ dài) → pooling đúng → normalize.
- Điểm để xếp hạng, không để tuyên bố.
- 1 triệu × 384 chiều ≈ 1,5 GB.
- Lưu model + version + hash cạnh vector.
- Đo trên câu hỏi của mình.

## 11. Tài liệu tham khảo
- [multilingual-e5-small — model card](https://huggingface.co/intfloat/multilingual-e5-small) · [BGE-M3](https://huggingface.co/BAAI/bge-m3).
- [ONNX Runtime — Java API](https://onnxruntime.ai/docs/get-started/with-java.html) · [DJL tokenizers](https://github.com/deepjavalibrary/djl/tree/master/extensions/tokenizers).
- [Sentence Transformers — Semantic search](https://www.sbert.net/examples/sentence_transformer/applications/semantic-search/README.html).
- Chip Huyen — *AI Engineering*, chương 3 và 6.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
