# ARCH-12 · Đáp án — JPA/Hibernate internals

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

1. `SELECT` đơn 1 (dòng `find` đầu). Lần hai không có SQL.
2. In ra `APPROVED`: `a` và `b` là một object.
3. `SELECT count` khách: **không** flush, vì query không đụng bảng đang có thay đổi.
4. `UPDATE` đơn, rồi `SELECT count` đơn: query đụng `PurchaseOrder` nên flush trước.
5. Commit: không còn gì để ghi.

Tổng 4 câu. Sai phổ biến: nghĩ UPDATE chạy ngay ở `approve()`, hoặc chỉ chạy ở commit.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) **Sai.** Flush chỉ gửi SQL; transaction khác thấy sau commit. (b) **Sai.** Bản *trả về* mới managed. (c) **Sai.** JPQL chạy query chính rồi SELECT từng quan hệ EAGER; vẫn N+1 mà không tắt được. (d) **Sai.** Id có sẵn trong proxy (với cách đặt annotation trên field như lab, Hibernate 6 vẫn trả id mà không nạp). (e) **Sai trong cấu hình Spring + Hibernate thường gặp:** flush mode chuyển sang MANUAL nên không UPDATE. Nhưng đây là tối ưu, không phải lá chắn: bulk update vẫn ghi được trên H2 (đã thử), còn PostgreSQL thì chặn ([ARCH-03 §3.5](../03-transactional-pitfalls/README.md)).
</details>

### E3
<details><summary>Xem đáp án</summary>

1 transient. 2 managed (có id từ sequence, INSERT chưa chạy). 3 detached, và INSERT **chưa kịp chạy nên mất**: `clear()` trước `flush()` bỏ luôn việc đang chờ. 4 `c` vẫn detached, `d` managed; nhưng đó là khi dòng của `c` có trong DB. Ở đây nó đã mất ở dòng 3, và Hibernate 6.6 (Boot 3.5.4) ném `OptimisticLockException`: có id mà không thấy dòng nào thì coi như đã bị người khác xóa. 5 `d` removed (nếu tới được đây).

Bài học chính nằm ở dòng 3: luôn `flush` trước `clear`.
</details>

### E4
<details><summary>Xem đáp án</summary>

(a) Projection với `count`. (b) Entity, `join fetch o.customer`. (c) Không dùng entity: JDBC với fetch size và con trỏ, hoặc `COPY ... TO`. Nếu buộc dùng JPA: `Stream` + `clear` theo lô. (d) Hai bước: id của trang, rồi `join fetch` theo `IN`. Hoặc nạp đơn rồi để batch fetch lấy các dòng.
</details>

### E5
<details><summary>Xem đáp án</summary>

Các con số nằm trong [lab/README.md §4](./lab/README.md). Chỗ hay đoán sai nhất: `bulkUpdateBypassesPersistenceContext` (`find` sau bulk update vẫn trả object cũ) và `collectionFetchWithPagingLoadsWholeTable` (80 entity).
</details>

### E6
<details><summary>Xem đáp án</summary>

`lab/solutions/.../BatchFetchSolutionTest.java`. Chạm vào proxy đầu tiên, Hibernate gom tối đa 10 proxy *chưa nạp* đang có trên bàn vào một `IN`. 20 khách / 10 = 2, cộng query chính = **3**. Với size 50: 1 + 1 = 2.

Đây là lưới an toàn, không thay thế việc chọn cách nạp: với 1.000 đơn vẫn là 101 câu.
</details>

### E7
<details><summary>Xem đáp án</summary>

```java
void assertMaxQueries(int max, Runnable work) {
    long actual = sqlCount(work);
    assertThat(actual).as("số câu SQL (trần %d)", max).isLessThanOrEqualTo(max);
}
```
Dùng trần thay vì số chính xác để test không vỡ vì thay đổi vô hại. Nhược điểm của `Statistics`: toàn cục cho `SessionFactory`, nên đừng chạy song song các test này. Thư viện `datasource-proxy` đếm theo thread, chính xác hơn.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1. Vì sao tăng dần.** `countByStatus` đụng bảng đơn nên kích hoạt flush *mỗi vòng*. Mỗi flush duyệt mọi entity trên bàn: vòng thứ *n* tốn cỡ *n*, tổng cỡ *n²*. Kiểm chứng: profile thấy `DefaultFlushEntityEventListener` chiếm phần lớn CPU; bỏ câu count thì đường cong phẳng lại.

**2. Hết bộ nhớ.** Một transaction = một context giữ mọi đơn, audit và bản chụp. Kiểm chứng: heap dump thấy `StatefulPersistenceContext`.

**3. Batching vô hiệu.** (i) Audit dùng IDENTITY. (ii) Flush mỗi vòng nên mỗi lô chỉ có một dòng. (iii) Thiếu `order_inserts`/`order_updates`.

**4. API treo.** Mỗi UPDATE giữ khóa dòng tới commit, tức tới hết job. API sửa cùng đơn phải chờ. Xem `pg_stat_activity` có `wait_event_type = 'Lock'`.

**5. Viết lại.**
```java
// KHÔNG @Transactional ở đây; mỗi lô một transaction ngắn, gọi qua bean khác (ARCH-03)
for (List<Long> chunk : partition(ids, 500)) errors += batch.reconcile(chunk);

@Transactional
int reconcile(List<Long> chunk) {
    em.createQuery("update PurchaseOrder o set o.status='RECONCILED' where o.id in :ids and o.status='DONE'")...;
    // INSERT ... SELECT cho audit bằng native SQL
}
```
| | Trước | Sau |
| :--- | ---: | ---: |
| Lượt đi về DB cho 400.000 đơn | ~4 × 400.000 = 1,6 triệu | ~3 × 800 lô = 2.400 |
| Entity trên bàn | tới 800.000 | ~0 |
| Khóa dòng giữ lâu nhất | cả job | một lô |

**6. Chạy lại.** Điều kiện `status='DONE'` làm lô lũy đẳng: đơn đã xong bị bỏ qua. Audit cần nằm trong cùng transaction với UPDATE của lô.
</details>

---

## Self-check (từ README §9) — đáp án gợi ý
<details><summary>Xem</summary>

1. Trả lại object đang có, không SQL. Query vẫn chạy SQL nhưng giữ object cũ, bỏ giá trị mới đọc.
2. Trước commit, trước query liên quan, khi gọi tay. Flush gửi SQL trong transaction; commit mới làm nó bền và để người khác thấy.
3. EAGER chỉ nói *phải nạp*, không nói *nạp bằng join*. Với JPQL nó nạp bằng SELECT riêng.
4. `LIMIT` cắt theo dòng SQL, không theo entity. Bước 1 phân trang trên id (mỗi đơn một dòng), bước 2 nạp đúng các id đó.
5. Id chỉ có sau khi INSERT chạy, nên phải INSERT ngay từng dòng.
</details>
