---
id: DB-16
title: "Backup, PITR và khôi phục sau thảm họa"
domain: 01-software-engineering/database
phase: Y1Q2
kind: lesson
status: draft
prerequisites: [DB-02]
related_lessons: [DB-02, DB-09, DIST-03, AWS-04, CICD-10, OBS-10, INC-19]
related_existing: []
last_updated: 2026-12-28
---

# DB-16 · Backup, PITR và khôi phục sau thảm họa

> **TL;DR** — Không ai cần backup. Người ta cần **khôi phục được**.
> - Backup hợp lệ = đã khôi phục thử thành công. Chưa thử thì chỉ là một file có tên đẹp.
> - **RPO**: mất tối đa bao nhiêu dữ liệu. **RTO**: dừng tối đa bao lâu. Hai con số này do nghiệp vụ chọn, rồi mới chọn kỹ thuật.
> - **PITR** = một bản chép vật lý + mọi WAL sau đó. Dừng được ở bất kỳ thời điểm nào, kể cả một giây trước khi `DELETE` chạy.
> - Replica **không phải** backup: nó sao chép cả lệnh xóa nhầm.
> - Lab chạy PostgreSQL thật, cùng một bản backup: 100, 150 hoặc 7 đơn hàng, tùy điểm dừng. Thiếu **một** file WAL thì không tới được đích.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q2 |
| **Chủ đề** | Database Internals & Tuning |
| **Tiên quyết** | [DB-02](../02-wal-durability/README.md) |

**Phạm vi bắt buộc**
- RPO, RTO và cách đổi chúng thành cấu hình
- backup logic và vật lý
- WAL archiving, recovery target, timeline
- kiểm chứng backup, diễn tập khôi phục
- xóa nhầm một phần dữ liệu: cứu thế nào

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao chép thư mục dữ liệu lúc DB đang ghi mà vẫn khôi phục được? → §3.3
- Vì sao có replica rồi vẫn cần backup? → §3.1
- Khôi phục tới đúng trước lúc sự cố thì những đơn sau đó đi đâu? → §3.6

