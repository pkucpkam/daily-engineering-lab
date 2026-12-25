# DIST-11 · Lab — Giết app giữa chừng

> **Mục tiêu:** đếm sự kiện ma, đơn câm và tin trùng của ba cách.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần PostgreSQL và cụm Kafka của [DIST-08](../../08-kafka-architecture/lab/README.md).

## 1. Schema
Bảng `orders(id uuid primary key, created_at timestamptz default now())` và bảng `outbox` ở [README §3.2](../README.md).

## 2. Khung chương trình
Dự án Maven: `postgresql`, `kafka-clients`. Điểm crash chọn bằng tham số, xác suất 1%.
```java
static void maybeCrash(String point) {
    if (point.equals(CRASH_POINT) && ThreadLocalRandom.current().nextInt(100) == 0) Runtime.getRuntime().halt(1);
}

static void sendInsideTransaction(Connection db, Producer<String, String> kafka, String id) throws Exception {
    insertOrder(db, id);
    kafka.send(new ProducerRecord<>("orders", id, id)).get();
    maybeCrash("before-commit");
    db.commit();
}

static void sendAfterCommit(Connection db, Producer<String, String> kafka, String id) throws Exception {
    insertOrder(db, id);
    db.commit();
    maybeCrash("after-commit");
    kafka.send(new ProducerRecord<>("orders", id, id)).get();
}

static void viaOutbox(Connection db, String id) throws Exception {
    insertOrder(db, id);
    insertOutbox(db, id);
    maybeCrash("before-commit");
    db.commit();
    maybeCrash("after-commit");
}

static void relayOnce(Connection db, Producer<String, String> kafka) throws Exception {
    List<String> ids = selectUnsentForUpdateSkipLocked(db, 100);
    for (Future<RecordMetadata> ack : ids.stream().map(id -> kafka.send(new ProducerRecord<>("orders", id, id))).toList()) ack.get();
    maybeCrash("after-ack");
    markSent(db, ids);
    db.commit();
}
```
Tự viết các hàm JDBC còn thiếu: đó là phần đáng luyện. Bọc trong vòng lặp shell để tự khởi động lại tới khi tạo đủ 2.000 đơn.

## 3. Đếm
Đọc hết topic ra file `kafka.txt`, xuất `SELECT id FROM orders` ra `db.txt`.
```bash
sort -u kafka.txt > k.txt; sort db.txt > d.txt
comm -23 k.txt d.txt | wc -l        # sự kiện ma
comm -13 k.txt d.txt | wc -l        # đơn câm
sort kafka.txt | uniq -d | wc -l    # tin trùng
```

| Cách | Điểm crash | Ma | Câm | Trùng |
| :--- | :--- | ---: | ---: | ---: |
| gửi trong transaction | before-commit | | | |
| gửi sau commit | after-commit | | | |
| outbox | after-commit | | | |
| outbox | after-ack | | | |

**Kỳ vọng:** outbox có 0 ma, 0 câm ở mọi điểm; trùng > 0 ở `after-ack`.

## 4. Thêm
- `docker compose stop` cả ba broker 1 phút: cách nào vẫn nhận đơn?
- Đổi relay sang `WHERE id > lastId` với id tăng dần, thêm transaction chậm: tìm sự kiện bị sót.

## 5. Khi gặp lỗi
- Đếm câm > 0 với outbox: relay chưa chạy hết; chờ tới khi `count(*) WHERE sent_at IS NULL` = 0 rồi mới đếm.
- Dòng `\r` ở cuối file trên Windows làm `comm` sai: `tr -d '\r'`.
