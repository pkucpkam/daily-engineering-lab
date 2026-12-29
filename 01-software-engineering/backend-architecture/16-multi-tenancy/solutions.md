# ARCH-16 · Đáp án — Multi-tenancy: một hệ thống, nhiều khách hàng

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

(a) Chung bảng + RLS. (b) Tách DB. (c) Vẫn nên chung bảng, phần cột riêng lưu ở `jsonb` hoặc bảng thuộc tính; tách schema chỉ khi khác biệt thật sự lớn. 150 schema còn quản được nhưng số khách sẽ tăng. (d) Không phải multi-tenant; là *phân quyền theo chi nhánh*. Vẫn cần lọc đúng, RLS vẫn dùng được, nhưng không cần `tenant_id` khắp nơi.
</details>

### E2
<details><summary>Xem đáp án</summary>

Đủ: (c), (e). (b) dùng để biết người dùng *muốn* vào đâu, rồi đối chiếu với (c) hoặc (e). (a), (d) do client tự ghi, không tin.

Chú ý (c): người dùng bị gỡ khỏi công ty nhưng token còn hạn. Token ngắn hạn, hoặc kiểm thêm (e) cho việc nhạy cảm.
</details>

### E3
<details><summary>Xem đáp án</summary>

`load`: khóa cache chỉ có `userDashboardId`; hai tenant trùng id thì thấy của nhau. Ngoài ra lần gọi trúng cache không đi qua kiểm tra quyền.

`exportReport`: chạy ở thread khác nên `ThreadLocal` tenant trống (thiếu dữ liệu hoặc lỗi), hoặc tệ hơn, còn tenant của việc trước nếu ai đó quên xóa. `findAll()` không có RLS thì xuất dữ liệu của mọi khách.
</details>

### E4
<details><summary>Xem đáp án</summary>

```sql
PRIMARY KEY (tenant_id, id),
UNIQUE (tenant_id, invoice_no),
FOREIGN KEY (tenant_id, customer_id) REFERENCES customer (tenant_id, id)
```
Khóa chính: dữ liệu một khách nằm gần nhau, và dời khách được. Unique: hai công ty được phép cùng số hóa đơn, và lỗi trùng không tiết lộ số của người khác. Khóa ngoại: hóa đơn của A không thể gắn vào khách hàng của B.
</details>

### E5
<details><summary>Xem đáp án</summary>

3 và 5; bị từ chối; 0 rồi 0; 3 rồi 3 (rò); `null` rồi chuỗi rỗng; 8 rồi 8.

Bỏ `NULLIF`: `withoutTenantNothingIsVisible` đỏ ở lần đếm **thứ hai** với lỗi `invalid input syntax for type bigint: ""`. Lần đầu biến chưa từng tồn tại nên là NULL, so sánh ra NULL, 0 dòng. Sau một transaction có `set_config`, nó là chuỗi rỗng.
</details>

### E6
<details><summary>Xem đáp án</summary>

Trước `FORCE`: 8 dòng (chủ bảng được miễn). Sau `FORCE`, chưa đặt tenant: 0; đặt tenant 1: 3. Superuser vẫn 8 vì luôn bỏ qua RLS, `FORCE` chỉ áp cho chủ bảng.

Kết luận thực hành: dùng user ứng dụng *không* sở hữu bảng, **và** bật `FORCE` để phòng khi ai đó cấu hình nhầm.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
private final Map<Long, Deque<Job>> queues = new LinkedHashMap<>();

