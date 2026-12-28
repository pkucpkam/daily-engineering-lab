---
id: ARCH-12
title: "JPA/Hibernate internals: persistence context, flush, fetch, batch"
domain: 01-software-engineering/backend-architecture
phase: Y1Q3
kind: lesson
status: draft
prerequisites: [ARCH-03]
related_lessons: [ARCH-03, DB-05, DB-12, DB-14, CQ-08, INC-01]
related_existing: [01-software-engineering/notes/n-plus-1-query-problem.md]
last_updated: 2026-12-28
---

# ARCH-12 · JPA/Hibernate internals: persistence context, flush, fetch, batch

> **TL;DR** — Hibernate không phải "thư viện sinh SQL". Nó là một **bản đồ object trong bộ nhớ** (persistence context) được đồng bộ xuống DB vào những lúc nó tự chọn.
> - Trong một transaction, mỗi id chỉ có **một object**. Sửa object đó là đủ; Hibernate tự so sánh và UPDATE khi **flush**.
> - Flush xảy ra trước commit và trước query có liên quan, *không phải* lúc gọi `save()`.
> - Quan hệ lazy nạp trong vòng lặp là **N+1**. Lab: 21 câu SQL, `join fetch` còn 1, batch fetch còn 3.
> - `join fetch` collection cùng phân trang: cắt trang **trong bộ nhớ**. Lab: cần 5 đơn, nạp 80 entity.
> - `GenerationType.IDENTITY` vô hiệu hóa insert batching. Lab, 1.000 dòng: 1.000 statement so với 22.
> - Màn hình chỉ đọc: dùng **projection**, đừng nạp entity.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q3 |
| **Chủ đề** | Backend Architecture (Spring Boot & API) |
| **Tiên quyết** | [ARCH-03](../03-transactional-pitfalls/README.md) |

**Phạm vi bắt buộc**
- persistence context, identity map, trạng thái entity
- dirty checking và flush
- lazy/eager, N+1, fetch join, batch fetch, projection
- phân trang với collection
- insert batching: IDENTITY vs SEQUENCE
- `@Version`, merge, bulk update

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao không gọi `save()` mà dữ liệu vẫn được ghi? → §3.2
- Vì sao thêm `join fetch` vào màn hình phân trang lại làm hết bộ nhớ? → §3.5
- Vì sao đã đặt `jdbc.batch_size` mà insert vẫn đi từng dòng? → §3.6

