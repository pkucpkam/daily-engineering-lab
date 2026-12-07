# INC-04 · Lab — Lost update do race condition

> 100 thread mua cùng lúc (`CountDownLatch` "mở bán"), tồn kho 50, PostgreSQL 14.15 embedded ở `READ COMMITTED`. Offline.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh
├── src/main/java/lab/incident/lostupdate/FlashSaleApp.java   # 4 chế độ: BUGGY (v2.3), ATOMIC, FOR_UPDATE, OPTIMISTIC
└── src/test/java/lab/incident/lostupdate/LostUpdateIncidentTest.java   # 2 test
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java                                # cả 4 chế độ
mvn -o -B -q exec:java "-Dexec.args=--mode=buggy"     # buggy | atomic | for_update | optimistic
```

`validatePromotion()` mô phỏng lời gọi service khác ~3ms giữa đọc và ghi (spin-wait để chính xác trên Windows).

## Số tham khảo của người soạn

`i5-11400H / Windows 11 / JDK 21.0.10 / PG 14.15`, 2026-12-07 — `Tests run: 2, Failures: 0`.

| Chế độ | Đơn | Tồn cuối | Retry | Thời gian |
| :--- | ---: | ---: | ---: | ---: |
| BUGGY | 100 | 47 | 0 | 343ms |
| ATOMIC | 50 | 0 | 0 | 245ms |
| FOR_UPDATE | 50 | 0 | 0 | 332ms |
| OPTIMISTIC | 50 | 0 | 873 | 458ms |

Nhóm `stock_seen` của BUGGY: 50 → 6 đơn, 49 → 27, 48 → 40, 47 → 27 (số cụ thể thay đổi mỗi lần chạy).

## Biến thể

- Bỏ `validatePromotion()` khỏi BUGGY — còn bán vượt không? (cửa sổ race nhỏ hơn nhưng vẫn còn)
- Chạy BUGGY ở `REPEATABLE READ` (`c.setTransactionIsolation(...)`) — kết quả? lỗi gì? cần thêm gì?
- Thêm `CHECK (stock >= 0)` vào schema rồi chạy BUGGY — có chặn được bán vượt không? Vì sao không? (gợi ý: giá trị ghi luôn ≥ 46)
