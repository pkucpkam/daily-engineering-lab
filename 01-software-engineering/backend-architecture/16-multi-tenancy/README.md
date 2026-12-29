---
id: ARCH-16
title: "Multi-tenancy: một hệ thống, nhiều khách hàng"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-03, DB-05]
related_lessons: [ARCH-03, ARCH-06, ARCH-09, DB-07, DB-14, DB-17, SEC-01, SEC-07, SEC-08, CICD-10]
related_existing: []
last_updated: 2026-12-29
---

# ARCH-16 · Multi-tenancy: một hệ thống, nhiều khách hàng

> **TL;DR** — Multi-tenant là nhiều công ty dùng chung một hệ thống mà không ai được thấy của ai.
> - Ba cách tách dữ liệu: chung bảng, tách schema, tách database. Đi từ rẻ tới đắt, từ dễ lộ tới khó lộ.
> - Mặc định hợp lý cho phần lớn hệ: **chung bảng + `tenant_id` + Row-Level Security**, rồi tách riêng vài khách lớn.
> - Lỗi nguy hiểm nhất là quên một `WHERE tenant_id = ?`. Đừng dựa vào trí nhớ: để DB chặn.
> - Đặt tenant bằng `SET` trên connection của pool thì request sau thừa hưởng. Phải đặt **theo transaction**.
> - Dữ liệu chỉ là một nửa. Cache, hàng đợi, log, file, và *tải* cũng phải tách.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture |
| **Tiên quyết** | [ARCH-03](../03-transactional-pitfalls/README.md), [DB-05](../../database/05-composite-covering-index/README.md) |

**Phạm vi bắt buộc**
- ba mô hình tách dữ liệu và cách chọn
- xác định tenant và truyền đi trong hệ
- Row-Level Security và connection pool
- khách ồn ào (noisy neighbor)
- vận hành: migration, khôi phục, xóa, chuyển khách

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Chọn chung bảng, tách schema hay tách DB dựa trên gì? → §3.1
- Vì sao code đúng mọi chỗ vẫn lộ dữ liệu qua connection pool? → §3.3
- Một khách chiếm hết tài nguyên thì chặn ở đâu? → §3.5
- Khôi phục dữ liệu cho *một* khách khi mọi khách chung bảng thế nào? → §3.6

