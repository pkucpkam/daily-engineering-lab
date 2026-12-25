---
id: AI-09
title: "Tool calling, Agents & MCP"
domain: 01-software-engineering/ai-engineering
phase: Y3Q1
kind: lesson
status: draft
prerequisites: [AI-08]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# AI-09 · Tool calling, Agents & MCP

> **TL;DR** — Model không *chạy* gì cả. Nó chỉ viết ra "hãy gọi hàm X với tham số Y"; **code của bạn** quyết định có chạy hay không.
> - **Workflow:** code quyết định bước tiếp theo. **Agent:** model quyết định. Mặc định chọn workflow.
> - Dùng agent khi *không viết trước được các bước*, giá trị đủ cao, và lỗi phát hiện được.
> - **MCP** là chuẩn cắm: một server công cụ dùng được cho nhiều ứng dụng AI, thay vì viết M × N bộ nối.
> - Mọi vòng lặp agent cần trần: số bước, tiền, thời gian. Tool mặc định chỉ đọc.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 3 · Q1 |
| **Chủ đề** | AI Engineering |
| **Tiên quyết** | [AI-08](../08-prompt-injection-guardrails/README.md) |

**Phạm vi bắt buộc**
- tool calling
- workflow vs agent
- MCP server/client
- khi nào KHÔNG dùng agent
- agent cho DevOps (incident triage)

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Khi nào workflow cố định tốt hơn agent? → §3.3
- MCP giải quyết vấn đề gì? → §3.5