**Ý tưởng lab / demo**
- Đếm số câu SQL và số entity được nạp cho từng cách đọc/ghi

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | E1, E2, E3; chạy `PersistenceContextTest` | nhìn một đoạn code và nói đúng câu SQL nào chạy, lúc nào |
| 2 (75') | §3.4–§3.6 | E4, E5, E6; chạy `FetchingTest`, `BatchingTest` | chọn được cách nạp cho 3 màn hình khác nhau và giải thích vì sao |
| 3 (cuối tuần) | §4–§8 | E7, E8, đọc lại [INC-01](../../../03-production-troubleshooting/incident-labs/01-n-plus-1-latency-spike/README.md) | viết được test chặn N+1 cho code của bạn |

**Hướng tiếp cận:** đừng học theo annotation. Với mỗi dòng code chạm vào entity, hỏi ba câu: *object này đang được quản lý không? Dòng này có chạy SQL không? Nếu không thì khi nào?* Bật log SQL và kiểm tra dự đoán của mình.

## 1. Vấn đề: tại sao phải biết cái này?

Màn hình danh sách đơn hàng, mỗi trang 50 dòng. Trên máy dev (DB cùng máy) mất 40 ms. Lên production, DB cách app 1 ms, mỗi trang mất 180 ms. Nguyên nhân: 151 câu SQL, mỗi câu một lượt đi về.

Lập trình viên thêm `join fetch o.lines`. Dev nhanh hẳn. Production hết heap: Hibernate bỏ `LIMIT`, kéo 2 triệu dòng về rồi mới cắt lấy 50.

Cả hai lỗi đều không có trong code Java nhìn thấy được. Người không biết Hibernate làm gì bên dưới sẽ sửa lỗi này bằng lỗi kia.

*(Các con số ở mục này là ví dụ minh họa; số đo thật của lab nằm từ §3 trở đi.)*

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** persistence context là **bàn làm việc** của bạn trong thư viện. Lấy một hồ sơ ra, nó nằm trên bàn. Hỏi lại đúng hồ sơ đó thì nhận *chính bản đang nằm trên bàn*. Bạn ghi chú thẳng lên hồ sơ; cuối buổi thủ thư so với bản chụp lúc lấy ra và cập nhật kho.

```mermaid
stateDiagram-v2
    [*] --> Transient: new
    Transient --> Managed: persist
    [*] --> Managed: find / query
    Managed --> Managed: sửa field (dirty)
    Managed --> Removed: remove
    Managed --> Detached: hết transaction / clear / detach
    Detached --> Managed: merge (trả về BẢN SAO managed)
    Removed --> [*]: flush → DELETE
```

**Chỗ ẩn dụ không còn đúng:** thủ thư không đợi cuối buổi. Mỗi khi bạn hỏi kho một câu có thể dính tới hồ sơ đang sửa, thủ thư dừng lại cập nhật kho *trước* rồi mới trả lời (§3.3).

## 3. Cơ chế bên trong

### 3.1 Persistence context: identity map

`EntityManager` giữ một map từ *(loại entity, id)* sang object. Hệ quả trong cùng một transaction:

- `find` cùng id hai lần: một câu SELECT, hai biến trỏ tới **cùng object** (`a == b`).
- Query JPQL *vẫn chạy SQL*, nhưng khi dựng kết quả, nếu id đã có trên bàn thì trả object cũ và **bỏ qua giá trị vừa đọc từ DB**. Người khác vừa sửa dòng đó, bạn cũng không thấy, kể cả ở READ COMMITTED.
- Mọi entity đã nạp bị giữ lại tới hết context. Job đọc 1 triệu dòng trong một transaction sẽ giữ 1 triệu object, cộng thêm bản chụp của chúng.

Với Spring, context gắn với transaction: `@Transactional` mở thì có, đóng thì mất. Bật `open-in-view` thì context sống hết request ([ARCH-03 §3.7](../03-transactional-pitfalls/README.md)).

### 3.2 Dirty checking: vì sao không gọi `save()` mà vẫn ghi?

Khi nạp entity, Hibernate giữ thêm một **bản chụp** (mảng giá trị gốc). Lúc flush, nó duyệt *mọi* entity đang quản lý, so từng field với bản chụp, khác thì sinh UPDATE.

```java
@Transactional
void approve(Long id) {
    PurchaseOrder order = em.find(PurchaseOrder.class, id);
    order.approve();          // chỉ đổi field trong bộ nhớ
}                             // commit → flush → UPDATE
```

Lab đo được 2 câu SQL: SELECT rồi UPDATE. Ba điều rút ra:

1. `repository.save(order)` ở cuối method là **thừa** với entity đang được quản lý.
2. Setter gọi "cho tiện hiển thị" trong transaction cũng bị ghi xuống DB. Đây là nguồn lỗi dữ liệu rất khó tìm.
3. Chi phí flush tỷ lệ với số entity trên bàn, không phải số entity đã sửa. `@Transactional(readOnly = true)` giúp Spring đặt Hibernate ở chế độ không flush và không cần giữ bản chụp.

Mặc định UPDATE ghi **mọi cột**, để dùng lại được một câu lệnh đã chuẩn bị. `@DynamicUpdate` chỉ ghi cột đã đổi, đáng dùng khi bảng rất rộng hoặc có cột lớn.

### 3.3 Flush: SQL chạy lúc nào?

Flush là *gửi SQL đang chờ xuống DB*, **không phải commit**. Với chế độ mặc định `AUTO`, nó xảy ra:

1. trước khi commit;
2. trước một query JPQL đụng tới bảng có thay đổi đang chờ;
3. khi gọi `em.flush()`.

Với native SQL gọi qua API JPA, Hibernate flush cho chắc vì không biết query đụng bảng nào. `JdbcTemplate` thì khác: nó đi thẳng qua connection, Hibernate không hay biết, nên **không có flush**. Trộn hai thứ trong một transaction thì phải tự `em.flush()` trước.

Thứ tự gửi cũng không theo thứ tự bạn viết. Hibernate gom theo loại: INSERT, UPDATE, xóa phần tử collection, chèn phần tử collection, rồi DELETE. Vì vậy "xóa dòng cũ có mã X rồi thêm dòng mới cũng mã X" trong một transaction vướng unique constraint: INSERT đi trước. Cách sửa: UPDATE dòng cũ, hoặc `flush()` giữa hai bước.

Hệ quả hay gặp: lỗi constraint nổ ra ở **commit**, tức bên ngoài `try/catch` của bạn. Muốn bắt tại chỗ, gọi `saveAndFlush`.

Flush kiểu `COMMIT` tránh được flush giữa chừng, nhưng query có thể đọc thiếu chính thay đổi của mình. Lab chứng minh: đếm đơn `APPROVED` ra 0 dù vừa duyệt một đơn.

### 3.4 Lazy, eager và N+1

Quan hệ lazy được thay bằng **proxy** (với `@ManyToOne`) hoặc collection đặc biệt (với `@OneToMany`). Chạm vào lần đầu mới chạy SELECT. Khi context đã đóng thì ném `LazyInitializationException`. Riêng `order.getCustomer().getId()` không cần SQL vì id nằm sẵn trong proxy.

Mặc định của JPA: `@ManyToOne`, `@OneToOne` là **EAGER**; `@OneToMany`, `@ManyToMany` là LAZY. Hãy đặt LAZY cho tất cả rồi *chọn cách nạp ở từng query*. EAGER không chữa N+1: với JPQL, Hibernate vẫn chạy query chính rồi SELECT từng quan hệ EAGER, và bạn không tắt được ở nơi không cần.

Bốn cách nạp, đo trên 20 đơn, mỗi đơn một khách:

| Cách | Số SQL | Dùng khi |
| :--- | ---: | :--- |
| Lazy trong vòng lặp | 21 | không bao giờ, trừ khi hiếm khi chạm tới |
| `join fetch o.customer` | 1 | quan hệ "một", cần entity để sửa |
| `default_batch_fetch_size=10` | 3 | lưới an toàn cho cả ứng dụng: gom id vào `IN (...)` |
| Projection (`select new OrderSummary(...)`) | 1 | màn hình chỉ đọc: chỉ lấy cột cần, không entity nào trên bàn |

`@EntityGraph` của Spring Data là cách khai báo tương đương `join fetch`.

**Tích Descartes:** `join fetch` hai collection cùng lúc (10 dòng hàng × 5 ghi chú) trả 50 dòng cho mỗi đơn. Nếu cả hai là `List` không có thứ tự, Hibernate ném `MultipleBagFetchException`. Đổi sang `Set` chỉ làm mất thông báo lỗi, tích vẫn còn. Hãy fetch một collection, cái còn lại để batch fetch.

### 3.5 Vì sao `join fetch` cộng phân trang làm hết bộ nhớ?

`LIMIT 5` áp lên *dòng SQL*. Sau khi join, một đơn 3 dòng hàng chiếm 3 dòng SQL, nên `LIMIT 5` sẽ cắt giữa đơn thứ hai. Hibernate không thể trả kết quả sai, nên nó **bỏ LIMIT**, đọc hết, gom lại rồi cắt trang trong bộ nhớ. Dấu hiệu duy nhất là một dòng WARN:

```text
HHH90003004: firstResult/maxResults specified with collection fetch; applying in memory
```

Lab: trang 5 đơn nạp **80** entity (cả bảng: 20 đơn + 60 dòng). Cách đúng là hai bước:

```java
List<Long> ids = /* select o.id ... order by o.id, có LIMIT */;
List<PurchaseOrder> page = /* from PurchaseOrder o join fetch o.lines where o.id in :ids */;
```

Lab: 2 câu SQL, 20 entity. Đặt `hibernate.query.fail_on_pagination_over_collection_fetch=true` để biến WARN thành lỗi ngay khi chạy test.

### 3.6 Vì sao đặt `batch_size` mà insert vẫn đi từng dòng?

`persist()` phải biết id ngay để đặt object lên bàn. Với `IDENTITY`, id do DB sinh *khi INSERT chạy*, nên Hibernate buộc phải INSERT ngay từng dòng. Batching bị tắt, không cảnh báo.

Với `SEQUENCE`, Hibernate xin trước một khối id (`allocationSize`, mặc định 50) nên INSERT có thể hoãn tới flush và gom lô. Lab, 1.000 dòng: **1.000** statement so với **22** (21 lần gọi sequence và một câu INSERT dùng lại cho 20 lô).

Cần thêm: `hibernate.jdbc.batch_size=50` và `hibernate.order_inserts=true` (gom cùng bảng lại với nhau). Với PostgreSQL, tham số driver `reWriteBatchedInserts=true` gộp tiếp thành INSERT nhiều dòng. Lưu ý increment của sequence trong migration phải **bằng** `allocationSize`, lệch thì trùng id hoặc nhảy số.

Job ghi lớn phải `flush()` rồi `clear()` theo lô, đúng thứ tự đó. Lab: số entity trên bàn tối đa 50 thay vì 1.000. Nạp hàng triệu dòng thì đừng dùng entity: dùng JDBC batch hoặc `COPY`.

### 3.7 `@Version`, merge và bulk update

**`@Version`** thêm điều kiện vào UPDATE: `... where id=? and version=?`. Không dòng nào khớp nghĩa là có người sửa trước, Hibernate ném `OptimisticLockException` (qua Spring Data là `ObjectOptimisticLockingFailureException`). Bắt lỗi rồi *đọc lại và thử lại cả transaction*, hoặc trả 409. So sánh với khóa bi quan ở [DB-12](../../database/12-row-locks-skip-locked/README.md).

**`merge(detached)`** nạp bản managed rồi **chép mọi field** của object bạn đưa vào đè lên, và trả về bản managed. Object bạn đưa vào vẫn detached. Nguy hiểm: dựng entity từ JSON của client rồi `save()` nghĩa là field client không gửi sẽ ghi `null` xuống DB. Hãy nạp entity rồi sửa đúng field cho phép.

**Bulk update** (`update PurchaseOrder o set ...`) đi thẳng xuống DB. Object trên bàn không hay biết, và cột version cũng không tăng trừ khi viết `update versioned`. Chạy bulk trước khi nạp entity, hoặc dùng `@Modifying(clearAutomatically = true, flushAutomatically = true)`.

## 4. Code minh họa

```java
// SAI: 1 + N câu SQL, và entity chỉ để đọc
List<OrderRow> list() {
    return repo.findAll().stream()
        .map(o -> new OrderRow(o.getId(), o.getCustomer().getName(), o.getLines().size()))
        .toList();
}

// ĐÚNG: DB làm việc của DB, không entity nào được nạp
@Query("""
    select new lab.architecture.jpa.OrderSummary(o.id, c.name, o.status, count(l))
    from PurchaseOrder o join o.customer c left join o.lines l
    group by o.id, c.name, o.status order by o.id""")
List<OrderSummary> summaries(Pageable page);
```

**`equals`/`hashCode`:** đừng để Lombok `@Data` sinh từ mọi field: nó chạm vào quan hệ lazy và đổi hash khi entity đổi. Dùng khóa nghiệp vụ bất biến, hoặc so id và cho `hashCode` trả hằng số theo class.

### 4.1 Legacy corner (Java 7 / JBoss)

- JBoss AS 7 kèm Hibernate 4 (JPA 2.0). Cơ chế ở §3.1–§3.7 **giống hệt**; khác package `javax.persistence` và tên cấu hình sequence (`hibernate.id.new_generator_mappings`, ở Hibernate 4 mặc định tắt).
- Context do container quản lý trong EJB cũng theo transaction. `PersistenceContextType.EXTENDED` trong stateful bean sống qua nhiều request, phình dần.
- Hệ JDBC thuần không có dirty checking, nhưng N+1 vẫn có: DAO gọi trong vòng lặp ([note có sẵn](../../notes/n-plus-1-query-problem.md)).

## 5. Quan sát & đo đạc

```properties
logging.level.org.hibernate.SQL=DEBUG
logging.level.org.hibernate.orm.jdbc.bind=TRACE
spring.jpa.properties.hibernate.generate_statistics=true
spring.jpa.properties.hibernate.log_slow_query=200
```

- Trong test: `Statistics.getPrepareStatementCount()` và `getEntityLoadCount()`. **Đặt trần số SQL cho mỗi màn hình quan trọng**; test đỏ khi ai đó gây N+1.
- Trong production: `pg_stat_statements`, tìm câu có `calls` rất cao và `mean_exec_time` rất thấp. Đó là chữ ký của N+1: log câu chậm không bao giờ thấy nó.
- `bind=TRACE` in cả dữ liệu khách hàng: chỉ bật ở máy dev.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Entity + dirty checking | code nghiệp vụ gọn, `@Version` có sẵn | SQL ẩn, giữ object | thêm/sửa theo từng aggregate |
| Projection / DTO | ít cột, không giữ gì | không sửa được | danh sách, báo cáo nhỏ |
| `JdbcClient` / jOOQ | thấy rõ SQL, dùng hết sức DB | tự ánh xạ | báo cáo, CTE, window function |
| JDBC batch / `COPY` | nhanh nhất | bỏ qua luật trong entity | nạp dữ liệu lớn |

Trộn các cách trong một ứng dụng là bình thường: entity cho đường ghi, projection hoặc SQL cho đường đọc.

## 7. Cạm bẫy production

1. **Sửa entity để hiển thị** — dữ liệu DB tự đổi, không ai gọi `save()` → dirty checking → ánh xạ sang DTO rồi mới sửa, dùng `readOnly = true`.
2. **EAGER ở entity dùng khắp nơi** — mọi query kéo theo vài SELECT → mặc định của `@ManyToOne` → đặt LAZY hết.
3. **`toString()`/log in entity** — log một dòng gây chục câu SQL hoặc `LazyInitializationException` → không đưa quan hệ vào `toString`.
4. **Job lớn không `clear()`** — càng chạy càng chậm rồi hết heap, vì flush duyệt mọi entity → chia transaction theo lô, `flush` + `clear`.
5. **Trả entity ra JSON** — vòng lặp vô hạn, lộ cột nhạy cảm, N+1 lúc serialize → DTO ở biên.
6. **`CascadeType.ALL` trên `@ManyToOne`** — xóa một dòng hàng kéo theo xóa đơn → chỉ cascade từ cha xuống con thuộc sở hữu ([ARCH-13](../13-ddd-tactical-essentials/README.md)).

## 8. Liên hệ thực tế công việc

Việc làm được ngay tuần này: chọn màn hình danh sách được mở nhiều nhất, bật log SQL trên máy dev, tải một trang và đếm. Hơn 5 câu thì tìm vòng lặp gây ra nó. Ghi số trước và sau khi sửa: đó là một bug-case tốt.

## 9. Self-check — Explain-back

1. Persistence context làm gì khi bạn `find` cùng một id hai lần? Khi một query trả về id đã có?
2. Kể ba thời điểm flush. Flush khác commit ở đâu?
3. Vì sao EAGER không chữa được N+1?
4. Vì sao `join fetch` collection không phân trang được trong SQL? Cách hai bước hoạt động ra sao?
5. Vì sao `IDENTITY` làm mất insert batching?

## 10. Cheatsheet 1 trang

- Managed + sửa field = UPDATE khi flush. `save()` là thừa.
- Flush: trước commit, trước query liên quan, khi gọi tay. Lỗi constraint nổ ở flush.
- Mọi quan hệ LAZY; chọn cách nạp ở query. Đọc → projection. Sửa → entity.
- Collection + phân trang → lấy id trước, nạp sau.
- Ghi nhiều → SEQUENCE + `batch_size` + `order_inserts` + `flush`/`clear` theo lô.
- `JdbcTemplate` và bulk update không đồng bộ với object trên bàn.
- Test đếm số SQL.

## 11. Tài liệu tham khảo

- [Hibernate ORM User Guide](https://docs.jboss.org/hibernate/orm/current/userguide/html_single/Hibernate_User_Guide.html) — chương Persistence Context, Flushing, Fetching, Batching.
- [Spring Data JPA Reference](https://docs.spring.io/spring-data/jpa/reference/) — `@EntityGraph`, `@Modifying`, projection.
- Vlad Mihalcea — *High-Performance Java Persistence*, và blog [vladmihalcea.com](https://vladmihalcea.com/).
- [Jakarta Persistence Specification](https://jakarta.ee/specifications/persistence/) — vòng đời entity, flush mode.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
