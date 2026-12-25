---
id: AI-07
title: "LLM trong production: latency, cost, caching"
domain: 01-software-engineering/ai-engineering
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [AI-06]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-07 · LLM trong production: latency, cost, caching

> **TL;DR** — Gọi LLM là gọi một dịch vụ bên ngoài *chậm, tính tiền theo chữ, và có thể trả lời sai mà vẫn HTTP 200*. Ba điểm đó quyết định toàn bộ thiết kế.
> - Tiền = token vào × giá vào + token ra × giá ra. Giá ra thường gấp 5 lần giá vào.
> - Prompt caching: phần *đầu* giống hệt nhau từng byte thì rẻ hơn hẳn. Nội dung thay đổi đặt ở cuối.
> - Streaming không làm xong sớm hơn; nó làm người dùng thấy chữ đầu tiên sớm hơn.
> - Chất lượng phải đo bằng mẫu có chấm điểm. Biểu đồ latency xanh không nói gì về câu trả lời đúng hay sai.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-06](../06-reranking-retrieval-eval/README.md) |

**Phạm vi bắt buộc**
- token và chi phí
- streaming
- prompt caching
- batching
- timeout & fallback
- observability cho LLM call

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Ước lượng chi phí 1 triệu request/tháng? → §3.2
- Đo chất lượng output LLM trong production thế nào? → §3.7