**Ý tưởng lab / demo**
- MCP server nhỏ đọc metric Prometheus cho agent triage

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
| 1 (60') | §1–§3.4 | E1, E2, E3 | vẽ được vòng lặp tool, chỉ ra chỗ nào là code của mình |
| 2 (45') | §3.5–§6 | E4, E5 | thuyết phục được đồng đội *không* dùng agent cho một việc cụ thể |
| 3 (90') | §7–§10 | [lab/](./lab/README.md), E6–E8 | hỏi "vì sao orders chậm?" và nhận câu trả lời có dẫn số liệu |

**Hướng tiếp cận:** viết việc đó bằng `if/else` trước. Chỗ nào không viết nổi vì quá nhiều nhánh thì mới là chỗ cho model.

## 1. Vấn đề: tại sao phải biết cái này?

"Làm agent phân loại ticket." Bản agent: 9 lần gọi model mỗi ticket, 14 giây, đôi khi gán nhãn không tồn tại, không ai tái hiện được lỗi. Bản một lần gọi có schema: 0,8 giây, rẻ hơn một bậc, sai thì biết sai ở đâu. Việc này chưa bao giờ cần agent.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** bác sĩ tư vấn qua điện thoại. Họ không chạm vào bệnh nhân; họ nói "đo huyết áp giúp tôi", bạn đo, đọc số, họ nói tiếp. Bạn có quyền nói "không, tôi không cho uống thuốc đó".

```mermaid
sequenceDiagram
    participant A as Code của bạn
    participant M as Model
    participant T as Tool (Prometheus)
    A->>M: câu hỏi + danh sách tool
    M-->>A: tool_use: queryMetrics("p99 orders")
    A->>A: kiểm quyền, kiểm tham số, đếm bước
    A->>T: chạy
    T-->>A: 8,2 s từ 14:02
    A->>M: tool_result
    M-->>A: tool_use: listDeploys("orders")
    A->>T: chạy
    T-->>A: v1.5 lúc 13:58
    A->>M: tool_result
    M-->>A: end_turn: "Nghi bản v1.5, vì…"
```
**Chỗ ẩn dụ không còn đúng:** bác sĩ nhớ cuộc gọi. Model thì không: mỗi vòng bạn gửi lại *toàn bộ* lịch sử, nên chi phí token đầu vào tăng gần theo bình phương số bước (prompt caching giảm bớt).

## 3. Cơ chế bên trong

### 3.1 Tool calling
Mỗi tool: tên, mô tả, JSON Schema của tham số. Model trả về `stop_reason: tool_use` cùng một hoặc *nhiều* khối yêu cầu; bạn chạy, gửi mọi kết quả trong **một** tin nhắn, lặp tới `end_turn`.

Quy tắc dễ sai:
- Chỉ chạy tool khi `stop_reason` đúng là `tool_use`. `max_tokens` có thể cắt giữa chừng tham số.
- Lỗi của tool trả về cho model với `isError` và *lời chỉ dẫn được*: "service không tồn tại; có: orders, billing". Model sửa được ở vòng sau.
- `strict: true` để tham số đúng schema. Đúng schema ≠ đúng nghiệp vụ: vẫn phải kiểm.

### 3.2 Thiết kế tool
**Mô tả là phần quan trọng nhất**: khi nào dùng, khi nào *không*, đơn vị, giới hạn. Viết như cho đồng nghiệp mới.

- Ít tool, mỗi tool một ý định: `getServiceHealth(service)` tốt hơn `httpGet(url)`.
- Trả về gọn: 20 dòng tóm tắt, không 5.000 dòng JSON. Mọi thứ trả về đều tốn context và tiền ở *mọi* vòng sau.
- Tham số kiểu enum khi có thể.
- Tool ghi phải idempotent: model có thể gọi lại.

### 3.3 Khi nào workflow cố định tốt hơn agent?
| | Workflow | Agent |
| :--- | :--- | :--- |
| Ai chọn bước tiếp | code | model |
| Chi phí, độ trễ | biết trước | dao động nhiều |
| Test | như code thường | phải đánh giá thống kê |
| Lỗi | ở một bước biết tên | lệch dần qua nhiều bước |
| Hợp | biết trước các bước | bước sau phụ thuộc điều vừa phát hiện |

**Workflow tốt hơn khi** vẽ được sơ đồ khối. Đa số việc "AI" trong doanh nghiệp thuộc loại này. Các mẫu: *chuỗi* (trích xuất → kiểm → soạn), *định tuyến* (phân loại rồi rẽ), *song song*, *soạn–chấm–sửa*.

Phép tính nên nhớ: mỗi bước đúng 95%, 10 bước liên tiếp → 0,95¹⁰ ≈ **60%**. Agent bù được một phần vì nó *thấy lỗi và thử lại*, với điều kiện môi trường cho phản hồi rõ (test đỏ, lệnh lỗi). Đó là lý do agent viết mã chạy tốt, còn agent "viết chiến lược" thì khó biết đúng sai.

### 3.4 Khi nào KHÔNG dùng agent
Hỏi bốn câu; một câu "không" là quay về workflow:
1. Việc có thật sự nhiều bước và khó định trước?
2. Kết quả có đáng chi phí và độ trễ cao hơn?
3. Model có làm tốt loại việc này không (đã thử trên 20 ví dụ)?
4. Sai thì có *phát hiện và quay lại* được không?

### 3.5 MCP giải quyết vấn đề gì?
Có M ứng dụng AI (IDE, chat, bot trực ca) và N hệ (Jira, Prometheus, DB). Không có chuẩn: M × N bộ nối. **Model Context Protocol**: mỗi hệ viết *một* server, mỗi ứng dụng *một* client: M + N. Tương tự LSP đã làm cho trình soạn thảo và ngôn ngữ.

Server cung cấp: **tools** (hàm model gọi), **resources** (dữ liệu đọc), **prompts** (mẫu). Vận chuyển: **stdio** (tiến trình con trên máy) hoặc **Streamable HTTP** (từ xa, có OAuth).

MCP **không** giải quyết: phân quyền nghiệp vụ, tool viết dở, prompt injection. Và nó thêm rủi ro: server của người khác có thể đổi mô tả tool, trả về nội dung độc. Đối xử như dependency: ghim phiên bản, danh sách cho phép, quyền tối thiểu ([AI-08](../08-prompt-injection-guardrails/README.md)).

Chỉ một ứng dụng dùng một bộ tool? Gọi thẳng, không cần MCP.

### 3.6 Agent cho DevOps: phân loại sự cố
Bài toán hợp: bước sau tùy vào điều vừa thấy, nhiều nguồn dữ liệu, sai thì người trực nhận ra. Ranh giới:

| Được | Không |
| :--- | :--- |
| đọc metric, log, danh sách deploy, runbook | restart, rollback, scale, sửa cấu hình |
| đề xuất giả thuyết *kèm bằng chứng và link* | khẳng định nguyên nhân không dẫn số |
| soạn nháp mốc thời gian | gửi thông báo cho khách |

Log chứa nội dung do người ngoài gửi vào (tên, URL, User-Agent): đó là đường tiêm lệnh. Agent chỉ đọc thì bị lừa cũng chỉ ra *kết luận sai*.

## 4. Code minh họa

### 4.1 Sai
```java
while (true) {                                                    // không trần
    Message response = client.messages().create(params.build());
    runShell(response);                                           // tool = shell, quyền của server
}
```

### 4.2 Đúng: vòng lặp có trần
`com.anthropic:anthropic-java`. Chưa chạy; đối chiếu với bản SDK bạn cài.
```java
public final class TriageAgent {
    private static final int MAX_STEPS = 12;

    private final AnthropicClient client = AnthropicOkHttpClient.fromEnv();
    private final ToolGate tools;                                  // allowlist + kiểm tham số + nhật ký, xem AI-08 §4.2

    public TriageAgent(ToolGate tools) {
        this.tools = tools;
    }

    public String investigate(String question) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model("claude-opus-5-6")
                .maxTokens(8_000L)
                .system(TriagePrompt.TEXT)
                .addUserMessage(question);
        tools.definitions().forEach(params::addTool);

        for (int step = 0; step < MAX_STEPS; step++) {
            Message response = client.messages().create(params.build());
            StopReason reason = response.stopReason().orElseThrow();
            if (reason.equals(StopReason.END_TURN)) {
                return textOf(response);
            }
            if (!reason.equals(StopReason.TOOL_USE)) {
                return "Dừng sớm (" + reason + "); cần người xem tiếp.";
            }
            params.addMessage(response);
            List<ContentBlockParam> results = response.content().stream()
                    .flatMap(block -> block.toolUse().stream())
                    .map(this::execute)
                    .toList();
            params.addMessage(MessageParam.ofUserOfContentBlockParams(results));   // MỌI kết quả trong một tin nhắn
        }
        return "Hết " + MAX_STEPS + " bước mà chưa kết luận; xem nhật ký tool.";
    }

    private ContentBlockParam execute(ToolUseBlock call) {
        ToolOutcome outcome = tools.invoke(call.name(), call._input());
        return ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                .toolUseId(call.id())
                .content(outcome.text())
                .isError(outcome.failed())
                .build());
    }

    private static String textOf(Message response) {
        return response.content().stream().flatMap(block -> block.text().stream()).map(TextBlock::text)
                .collect(Collectors.joining("\n"));
    }
}
```
SDK có sẵn *tool runner* (beta) làm vòng lặp này hộ; tự viết một lần để hiểu, rồi dùng nó nếu không cần duyệt từng bước.

Prompt hệ thống, phần đáng giá:
```text
Bạn giúp người trực tìm nguyên nhân. Chỉ đọc, không thay đổi gì.
Trình tự gợi ý: ảnh hưởng → từ khi nào → vừa đổi gì → phụ thuộc nào.
Mỗi nhận định phải kèm truy vấn và con số đã thấy. Thiếu dữ liệu thì nói "chưa biết" và nêu bước kiểm tiếp theo.
Kết thúc: tối đa 3 giả thuyết, xếp theo khả năng, mỗi cái một cách bác bỏ.
```

### 4.3 MCP server đọc Prometheus (stdio)
Theo tài liệu MCP Java SDK bản mới (`io.modelcontextprotocol.sdk:mcp`); API này đổi nhiều giữa các bản lớn.
```java
public final class PrometheusMcpServer {
    private static final Set<String> SERVICES = Set.of("orders", "inventory", "payment");

    public static void main(String[] args) {
        PrometheusClient prometheus = new PrometheusClient(URI.create(System.getenv("PROMETHEUS_URL")));
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of("service", Map.of("type", "string", "enum", List.copyOf(SERVICES))),
                "required", List.of("service"),
                "additionalProperties", false);

        McpServer.sync(new StdioServerTransportProvider(McpJsonDefaults.getMapper()))
                .serverInfo("prometheus-readonly", "1.0.0")
                .toolCall(
                        McpSchema.Tool.builder("getServiceHealth", schema)
                                .description("Tỉ lệ lỗi, p99 (giây) và rps của MỘT service trong 5 phút qua, so với cùng giờ hôm qua. "
                                        + "Gọi đầu tiên khi điều tra. Không trả về log.")
                                .build(),
                        (exchange, request) -> {
                            String service = String.valueOf(request.arguments().get("service"));
                            boolean known = SERVICES.contains(service);
                            String text = known ? prometheus.healthSummary(service) : "Service không tồn tại. Có: " + SERVICES;
                            return McpSchema.CallToolResult.builder()
                                    .addTextContent(text)
                                    .isError(!known)
                                    .build();
                        })
                .build();
    }
}
```
Với stdio, **stdout là kênh giao thức**: một dòng `System.out.println` hay banner của framework làm hỏng kết nối. Log ra stderr.

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Tool theo ý định, không nhận PromQL tự do | câu trả lời ổn định, không truy vấn làm sập Prometheus | enum chặn chèn vào PromQL |
| Trần 12 bước | hóa đơn có giới hạn, người trực không chờ mãi | chống lặp vô tận |
| Chỉ đọc | bị lừa cũng không gây hại | không có tool ghi thì không ghi được |

### 4.4 Legacy corner
Hệ cũ chỉ có script và cron: bọc 3–4 script *chỉ đọc* thành tool là có trợ lý trực ca đầu tiên, không sửa hệ cũ. Kiểm tham số trước khi đưa vào lệnh; dùng `ProcessBuilder` với danh sách tham số, không ghép chuỗi shell.

## 5. Quan sát & đo đạc
- Mỗi lần chạy: số bước, token, tiền, thời gian, lý do dừng. Trace mỗi bước là một span ([OBS-06](../../../02-devops-and-cloud/observability-sre/06-opentelemetry-tracing/README.md)).
- Đánh giá: 20 sự cố đã biết đáp án, chấm "có nêu đúng nguyên nhân trong top 3", "có dẫn số thật". Chạy mỗi cái 3 lần: agent không tất định.
- So với đường cơ sở: một script in sẵn 6 con số cho người trực. Agent phải *hơn* nó.

## 6. Trade-offs & khi nào KHÔNG dùng
Agent đổi tính đoán trước lấy tính linh hoạt. Bắt đầu: một lần gọi → workflow → agent, chỉ lên bậc khi *đo được* bậc dưới không đủ. Nhiều agent phối hợp là bậc tốn kém nhất; hiếm khi là câu trả lời đầu tiên.

## 7. Cạm bẫy production
1. **40 tool** → chọn sai, tốn context ở mọi vòng.
2. **Tool trả 2 MB log.**
3. **Tin câu "tôi đã kiểm tra"**: xem nhật ký tool có gọi thật không.
4. **Lặp cùng một lời gọi lỗi**: phát hiện (tên + tham số trùng 3 lần) và dừng.
5. **Token quyền cao dùng chung** cho mọi người dùng của agent.
6. **Cài MCP server lạ** chạy trên máy lập trình viên với đủ quyền của họ.

## 8. Liên hệ thực tế công việc
- Một việc lặp lại hằng tuần ở chỗ bạn: vẽ được sơ đồ khối không? Vẽ được thì viết script.

## 9. Self-check — Explain-back
1. Ai thực thi tool, và vì sao điều đó quan trọng?
2. Workflow và agent khác nhau ở ai quyết định gì?
3. 10 bước × 95%: bao nhiêu, và cái gì bù lại?
4. MCP giảm M × N thành gì? Nó *không* giải quyết gì?
5. Ba cái trần của một vòng lặp agent?

## 10. Cheatsheet 1 trang
- `tool_use` → kiểm → chạy → mọi `tool_result` trong một tin nhắn → lặp.
- Workflow trước. Agent khi không vẽ được sơ đồ.
- Tool: ít, theo ý định, mô tả kỹ, trả gọn, lỗi có chỉ dẫn.
- Trần: bước, tiền, giờ. Chỉ đọc trước.
- MCP stdio: không in gì ra stdout.

## 11. Tài liệu tham khảo
- Anthropic: [Building effective agents](https://www.anthropic.com/engineering/building-effective-agents) · [Tool use](https://platform.claude.com/docs/en/agents-and-tools/tool-use/overview).
- [Model Context Protocol](https://modelcontextprotocol.io/) · [MCP Java SDK: server](https://java.sdk.modelcontextprotocol.io/latest/server/).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
