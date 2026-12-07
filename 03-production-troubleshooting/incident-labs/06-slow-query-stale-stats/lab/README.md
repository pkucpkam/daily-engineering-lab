# INC-06 · Lab — Query chậm đột ngột do statistics cũ / plan đổi

> 1 triệu đơn; thống kê chụp khi 40% `PENDING`; `autovacuum_enabled = false`; batch đổi 399.500 dòng → còn 500 đơn mới nhất `PENDING`. EmbeddedPostgres PG 14.15 + `pg_stat_statements`, offline.

## Cấu trúc

```text
lab/
├── pom.xml
├── scripts/trigger.ps1 | trigger.sh
├── src/main/java/lab/incident/stats/StaleStatsApp.java       # setup, runDashboard, explain, evidence; --mode=stale|analyze|partial-index
└── src/test/java/lab/incident/stats/StaleStatsIncidentTest.java   # 2 test
```

## Chạy

```powershell
mvn -o -B verify
mvn -o -B -q exec:java "-Dexec.args=--mode=stale --evidence=target/pg-diagnostics.txt"
mvn -o -B -q exec:java "-Dexec.args=--mode=analyze"
mvn -o -B -q exec:java "-Dexec.args=--mode=partial-index"
```

## Số tham khảo của người soạn

`i5-11400H / Windows 11 / JDK 21.0.10 / PG 14.15`, 2026-12-07 — `Tests run: 2, Failures: 0`.

| Chế độ | Plan | Mean 50 lần | Buffers |
| :--- | :--- | ---: | ---: |
| stale | Index Scan `shipment_created_at_idx` + Filter (`Rows Removed by Filter: 998822`) | 310,42 ms | 223.797 |
| analyze | Index Scan `shipment_status_idx` → top-N heapsort | 0,37 ms | 36 |
| partial-index | Index Scan `shipment_pending_created_idx` | 0,24 ms | 6 |

> 💡 Quá trình soạn: hai hình dạng truy vấn đầu tiên thử (JOIN với ước lượng 1 dòng → Nested Loop/Hash Join) chỉ chậm 1,2–1,7× trong bộ nhớ — planner PG khá "chịu lỗi" với join. Kiểu `WHERE <hiếm> ORDER BY <cột khác> LIMIT n` + dữ liệu khớp nằm cuối index mới cho chênh lệch hàng nghìn lần ổn định. Trên production với dữ liệu không nằm hết trong RAM, plan Nested Loop sai cũng có thể chậm hàng trăm lần vì I/O ngẫu nhiên — chưa kiểm chứng trong lab này.

## Biến thể

- Giữ `PENDING` rải đều (không phải đơn mới nhất): plan sai còn chậm bao nhiêu? (gợi ý: tương quan)
- Thay partial index bằng composite `(status, created_at)` — plan và buffers?
- Bật lại autovacuum với `autovacuum_naptime = 5s` và chờ — auto-analyze có tự sửa không? Bao lâu?
