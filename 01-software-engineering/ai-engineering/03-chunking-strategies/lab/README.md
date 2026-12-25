# AI-03 · Lab — So cách chunk trên chính repo này

> **Mục tiêu:** đo recall@k và MRR của 5 cách chunk × 3 cách tìm, không cần thư viện hay GPU.
> **Thời lượng:** 60 phút · **Cấp:** L2 · Chỉ cần JDK 21, chạy khoảng 7 giây.
> ✅ **Đã chạy** ngày 2026-12-25 (Windows 11, i5-11400H, JDK 21.0.10). [AI-05](../../05-hybrid-search-bm25/lab/README.md) và [AI-06](../../06-reranking-retrieval-eval/lab/README.md) dùng lại chương trình này.

## 1. Chạy
Từ thư mục gốc repo:
```bash
java -Dstdout.encoding=UTF-8 01-software-engineering/ai-engineering/03-chunking-strategies/lab/RetrievalLab.java . \
  01-software-engineering/ai-engineering/03-chunking-strategies/lab/questions.txt
```
- [RetrievalLab.java](./RetrievalLab.java): chunking, BM25, so khớp mờ, RRF, đo.
- [questions.txt](./questions.txt): 20 câu, dạng `câu hỏi | file chứa đáp án`.

"mờ" = cụm 3 ký tự đã bỏ dấu + TF-IDF + cosine. Nó chịu được sai chính tả và biến thể, nhưng **không hiểu nghĩa** như embedding thật. Dùng nó để học quy trình đo; thay bằng `LocalEmbedder` của [AI-02](../../02-embeddings-fundamentals/README.md) ở bước mở rộng.

## 2. Dự đoán trước khi chạy
Cách chunk nào tốt nhất cho BM25? Cho so khớp mờ? Thêm đường dẫn heading có giúp không?

Kết quả tham khảo ở [README §5](../README.md). Số của bạn sẽ khác vì repo tiếp tục có thêm bài.

## 3. Nhiệm vụ
1. In 10 chunk ngẫu nhiên của mỗi cách. Chunk nào tự đọc không hiểu?
2. In các câu hỏi có hạng > 1 kèm 3 file đứng đầu. Vì sao chúng thua?
3. Thêm 20 câu hỏi **không nhìn tài liệu khi viết**. Điểm đổi ra sao?
4. Sửa lỗi có thật trong `byHeading`: dòng `## ` bên trong khối code bị coi là heading. Đo lại.
5. Thay `trigrams` bằng embedding thật. So cột "mờ" cũ và mới.

| Thay đổi | R@1 | R@5 | MRR | Kết luận (có vượt mức nhiễu không?) |
| :--- | ---: | ---: | ---: | :--- |
| gốc, 20 câu | | | | |
| 40 câu | | | | |
| sửa khối code | | | | |
| embedding thật | | | | |

## Khi gặp lỗi
- `Không có file: …`: chạy sai thư mục gốc, hoặc đường dẫn trong `questions.txt` đã đổi.
- Chữ tiếng Việt vỡ: thiếu `-Dstdout.encoding=UTF-8` hoặc terminal chưa `chcp 65001`.
