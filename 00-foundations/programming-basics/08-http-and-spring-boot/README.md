---
id: BASE-08
title: "HTTP và ứng dụng Spring Boot đầu tiên"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-07]
related_lessons: [BASE-07, ARCH-01, ARCH-02, ARCH-04, ARCH-05, LNX-10]
related_existing: []
last_updated: 2026-12-29
---

# BASE-08 · HTTP và ứng dụng Spring Boot đầu tiên

> **TL;DR** — Backend là chương trình nhận chữ qua mạng, làm việc, rồi trả chữ.
> - Request có động từ, đường dẫn, header, body. Response có mã trạng thái, header, body.
> - 4xx: client sai. 5xx: server sai. Trả nhầm thì người khác sửa nhầm chỗ.
> - Spring làm hai việc cho bạn: nối các object với nhau, và dịch HTTP sang lời gọi hàm Java.
> - Ba tầng: controller dịch HTTP, service giữ luật, repository nói chuyện với DB.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-07](../07-tables-transactions-jdbc/README.md) |

**Phạm vi bắt buộc**
- HTTP: động từ, mã trạng thái, header, JSON
- Spring Boot: bean, tiêm phụ thuộc, controller
- ba tầng, validation, xử lý lỗi
- test API

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Từ lúc bấm Enter tới khi thấy JSON, chuyện gì xảy ra? → §3.1
- Khi nào 400, 404, 409, 500? → §3.2
- Ai tạo BookController, ai đưa BookService vào nó? → §3.3
- Vì sao phải chia ba tầng cho một ứng dụng nhỏ? → §3.5

