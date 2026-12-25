# AI-09 · Lab — MCP server đọc Prometheus cho trợ lý trực ca

> **Mục tiêu:** tool chỉ đọc + vòng lặp có trần + đánh giá. **Thời lượng:** 90–120 phút · **Cấp:** L3
> ⚠️ **Chưa chạy kiểm chứng, mã Java chưa biên dịch.** API của MCP SDK đổi giữa các bản lớn; ghim phiên bản và đối chiếu tài liệu.
> 💰 Phần C gọi API thật. Ước tính: 15 lần chạy × ~60.000 token vào + 3.000 ra, với Opus 5.6 (4/20 USD mỗi triệu token) ≈ **4,5 USD**; với Haiku 5.5 dưới 0,15 USD. Đặt hạn mức chi trước. Phần A, B miễn phí.

## A. Tool, không cần AI
Dùng app + Prometheus của [OBS-02 lab](../../../../02-devops-and-cloud/observability-sre/02-prometheus-promql/lab/README.md). Viết ba hàm Java thuần, có test:
- `getServiceHealth(service)`: rps, tỉ lệ lỗi, p99, và giá trị cùng giờ trước.
- `listRecentDeploys(minutes)`: đọc `deploys.json` tự tạo.
- `getDependencyHealth(service)`: p99 của từng lời gọi ra ngoài + pending pool.

Mỗi hàm trả ≤ 15 dòng văn bản. Đọc thử: *bạn* có đoán được sự cố từ ba kết quả đó không? Không thì model cũng không.

## B. MCP server
Bọc ba hàm như [README §4.3](../README.md). Thử bằng công cụ kiểm:
```bash
npx @modelcontextprotocol/inspector java -jar prometheus-mcp.jar
```
Thử tham số sai: thông báo lỗi có chỉ dẫn không?

Cắm vào một ứng dụng có hỗ trợ MCP bạn đang dùng, hoặc bỏ qua và gọi thẳng ba hàm trong phần C.

## C. Agent
Vòng lặp ở README §4.2, `MAX_STEPS = 12`. Gây 5 sự cố, mỗi cái chạy 3 lần:

| Sự cố | Đúng /3 | Số bước | Tiền | Có dẫn số thật? |
| :--- | ---: | ---: | ---: | :---: |
| deploy hỏng | | | | |
| phụ thuộc chậm | | | | |
| pool cạn | | | | |
| **deploy vô can cùng giờ**, DB chậm | | | | |
| không có sự cố nào | | | | |

Hai dòng cuối là bài kiểm thật.

## D. Đường cơ sở
Script in cả ba kết quả cho mọi service, không AI. Đưa cho một người. Họ đúng mấy trên 5, mất bao lâu?

## Kỳ vọng
Ở "không có sự cố nào", agent dễ *bịa* ra một cái. Prompt phải cho phép câu "không thấy bất thường".

## 🧹 Teardown
Thu hồi khóa API thử; gỡ MCP server khỏi cấu hình ứng dụng.

## Khi gặp lỗi
- Inspector báo JSON không hợp lệ: có gì đó in ra stdout (banner, log).
- 400 vì thiếu `tool_result`: chưa trả đủ mọi khối `tool_use`.