Job next() {
    var first = queues.entrySet().iterator();
    if (!first.hasNext()) return null;
    var entry = first.next();
    first.remove();
    Job job = entry.getValue().poll();
    if (!entry.getValue().isEmpty()) queues.put(entry.getKey(), entry.getValue());   // xuống cuối vòng
    return job;
}
```
B được làm ở lượt 2. Khi mỗi khách chỉ có một việc, cách này bằng vào trước ra trước cộng thêm chi phí quản lý. Nhược điểm khác: khách trả nhiều tiền không được ưu tiên (thêm trọng số), và nhiều worker thì cần trạng thái chung.

(Đoạn code này chưa chạy kiểm chứng.)
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.** `SET` gắn vào *server connection*. Với transaction pooling, sau mỗi transaction PgBouncer đưa server connection cho client khác. App tưởng đã đặt tenant trên "connection của mình", nhưng câu truy vấn sau chạy trên server connection đang mang tenant của ai đó. Kể cả không có PgBouncer, đặt một lần cho mỗi connection trong HikariCP đã sai, vì connection được dùng lại cho nhiều tenant.

Staging: một instance, ít người, thường chỉ có một tenant hoạt động nên giá trị cũ tình cờ đúng.

**2.** Không. App nối bằng chủ bảng và chưa `FORCE`, nên RLS không áp dụng cho bất kỳ truy vấn nào của app: **71 bảng "đã bật" cũng như không**. Truy vấn có `WHERE tenant_id = ?` với tham số lấy từ request vẫn đúng. Lộ là những truy vấn *không* có WHERE, hoặc lấy tenant từ `current_setting(…)` thay vì tham số.

Suy ra: "hầu hết" là phần phải đi tìm.

**3.** Cầm máu: quay về bản trước đợt deploy 16 ngày, hoặc tắt các màn hình bị báo. Đồng thời **giữ log** (kéo dài thời hạn lưu log truy cập) và báo người phụ trách bảo mật/pháp chế: có nghĩa vụ thông báo theo thời hạn. Đừng sửa âm thầm.

**4.**
- Code: `set_config('app.tenant_id', ?, true)` ở đầu mỗi transaction; bỏ `SET`.
- DB: tạo role `app_user` không sở hữu bảng, chỉ có quyền DML; bật RLS cho 12 bảng còn lại; `FORCE` cho tất cả.
- Thứ tự: (i) code đặt tenant theo transaction, chưa đổi gì ở DB: an toàn vì RLS chưa có tác dụng. (ii) Trên staging, đổi sang `app_user` và chạy toàn bộ test, tìm chỗ thiếu tenant (sẽ thấy 0 dòng). (iii) Production: canary một instance dùng `app_user`, theo dõi các truy vấn trả 0 dòng bất thường. (iv) Bật nốt 12 bảng, từng bảng một.
- Kiểm chứng: test tự động nối bằng *đúng user và cấu hình của ứng dụng*, chạy `SELECT count(*)` không WHERE với hai tenant, khẳng định hai kết quả khác nhau và đều khác tổng. Thêm test quét `relrowsecurity`.
- Test tải: hai tenant xen kẽ trên pool nhỏ.

**5.** Khớp log truy cập (user, tenant, endpoint, thời điểm) với danh sách endpoint có truy vấn thiếu lọc. Nếu log không ghi id bản ghi trả về thì không xác định được chính xác: khi đó phải coi *mọi khách có dữ liệu ở các bảng đó* là có thể bị lộ và thông báo theo phạm vi rộng nhất. Đây là lý do audit log cho việc *đọc* dữ liệu nhạy cảm đáng tiền ([SEC-08](../../security/08-audit-log-data-protection/README.md)).
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Chung bảng rẻ và dễ vận hành nhưng một lỗi là lộ; tách schema ở giữa, migration nhân theo số khách; tách DB cách ly mạnh, đắt. 5.000 cửa hàng: chung bảng + RLS; 3 chuỗi lớn: DB riêng; có bảng tra tenant → nơi chứa.
2. `SET` sống theo connection, connection quay lại pool và phục vụ tenant khác. Dùng `set_config(…, true)` để giá trị mất khi transaction kết thúc.
3. Ứng dụng nối bằng superuser/`BYPASSRLS`, hoặc bằng chủ bảng mà chưa `FORCE`.
4. Khóa ngoại gồm tenant ngăn dữ liệu của A trỏ sang B. Unique gồm tenant cho phép hai khách dùng cùng số và không để lộ giá trị của nhau qua lỗi trùng.
5. Cache, index tìm kiếm, file/S3, hàng đợi và job nền (mất hoặc dính tenant), log và báo cáo xuất ra.
</details>
