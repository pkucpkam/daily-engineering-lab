# AI-06 · Lab — Bộ câu hỏi vàng và một reranker

> **Mục tiêu:** có bộ 30 câu của riêng bạn, và một phép so trước/sau trung thực.
> **Thời lượng:** 2 giờ · **Cấp:** L2 · Phần 1–3 chỉ cần JDK 21.
> ⚠️ **Phần rerank chưa chạy kiểm chứng.** Phần tìm kiếm nền đã chạy ở [AI-03](../../03-chunking-strategies/lab/README.md).

## 1. Viết 30 câu
Chép `questions.txt` của [AI-03](../../03-chunking-strategies/lab/questions.txt) sang file mới của bạn, thêm cột loại:
```text
câu hỏi | file đúng | loại (mã / tự nhiên / không dấu / không có đáp án)
```
Luật: viết **không mở tài liệu**; 5 câu nhờ người khác; 4 câu mà repo *không* trả lời được (`-` ở cột file).

## 2. Mốc
Chạy `RetrievalLab` với bộ mới. Ghi lại *trước* khi sửa bất cứ gì:

| Loại | Số câu | R@1 | R@5 | MRR |
| :--- | ---: | ---: | ---: | ---: |
| mã | | | | |
| tự nhiên | | | | |
| không dấu | | | | |

## 3. Reranker bằng luật
Thêm vào bản của bạn, áp dụng cho 30 ứng viên đầu:
```java
static List<Integer> rerank(String question, List<Integer> candidates, List<Chunk> chunks) {
    Set<String> terms = new HashSet<>(words(question));
    Map<Integer, Double> scores = new HashMap<>();
    for (int position = 0; position < Math.min(30, candidates.size()); position++) {
        int id = candidates.get(position);
        String heading = chunks.get(id).text().lines().findFirst().orElse("");
        Set<String> body = new HashSet<>(words(chunks.get(id).text()));
        double coverage = terms.stream().filter(body::contains).count() / (double) terms.size();
        double inHeading = terms.stream().filter(new HashSet<>(words(heading))::contains).count() / (double) terms.size();
        scores.put(id, coverage + 0.5 * inHeading + 0.3 / (position + 1));      // giữ một phần ý kiến vòng một
    }
    return scores.entrySet().stream().sorted(Map.Entry.<Integer, Double>comparingByValue().reversed()).map(Map.Entry::getKey).toList();
}
```
**Dự đoán** trước: giúp loại nào, hại loại nào?

| | R@1 | MRR | Câu tốt lên | Câu tệ đi |
| :--- | ---: | ---: | ---: | ---: |
| trước | | | — | — |
| sau | | | | |

Đọc *từng* câu tệ đi. Viết kết luận một dòng, kể cả khi kết luận là "không chứng minh được gì".

## 4. Cross-encoder thật (mở rộng)
Tải một reranker đa ngôn ngữ có bản ONNX, chạy bằng cùng cách với [AI-02](../../02-embeddings-fundamentals/README.md) nhưng đưa *cặp* câu hỏi–đoạn vào tokenizer (`tokenizer.encode(question, passage)`); đầu ra là một số. Đo ms mỗi cặp, rồi tính số ứng viên tối đa trong 500 ms.

## Khi gặp lỗi
- MRR không đổi chút nào: rerank đang trả thứ tự cũ, hoặc `evaluate` vẫn gọi hàm cũ.
- Điểm câu "không có đáp án": đừng tính chung vào recall; báo cáo riêng.
