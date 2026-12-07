# INC-03 · Lab — Deadlock trong database

> Tái hiện `fulfillment-service`: API hủy đơn và job nhập kho ghi `order_line` + `inventory` theo thứ tự ngược nhau. EmbeddedPostgres (PG 14.15, `deadlock_timeout = 1s`), offline.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh
├── src/main/java/lab/incident/deadlock/FulfillmentApp.java   # cancelOrder/restock (v4.1) và bản *Fixed
└── src/test/java/lab/incident/deadlock/DeadlockIncidentTest.java  # 2 test
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy"
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy --retries=3"
mvn -o -B -q exec:java "-Dexec.args=--mode=fixed"
```

8 thread API + 2 thread job, 4 SKU × 5 dòng đơn, 10 giây. In lỗi deadlock đầu tiên (DETAIL giống log server).

## Số tham khảo của người soạn

`i5-11400H / Windows 11 / JDK 21.0.10 / PG 14.15`, 2026-12-07 — `Tests run: 2, Failures: 0`.

| Chế độ | ops/s | 40P01 | p99 |
| :--- | ---: | ---: | ---: |
| buggy | 42,8 | 14 | 5.051ms |
| buggy + retry 3 | 17,2 | 21 | 13.120ms |
| fixed | 13.086,5 | 0 | 3ms |

(Kết quả `buggy` dao động giữa các lần chạy: một lần khác đo 12,1 ops/s, 16 deadlock.)

## Biến thể

- Đặt `deadlock_timeout = 100ms` (sửa `main`) — thông lượng `buggy` thay đổi thế nào? Vì sao không nên hạ quá thấp ở production?
- Tăng SKU từ 4 lên 400 — tần suất deadlock?
- Chỉ đổi `cancelOrder` sang thứ tự mới, giữ `restock` cũ — còn deadlock không?
