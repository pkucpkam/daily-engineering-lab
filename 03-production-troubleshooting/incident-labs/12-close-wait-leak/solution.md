# INC-12 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
`orderStatus()` chỉ đóng socket ở nhánh **thành công**. Khi đối tác trả 503, method ném `IOException` trước khi tới `socket.close()`. Mỗi lần lỗi rò một socket, tức một file descriptor.

## 2. Bằng chứng
| Tín hiệu | Ý nghĩa |
| :--- | :--- |
| `failures=500` trong `app.log`, `500 CLOSE_WAIT` trong `netstat` | khớp chính xác: rò đúng một socket mỗi lần lỗi |
| `CLOSE_WAIT` thuộc PID của app | phía *mình* chưa đóng |
| `500 FIN_WAIT_2` | đầu kia của chính 500 kết nối đó (đối tác giả chạy cùng máy): đã đóng, đang chờ mình |
| `2000 TIME_WAIT` = số lần thành công | bình thường, tự hết |
| `heapUsed` 15–67 MB, không tăng | object `Socket` bé tí; tài nguyên cạn là fd, không phải heap |

```text
đối tác: close() ──FIN──▶ app: hệ điều hành ACK, socket → CLOSE_WAIT
                          app: phải gọi close() … không bao giờ gọi
```

**Vì sao đôi khi "tự khỏi"?** Từ JDK 13, socket không ai tham chiếu nữa được `Cleaner` đóng sau GC. Lab giữ tham chiếu trong `openConnections` (như một pool hoặc danh sách theo dõi trong thực tế), nên GC không cứu được. App ít GC cũng vậy.

**Tính thời gian chết:** `ulimit / tốc độ lỗi`. 65.535 fd với khoảng 0,2 lỗi mỗi giây ≈ 3,8 ngày: đúng nhịp trong ticket. Tăng `ulimit` là mua thêm thời gian.

## 3. Xử lý
**Hotfix:** restart theo lịch trước ngưỡng; alert khi fd > 70%.

**Sửa đúng** ([lab/fixed/PartnerPolling.java](./lab/fixed/PartnerPolling.java)): `try-with-resources` bao toàn bộ vòng đời; thêm connect/read timeout. Kết quả đo: **0** `CLOSE_WAIT` sau 2.500 lần gọi với cùng 500 lỗi.

| Thư viện thật | Lỗi tương đương | Cách đúng |
| :--- | :--- | :--- |
| Apache HttpClient | không đóng `CloseableHttpResponse` khi status ≠ 200 | `try (response)` hoặc dùng `ResponseHandler` |
| `HttpURLConnection` | không đọc hết/đóng `getErrorStream()` | đọc hết và đóng stream lỗi |
| OkHttp | quên `response.close()` | `try (Response r = …)` |
| `RestTemplate`/`RestClient` | tự đóng, trừ khi tự lấy stream ra ngoài | dùng extractor |

Với client có pool, triệu chứng khác một chút: `ConnectionPoolTimeoutException`, vì pool cạn trước fd.

**Java 7:** `try-with-resources` có sẵn từ Java 7. Java 6: `finally { if (socket != null) socket.close(); }`.

## 4. Phòng ngừa
- Metric `process_files_open_fds`; alert theo *xu hướng tăng*, không chỉ ngưỡng.
- Đếm `CLOSE_WAIT` theo tiến trình: `ss -tan state close-wait | wc -l`.
- Test: server giả trả lỗi 1.000 lần, assert số fd không tăng.
- Phân tích tĩnh: Error Prone `MustBeClosed`, SonarQube quy tắc "Resources should be closed".
- **Bài học chung:** nhánh lỗi ít được test nhất và hay rò rỉ nhất.

## 5. Kiến thức liên quan
[ARCH-08 · Timeout & retry](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md) · RFC 9293, mục về trạng thái TCP
</details>
