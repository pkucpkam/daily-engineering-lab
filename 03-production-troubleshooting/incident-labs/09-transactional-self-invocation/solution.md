# INC-09 · Phân tích & Đáp án

> ⚠️ Chỉ mở sau khi đã tự điều tra hoặc hết giờ.

<details><summary>🔓 Mở phân tích</summary>

## 1. Root cause
**Self-invocation.** `@Transactional` không làm gì với bản thân method. Nó là ghi chú để *proxy* bọc quanh bean đọc và mở transaction. `importFile()` gọi `this.saveOrder()`, tức gọi thẳng object thật, đi vòng qua proxy. Không ai mở transaction, mỗi câu SQL tự commit. `INSERT` đơn đã commit xong thì `UPDATE` tồn kho mới lỗi.

## 2. Chuỗi nhân quả và bằng chứng
```text
job → proxy.importFile()            không có @Transactional → không mở TX
        → this.saveOrder()          bỏ qua proxy
            → INSERT orders         [autocommit]  ← đã vĩnh viễn
            → UPDATE stock          vi phạm check constraint → exception
        → catch, ghi WARN, đi tiếp  → đơn F-2 tồn tại, kho không trừ
```
| Bằng chứng trong log | Nói lên điều gì |
| :--- | :--- |
| API: `TX BEGIN … ROLLBACK` | cơ chế transaction hoạt động tốt; loại giả thuyết của đội |
| Job: **không có** `TX BEGIN` nào | không phải rollback lỗi, mà là chưa từng có transaction |
| `[autocommit]` cuối dòng SQL | từng câu lệnh commit riêng |
| Đối soát: `orders` có F-2, `stock` SKU-2 vẫn 1 | dữ liệu ghi một nửa |

Trong hệ Spring thật, bằng chứng tương đương: bật `logging.level.org.springframework.transaction.interceptor=TRACE` (thấy `Getting transaction for …`), hoặc in `TransactionSynchronizationManager.isActualTransactionActive()` trong method.

## 3. Xử lý
**Dọn dữ liệu trước.** Tìm đơn từ file không có bút toán giữ hàng; đối chiếu với kho: còn hàng thì giữ bù, hết thì hủy và báo khách. Chạy thử bằng `SELECT` trước khi `UPDATE`.

**Hotfix:** tạm dừng job nhập đêm, hoặc chạy nó qua API từng đơn.

**Sửa đúng:** tách phần điều phối ra bean khác, xem [lab/fixed/OrderImport.java](./lab/fixed/OrderImport.java). `OrderFileImporter` nhận `OrderService` *đã được bọc proxy*. Mỗi đơn một transaction; đơn lỗi không ảnh hưởng đơn khác.

| Cách khác | Nhận xét |
| :--- | :--- |
| `TransactionTemplate` trong `importFile()` | rõ ràng, tốt không kém; hợp khi không muốn thêm class |
| Tự tiêm chính mình (`@Lazy self`) | chạy được, khó hiểu với người đọc sau |
| `@Transactional` trên `importFile()` | **sai nghiệp vụ:** một đơn lỗi làm hỏng cả file; nếu `catch` bên trong thì dữ liệu nửa vời vẫn commit |

Kiểm chứng: chạy bản sửa, `orders = [F-1, F-3]`, mỗi đơn có `BEGIN/COMMIT` riêng, F-2 có `ROLLBACK`.

## 4. Phòng ngừa
- **Test tích hợp** cho luồng job: gây lỗi ở bước hai, assert không có dòng nào ở bước một. Unit test với mock không bao giờ bắt được lỗi này.
- **ArchUnit:** Có sẵn `ProxyRules.no_classes_should_directly_call_other_methods_declared_in_the_same_class_that_are_annotated_with(Transactional.class)`.
- **Ràng buộc nghiệp vụ:** job đối soát hằng ngày "đơn không có giữ hàng".
- Cùng họ lỗi: `@Async`, `@Cacheable`, `@Retry`, method `private`/`final`.

## 5. Kiến thức liên quan
[ARCH-02 · Bean lifecycle & proxy](../../../01-software-engineering/backend-architecture/02-bean-lifecycle-proxies/README.md) · [ARCH-03 · @Transactional pitfalls](../../../01-software-engineering/backend-architecture/03-transactional-pitfalls/README.md)
</details>