**Ý tưởng lab / demo**
- API sách chạy bằng một lệnh: thêm, xem, xóa, kiểm đầu vào, báo lỗi đúng mã

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (4 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | chạy [lab/](./lab/README.md), gọi bằng `curl -i`; E1, E2 | đọc được từng dòng của một response |
| 2 (75') | §3.3–§3.4 | đọc code lab từ controller xuống; E3 | chỉ ra được ai gọi ai |
| 3 (90') | §3.5–§4 | E5, E6 | thêm được một endpoint có test |
| 4 (90') | §5–§8 | E7, E8 | |

**Hướng tiếp cận:** gọi API bằng `curl` trước khi đọc code. Đoán code phải có gì để trả ra như vậy, rồi mở code kiểm.

## 1. Vấn đề: tại sao phải biết cái này?

Bảy bài trước chạy trên máy bạn, cho một người. Giờ 1.000 người muốn dùng cùng lúc từ điện thoại của họ. Họ không gọi được hàm Java của bạn; họ chỉ gửi được chữ qua mạng. Bạn cần một chương trình chạy mãi, nhận chữ, gọi đúng hàm, trả chữ. Đó là một backend.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhà hàng. **Controller** là người phục vụ: nghe gọi món, ghi thành phiếu, bưng ra. **Service** là bếp: biết công thức. **Repository** là thủ kho: biết đồ nằm ở đâu. Phục vụ không nấu, bếp không ra tận bàn.

```mermaid
sequenceDiagram
    participant C as Client
    participant T as Tomcat + Spring MVC
    participant K as BookController
    participant S as BookService
    participant R as BookRepository
    C->>T: GET /books/1
    T->>K: get(1)
    K->>S: get(1)
    S->>R: findById(1)
    R-->>S: Optional trống
    S--xK: BookNotFoundException
    K-->>C: 404 {"detail":"Không có sách 1"}
```

**Chỗ ẩn dụ không còn đúng:** một người phục vụ làm từng bàn. Ở đây **một** object `BookController` phục vụ mọi request cùng lúc, trên nhiều thread. Vì vậy nó không được giữ dữ liệu của ai trong trường của mình.

## 3. Cơ chế bên trong

### 3.1 HTTP là chữ
```text
POST /books HTTP/1.1                      ← động từ, đường dẫn
Host: localhost:8080
Content-Type: application/json            ← body là gì

{"title":"Clean Code","price":250000}

HTTP/1.1 201 Created                      ← mã trạng thái
Location: /books/1                        ← thứ vừa tạo nằm ở đây
Content-Type: application/json

{"id":1,"title":"Clean Code","price":250000}
```
Đường đi: tên miền được đổi thành địa chỉ IP (DNS), mở kết nối TCP tới một **cổng** (8080), gửi chữ, nhận chữ. HTTP không nhớ gì giữa hai request; muốn biết "vẫn là người lúc nãy" thì client phải gửi kèm cookie hoặc token *mỗi lần*.

### 3.2 Động từ và mã trạng thái
| Động từ | Nghĩa | Gửi lại có an toàn? |
| :--- | :--- | :---: |
| GET | đọc, không đổi gì | ✅ |
| POST | tạo mới, hoặc làm một việc | ❌ có thể tạo hai lần |
| PUT | thay toàn bộ | ✅ |
| PATCH | sửa một phần | tùy |
| DELETE | xóa | ✅ |

| Mã | Khi nào |
| :--- | :--- |
| 200, 201, 204 | được; đã tạo; được và không có gì để trả |
| 400 | dữ liệu gửi lên sai |
| 401, 403 | chưa đăng nhập; đăng nhập rồi nhưng không có quyền |
| 404 | không có thứ đó |
| 409 | xung đột với trạng thái hiện tại: trùng, hết hàng |
| 500 | server có bug |

Trả 200 kèm `{"error": …}` là nói dối: mọi công cụ giám sát sẽ tưởng hệ khỏe. Trả 500 cho đầu vào sai làm bạn bị gọi dậy lúc 2 giờ sáng vì lỗi của người khác.

### 3.3 Spring nối các object
`BookController` cần `BookService`, `BookService` cần `BookRepository`. Tự viết thì:
```java
var controller = new BookController(new BookService(new BookRepository(jdbc)));
```
Với 300 class thì không ai muốn viết. Khi khởi động, Spring quét package của `@SpringBootApplication`, tìm `@RestController`, `@Service`, `@Repository`, nhìn **constructor** để biết mỗi cái cần gì, tạo theo đúng thứ tự và đưa vào. Mỗi object như vậy gọi là **bean**, mặc định chỉ có *một* bản. Việc "cái cần được đưa từ ngoài vào" gọi là *tiêm phụ thuộc* (dependency injection).

Lợi ích không nằm ở chỗ đỡ gõ. Vì `BookService` không tự `new` repository, khi test bạn đưa vào bản khác được.

Spring **Boot** thêm một tầng: thấy thư viện web trong classpath thì tự bật Tomcat, thấy H2 thì tự tạo `DataSource`. Cách nó quyết định: [ARCH-01](../../../01-software-engineering/backend-architecture/01-spring-boot-autoconfiguration/README.md).

### 3.4 Từ HTTP tới hàm Java
```java
@PostMapping
public ResponseEntity<Book> add(@Valid @RequestBody NewBook newBook) {
    Book book = books.add(newBook);
    return ResponseEntity.created(URI.create("/books/" + book.id())).body(book);
}
```
`@RequestBody` đổi JSON thành object. `@Valid` kiểm các luật ghi trên `NewBook` (`@NotBlank`, `@PositiveOrZero`), sai thì trả 400 và **hàm không được gọi**. `@PathVariable` lấy phần `{id}` trong đường dẫn; `/books/abc` tự thành 400 vì `abc` không phải số.

`NewBook` không có `id`: client không được quyền chọn id. Tách "thứ được gửi lên" khỏi "thứ lưu trữ" ngay từ đầu tránh cả một lớp lỗ hổng, khi client gửi thêm `"role":"ADMIN"` và bạn vô tình lưu.

### 3.5 Vì sao ba tầng?
| Tầng | Biết | Không biết |
| :--- | :--- | :--- |
| Controller | HTTP, JSON, mã trạng thái | luật nghiệp vụ, SQL |
| Service | luật nghiệp vụ, transaction | HTTP |
| Repository | SQL | cả hai thứ trên |

Phép thử: ngày mai cần nhập sách từ file CSV. Nếu luật nằm trong controller thì phải chép lại; nằm trong service thì gọi là xong. Với ứng dụng này service gần như chỉ chuyển tiếp. Vậy cũng được; luật sẽ tới.

### 3.6 Lỗi ở một chỗ
`BookNotFoundException` ném từ service, không biết gì về 404. Một hàm `@ExceptionHandler` dịch nó thành 404 kèm lý do theo dạng chuẩn *Problem Details*. Lỗi không ai lường trước thì thành 500; chi tiết chỉ ghi vào log, **không gửi** stack trace cho client.

## 4. Code minh họa

### 4.1 Sai
```java
@RestController
class BookController {
    private Book current;                                  // dùng chung cho MỌI người
    @GetMapping("/getBook")                                // động từ nằm trong đường dẫn
    Object get(@RequestParam String id) {
        try { current = jdbc.query("… WHERE id = " + id); return current; }
        catch (Exception e) { return "error"; }            // 200 OK, body "error"
    }
}
```
Hai người gọi cùng lúc có thể nhận sách của nhau. Thêm SQL injection và mã 200 cho lỗi.

### 4.2 Đúng
[BookController.java](./lab/src/main/java/lab/basics/books/BookController.java) và ba class bên cạnh, tổng cộng dưới 150 dòng.

### 4.3 Legacy corner
Servlet là thứ nằm dưới Spring MVC: một class có `doGet(request, response)`. Hệ JBoss cũ viết thẳng servlet, hoặc JAX-RS (`@Path`, `@GET`). Khái niệm giống hệt: một object phục vụ mọi thread, đừng giữ trạng thái trong trường. Spring cũ khai báo bean bằng XML thay cho annotation.

## 5. Quan sát & đo đạc

- `curl -i` in cả mã trạng thái và header. Dùng nó trước khi nghi code.
- Log khởi động có dòng `Tomcat started on port 8080`. Lỗi `Port 8080 was already in use`: đổi bằng `--server.port=8081`.
- `No qualifying bean of type …`: Spring không tìm thấy class cần đưa vào. Thường do quên annotation, hoặc class nằm ngoài package được quét.
- `logging.level.org.springframework.web=DEBUG` cho thấy request đi vào hàm nào.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Hợp khi |
| :--- | :--- |
| Spring Boot | ứng dụng nghiệp vụ, đội đông, cần nhiều tích hợp |
| `HttpServer` có sẵn trong JDK | học, công cụ nhỏ, test |
| Không làm web | script chạy một lần: chương trình dòng lệnh là đủ |

H2 trong bộ nhớ chỉ để học. Hệ thật test trên cùng loại DB với production ([CQ-08](../../../01-software-engineering/code-quality/08-testcontainers/README.md)).

## 7. Cạm bẫy production

1. **Khách A thấy dữ liệu khách B** → giữ dữ liệu request trong trường của controller/service → biến cục bộ.
2. **Bấm hai lần, tạo hai đơn** → POST gửi lại không an toàn → mã chống trùng ([ARCH-04](../../../01-software-engineering/backend-architecture/04-rest-api-design/README.md)).
3. **`GET /books` làm sập server** → trả cả bảng 5 triệu dòng → luôn có giới hạn; lab đặt `LIMIT 100`.
4. **Ai cũng xóa được sách** → chưa có đăng nhập và phân quyền → không đưa lab này lên Internet; học [SEC-07](../../../01-software-engineering/security/07-spring-security-in-practice/README.md).

## 8. Liên hệ thực tế công việc

Chọn một API ở công ty, gọi thử trên môi trường dev với đầu vào sai, id không tồn tại, và không có token. Ghi mã nó trả. Cái nào sai so với §3.2? Rồi lần code từ controller tới SQL, vẽ năm ô.

## 9. Self-check — Explain-back

1. Một request HTTP gồm những phần nào? Response gồm những phần nào?
2. Phân biệt 400, 401, 403, 404, 409, 500. Vì sao trả 200 kèm lỗi là có hại?
3. Tiêm phụ thuộc là gì? Spring biết `BookController` cần gì bằng cách nào?
4. Vì sao controller không được giữ dữ liệu của request trong trường?
5. Luật "không bán sách cho người dưới 18" đặt ở tầng nào, vì sao?

## 10. Cheatsheet 1 trang

- `curl -i` trước, đọc code sau.
- 4xx client sai, 5xx mình sai.
- POST tạo → 201 + `Location`. DELETE → 204.
- Constructor injection, trường `final`.
- Object nhận vào khác object lưu trữ.
- Danh sách luôn có giới hạn.

## 11. Tài liệu tham khảo

- MDN: [Overview of HTTP](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/Overview), [Status codes](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Status).
- Spring Guides: [Building a RESTful Web Service](https://spring.io/guides/gs/rest-service).
- [Spring Boot reference](https://docs.spring.io/spring-boot/3.5/reference/index.html). [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457): Problem Details.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
