# INC-04 · Phân tích & Đáp án — Lost update do race condition

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 25 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Timeline 2 transaction

```text
t   T_A (buyer 1)                          T_B (buyer 2)
1   SELECT stock → 48
2                                          SELECT stock → 48
3   validatePromotion (~3ms)               validatePromotion (~3ms)
4   UPDATE product SET stock = 47  (khóa dòng)
5                                          UPDATE product SET stock = 47  ← chờ khóa của T_A
6   INSERT sale_order; COMMIT  (nhả khóa)
7                                          (được chạy) ghi 47 — đè lên 47 của T_A; INSERT; COMMIT
→ 2 đơn, tồn kho giảm 1. Cả hai đều "thấy" còn hàng.
```

Với 100 transaction: chỉ có 4 giá trị `stock_seen` khác nhau (50, 49, 48, 47) → tồn kho giảm đúng 3 (50 → 47); mọi transaction đều qua kiểm tra `stock > 0`.

## 2. Root cause

**Read-modify-write không nguyên tử** ở `READ COMMITTED`: điều kiện (`stock > 0`) và giá trị ghi (`stock − 1`) tính từ một snapshot cũ ở app, ghi lại giá trị **tuyệt đối**. PostgreSQL `READ COMMITTED` không chặn lost update theo mẫu này (`UPDATE ... SET stock = 47` không có gì để đánh giá lại).

**Vì sao không ai thấy:** không có exception nào — DB làm đúng những gì được yêu cầu. Test tích hợp chạy tuần tự. Log chỉ có `201`.

## 3. So sánh cách sửa (lab, 100 người mua, tồn 50)

| Cách | Đơn | Tồn cuối | Retry | Thời gian | Nhận xét |
| :--- | ---: | ---: | ---: | ---: | :--- |
| v2.3 (đọc → tính → ghi) | **100** | **47** | 0 | 343ms | ❌ bán vượt 50 |
| **Atomic UPDATE** `SET stock = stock - 1 WHERE sku = ? AND stock >= 1 RETURNING stock` | 50 | 0 | 0 | 245ms | ✅ nhanh nhất; khóa dòng chỉ trong 1 câu |
| `SELECT ... FOR UPDATE` | 50 | 0 | 0 | 332ms | ✅ nhưng giữ khóa trong lúc gọi `promotionClient` → tuần tự hóa cả lời gọi ngoài |
| Optimistic `@Version` + retry | 50 | 0 | **873** | 458ms | ✅ nhưng retry bùng nổ khi 100 người tranh 1 dòng |

**Chọn cho flash sale: atomic UPDATE** — điều kiện và trừ trong một câu, DB tự đánh giá lại `stock >= 1` trên phiên bản mới nhất sau khi chờ khóa (EvalPlanQual). `validatePromotion` làm **trước**, ngoài phần ghi. Thêm `CHECK (stock >= 0)` làm lưới an toàn cho các câu cập nhật tương đối. Optimistic hợp với dữ liệu ít tranh chấp (sửa hồ sơ), không hợp với một dòng "nóng" ([CD-01](../../../01-software-engineering/concept-decisions/isolation-level-choice.md): 913 vs 11.667 tx/s).

```java
int updated = jdbc.update(
    "UPDATE product SET stock = stock - 1 WHERE sku = ? AND stock >= 1", sku);
if (updated == 0) throw new SoldOutException();
// JPA: @Modifying @Query("update Product p set p.stock = p.stock - 1 where p.sku = :sku and p.stock >= 1")
```

## 4. Xử lý hậu quả

- Xác định 50 đơn vượt: theo `created_at` (hoặc `id`), 50 đơn đầu tiên giữ, 50 đơn sau → hủy + hoàn tiền + voucher xin lỗi; liên lạc chủ động trước khi khách phát hiện.
- Sửa `product.stock` về đúng thực tế (0) sau khi hủy.
- Rà các flash sale trước bằng cùng truy vấn `stock_seen` / so `count(sale_order)` với tồn kho thực xuất.

## 5. Prevention

- **Quy ước code:** cập nhật số lượng/số dư luôn bằng câu SQL tương đối có điều kiện (`SET x = x - ? WHERE x >= ?`); cấm mẫu `entity.setX(entity.getX() - n)` cho cột "đếm" (review checklist, ArchUnit/PMD rule tùy chỉnh).
- **Ràng buộc DB:** `CHECK (stock >= 0)` — lưới an toàn cho các câu cập nhật **tương đối** (ví dụ ai đó quên `AND stock >= 1`). Lưu ý: nó **không** bắt được lost update kiểu ghi tuyệt đối của v2.3 (giá trị ghi luôn ≥ 46 — xem biến thể trong `lab/README.md`); chỉ cách sửa ở mục 3 mới chặn được.
- **Test đồng thời** cho mọi thao tác trừ tài nguyên (như `LostUpdateIncidentTest`: 100 thread + `CountDownLatch`).
- **Đối soát tự động** sau mỗi sale: `count(order) + stock = tồn kho mở bán`; alert khi lệch.
- Dữ liệu rất nóng (hàng chục nghìn người/giây): giữ tồn kho trong Redis (`DECR` nguyên tử) hoặc hàng đợi đặt chỗ, ghi DB bất đồng bộ — ngoài phạm vi lab.

## 6. Bài học hệ thống

- Lỗi race không có exception: chỉ đối soát nghiệp vụ mới phát hiện. Hãy thiết kế **bất biến có thể kiểm tra** (`orders + stock = initial`).
- `@Transactional` không có nghĩa "an toàn đồng thời"; mức mặc định `READ COMMITTED` cho phép lost update.
- Test tuần tự không chứng minh gì về hành vi đồng thời.
- Lý thuyết: [DB-10](../../../01-software-engineering/database/10-isolation-levels-anomalies/README.md), [DB-12](../../../01-software-engineering/database/12-row-locks-skip-locked/README.md), [CD-01](../../../01-software-engineering/concept-decisions/isolation-level-choice.md), [pessimistic-vs-optimistic-lock.md](../../../01-software-engineering/concept-decisions/pessimistic-vs-optimistic-lock.md).

</details>