**Ý tưởng lab / demo**
- Row-Level Security trên PostgreSQL thật: quên WHERE, ghi hộ khách khác, rò qua connection, superuser

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1–E3 | bảo vệ được lựa chọn mô hình cho một đề bài cụ thể |
| 2 (75') | §3.3–§4 | E4, E5; chạy [lab/](./lab/README.md) | giải thích được vì sao `SET` rò còn `set_config(…, true)` thì không |
| 3 (90') | §3.5–§8 | E6–E8 | liệt kê được mọi chỗ ngoài DB có thể lẫn khách |

**Hướng tiếp cận:** với mỗi thành phần trong sơ đồ hệ thống, hỏi hai câu: *nó có thể trả dữ liệu của A cho B không?* và *A có thể làm B chậm không?* Câu đầu là cách ly dữ liệu, câu sau là cách ly tải.

## 1. Vấn đề: tại sao phải biết cái này?

Phần mềm hóa đơn của bạn có 300 công ty dùng. Một lập trình viên viết báo cáo mới, quên `AND tenant_id = ?`. Test dùng một công ty duy nhất nên xanh. Sáng thứ Hai, công ty A tải về danh sách khách hàng của công ty B.

Đây không phải bug thường. Nó là sự cố lộ dữ liệu: phải báo khách, có thể phải báo cơ quan quản lý, và mất niềm tin của *mọi* khách, kể cả người không bị lộ. Hệ có 400 câu truy vấn thì có 400 cơ hội quên.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** nhà cho thuê.

```mermaid
flowchart LR
    subgraph S["Chung bảng"]
        S1["invoice<br/>tenant 1, 2, 3 …"]
    end
    subgraph H["Tách schema"]
        H1["t1.invoice"]
        H2["t2.invoice"]
    end
    subgraph D["Tách database"]
        D1[("DB khách 1")]
        D2[("DB khách 2")]
    end
    S -->|"cách ly tăng, chi phí tăng"| H --> D
```

Chung bảng là ký túc xá: một phòng lớn, mỗi người một ngăn tủ có khóa. Tách schema là chung cư: phòng riêng, chung điện nước. Tách DB là nhà riêng.

**Chỗ ẩn dụ không còn đúng:** người thuê thật nhìn thấy mình vào nhầm phòng. Truy vấn thì không: nó trả về dữ liệu sai chủ với đúng định dạng, đúng tốc độ, HTTP 200.

## 3. Cơ chế bên trong

### 3.1 Ba mô hình và cách chọn

| | Chung bảng | Tách schema | Tách database |
| :--- | :--- | :--- | :--- |
| Quên lọc thì | lộ, trừ khi có RLS | lỗi hoặc sai schema | không kết nối được |
| 1.000 khách | 1 bộ bảng | 1.000 × 80 = 80.000 bảng: catalog phình, migration lâu | 1.000 DB: phải tự động hóa hoàn toàn |
| Migration | 1 lần | 1.000 lần, có thể dở dang ở khách 637 | 1.000 lần |
| Connection pool | dùng chung | chung, đổi `search_path` | mỗi khách một pool |
| Khôi phục một khách | khó | vừa | dễ |
| Báo cáo xuyên khách | dễ | khó | phải gom ra kho riêng |
| Tùy biến schema riêng | không | được | được |
| Yêu cầu dữ liệu nằm ở nước cụ thể | không | không | được |

**Quy tắc chọn, theo số khách và yêu cầu:**
- Hàng trăm tới hàng triệu khách nhỏ → chung bảng.
- Vài chục khách lớn, hợp đồng đòi tách biệt, trả đủ tiền → tách DB.
- Tách schema hợp ở khoảng giữa (vài chục tới vài trăm), và là nơi nhiều hệ mắc kẹt khi lớn lên.

Phần lớn hệ lớn dùng **lai**: chung bảng cho số đông, DB riêng cho vài khách. Muốn vậy, ngay từ đầu phải có một bảng tra `tenant → nơi chứa`, kể cả khi hôm nay mọi dòng đều trỏ về cùng một nơi. Và khóa chính phải không trùng giữa các nơi (UUID, hoặc luôn đi kèm `tenant_id`), để sau này dời được.

### 3.2 Tenant là ai, lấy từ đâu?

Lấy từ thứ đã được **chứng thực**: claim trong token, hoặc bảng thành viên tra theo người dùng. Subdomain và đường dẫn (`acme.app.vn`) chỉ là *yêu cầu*, phải đối chiếu với quyền của người gọi. Không bao giờ tin header `X-Tenant-Id` do client gửi: đó là BOLA ở cấp cả công ty ([SEC-07](../../security/07-spring-security-in-practice/README.md)).

Trong ứng dụng, tenant phải đi theo công việc:
- Trong một request: `ThreadLocal`, hoặc truyền tường minh. `ThreadLocal` **không** tự sang thread khác: `@Async`, `CompletableFuture`, parallel stream đều mất nó. Dùng `TaskDecorator` để chép sang, và xóa trong `finally`, nếu không thread của pool mang tenant cũ sang việc mới.
- Trong message: `tenant_id` nằm trong header của mọi message.
- Trong job nền: lặp tường minh qua từng khách, mỗi khách một transaction. Một khách lỗi không làm dừng khách khác.

Không có tenant thì **từ chối**, không mặc định thành "xem tất cả".

### 3.3 Row-Level Security: để DB nhớ hộ

RLS là điều kiện mà PostgreSQL tự thêm vào *mọi* truy vấn trên bảng:

```sql
ALTER TABLE invoice ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON invoice
  USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::bigint);
```

`SELECT count(*) FROM invoice` không có `WHERE` nào: lab trả 3 cho khách 1 và 5 cho khách 2. `INSERT` với `tenant_id` của khách khác bị chặn: `new row violates row-level security policy`. (Policy không ghi `WITH CHECK` thì `USING` được dùng cho cả ghi.)

**Ba cách RLS vẫn thủng, đều có trong lab:**

**(1) Rò qua connection pool.** Đây là câu trả lời cho "code đúng mọi chỗ vẫn lộ". `SET app.tenant_id = '1'` sống theo *phiên*, tức là theo connection. Trả connection về pool, request sau mượn đúng nó. Nếu request sau quên đặt tenant, nó thấy dữ liệu của khách 1. Cách đúng là đặt theo transaction:

```sql
SELECT set_config('app.tenant_id', '1', true);   -- true: hết transaction thì mất
```
Với PgBouncer ở chế độ transaction pooling thì đây là cách *duy nhất* đúng, vì hai transaction liên tiếp của bạn có thể chạy trên hai connection khác nhau.

**(2) User có đặc quyền.** Superuser và role có `BYPASSRLS` **luôn** bỏ qua policy, kể cả khi bật `FORCE`: lab đếm được cả 8 dòng. Chủ sở hữu bảng cũng bỏ qua, trừ khi có `FORCE ROW LEVEL SECURITY`. Vì vậy ứng dụng phải nối bằng một user riêng, không sở hữu bảng. Rất nhiều hệ "đã bật RLS" nhưng app nối bằng chính user chạy migration.

**(3) Chuỗi rỗng.** Sau khi transaction kết thúc, `current_setting('app.tenant_id', true)` trở về `''`, không phải `NULL` như lần đầu. Không có `NULLIF` thì `''::bigint` ném lỗi, và *chỉ trên connection đã từng dùng*: chạy lần đầu được, lần sau lỗi, rất khó tái hiện.

RLS không che hết: vi phạm unique vẫn để lộ là "giá trị này đã tồn tại". Nên unique phải gồm tenant: `UNIQUE (tenant_id, invoice_no)`.

### 3.4 Index và khóa

- Đặt `tenant_id` **đầu tiên** trong khóa chính và gần như mọi index: `PRIMARY KEY (tenant_id, id)`. Mọi truy vấn đều có nó, và dữ liệu một khách nằm gần nhau trong index.
- Khóa ngoại gồm cả tenant: `FOREIGN KEY (tenant_id, customer_id) REFERENCES customer (tenant_id, id)`. Nhờ vậy hóa đơn của A *không thể* trỏ tới khách hàng của B, dù code sai.
- Dữ liệu lệch: khách lớn nhất có 40% số dòng, phần còn lại mỗi khách 0,1%. Cùng một câu SQL cần hai plan khác nhau; prepared statement dùng plan chung có thể chọn sai ([DB-07](../../database/07-statistics-bad-plans/README.md)).

### 3.5 Khách ồn ào

Một khách nhập 2 triệu dòng lúc 9 giờ sáng. Không có gì sai quyền, nhưng 299 khách kia thấy hệ chậm. Chặn theo từng lớp:

| Lớp | Giới hạn theo tenant |
| :--- | :--- |
| Cổng vào | rate limit, kích thước request |
| Thread / connection | số việc chạy đồng thời tối đa (bulkhead, [ARCH-09](../09-circuit-breaker-bulkhead/README.md)) |
| Hàng đợi | xoay vòng giữa các khách, thay vì vào trước ra trước |
| DB | `statement_timeout`; việc nặng chạy trên replica |
| Dung lượng | hạn mức dòng, file; báo khi đạt 80% |

Hàng đợi là chỗ hay quên nhất. Một hàng chung vào trước ra trước nghĩa là 2 triệu việc của A đứng trước một email của B.

### 3.6 Vận hành từng khách

- **Khôi phục một khách** khi chung bảng: khôi phục cả DB ra server phụ ([DB-16](../../database/16-backup-pitr/README.md)), chép riêng các dòng của khách đó về. Phải biết *thứ tự các bảng* theo khóa ngoại và dữ liệu nào đã đổi hợp lệ sau thời điểm sự cố. Viết sẵn công cụ xuất/nhập theo tenant: nó phục vụ cả khôi phục, dời khách, và trả dữ liệu khi khách rời đi.
- **Xóa khách:** hơn 80 bảng, cộng cache, file, index tìm kiếm, log, backup. Có danh sách sẵn, có test đếm lại bằng 0 ([SEC-08](../../security/08-audit-log-data-protection/README.md)).
- **Migration** với nhiều schema/DB: phải chạy lại được, ghi phiên bản của *từng* khách, và ứng dụng phải chạy được với cả schema cũ lẫn mới trong lúc đang đi dở.

### 3.7 Những chỗ ngoài DB

| Chỗ | Lỗi điển hình | Cách chặn |
| :--- | :--- | :--- |
| Cache | khóa `invoice:42` dùng chung | `t:1:invoice:42`; ép trong một lớp bọc |
| `@Cacheable` | khóa không có tenant | `KeyGenerator` chung cho cả ứng dụng |
| File, S3 | đoán được đường dẫn | tiền tố theo tenant, URL ký có hạn |
| Tìm kiếm | thiếu bộ lọc | alias có filter, hoặc index riêng |
| Log, metric | không biết khách nào | `tenant_id` trong MDC; cẩn thận cardinality của metric |
| Cấu hình, tính năng | biến tĩnh | đọc theo tenant |

## 4. Code minh họa

### 4.1 Sai
```java
try (Connection connection = pool.getConnection(); Statement statement = connection.createStatement()) {
    statement.execute("SET app.tenant_id = '" + tenantId + "'");   // sống theo connection, và nối chuỗi SQL
    return loadInvoices(connection);
}   // connection về pool, vẫn mang tenant của bạn
```

### 4.2 Đúng
```java
connection.setAutoCommit(false);
try (PreparedStatement statement = connection.prepareStatement("SELECT set_config('app.tenant_id', ?, true)")) {
    statement.setString(1, Long.toString(tenantId));
    statement.execute();
}
```
`SET` không nhận tham số, `set_config` thì có. Bản đầy đủ: [TenantTransactions.java](./lab/src/main/java/lab/arch/tenancy/TenantTransactions.java). Với Spring, đặt nó ở nơi transaction bắt đầu. Hibernate 6 có `@TenantId` tự thêm điều kiện, nhưng **native query không được bảo vệ**: RLS vẫn cần làm lớp cuối.

### 4.3 Test hai khách
Mọi test truy vấn phải có dữ liệu của **ít nhất hai** khách. Test một khách không bao giờ bắt được lỗi quên lọc. Tốt hơn: một test duyệt danh sách mọi bảng có `tenant_id` và kiểm RLS đã bật (`pg_class.relrowsecurity`), để bảng mới thêm tuần sau cũng bị kiểm.

### 4.4 Legacy corner
Hệ JDBC thuần, hàng trăm câu SQL rải rác: không thể sửa hết trong một lần. RLS có ích nhất ở đây, vì không phải đụng vào SQL. Chỉ cần bọc `DataSource` để mỗi transaction đặt tenant, rồi bật RLS **từng bảng một**, bắt đầu từ bảng nhạy cảm nhất. Oracle có tính năng tương đương là Virtual Private Database (`DBMS_RLS`) với application context.

## 5. Quan sát & đo đạc

- Số request, thời gian DB, số việc trong hàng theo từng tenant: 10 khách đứng đầu. Đủ để trả lời "ai làm chậm".
- Số truy vấn chạy khi chưa đặt tenant. Phải bằng 0.
- `SELECT relname FROM pg_class c JOIN pg_attribute a ON a.attrelid = c.oid WHERE a.attname = 'tenant_id' AND c.relkind = 'r' AND NOT c.relrowsecurity;` phải trống.
- Chi phí theo khách: cần cho cả định giá lẫn quyết định ai nên tách riêng.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Chỉ lọc trong code | đơn giản | một lần quên là lộ | bản thử, dữ liệu không nhạy cảm |
| Lọc trong code + RLS | hai lớp độc lập | thêm khái niệm, cần user DB riêng | **mặc định** |
| Tách schema | tùy biến, khôi phục dễ hơn | migration × N | vài chục tới vài trăm khách |
| Tách DB | cách ly mạnh nhất, đặt vùng riêng | chi phí, tự động hóa | khách lớn, luật định |

Hệ nội bộ một công ty thì đừng thêm `tenant_id` "phòng khi". Nó đi vào mọi khóa, mọi truy vấn. Chỉ thêm khi đã có khách thứ hai trong kế hoạch.

## 7. Cạm bẫy production

1. **Báo cáo mới lộ dữ liệu** → quên lọc, test một khách → RLS + test hai khách.
2. **Thỉnh thoảng thấy dữ liệu khách khác, tải lại thì hết** → tenant dính theo connection hoặc theo thread → đặt theo transaction, xóa `ThreadLocal` trong `finally`.
3. **RLS bật mà không có tác dụng** → app nối bằng chủ bảng hoặc superuser → user riêng, thêm test.
4. **Cache trả nhầm khách** → khóa thiếu tenant → lớp bọc bắt buộc.
5. **Mọi khách nhận email trễ 3 giờ** → một khách đẩy 2 triệu việc vào hàng chung → xoay vòng, hạn mức.
6. **Migration dừng ở khách 637/1.000** → ứng dụng mới lỗi với 363 khách còn lại → expand–contract ([CICD-10](../../../02-devops-and-cloud/ci-cd-pipelines/10-db-migration-expand-contract/README.md)), chạy lại được.

## 8. Liên hệ thực tế công việc

Hệ nội bộ cũng thường có "tenant" dưới tên khác: chi nhánh, đơn vị, công ty con. Tìm cột đó (`branch_id`, `org_id`). Chọn năm truy vấn báo cáo bất kỳ và xem có lọc đủ không. Hỏi thêm: nhân viên chi nhánh A có gọi API lấy được dữ liệu chi nhánh B bằng cách đổi một con số không?

## 9. Self-check — Explain-back

1. So sánh ba mô hình tách dữ liệu. Hệ 5.000 cửa hàng nhỏ và 3 chuỗi lớn thì chọn thế nào?
2. Vì sao `SET` làm lộ dữ liệu khi dùng connection pool, và sửa thế nào?
3. RLS đã bật nhưng ứng dụng vẫn thấy mọi dòng. Hai nguyên nhân?
4. Vì sao khóa ngoại và unique nên gồm `tenant_id`?
5. Ngoài DB, kể bốn chỗ có thể trả nhầm dữ liệu giữa các khách.

## 10. Cheatsheet 1 trang

- Mặc định: chung bảng + `tenant_id` + RLS + user DB riêng. Khách lớn tách DB.
- Tenant lấy từ token đã kiểm, không từ header.
- `set_config(…, true)` trong transaction. Không `SET`.
- `tenant_id` đứng đầu khóa chính, index, unique, khóa ngoại.
- Không có tenant → từ chối.
- Test luôn có hai khách.
- Cache, hàng đợi, file, log, job nền: hỏi lại đúng hai câu ở đầu bài.

## 11. Tài liệu tham khảo

- PostgreSQL docs: [Row Security Policies](https://www.postgresql.org/docs/17/ddl-rowsecurity.html), [set_config](https://www.postgresql.org/docs/17/functions-admin.html).
- AWS: [SaaS Tenant Isolation Strategies](https://docs.aws.amazon.com/whitepapers/latest/saas-tenant-isolation-strategies/saas-tenant-isolation-strategies.html).
- Microsoft: [Architect multitenant solutions on Azure](https://learn.microsoft.com/en-us/azure/architecture/guide/multitenant/overview).
- Hibernate User Guide: [Multitenancy](https://docs.jboss.org/hibernate/orm/6.6/userguide/html_single/Hibernate_User_Guide.html#multitenacy).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
