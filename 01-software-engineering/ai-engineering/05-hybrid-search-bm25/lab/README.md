# AI-05 · Lab — BM25, mờ, và RRF trên repo này

> **Mục tiêu:** thấy mỗi phương pháp thua ở đâu và khi nào gộp giúp hoặc hại.
> **Thời lượng:** 60 phút · **Cấp:** L2 · Phần A chỉ cần JDK 21.
> ✅ **Phần A đã chạy** ngày 2026-12-25 (chương trình của [AI-03](../../03-chunking-strategies/lab/README.md)); phần B chưa.

## Phần A: Java thuần
Chạy `RetrievalLab.java` theo hướng dẫn ở [AI-03 lab](../../03-chunking-strategies/lab/README.md). Chép ra một bản của bạn rồi sửa:

1. In mỗi câu hỏi kèm hạng của file đúng ở ba phương pháp.

| Câu hỏi | BM25 | mờ | RRF | Vì sao? |
| :--- | ---: | ---: | ---: | :--- |
| | | | | |

2. Thêm 10 câu loại *mã* (`acks=all`, `SKIP LOCKED`, `RFC 9457`…) và 10 câu *diễn đạt khác từ*. Báo cáo theo nhóm.
3. Đổi `60` thành 1, 10, 200. Điểm có đổi quá 0,05 không? (0,05 = một câu.)
4. Cố ý làm một nhánh hỏng (xáo trộn ngẫu nhiên kết quả "mờ"). RRF còn bao nhiêu? Bài học?

**Kết quả gốc để so:** bảng ở [AI-03 §5](../../03-chunking-strategies/README.md).

## Phần B: PostgreSQL
Dùng container pgvector của [AI-04](../../04-vector-search-pgvector/lab/README.md), nạp chunk theo heading, embedding từ [AI-02](../../02-embeddings-fundamentals/README.md), chạy câu SQL ở [README §4.1](../README.md).
```sql
SELECT * FROM ts_debug('simple', 'max.poll.interval.ms ORA-01555 mật khẩu');
```
Kiểm tra bắt buộc: chạy *riêng* từng CTE và đếm số câu trả 0 dòng, trước khi nhìn điểm gộp.

## Khi gặp lỗi
- `function unaccent(unknown, text) does not exist`: `CREATE EXTENSION unaccent;` và kiểm tra schema trong hàm bọc.
- `generation expression is not immutable`: đang gọi thẳng `unaccent` hoặc dùng `to_tsvector` một tham số.
