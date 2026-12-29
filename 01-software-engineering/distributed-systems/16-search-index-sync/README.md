---
id: DIST-16
title: "Tìm kiếm với Elasticsearch và đồng bộ từ database"
domain: 01-software-engineering/distributed-systems
phase: Y1Q4
kind: lesson
status: draft
prerequisites: [DIST-10, DIST-11]
related_lessons: [DIST-04, DIST-10, DIST-11, DIST-13, DB-04, ARCH-06, AI-05]
related_existing: []
last_updated: 2026-12-29
---

# DIST-16 · Tìm kiếm với Elasticsearch và đồng bộ từ database

> **TL;DR** — Index tìm kiếm là **bản sao dựng lại được**, không phải nơi giữ sự thật.
> - Ghi DB rồi ghi Elasticsearch trong cùng một hàm sẽ lệch, sớm hay muộn, và không báo lỗi nào.
> - Lấy thay đổi từ outbox/CDC, và gắn **số phiên bản** vào mỗi tài liệu: bản cũ tới sau tự bị từ chối.
> - Xóa cũng cần phiên bản, nếu không tài liệu đã xóa sẽ sống lại.
> - Dựng lại index không downtime: ghi song song **trước**, chụp dữ liệu **sau**, đối chiếu, đổi alias.
> - Trước khi thêm Elasticsearch, thử tìm kiếm của PostgreSQL.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q4 |
| **Chủ đề** | Distributed Systems |
| **Tiên quyết** | [DIST-10](../10-delivery-semantics/README.md), [DIST-11](../11-outbox-pattern/README.md) |

**Phạm vi bắt buộc**
- inverted index, analyzer, near-real-time
- khi nào PostgreSQL là đủ
- đồng bộ: dual write, outbox, CDC
- phiên bản, xóa, sai thứ tự
- reindex không downtime, đối chiếu

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao ghi thẳng vào cả hai nơi lại lệch mà không có lỗi? → §3.3
- Sự kiện tới sai thứ tự thì kết quả cuối có đúng không? → §3.4
- Đổi mapping cho 50 triệu tài liệu mà không ngừng tìm kiếm thế nào? → §3.5
- Người dùng vừa lưu xong tìm không thấy: lỗi hay bình thường? → §3.2