**Ý tưởng lab / demo**
- Xóa cả bảng, khôi phục từ cùng một backup với bốn điểm dừng khác nhau; làm mất một file WAL

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (60') | §1–§3.2 | E1, E2 | đổi được câu "không được mất dữ liệu" thành hai con số |
| 2 (75') | §3.3–§3.6 | E3, E4; chạy [lab/](./lab/README.md) | vẽ được dòng thời gian backup, WAL và điểm dừng |
| 3 (cuối tuần) | §4–§8 | E5–E8, rồi [INC-19](../../../03-production-troubleshooting/incident-labs/19-backup-cannot-restore/README.md) | viết được runbook khôi phục cho một DB bạn đang dùng |

**Hướng tiếp cận:** học ngược, bắt đầu từ lúc khôi phục. Với mỗi loại tai nạn, hỏi: *tôi lấy lại dữ liệu từ đâu, mất bao lâu, thiếu những gì?* Rồi mới quay lại xem cần sao lưu thế nào.

## 1. Vấn đề: tại sao phải biết cái này?

14:07, một người chạy script dọn dữ liệu thử nghiệm và quên `WHERE`. Bảng `orders` trống. Replica cũng trống sau vài chục mili giây. Có bản `pg_dump` lúc 01:00: khôi phục nó thì mất 13 tiếng đơn hàng.

Mất dữ liệu khác mọi sự cố khác ở một điểm: **sửa code không cứu được**. Service chết thì khởi động lại. Dữ liệu không còn bản sao thì hết.

Điều đáng sợ hơn là phát hiện ra *lúc đó* rằng backup hỏng từ ba tháng trước. Sự cố GitLab ngày 31/01/2017 là ví dụ công khai nổi tiếng: xóa nhầm thư mục dữ liệu trên máy chính, và khi cần tới thì nhiều cơ chế sao lưu đều không dùng được. Họ cứu lại từ một snapshot khoảng 6 tiếng tuổi, tình cờ được chụp tay cho mục đích khác.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** trò chơi điện tử. Base backup là **điểm lưu**. WAL là **đoạn phim quay lại mọi thao tác** sau điểm lưu. Khôi phục là nạp điểm lưu rồi tua phim. PITR là bấm dừng phim ngay trước lúc bạn rơi xuống vực.

```mermaid
flowchart LR
    B["Base backup<br/>100 đơn"] --> W1["WAL 03<br/>+50 đơn"] --> W2["WAL 04<br/>điểm đánh dấu · DELETE · +7 đơn"]
    B -. "immediate: 100" .-> R1((dừng))
    W2 -. "trước DELETE: 150" .-> R2((dừng))
    W2 -. "hết phim: 7" .-> R3((dừng))
```

**Chỗ ẩn dụ không còn đúng:** trong game, nạp lại là mọi thứ quay về. Ngoài đời thế giới không quay lại: khách đã nhận email, tiền đã trừ ở cổng thanh toán. Khôi phục DB xong còn phải **đối soát** với bên ngoài ([ARCH-14](../../backend-architecture/14-batch-reconciliation/README.md)).

## 3. Cơ chế bên trong

### 3.1 Sáu loại tai nạn, không có một thuốc chữa chung

| Tai nạn | Replica | Backup cùng máy | Backup nơi khác | PITR |
| :--- | :---: | :---: | :---: | :---: |
| Hỏng ổ đĩa, chết máy | ✅ nhanh nhất | ❌ | ✅ | ✅ |
| Xóa nhầm, bug ghi sai | ❌ sao chép luôn cái sai | một phần | một phần | ✅ |
| Mất cả trung tâm dữ liệu | chỉ khi ở nơi khác | ❌ | ✅ | ✅ nếu WAL ở nơi khác |
| Mã độc, tài khoản quản trị bị chiếm | ❌ | ❌ | chỉ khi **không xóa được** từ tài khoản đó | như bên trái |
| Hỏng dữ liệu âm thầm, phát hiện sau 3 tuần | ❌ | tùy thời hạn giữ | tùy thời hạn giữ | tùy thời hạn giữ |
| Nâng cấp phiên bản lỗi | ❌ | ✅ | ✅ | ✅ |

Replica phục vụ **sẵn sàng** (máy chết vẫn chạy). Backup phục vụ **quay ngược thời gian**. Cần cả hai. Có loại nằm giữa: replica trễ có chủ ý (`recovery_min_apply_delay = '1h'`), cho bạn một giờ để kịp bấm dừng.

Quy tắc **3-2-1**: 3 bản, 2 loại nơi lưu, 1 bản ở nơi khác. Ngày nay nên thêm: 1 bản **bất biến** (ví dụ S3 Object Lock) mà cả quản trị viên cũng không xóa được trong thời hạn.

### 3.2 RPO và RTO: hai con số quyết định mọi thứ

```text
    backup cuối            sự cố                      chạy lại
────────●────────────────────✖──────────────────────────●────▶
        └─── dữ liệu mất ────┘└──── thời gian dừng ──────┘
               (RPO)                    (RTO)
```

| Cách | RPO xấu nhất | RTO với DB 500 GB (ước tính) |
| :--- | :--- | :--- |
| `pg_dump` mỗi đêm | 24 giờ | nhiều giờ: nạp lại dữ liệu *và* dựng lại mọi index |
| Base backup + WAL archive, `archive_timeout = 60` | khoảng 1 phút, cộng độ trễ chép | chép 500 GB ở 200 MB/s ≈ 42 phút, cộng thời gian phát lại WAL |
| Thêm `pg_receivewal` hoặc replica không đồng bộ | thường dưới vài giây | failover sang replica: dưới vài phút |
| Replica đồng bộ | 0 cho giao dịch đã báo thành công | như trên; giá là mọi commit chờ thêm một vòng mạng |

Phép tính RTO đừng quên: `phát hiện + quyết định + chép + phát lại WAL + kiểm tra + trỏ ứng dụng sang`. Hai mục đầu thường lâu nhất và không công cụ nào rút ngắn hộ bạn.

### 3.3 Backup vật lý: vì sao chép lúc đang ghi mà vẫn đúng?

Chép 500 GB mất 40 phút, trong lúc đó các page vẫn đổi. Bản chép vì thế **không nhất quán**: đầu file là lúc 01:00, cuối file là 01:40. Tự nó không dùng được.

PostgreSQL biến nó thành dùng được bằng cách sau:

1. `pg_backup_start()`: ép một **checkpoint**, ghi lại vị trí WAL (gọi là *redo point*), và bật ghi full page image để bản chép có page bị rách vẫn sửa được.
2. Chép file. Ai ghi cứ ghi.
3. `pg_backup_stop()`: trả về `backup_label` (bắt đầu phát lại từ đâu) và vị trí kết thúc.
4. Khi khôi phục: phát lại mọi WAL từ redo point tới *ít nhất* vị trí kết thúc. Mỗi page được đưa về trạng thái đúng, bất kể lúc chép nó đang ở đâu.

Đây là cùng một cơ chế với crash recovery ở [DB-02](../02-wal-durability/README.md): *file dữ liệu có thể sai, miễn là WAL đủ để sửa*. Log trong lab ghi rõ lúc đó: `consistent recovery state reached at 0/2000120`. Trước điểm này DB chưa dùng được.

`pg_basebackup` làm hộ cả bốn bước. Quên `backup_label`, hoặc xóa nó vì "file lạ", thì PostgreSQL tưởng đây là một lần crash thường, bắt đầu từ checkpoint sai, và bạn có một DB hỏng mà không báo lỗi.

### 3.4 WAL archiving

```ini
wal_level = replica
archive_mode = on
archive_command = 'test ! -f /archive/%f && cp %p /archive/%f'
archive_timeout = 60        # tối đa 60 giây phải đổi file, kể cả khi file chưa đầy
```

- Mỗi khi một file WAL 16 MB đầy (hoặc hết `archive_timeout`), PostgreSQL chạy lệnh này. Trả về 0 nghĩa là "đã an toàn, được phép tái sử dụng file".
- Trả về khác 0: PostgreSQL **giữ lại file và thử mãi**. Archive hỏng một đêm thì `pg_wal` phình ra cho tới khi đầy đĩa và DB dừng. Đây là cách phổ biến để backup làm sập production.
- `cp` không gọi `fsync`: mất điện đúng lúc đó thì file archive có thể rỗng. Production dùng **pgBackRest**, **Barman** hoặc **WAL-G**, chúng còn nén, mã hóa, chép song song và kiểm checksum.
- `archive_timeout` nhỏ tốn chỗ: 60 giây × 16 MB có thể tới 23 GB mỗi ngày trước khi nén, dù DB gần như không ghi gì (hoàn toàn không ghi thì không đổi file).

### 3.5 Khôi phục và điểm dừng

Khôi phục = chép base backup vào thư mục trống + tạo file `recovery.signal` + chỉ chỗ lấy WAL:

```ini
restore_command = 'cp /archive/%f %p'
recovery_target_time = '2027-01-31 14:06:59+07'
recovery_target_action = 'pause'      # mặc định: dừng để bạn xem trước, chưa mở cho ghi
```

| Đích | Dùng khi |
| :--- | :--- |
| `recovery_target_time` | biết khoảng thời gian sự cố |
| `recovery_target_name` | đã gọi `pg_create_restore_point('truoc_migration')` trước việc nguy hiểm |
| `recovery_target_xid`, `_lsn` | đã dùng `pg_waldump` tìm đúng giao dịch gây lỗi |
| `recovery_target = 'immediate'` | chỉ cần bản backup, không cần WAL sau đó |
| không đặt gì | máy hỏng: lấy mọi thứ có được. Xóa nhầm thì **đừng**: nó phát lại cả lệnh xóa |

Kết quả đo trong lab, cùng một bản backup có 100 đơn:

| Đích | Số đơn | Vì sao |
| :--- | ---: | :--- |
| `immediate` | 100 | mất 50 đơn tạo sau backup |
| tên hoặc thời điểm, ngay trước `DELETE` | **150** | đủ |
| không đặt | 7 | phát lại cả `DELETE`, chỉ còn đơn tạo sau đó |
| thiếu một file WAL | không khởi động | `FATAL: recovery ended before configured recovery target was reached` |

Dòng cuối là hành vi tốt: PostgreSQL từ chối mở một DB thiếu dữ liệu mà bạn tưởng là đủ. Chú ý: nếu **không** đặt đích, thiếu file ở giữa sẽ *không* báo lỗi, nó chỉ dừng sớm và mở ra. Vì vậy luôn đặt đích, và luôn đếm lại.

**Timeline:** sau khi khôi phục và mở cho ghi, DB rẽ sang một nhánh lịch sử mới (log: `selected new timeline ID: 2`), tên file WAL đổi 8 ký tự đầu. Nhờ vậy WAL mới không đè lên WAL của nhánh cũ, và bạn còn khôi phục lại lần nữa được nếu chọn sai điểm dừng.

### 3.6 Xóa nhầm một bảng: đừng quay ngược cả DB

Quay cả DB về 14:06 thì mất mọi thứ đã xảy ra từ đó tới lúc bạn khôi phục xong. Cách thường dùng:

1. **Chặn ghi** vào phần bị ảnh hưởng. Không tắt hẳn nếu không cần.
2. Khôi phục PITR ra một **server phụ**.
3. Chép riêng các dòng bị mất về: `COPY (SELECT … ) TO` rồi `INSERT … ON CONFLICT DO NOTHING`.
4. Kiểm tra quan hệ: dòng con, sequence, số tổng hợp, dữ liệu đã gửi sang hệ khác.

RTO của phần còn lại gần như bằng 0. Bản khôi phục ở server phụ còn dùng để so sánh trước khi chép.

### 3.7 Logic hay vật lý?

| | Logic (`pg_dump`) | Vật lý (base backup + WAL) |
| :--- | :--- | :--- |
| Đơn vị | bảng, schema, DB | cả cluster |
| Khôi phục một bảng | dễ | phải dựng cả cluster ở chỗ khác |
| Sang phiên bản lớn khác, sang kiến trúc CPU khác | được | không |
| Dừng ở thời điểm bất kỳ | không | được |
| DB lớn | chậm hai chiều; giữ snapshot lâu, cản VACUUM ([DB-09](../09-vacuum-bloat/README.md)) | nhanh; PostgreSQL 17 có backup tăng dần |
| Mang theo user, quyền | không: cần `pg_dumpall --globals-only` | có |

Hệ quan trọng thường có cả hai: vật lý để cứu nhanh, logic hằng tuần để có bản độc lập với định dạng file.

## 4. Code minh họa

Khôi phục thử tự động, chạy hằng đêm trên một máy khác:

```bash
#!/usr/bin/env bash
set -euo pipefail
target=/restore/$(date +%F); port=5499
pgbackrest --stanza=shop --pg1-path="$target" \
  --type=time --target="$(date -d '10 minutes ago' '+%F %T%z')" --target-action=promote restore
pg_ctl -D "$target" -o "-p $port -c archive_mode=off" -w -t 3600 start

newest=$(psql -p $port -d shop -Atc "SELECT extract(epoch FROM now() - max(created_at))::int FROM orders")
rows=$(psql -p $port -d shop -Atc "SELECT count(*) FROM orders")
pg_ctl -D "$target" -m fast stop

(( newest < 1800 && rows > 1000000 )) || { echo "RESTORE TEST FAILED newest=${newest}s rows=$rows"; exit 1; }
echo "restore_test_success $(date +%s)" > /metrics/restore.prom
```

> ⚠️ Script này chưa chạy kiểm chứng (cần pgBackRest). Phần đã chạy thật nằm ở [lab/](./lab/README.md).

`archive_mode=off` rất quan trọng: bản khôi phục mang theo `archive_command` của production. Không tắt, nó ghi WAL của mình vào kho của production.

### 4.1 Legacy corner

Hệ dùng Oracle có đúng các khái niệm này dưới tên khác: RMAN, archived redo log, `SCN`, `FLASHBACK TABLE … TO BEFORE DROP`. Trước khi chạy script sửa dữ liệu tay trên production, chụp phần sắp đụng tới: `CREATE TABLE orders_bak_20270131 AS SELECT * FROM orders WHERE …`. Rẻ nhất, và là thứ hay cứu người nhất. Nhớ hẹn ngày xóa bảng đó, vì nó cũng chứa dữ liệu khách hàng.

## 5. Quan sát & đo đạc

- `SELECT archived_count, failed_count, last_archived_time, last_failed_wal FROM pg_stat_archiver;` Cảnh báo khi `now() - last_archived_time` vượt RPO.
- Dung lượng `pg_wal`: tăng đều nghĩa là archive hoặc replication slot đang kẹt.
- **Tuổi của lần khôi phục thử thành công gần nhất.** Đây là chỉ số quan trọng nhất và ít ai có.
- Kích thước backup so với hôm qua: lệch hơn 20% thì hỏi.
- `pg_verifybackup` kiểm checksum từng file với manifest. Nó nói file còn nguyên, không nói dữ liệu đúng.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Chỉ `pg_dump` | đơn giản | RPO 24 giờ, khôi phục chậm | DB nhỏ, dữ liệu dựng lại được |
| PITR tự vận hành | kiểm soát, rẻ | phải có người diễn tập | có người hiểu, dữ liệu buộc ở nội bộ |
| Dịch vụ quản lý (RDS) | PITR bật sẵn, tối đa 35 ngày | khôi phục luôn ra **instance mới** ([AWS-04](../../../02-devops-and-cloud/aws-cloud/04-rds/README.md)) | mặc định tốt cho phần lớn đội |
| Snapshot ổ đĩa | nhanh | phải là snapshot nguyên tử của *mọi* ổ | kèm WAL, không thay WAL |

**Không cần PITR** cho dữ liệu dựng lại được từ nguồn khác: cache, index tìm kiếm, read model. Với chúng, đo thời gian dựng lại; đó chính là RTO.

## 7. Cạm bẫy production

1. **"Backup OK" nhưng file rỗng** — phát hiện lúc cần → script chỉ xem mã thoát của lệnh cuối trong pipe → `set -o pipefail`, kiểm nội dung, khôi phục thử ([INC-19](../../../03-production-troubleshooting/incident-labs/19-backup-cannot-restore/README.md)).
2. **Archive hỏng làm đầy đĩa** — DB dừng lúc nửa đêm → `archive_command` lỗi, WAL bị giữ lại → cảnh báo theo `pg_stat_archiver` và dung lượng `pg_wal`.
3. **Backup chung tài khoản với production** — một tài khoản bị chiếm, mất cả hai → tài khoản riêng, chỉ ghi thêm, có Object Lock.
4. **Khôi phục đè lên hiện trường** — chọn sai điểm dừng, không làm lại được → luôn khôi phục ra chỗ khác, giữ nguyên DB hỏng.
5. **Có backup, không có khóa giải mã** — khóa nằm trong chính DB hoặc máy vừa mất → cất khóa và cấu hình riêng, diễn tập từ máy trắng.
6. **Dữ liệu đã xóa theo yêu cầu khách hàng sống lại** sau khi khôi phục → giữ danh sách yêu cầu xóa ở nơi khác, chạy lại sau mỗi lần khôi phục.

## 8. Liên hệ thực tế công việc

Tuần này hỏi người vận hành ba câu: *Lần khôi phục thử gần nhất là khi nào? Mất bao lâu? Ai khác ngoài anh/chị làm được?* Nếu câu đầu là "chưa bao giờ", bạn vừa tìm được việc có giá trị nhất quý này. Bắt đầu bằng một lần khôi phục ra máy phụ và ghi lại từng bước: đó là runbook.

## 9. Self-check — Explain-back

1. RPO và RTO khác nhau thế nào? Cho ví dụ hệ cần RPO nhỏ nhưng RTO lớn cũng được.
2. Vì sao có replica rồi vẫn cần backup?
3. Chép file lúc DB đang ghi: vì sao kết quả vẫn dùng được, và cần thêm điều kiện gì?
4. Có người xóa nhầm một bảng. Vì sao không nên quay ngược cả DB?
5. Làm sao biết backup đêm qua dùng được?

## 10. Cheatsheet 1 trang

- Backup chưa khôi phục thử = chưa có backup.
- RPO → tần suất và WAL. RTO → tốc độ chép + phát lại + con người.
- PITR = base backup + *mọi* WAL liên tục. Thiếu một file là đứt.
- Luôn đặt recovery target; không đặt thì phát lại cả tai nạn.
- Khôi phục ra chỗ khác, `archive_mode=off`, giữ hiện trường.
- Trước việc nguy hiểm: `pg_create_restore_point()`.
- 3-2-1 + một bản không xóa được.

## 11. Tài liệu tham khảo

- PostgreSQL docs: [Continuous Archiving and PITR](https://www.postgresql.org/docs/17/continuous-archiving.html), [Recovery Target](https://www.postgresql.org/docs/17/runtime-config-wal.html#RUNTIME-CONFIG-WAL-RECOVERY-TARGET), [pg_basebackup](https://www.postgresql.org/docs/17/app-pgbasebackup.html), [pg_verifybackup](https://www.postgresql.org/docs/17/app-pgverifybackup.html).
- [Postmortem of database outage of January 31](https://about.gitlab.com/blog/postmortem-of-database-outage-of-january-31/) — GitLab.
- [pgBackRest User Guide](https://pgbackrest.org/user-guide.html).
- Google SRE Book, chương [Data Integrity](https://sre.google/sre-book/data-integrity/): "không ai muốn backup, người ta muốn restore".

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
