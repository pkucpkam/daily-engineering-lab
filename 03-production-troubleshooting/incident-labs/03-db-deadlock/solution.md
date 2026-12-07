# INC-03 · Phân tích & Đáp án — Deadlock trong database

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 30 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Wait-for graph (từ log 14:02:11)

```mermaid
flowchart LR
    A["P23124 · API cancelOrder<br/>đã giữ: order_line(id) — tx 1253"] -- "chờ ShareLock tx 1249<br/>UPDATE inventory WHERE sku" --> B
    B["P19968 · restock-job<br/>đã giữ: inventory(sku) — tx 1249"] -- "chờ ShareLock tx 1253<br/>UPDATE order_line WHERE sku" --> A
```

"ShareLock on transaction X" = chờ transaction X kết thúc vì X đang giữ khóa dòng cần sửa ([DB-12](../../../01-software-engineering/database/12-row-locks-skip-locked/README.md): hàng đợi khóa dòng). Sau `deadlock_timeout` (1s), PG kiểm tra chu trình, hủy một bên bằng `40P01`.

## 2. Giả thuyết & kiểm chứng

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | DB quá tải | CPU 6% | Loại |
| H2 | Khóa bảng / DDL | Log chỉ có `ShareLock on transaction` (khóa dòng), không có `AccessExclusiveLock` | Loại |
| H3 | Hai luồng ghi cùng tập dòng theo thứ tự ngược nhau | Log: một bên chờ `inventory`, bên kia chờ `order_line`; code: `cancel` = order_line→inventory, `restock` = inventory→order_line | **Root cause** |
| H4 | Thiếu index làm UPDATE khóa nhiều dòng | Có index `order_line(sku)`; nhưng `restock` *cố ý* khóa mọi dòng của SKU → mở rộng vùng va chạm | Yếu tố khuếch đại |

## 3. Root cause & causal chain

```text
v4.1: cancelOrder trả hàng giữ chỗ trong cùng tx → thứ tự order_line → inventory
restock-job (có từ trước):                             thứ tự inventory → order_line(*sku)
  └─► cùng SKU, chạy chồng nhau → chu trình chờ → 40P01
        ├─► bình thường: job 2 phút/lần, hủy đơn rải trên hàng nghìn SKU → hiếm khi chạm nhau
        └─► 14:00: flash sale 4 SKU + job chạy liên tục 2 worker → va chạm liên tục
              └─► mỗi deadlock: 2 tx kẹt ≥ deadlock_timeout (1s), hàng chờ phía sau cũng đứng
                    └─► thông lượng 300 → 40 tx/s, p99 5s; 1 bên bị hủy → 500
                          └─► retry giữ nguyên thứ tự → deadlock lại → thêm 1s/lần → chậm hơn
```

**Lab:**

| Chế độ | ops/s | 40P01 | lỗi cuối cùng | p99 |
| :--- | ---: | ---: | ---: | ---: |
| buggy, không retry | 42,8 | 14 | 14 | 5.051ms |
| buggy, retry 3 | 17,2 | 21 | 2 | 13.120ms |
| **fixed** (cùng thứ tự) | **13.086** | **0** | 0 | **3ms** |

Chênh ~300× không phải do "deadlock" thuần mà do mỗi deadlock **giữ hàng chờ** suốt `deadlock_timeout` trên dữ liệu nóng.

## 4. Fix

**Hotfix:** tạm dừng chế độ "liên tục" của `restock-job` (quay về 2 phút/lần) hoặc cho job bỏ qua SKU đang flash sale; retry 40P01 **có** jitter cho API chỉ như lưới an toàn.

**Proper fix — một thứ tự khóa toàn cục: cha (`inventory`) trước, con (`order_line`) theo `id`:**

```java
// cancelOrderFixed
UPDATE inventory  SET reserved = reserved - 1 WHERE sku = ?;   // 1. cha
UPDATE order_line SET status = 'CANCELLED' WHERE id = ?;       // 2. con
// restockFixed
UPDATE inventory  SET on_hand = on_hand + 10 WHERE sku = ?;    // 1. cha
SELECT id FROM order_line WHERE sku = ? ORDER BY id FOR UPDATE; // 2. con, theo id
UPDATE order_line SET status = 'READY_TO_SHIP' WHERE sku = ? AND status <> 'SHIPPED';
```

Khóa dòng `inventory` đóng vai trò "mutex theo SKU" — mọi thao tác trên cùng SKU được tuần tự hóa ở một điểm, không còn chu trình.

**Cách khác:** `SELECT ... FROM inventory WHERE sku = ? FOR UPDATE` ở đầu mọi transaction đụng tới SKU; advisory lock theo SKU ([DB-13](../../../01-software-engineering/database/13-advisory-locks-contention/README.md)); tách `restock` thành transaction nhỏ theo từng dòng đơn (giảm vùng va chạm, đổi lại không nguyên tử theo SKU).

## 5. Prevention

- **Quy ước thứ tự khóa** ghi vào tài liệu kiến trúc (bảng cha trước bảng con; trong bảng theo khóa chính tăng dần) và vào checklist review cho mọi transaction ghi ≥ 2 bảng.
- **Test đồng thời** cho các cặp nghiệp vụ ghi cùng bảng (như `DeadlockIncidentTest`) chạy trong CI.
- **Alert:** `rate(pg_stat_database_deadlocks[5m]) > 0`; đếm log `still waiting for` (`log_lock_waits = on`).
- `lock_timeout` hợp lý cho API ([DB-15](../../../01-software-engineering/database/15-timeout-chain/README.md)) để không treo lâu sau khóa.
- Retry 40P01/40001 tập trung một chỗ, có backoff + jitter + giới hạn — nhưng coi retry là lưới, không phải cách sửa.

## 6. Bài học hệ thống

- Deadlock là lỗi **thiết kế thứ tự khóa**, không phải lỗi "xui". Nó luôn tiềm ẩn; tải dồn vào ít dòng dữ liệu (flash sale) chỉ làm lộ ra.
- Chi phí thật của deadlock trên dữ liệu nóng là `deadlock_timeout` × hàng chờ, không chỉ một transaction bị hủy.
- Retry không sửa nguyên nhân có thể làm sự cố nặng hơn.
- Lý thuyết: [DB-12](../../../01-software-engineering/database/12-row-locks-skip-locked/README.md) (row lock, `LockOrderingSolutionTest`), [DB-13](../../../01-software-engineering/database/13-advisory-locks-contention/README.md), [CONC-09](../../../01-software-engineering/concurrency/09-deadlock-livelock-starvation/README.md).

</details>