**Ý tưởng lab / demo**
- Mô phỏng index có phiên bản và alias: dual write đảo thứ tự, sự kiện muộn, dựng lại có và không ghi song song

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2–3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1–E3 | giải thích được vì sao `LIKE '%áo%'` chậm còn inverted index thì không |
| 2 (75') | §3.3–§3.5 | E4, E5; chạy [lab/](./lab/README.md) | vẽ được các bước reindex và chỉ ra bước nào đổi chỗ là mất dữ liệu |
| 3 (90') | §4–§8 | E6–E8 | thiết kế được job đối chiếu |

**Hướng tiếp cận:** ở mỗi thiết kế, hỏi: *nếu xóa sạch index bây giờ, tôi dựng lại được không, mất bao lâu?* Câu trả lời "không" nghĩa là index đã âm thầm trở thành database.

## 1. Vấn đề: tại sao phải biết cái này?

Cửa hàng có 2 triệu sản phẩm. Người dùng gõ "ao khoac nu" không dấu, sai chính tả, muốn kết quả hay nhất lên đầu, kèm số lượng theo từng hãng. `WHERE name LIKE '%…%'` quét cả bảng và chẳng làm được điều nào trong số đó.

Đội thêm Elasticsearch, ghi vào cả hai nơi. Ba tháng sau: sản phẩm đã ngừng bán vẫn hiện, giá trong kết quả khác giá trong trang chi tiết, và không có dòng log lỗi nào. Tìm kiếm là phần dễ. **Giữ hai nơi khớp nhau** mới là bài toán của bài này.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** mục lục cuối sách. Muốn biết trang nào nói về "khóa", bạn không đọc cả sách mà tra mục lục. Mục lục được làm *từ* nội dung; mất mục lục thì làm lại được, mất nội dung thì không.

```mermaid
flowchart LR
    A[Ứng dụng] -->|"1 transaction"| D[("PostgreSQL<br/>product + outbox")]
    D --> R["Relay / CDC"] --> K[Kafka] --> I["Indexer<br/>ghi kèm phiên bản"] --> E[("Elasticsearch")]
    U[Người dùng] -->|tìm| E
    U -->|"xem chi tiết, giá, tồn kho"| D
    C["Đối chiếu hằng đêm"] --> D & E
```

**Chỗ ẩn dụ không còn đúng:** sách in xong không đổi. Ở đây sách được sửa mỗi giây, và mục lục luôn trễ một chút.

## 3. Cơ chế bên trong

### 3.1 Inverted index và analyzer

Văn bản được **analyzer** cắt thành từ (token) rồi chuẩn hóa. Index lưu bản đồ ngược: *từ → danh sách tài liệu*.

```text
#1 "Áo khoác nữ"   → ao, khoac, nu           ao     → 1, 2
#2 "Áo sơ mi nam"  → ao, so, mi, nam         khoac  → 1
                                             nam    → 2
```

Tìm "áo khoác" là lấy hai danh sách và giao nhau, không đọc văn bản nào. Kết quả được xếp theo **BM25**: từ hiếm và tài liệu ngắn thì điểm cao hơn ([AI-05](../../ai-engineering/05-hybrid-search-bm25/README.md)).

Hai hệ quả hay gây bối rối:
- **Câu tìm cũng phải qua analyzer tương thích.** Lúc ghi bỏ dấu mà lúc tìm không bỏ thì không khớp gì.
- **`text` và `keyword` là hai kiểu khác nhau.** `text` để tìm; `keyword` giữ nguyên chuỗi để lọc, sắp xếp, đếm nhóm. Trường cần cả hai thì khai báo cả hai.

Với tiếng Việt, bỏ dấu (`asciifolding` hoặc ICU folding) giúp gõ không dấu vẫn ra, nhưng làm "má", "mà", "mã" thành một. Cách thường dùng: hai trường con, một giữ dấu có trọng số cao hơn, một bỏ dấu. Từ ghép ("khoác", "áo khoác") cần plugin tách từ nếu muốn chính xác hơn.

### 3.2 Gần thời gian thực

Ghi xong chưa tìm thấy ngay: tài liệu nằm trong bộ đệm cho tới lần **refresh**, mặc định khoảng 1 giây. Cộng thêm độ trễ của outbox và Kafka, thường tổng cộng vài giây. Vậy "vừa lưu xong tìm không thấy" là **bình thường**, và phải thiết kế giao diện cho nó:

- Sau khi lưu, đưa người dùng tới trang chi tiết đọc từ DB, không về trang tìm kiếm.
- Trang quản trị "danh sách sản phẩm của tôi" đọc từ DB.
- Đừng gọi `refresh=true` sau mỗi lần ghi: nó tạo ra vô số segment nhỏ và làm cả cụm chậm.

### 3.3 Vì sao dual write lệch?

```java
productRepository.save(product);      // DB
searchClient.index(product);          // Elasticsearch
```

Ba cách hỏng:

1. **Chết giữa hai dòng.** DB có, index không. Không ai gửi lại.
2. **Transaction rollback** sau khi đã ghi index. Index có thứ chưa từng tồn tại.
3. **Đảo thứ tự.** Hai request cùng sửa một sản phẩm:

```text
Request A: DB "áo đỏ"  ──────────────────────▶ index "áo đỏ"   (tới sau, thắng)
Request B:      DB "áo xanh" ──▶ index "áo xanh"
Kết quả: DB = áo xanh, index = áo đỏ. Cả hai request đều trả 200.
```

Lab tái hiện đúng cách thứ ba: index giữ "áo đỏ" **mãi mãi**, tới lần sửa kế tiếp. Bọc `try/catch` và retry không chữa được, vì *không có lỗi nào để bắt*.

### 3.4 Phiên bản: để thứ tự không còn quan trọng

Lấy thay đổi từ outbox hoặc CDC loại được cách 1 và 2. Cách 3 vẫn còn khi có gửi lại, nhiều partition, hay dựng lại song song. Chữa bằng cách gắn cho mỗi tài liệu một số **chỉ tăng**, lấy từ DB (cột `version` tăng mỗi lần sửa), và dùng external versioning:

```http
PUT /products_v2/_doc/42?version=7&version_type=external
```

Elasticsearch chỉ nhận khi 7 lớn hơn phiên bản đang có; nếu không trả **409**. Với indexer, 409 nghĩa là "đã có bản mới hơn rồi": *thành công*, không retry, không báo động. Nhờ vậy sự kiện trùng và sai thứ tự đều vô hại. Lab: gửi phiên bản 2, rồi 1, rồi 2 lần nữa, kết quả vẫn là bản 2.

**Phiên bản lấy từ đâu?** Cột đếm trong DB là tốt nhất. `updated_at` có hai vấn đề: hai lần sửa trong cùng mili giây, và đồng hồ giữa các máy lệch ([DIST-07](../07-time-clocks-ordering/README.md)).

**Xóa** cũng mang phiên bản. Nếu chỉ gỡ tài liệu đi, sự kiện "sửa" cũ tới muộn sẽ tạo lại nó. Elasticsearch nhớ phiên bản của tài liệu đã xóa, nhưng mặc định chỉ khoảng 60 giây (`index.gc_deletes`). Sự kiện có thể trễ hơn thế, khi consumer dừng 10 phút chẳng hạn, thì nên **đánh dấu xóa** (`deleted: true`, lọc khi tìm) rồi dọn sau.

**Gửi sự kiện mỏng hay đầy?** Sự kiện chỉ có id, indexer đọc lại DB: luôn lấy bản mới nhất, dữ liệu gộp nhiều bảng dễ dựng, đổi lại thêm tải đọc. Sự kiện đầy đủ: không đụng DB nhưng phải lo hợp đồng dữ liệu ([DIST-15](../15-data-contracts-schema-evolution/README.md)). Với tìm kiếm, *mỏng* thường đơn giản hơn. Dù chọn cách nào vẫn cần phiên bản: hai worker đọc lại cùng một dòng ở hai thời điểm vẫn có thể ghi ngược thứ tự.

Đừng quên **dữ liệu gộp**: tài liệu chứa tên hãng thì đổi tên một hãng phải ghi lại 30.000 sản phẩm.

### 3.5 Đổi mapping mà không ngừng tìm kiếm

Kiểu và analyzer của trường đã có **không đổi được**. Phải tạo index mới. Ứng dụng luôn tìm qua **alias** `products`, không bao giờ qua tên thật `products_v1`.

```mermaid
sequenceDiagram
    participant I as Indexer
    participant V1 as products_v1
    participant V2 as products_v2
    participant DB
    Note over I,V1: alias products → v1
    I->>V2: 1. tạo v2 với mapping mới
    I->>V1: 2. từ giờ ghi song song
    I->>V2: 2. từ giờ ghi song song
    DB->>V2: 3. chụp và chép toàn bộ, kèm phiên bản
    Note over DB,V2: 4. đối chiếu số lượng, lấy mẫu so nội dung
    Note over V1,V2: 5. đổi alias → v2 (một lệnh, nguyên tử)
    Note over V1: 6. giữ v1 và vẫn ghi vài ngày để lùi được
```

**Thứ tự 2 trước 3 là điểm mấu chốt.** Chụp trước rồi mới ghi song song thì thay đổi xảy ra ở giữa bị mất: lab có đúng test đó, và kết quả giữ lại "áo đỏ" cũ. Nhờ phiên bản, bản chụp cũ gặp sự kiện mới hơn thì tự thua, nên hai luồng chạy đè lên nhau thoải mái.

Khi chép khối lớn: `refresh_interval: -1`, `number_of_replicas: 0`, ghi theo lô (bulk) 5–15 MB, xong thì đặt lại. Đọc từng mục trong kết quả bulk: HTTP 200 nhưng bên trong vẫn có thể có mục lỗi.

Ước lượng: 50 triệu tài liệu ở 10.000 tài liệu/giây ≈ 83 phút. Con số này cũng chính là **RTO** của tìm kiếm khi mất cụm.

### 3.6 Đối chiếu

Không cơ chế nào ở trên chống được bug trong chính indexer. Mỗi đêm:
1. So số lượng, chia theo nhóm (danh mục, ngày sửa).
2. Duyệt cả hai bên theo thứ tự id, so `(id, version)`. Chỉ hai số nên 50 triệu dòng vẫn chạy được trong vài phút tới vài chục phút.
3. Lệch thì *phát lại sự kiện* cho id đó. Bỏ qua những dòng vừa sửa trong 5 phút gần đây: đó là độ trễ bình thường.

### 3.7 Có cần Elasticsearch không?

PostgreSQL có sẵn full-text (`tsvector` + GIN) và tìm gần đúng (`pg_trgm`), xem [DB-04](../../database/04-index-types/README.md). Nó **luôn khớp với dữ liệu**, trong cùng transaction, không thêm hệ nào để trực.

| Nhu cầu | PostgreSQL | Elasticsearch |
| :--- | :---: | :---: |
| Vài triệu dòng, tìm theo từ, gõ sai nhẹ | ✅ | ✅ |
| Đếm nhóm nhiều chiều (hãng, giá, màu) trên kết quả lớn | chậm dần | ✅ |
| Tinh chỉnh xếp hạng, từ đồng nghĩa, gợi ý khi gõ | hạn chế | ✅ |
| Tìm trong hàng tỉ dòng log | ❌ | ✅ |
| Nhất quán ngay | ✅ | ❌ |

## 4. Code minh họa

### 4.1 Sai
```java
@Transactional
public void rename(long id, String name) {
    products.rename(id, name);
    searchClient.index(id, name);        // trong transaction: chậm, và rollback không thu hồi được
}
```

### 4.2 Đúng
```java
@Transactional
public void rename(long id, String name) {
    long version = products.renameAndIncrementVersion(id, name);
    outbox.add(new ProductChanged(id, version));
}

// Indexer
Response response = index(product, product.version());
if (response.status() == 409) {
    skippedAsStale.increment();          // bình thường, không retry
}
```
Mô phỏng chạy được: [SearchCluster.java](./lab/src/main/java/lab/distributed/search/SearchCluster.java), [ProductIndexer.java](./lab/src/main/java/lab/distributed/search/ProductIndexer.java). Hai đoạn trên là minh họa.

### 4.3 Phân trang
`from + size` bị chặn ở 10.000 kết quả theo mặc định, vì mỗi shard phải gửi về mọi thứ tới trang đó. Dùng `search_after` với một trường sắp xếp duy nhất, cùng nguyên tắc cursor của [ARCH-04](../../backend-architecture/04-rest-api-design/README.md). Hoặc hỏi lại nghiệp vụ: ai xem trang 500?

### 4.4 Legacy corner
Máy không gọi được dịch vụ ngoài: **Apache Lucene**, thư viện nằm dưới Elasticsearch, nhúng thẳng vào ứng dụng Java. Hợp với một instance và dữ liệu vài trăm nghìn dòng; Hibernate Search bọc sẵn nó. Oracle có Oracle Text. Trước khi thêm gì, thử một cột đã bỏ dấu và viết thường kèm index: nó giải quyết phần lớn phàn nàn "tìm không ra".

## 5. Quan sát & đo đạc

- **Độ trễ đồng bộ:** thời điểm index nhận trừ thời điểm DB commit, p99. Đây là con số để hứa với nghiệp vụ.
- Số 409 (bản cũ bị bỏ). Tăng vọt là dấu hiệu gửi lại hoặc sai thứ tự nhiều hơn thường lệ.
- Số lệch của lần đối chiếu gần nhất và tuổi của lần đó.
- Tỉ lệ tìm không ra kết quả, và danh sách từ khóa không ra: nguồn cải tiến tốt nhất.
- Cụm: heap, số shard, thời gian refresh và merge, hàng đợi bị từ chối (429).

## 6. Trade-offs & khi nào KHÔNG dùng

| Cách đồng bộ | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Dual write | ít code | lệch âm thầm | bản thử nghiệm |
| Dựng lại cả index mỗi đêm | rất đơn giản, tự sửa sai | trễ một ngày | dữ liệu ít đổi, dưới vài triệu dòng |
| Outbox + indexer có phiên bản | đúng, trễ vài giây | thêm bảng và consumer | **mặc định** |
| CDC (Debezium) | bắt cả SQL chạy tay | thêm hạ tầng, dính vào schema bảng | nhiều nguồn ghi, không sửa được ứng dụng |

Không dùng index để: trừ tồn kho, kiểm quyền, lấy giá khi thanh toán, làm nơi duy nhất giữ dữ liệu. Danh sách kết quả hiển thị giá từ index thì được; lúc thêm vào giỏ phải đọc từ DB.

## 7. Cạm bẫy production

1. **Sản phẩm ngừng bán vẫn hiện** → sự kiện xóa bị mất, hoặc sự kiện sửa cũ tới sau → xóa có phiên bản, đối chiếu.
2. **Retry vô hạn trên 409** → coi 409 là lỗi → đếm rồi bỏ qua.
3. **Mapping nổ** → JSON tự do tạo ra hàng nghìn trường, cụm treo → `dynamic: strict`, hoặc kiểu `flattened`.
4. **Reindex xong thiếu 1.200 sản phẩm** → chụp trước khi ghi song song, hoặc không đọc lỗi trong kết quả bulk → đúng thứ tự, đối chiếu trước khi đổi alias.
5. **Lộ dữ liệu qua tìm kiếm** → quên lọc quyền/tenant trong truy vấn → bộ lọc bắt buộc ở một lớp ([ARCH-16](../../backend-architecture/16-multi-tenancy/README.md)); cụm không mở ra Internet.

## 8. Liên hệ thực tế công việc

Tìm một nơi hệ của bạn đang giữ *hai bản* của cùng dữ liệu: cache, bảng tổng hợp, hệ báo cáo, file đồng bộ sang phòng khác. Nó không cần là Elasticsearch. Hỏi: có phiên bản không, có đối chiếu không, dựng lại được không? Ba câu này áp dụng cho mọi bản sao.

## 9. Self-check — Explain-back

1. Inverted index là gì, và vì sao analyzer lúc ghi và lúc tìm phải khớp nhau?
2. Vẽ một tình huống dual write lệch mà không request nào lỗi.
3. Số phiên bản giải quyết trùng và sai thứ tự thế nào? Indexer làm gì khi nhận 409?
4. Khi dựng lại index, vì sao phải ghi song song trước rồi mới chụp dữ liệu?
5. Khi nào PostgreSQL là đủ, không cần Elasticsearch?

## 10. Cheatsheet 1 trang

- DB là sự thật, index là bản sao dựng lại được.
- Outbox/CDC → indexer → `version_type=external`. 409 = xong.
- Xóa cũng có phiên bản; sự kiện có thể trễ hơn 60 giây thì đánh dấu xóa.
- Ứng dụng chỉ biết alias.
- Reindex: tạo → ghi song song → chép → đối chiếu → đổi alias → giữ bản cũ.
- Đọc từng mục trong kết quả bulk.
- Đối chiếu `(id, version)` hằng đêm.

## 11. Tài liệu tham khảo

- Elasticsearch: [Index API, external versioning](https://www.elastic.co/guide/en/elasticsearch/reference/8.17/docs-index_.html), [Near real-time search](https://www.elastic.co/guide/en/elasticsearch/reference/8.17/near-real-time.html), [Aliases](https://www.elastic.co/guide/en/elasticsearch/reference/8.17/aliases.html), [Paginate search results](https://www.elastic.co/guide/en/elasticsearch/reference/8.17/paginate-search-results.html).
- PostgreSQL: [Full Text Search](https://www.postgresql.org/docs/17/textsearch.html), [pg_trgm](https://www.postgresql.org/docs/17/pgtrgm.html).
- *Designing Data-Intensive Applications* (Kleppmann), chương 11, phần Keeping Systems in Sync.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