**Ý tưởng lab / demo**
- Thêm metric latency/token/cost cho RAG service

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | ước lượng được tiền tháng cho một tính năng trên giấy trong 5 phút |
| 2 (60') | §3.5–§6 | E4, E5 | vẽ được cây quyết định khi lời gọi chậm, lỗi, hoặc bị cắt |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | có bảng latency/token/chi phí theo tính năng |

**Hướng tiếp cận:** áp dụng mọi thứ bạn biết về dependency bên ngoài ([ARCH-08](../../backend-architecture/08-timeout-retry-backoff/README.md), [ARCH-09](../../backend-architecture/09-circuit-breaker-bulkhead/README.md)), rồi thêm hai chiều mới: *tiền mỗi lần gọi* và *đúng sai không nhị phân*.

## 1. Vấn đề: tại sao phải biết cái này?

Trợ lý tra cứu tài liệu chạy tốt ở bản demo. Lên production: hóa đơn tháng đầu gấp 6 lần dự tính vì mỗi câu hỏi kèm 20 đoạn tài liệu; người dùng nhìn vòng xoay 14 giây rồi bấm lại, tạo thêm một lời gọi nữa; và hai tuần sau mới có người phát hiện nó trả lời sai chính sách hoàn tiền. Không metric nào báo.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** gọi điện cho một chuyên gia tính tiền theo từng chữ, cả chữ bạn đọc cho họ lẫn chữ họ nói. Họ không nhớ cuộc gọi trước, nên lần nào bạn cũng đọc lại hồ sơ. Prompt caching là "hồ sơ hôm qua, đoạn đầu giống hệt": đọc lại với giá rẻ.

```mermaid
flowchart LR
    U[Người dùng] --> G["LLM gateway trong app"]
    G --> C{"đã có câu trả lời<br/>cho đúng câu này?"}
    C -->|có| U
    C -->|không| B{"còn ngân sách?<br/>circuit đóng?"}
    B -->|không| F["dự phòng: kết quả tìm kiếm thô"]
    B -->|có| M["Gọi model<br/>timeout, streaming"]
    M -->|"lỗi / quá hạn"| F
    M --> V{"stop reason ổn?<br/>đúng schema?"}
    V -->|không| F
    V -->|có| U
    M -.-> O["metric: token, tiền, TTFT, kết quả"]
```
**Chỗ ẩn dụ không còn đúng:** chuyên gia thật sẽ nói "tôi không biết". Model có thể trả lời trôi chảy và sai.

## 3. Cơ chế bên trong

### 3.1 Token
Model đọc và viết theo *token*, mảnh vài ký tự. Tiếng Việt có dấu thường tốn nhiều token hơn tiếng Anh cho cùng nội dung. Đừng đoán theo số chữ: dùng API đếm token của *đúng model đó*; mỗi họ model một tokenizer, thư viện đếm của hãng khác cho số sai.

Đầu ra gồm cả token *suy luận* (thinking) ở các model có tính năng này, và chúng được tính tiền như đầu ra dù bạn không hiển thị.

### 3.2 Ước lượng chi phí 1 triệu request/tháng?
Bốn con số: token vào ổn định (system prompt, chỉ dẫn), token vào thay đổi (tài liệu tìm được, câu hỏi), token ra, giá.

Ví dụ trợ lý RAG: 2.000 ổn định + 1.000 thay đổi + 300 ra. Giá Claude API tra ngày 2026-12-25, USD mỗi triệu token (MTok); đổi được bất cứ lúc nào, [xem trang giá](https://platform.claude.com/docs/en/about-claude/pricing):

| Model | Vào | Ra | Đọc cache | 1 triệu request, không cache | Có cache phần ổn định |
| :--- | ---: | ---: | ---: | ---: | ---: |
| `claude-haiku-5-5` (prompt ≤ 100K) | 0,10 | 0,50 | tra trang giá | 300 + 150 = **$450** | — |
| `claude-sonnet-5-6` | 2 | 10 | 0,10 | 6.000 + 3.000 = **$9.000** | 200 + 2.000 + 3.000 = **$5.200** |
| `claude-opus-5-6` | 4 | 20 | 0,20 | 12.000 + 6.000 = **$18.000** | 400 + 4.000 + 6.000 = **$10.400** |

Cách tính dòng Sonnet có cache: 2.000 MTok × 0,10 + 1.000 MTok × 2 + 300 MTok × 10. Cộng thêm tiền *ghi* cache: nhỏ nếu traffic đều, đáng kể nếu thưa.

Ba bài học từ bảng:
1. Chọn model chênh tới 40 lần, lớn hơn mọi tối ưu khác. Vì vậy phải có bộ đánh giá ([AI-06](../06-reranking-retrieval-eval/README.md)) để biết model rẻ có *đủ tốt* không.
2. Sau khi cache, tiền nằm ở phần thay đổi và phần ra: bớt từ 10 xuống 4 đoạn tài liệu có tác dụng hơn viết ngắn system prompt.
3. Tính theo *việc hoàn thành*, không theo request: model rẻ phải gọi ba lần mới đúng có thể đắt hơn.

### 3.3 Prompt caching
Nhà cung cấp giữ trạng thái đã tính của phần **đầu** prompt. Khớp theo *tiền tố, từng byte*: đổi một ký tự ở đâu thì từ đó về sau mất cache. Thứ tự: định nghĩa tool → system → messages.

Với Claude API: đánh dấu `cache_control`; tối đa 4 điểm; TTL 5 phút (ghi giá 1,25× giá vào) hoặc 1 giờ (2×); đọc rẻ hơn nhiều lần. Có độ dài tối thiểu tùy model, ngắn hơn thì *không cache và không báo lỗi*. Kiểm tra bằng `usage.cache_read_input_tokens`: bằng 0 qua nhiều lần gọi là có thứ phá cache. Thủ phạm hay gặp: thời gian hiện tại trong system prompt, tên người dùng ở dòng đầu, `HashMap` cho ra JSON khác thứ tự.

Đừng lẫn với **cache câu trả lời** ở app: cùng câu hỏi thì trả luôn, không gọi model. Mạnh hơn nhưng chỉ đúng khi câu trả lời không phụ thuộc người dùng, quyền, hay thời điểm.

### 3.4 Streaming
Token sinh lần lượt, nên câu trả lời 800 token mất nhiều giây. Hai số đo: **TTFT** (tới token đầu) và **tổng thời gian**. Streaming giảm thời gian *cảm nhận*, không giảm tổng. Nó còn tránh timeout của proxy với câu trả lời dài.

Cái giá: đã hiện nửa câu thì không rút lại được. Đầu ra cần kiểm tra trước khi cho xem (JSON, nội dung nhạy cảm) thì đừng stream thẳng. Người dùng đóng tab: phải *hủy* stream, nếu không model viết tiếp và bạn trả tiền tiếp.

### 3.5 Timeout, retry, fallback
- **Hai timeout:** tới token đầu (5–10 giây) và giữa hai token. Một timeout tổng cho mọi độ dài là sai với cả câu ngắn lẫn câu dài. SDK chính thức mặc định timeout nhiều phút: quá dài cho màn hình có người chờ.
- **Retry:** SDK đã tự thử lại 429, 5xx và lỗi mạng (mặc định 2 lần). Thêm vòng retry của bạn bên ngoài là nhân lên ([ARCH-08](../../backend-architecture/08-timeout-retry-backoff/README.md)). Mỗi lần thử có thể tốn tiền.
- **HTTP 200 không có nghĩa thành công.** Đọc `stop_reason`: `end_turn` là xong; `max_tokens` là bị cắt giữa chừng; `refusal` là model từ chối; `tool_use` là đang chờ bạn chạy tool.
- **Dự phòng** xếp theo thứ tự: model khác → câu trả lời đã cache → kết quả tìm kiếm thô → "chưa trả lời được, đã chuyển nhân viên". Fallback sang model khác phải *được đánh giá trước*, prompt tốt cho model này chưa chắc tốt cho model kia.
- **Bulkhead:** lời gọi 10 giây giữ thread 10 giây. Virtual thread giải quyết phần thread, vẫn cần giới hạn đồng thời.

### 3.6 Batch
Việc không gấp (phân loại 200.000 ticket đêm nay): Message Batches API bất đồng bộ, giá giảm 50%. Kết quả trả về *không theo thứ tự*, ghép bằng `custom_id`.

### 3.7 Đo chất lượng output LLM trong production thế nào?
Không có một số duy nhất. Ghép bốn nguồn:

| Nguồn | Bắt được | Giới hạn |
| :--- | :--- | :--- |
| Kiểm tra tự động trên *mọi* câu: đúng schema, có trích nguồn, nguồn có thật trong ngữ cảnh | lỗi hình thức, bịa nguồn | không biết nội dung đúng |
| Tín hiệu người dùng: hỏi lại, sửa, bấm 👎, gọi tổng đài | vấn đề thật | ít và lệch: người hài lòng không bấm |
| Lấy mẫu 1–2% cho LLM chấm theo rubric | xu hướng | phải hiệu chỉnh với người chấm; model chấm cũng sai |
| Người chấm 50 câu mỗi tuần | sự thật để hiệu chỉnh | đắt |

Cộng với **bộ câu hỏi vàng** chạy trước mỗi lần đổi prompt, model, hay dữ liệu: đó là test hồi quy. Lỗi tìm thấy ở production → thêm vào bộ vàng.

Theo dõi tách theo *phiên bản prompt*. Không có cột đó, chất lượng tụt mà bạn không biết từ thay đổi nào.

### 3.8 Observability cho LLM call
Mỗi lời gọi ghi: tính năng, model, phiên bản prompt, token vào/ra/cache, chi phí, TTFT, tổng thời gian, stop reason, số lần thử, mã trace. OpenTelemetry có quy ước tên `gen_ai.*` cho việc này.

Nội dung prompt có thể chứa dữ liệu cá nhân: mặc định *không* ghi; nếu cần thì lấy mẫu, che, và đặt hạn xóa. Không đặt `userId` làm nhãn metric ([OBS-03](../../../02-devops-and-cloud/observability-sre/03-cardinality/README.md)).

## 4. Code minh họa

### 4.1 Sai
```java
String system = "Bây giờ là " + LocalDateTime.now() + ". Bạn là trợ lý...";   // phá cache mỗi lần gọi
Message reply = client.messages().create(paramsOf(system, question));
return reply.content().get(0).text().get().text();                            // không xem stop reason; vỡ khi khối đầu không phải text
```

### 4.2 Đúng: Java SDK
Phụ thuộc `com.anthropic:anthropic-java`.
```java
public final class DocAssistant {
    private final AnthropicClient client = AnthropicOkHttpClient.builder()
            .fromEnv()                                    // khóa lấy từ môi trường, không nằm trong code
            .timeout(Duration.ofSeconds(30))
            .maxRetries(1)                                // người dùng đang chờ: thử lại ít
            .build();

    public Answer answer(String question, List<Passage> passages) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model("claude-opus-5-6")
                .maxTokens(4_000L)
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())
                .systemOfTextBlockParams(List.of(TextBlockParam.builder()
                        .text(STABLE_INSTRUCTIONS)        // không thời gian, không tên người dùng
                        .cacheControl(CacheControlEphemeral.builder().build())
                        .build()))
                .addUserMessage(render(passages, question))   // phần thay đổi nằm cuối
                .build();

        Message reply = client.messages().create(params);
        metrics.record("doc-assistant", PROMPT_VERSION, reply.usage());

        StopReason stop = reply.stopReason().orElse(null);
        if (!StopReason.END_TURN.equals(stop)) return Answer.unavailable("stop=" + stop);
        String text = reply.content().stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlock::text)
                .collect(Collectors.joining());
        return Answer.of(text);
    }
}
```
Model là *tham số cấu hình*, chọn bằng bộ đánh giá. `maxTokens` quá thấp sẽ cắt câu trả lời, và ở model có suy luận thì phần suy luận cũng dùng chung hạn mức đó.

### 4.3 Streaming
```java
MessageAccumulator accumulator = MessageAccumulator.create();
try (StreamResponse<RawMessageStreamEvent> stream = client.messages().createStreaming(params)) {
    stream.stream()
            .peek(accumulator::accumulate)
            .flatMap(event -> event.contentBlockDelta().stream())
            .flatMap(delta -> delta.delta().text().stream())
            .forEach(piece -> emitter.send(piece.text()));
}                                                        // đóng = hủy: người dùng rời đi thì ngừng tốn tiền
Message complete = accumulator.message();                // có usage và stop reason để ghi metric
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Phần ổn định đặt đầu | giảm hơn 40% hóa đơn ở ví dụ §3.2 | cache khớp theo tiền tố |
| Kiểm tra stop reason | không hiện câu cụt như thể đã xong | HTTP 200 không nói lên điều đó |
| Ghi phiên bản prompt | biết thay đổi nào làm khách phàn nàn | tách được theo nhãn |

### 4.4 Legacy corner
Java 7 không dùng được SDK. Dựng một service Java 21 nhỏ làm *LLM gateway*: giữ khóa API, ngân sách, cache, metric ở một chỗ; hệ cũ gọi HTTP nội bộ. Cách này nên làm ngay cả khi không có hệ cũ, khi có từ ba ứng dụng trở lên cùng gọi model.

## 5. Quan sát & đo đạc
- Bảng điều khiển: chi phí mỗi ngày *theo tính năng*; TTFT p50/p95; tỉ lệ đọc cache; tỉ lệ stop reason khác `end_turn`; tỉ lệ rơi vào dự phòng.
- Cảnh báo theo *chi phí mỗi giờ*: một vòng lặp lỗi có thể tiêu ngân sách tháng trong một đêm.

## 6. Trade-offs & khi nào KHÔNG dùng
Đừng dùng LLM khi: có quy tắc rõ ràng (tính thuế); cần đúng 100% và không có người kiểm; cần dưới 100 ms; tra cứu chính xác theo mã.

Model lớn cho mọi thứ: đơn giản, đắt. Định tuyến (rẻ trước, khó thì chuyển lên): tiết kiệm, thêm một thứ phải đánh giá, và cache không dùng chung giữa các model. Thử hạ mức suy luận của *một* model trước khi dựng hệ định tuyến.

## 7. Cạm bẫy production
1. **Gửi cả lịch sử chat** mỗi lượt: chi phí tăng theo bình phương số lượt. Cắt hoặc tóm tắt.
2. **Không giới hạn theo người dùng** → một script lạm dụng tiêu hết ngân sách.
3. **Retry chồng retry** giữa SDK, service, và người bấm lại nút.
4. **Đổi model qua bí danh "mới nhất"** mà không chạy bộ đánh giá.
5. **Tin JSON** từ câu trả lời tự do. Dùng structured outputs, vẫn kiểm tra giá trị theo luật nghiệp vụ.
6. **Ghi nguyên prompt vào log** → log thành kho dữ liệu cá nhân.

## 8. Liên hệ thực tế công việc
- Nghĩ một tính năng LLM cho hệ của bạn. Viết bốn con số §3.2 và câu trả lời khi model ngừng một giờ. Không trả lời được câu thứ hai thì chưa nên làm.

## 9. Self-check — Explain-back
1. Công thức chi phí, và phần nào thường lớn nhất sau khi có cache?
2. Vì sao thời gian hiện tại trong system prompt làm tăng hóa đơn?
3. Streaming cải thiện số đo nào, không cải thiện số đo nào?
4. Ba stop reason và cách xử lý?
5. Vì sao 👎 của người dùng không đủ để đo chất lượng?

## 10. Cheatsheet 1 trang
- Ổn định đầu, thay đổi cuối.
- Đọc `usage` và `stop_reason` ở *mọi* lời gọi.
- Timeout cho token đầu; hủy khi người dùng rời đi.
- Không gấp → batch, −50%.
- Bộ câu hỏi vàng trước mỗi thay đổi; mẫu có chấm điểm sau khi lên.

## 11. Tài liệu tham khảo
- Claude docs: [Pricing](https://platform.claude.com/docs/en/about-claude/pricing) · [Prompt caching](https://platform.claude.com/docs/en/build-with-claude/prompt-caching) · [Batch processing](https://platform.claude.com/docs/en/build-with-claude/batch-processing).
- [OpenTelemetry GenAI semantic conventions](https://opentelemetry.io/docs/specs/semconv/gen-ai/).
- Chip Huyen, *AI Engineering* (O'Reilly).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
