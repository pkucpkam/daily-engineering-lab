# DIST-09 · Lab — Vòng xoáy rebalance

> **Mục tiêu:** tự gây rebalance loop, thấy cùng một tin bị xử lý nhiều lần, rồi chữa.
> **Thời lượng:** 75 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Dùng cụm Kafka của [DIST-08](../../08-kafka-architecture/lab/README.md).

## 1. Chuẩn bị
```bash
kt kafka-topics.sh --create --topic emails --partitions 4 --replication-factor 3
seq 1 400 | sed 's/.*/k&:mail-&/' | docker compose exec -T k1 /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server k1:9092 --topic emails --property parse.key=true --property key.separator=:
```

## 2. Consumer
```java
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import java.time.*;
import java.util.*;

public class SlowConsumer {
    public static void main(String[] args) throws Exception {
        String name = args[0], maxRecords = args[1];
        Properties config = new Properties();
        config.put("bootstrap.servers", "localhost:19092,localhost:29092,localhost:39092");
        config.put("group.id", "email");
        config.put("key.deserializer", StringDeserializer.class);
        config.put("value.deserializer", StringDeserializer.class);
        config.put("auto.offset.reset", "earliest");
        config.put("enable.auto.commit", false);
        config.put("max.poll.records", maxRecords);
        config.put("max.poll.interval.ms", 10_000);        // thu nhỏ từ 300 s để lab nhanh
        config.put("session.timeout.ms", 10_000);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(config)) {
            consumer.subscribe(List.of("emails"), new ConsumerRebalanceListener() {
                public void onPartitionsRevoked(Collection<org.apache.kafka.common.TopicPartition> p) { log(name, "BỊ THU " + p); }
                public void onPartitionsLost(Collection<org.apache.kafka.common.TopicPartition> p) { log(name, "MẤT " + p); }
                public void onPartitionsAssigned(Collection<org.apache.kafka.common.TopicPartition> p) { log(name, "NHẬN " + p); }
            });
            while (true) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(500));
                if (records.isEmpty()) continue;
                log(name, "lô " + records.count() + " tin");
                for (ConsumerRecord<String, String> r : records) {
                    Thread.sleep(200);                         // gửi email
                    System.out.println("SENT " + r.value());
                }
                try {
                    consumer.commitSync();
                    log(name, "commit OK");
                } catch (CommitFailedException e) {
                    log(name, "COMMIT THẤT BẠI: đã bị loại khỏi group");
                }
            }
        }
    }
    static void log(String name, String text) { System.out.println(LocalTime.now() + " [" + name + "] " + text); }
}
```

## 3. Thí nghiệm
| # | Consumer | `max.poll.records` | Dự đoán |
| :---: | :--- | ---: | :--- |
| 1 | 1 | 400 | |
| 2 | 2 | 400 | |
| 3 | 2 | 20 | |

Mỗi lần chạy 90 giây, ghi output ra file rồi đếm. Giữa các lần, dừng consumer và đặt lại offset:
`kt kafka-consumer-groups.sh --group email --topic emails --reset-offsets --to-earliest --execute`
```bash
grep -h '^SENT' c1.log c2.log | sort | uniq -c | sort -rn | head    # tin gửi nhiều lần nhất
grep -hc 'COMMIT THẤT BẠI' c1.log c2.log
```

| # | Số tin khác nhau đã gửi | Tổng số lần gửi | Commit OK | Commit thất bại |
| :---: | ---: | ---: | ---: | ---: |
| 1 | | | | |
| 2 | | | | |
| 3 | | | | |

**Kỳ vọng:** lô lớn × 0,2 s > 10 s → commit thất bại lặp lại, tổng số lần gửi lớn hơn số tin. Lô 20 tin = 4 s: sạch.

Lưu ý: một lần poll không nhất thiết trả đủ `max.poll.records`; nó còn phụ thuộc lượng tin đã tải về. Đọc dòng "lô N tin".

## 4. Mở rộng
Thêm `partition.assignment.strategy` CooperativeSticky; bật consumer thứ hai khi thứ nhất đang chạy khỏe. So dòng "BỊ THU".

## 5. Khi gặp lỗi
- `Assignments can only be reset if the group is inactive`: còn consumer đang chạy, hoặc chưa hết 10 giây session timeout.
- Không nhận gì ở lần sau: offset đã commit; reset.
