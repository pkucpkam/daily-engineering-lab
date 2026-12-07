# INC-01 · Phân tích & Đáp án — N+1 query gây latency spike

> ⚠️ **Chỉ mở sau khi bạn đã tự điều tra xong hoặc hết timebox 30 phút.**

<details><summary>🔓 Mở phân tích Root Cause, Causal Chain, Fix & Prevention</summary>

## 1. Giả thuyết & kiểm chứng

| # | Giả thuyết | Kiểm chứng | Kết luận |
| :--- | :--- | :--- | :--- |
| H1 | Một câu SQL mới chậm (thiếu index) | Slow query log trống; `mean exec` câu chậm nhất giảm còn `0,04ms` | Loại |
| H2 | DB quá tải | CPU DB `22 → 27%`, transactions/s không đổi | Loại |
| H3 | Nâng Spring Boot/JDBC (`OPS-77`) làm chậm | Lab tái hiện trên cùng phiên bản thư viện, chỉ khác code endpoint → vẫn chậm | Loại (không phải nguyên nhân) |
| H4 | Mỗi request phát nhiều câu SQL hơn | Statements/s `×47`; log 1 request: **51 câu** (1 câu danh sách + 50 câu `customer where id=?`) | **Root cause** |
| H5 | Mạng app–DB chậm hơn (`OPS-80`, khác AZ) | RTT ~1ms; lab: cùng code, `rttMs=0` → p50 `8,4ms`, `rttMs=1` → `60,8ms` | **Yếu tố khuếch đại** |

## 2. Root cause

`FEAT-902` thêm cột "Khách hàng"/"Hạng" vào danh sách đơn. Code ánh xạ entity → DTO gọi `o.getCustomer().getName()` trên quan hệ `@ManyToOne(fetch = LAZY)`. Câu HQL `from PurchaseOrder` không lấy kèm `customer`, nên mỗi lần chạm vào proxy chưa khởi tạo, Hibernate phát **một** câu `select ... from customer where id=?` → **N+1 = 51 câu** cho trang 50 dòng (50 khách hàng khác nhau; nếu trùng khách, Hibernate dùng lại entity trong persistence context nên có thể ít hơn).

> `FetchType.EAGER` **không** chữa được: với HQL/JPQL, Hibernate vẫn tải quan hệ EAGER bằng các câu select phụ sau câu chính (vẫn N+1), chỉ là xảy ra ngay cả ở những màn hình không cần.

## 3. Causal chain

```text
FEAT-902: DTO danh sách đọc o.getCustomer().getName()/getTier()
  └─► customer là LAZY proxy, HQL không JOIN FETCH
        └─► mỗi dòng 1 câu SELECT customer → 1 + 50 = 51 round-trip/request
              ├─► mỗi câu rất nhanh (0,04ms exec) → slow query log (≥200ms) không thấy
              ├─► staging: app & DB cùng VM, RTT≈0 → 51 × 0 ≈ 0 → load test PASS
              └─► prod sau OPS-80: khác AZ, RTT≈1ms → +50ms/request
                    └─► connection bị giữ ~60ms thay vì ~10ms
                          └─► Little's Law mỗi pod (3 pod, ~138 req/s): 138 × 0,06s ≈ 8,3 connection, sát pool 10
                                (trước đó 138 × 0,011s ≈ 1,5)
                                └─► connections_pending tăng → p99 140ms
```

## 4. Bằng chứng định lượng (lab)

| Cấu hình | SQL/request | p50 | p99 |
| :--- | ---: | ---: | ---: |
| buggy, RTT 0 (staging) | 51 | 8,4ms | 21,1ms |
| fixed, RTT 0 | 1 | 8,3ms | 26,5ms |
| **buggy, RTT 1ms (prod)** | **51** | **60,8ms** | 66,2ms |
| **fixed, RTT 1ms** | **1** | **9,1ms** | 12,7ms |

`60,8 − 9,1 ≈ 51,7ms` ≈ `50 round-trip × ~1ms` — khớp mô hình.

## 5. Fix

**Hotfix (vài giờ):** đổi câu truy vấn của endpoint sang JOIN + DTO projection (đã có trong lab — `listOrdersFixed`):

```java
select new ...OrderRow(o.id, c.name, c.tier, o.total, o.status)
from PurchaseOrder o join o.customer c order by o.id desc
```

**Các lựa chọn khác và đánh đổi:**

| Cách | SQL/request | Ghi chú |
| :--- | ---: | :--- |
| DTO projection + `join` (chọn) | 1 | Chỉ lấy cột cần; không tải entity → không dirty checking; tốt nhất cho màn hình chỉ đọc |
| `join fetch o.customer` | 1 | Vẫn dùng entity; **cẩn thận** `join fetch` collection (`@OneToMany`) + phân trang → Hibernate phân trang trong bộ nhớ (`HHH90003004`) |
| `@BatchSize(size = 50)` / `hibernate.default_batch_fetch_size` | 2 | Sửa toàn cục, ít đụng code; vẫn 2 round-trip; tốt làm lưới an toàn |
| `@EntityGraph(attributePaths = "customer")` (Spring Data) | 1 | Khai báo theo method repository |
| Đổi sang `EAGER` | vẫn 51 | **Sai** — xem mục 2 |

**Proper fix:** đặt `hibernate.default_batch_fetch_size=50` làm lưới an toàn cho toàn app; quy ước màn hình danh sách dùng DTO projection; review mọi DTO mapper truy cập quan hệ LAZY.

## 6. Prevention

- **Test đếm query:** assert số câu SQL cho mỗi endpoint quan trọng (lab: `NPlusOneIncidentTest` dùng `Statistics.getPrepareStatementCount()`; ngoài Hibernate có thể dùng `datasource-proxy` / `QuickPerf @ExpectSelect(1)`). Test này fail ngay ở PR của FEAT-902.
- **Staging giống prod về mạng:** chạy load test với độ trễ mạng thật (app và DB khác AZ, hoặc `tc netem` thêm 1ms) — "PASS ở staging" với RTT≈0 che mọi lỗi kiểu chatty.
- **Metric:** `pg_stat_statements` — alert khi `calls/s` của một `queryid` tăng ×10 sau deploy; tỉ lệ statements/transaction; APM (span count per request).
- **Bật `hibernate.generate_statistics` + log `Session Metrics`** ở staging để thấy số câu mỗi session.
- `spring.jpa.open-in-view=false` để lazy loading ngoài transaction ném lỗi thay vì âm thầm phát query ở tầng view.

## 7. Bài học hệ thống

- "Query nhanh" không có nghĩa "endpoint nhanh": chi phí là **số round-trip × RTT**, không chỉ thời gian thực thi.
- Slow query log và dashboard theo từng câu SQL **mù** với N+1; phải đo theo **request** (số câu/request).
- Một thay đổi hạ tầng vô hại (`OPS-80`) có thể biến một lỗi tiềm ẩn thành sự cố — điều tra cả "thay đổi làm lỗi lộ ra", không chỉ "thay đổi tạo ra lỗi".
- Lý thuyết: [n-plus-1-query-problem.md](../../../01-software-engineering/notes/n-plus-1-query-problem.md), [DB-06 EXPLAIN ANALYZE](../../../01-software-engineering/database/06-explain-analyze-planner/README.md), [DB-14 pool sizing](../../../01-software-engineering/database/14-connection-pool-sizing/README.md) (Little's Law).

</details>
