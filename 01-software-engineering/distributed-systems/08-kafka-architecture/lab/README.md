# DIST-08 · Lab — Cụm 3 broker, giết một broker

> **Mục tiêu:** đếm tin mất theo cấu hình `acks` và `min.insync.replicas`.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Cần Docker, khoảng 3 GB RAM. Các lab DIST-09 tới 11 dùng lại cụm này.

## 1. Cụm
`compose.yaml` (KRaft, mỗi node vừa là broker vừa là controller: chỉ để học):
```yaml
name: kafkalab
x-kafka: &kafka
  image: apache/kafka:3.9.0
  mem_limit: 900m
x-env: &env
  CLUSTER_ID: "MkU3OEVBNTcwNTJENDM2Qk"
  KAFKA_HEAP_OPTS: "-Xms384m -Xmx384m"
  KAFKA_PROCESS_ROLES: broker,controller
  KAFKA_CONTROLLER_QUORUM_VOTERS: 1@k1:9093,2@k2:9093,3@k3:9093
  KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
  KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL
  KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,INTERNAL:PLAINTEXT,HOST:PLAINTEXT
  KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 3
  KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 3
  KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 2
  KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"
services:
  k1:
    <<: *kafka
    ports: ["127.0.0.1:19092:19092"]
    environment:
      <<: *env
      KAFKA_NODE_ID: 1
      KAFKA_LISTENERS: INTERNAL://:9092,CONTROLLER://:9093,HOST://:19092
      KAFKA_ADVERTISED_LISTENERS: INTERNAL://k1:9092,HOST://localhost:19092
  k2:
    <<: *kafka
    ports: ["127.0.0.1:29092:29092"]
    environment:
      <<: *env
      KAFKA_NODE_ID: 2
      KAFKA_LISTENERS: INTERNAL://:9092,CONTROLLER://:9093,HOST://:29092
      KAFKA_ADVERTISED_LISTENERS: INTERNAL://k2:9092,HOST://localhost:29092
  k3:
    <<: *kafka
    ports: ["127.0.0.1:39092:39092"]
    environment:
      <<: *env
      KAFKA_NODE_ID: 3
      KAFKA_LISTENERS: INTERNAL://:9092,CONTROLLER://:9093,HOST://:39092
      KAFKA_ADVERTISED_LISTENERS: INTERNAL://k3:9092,HOST://localhost:39092
```
```bash
docker compose up -d
kt() { MSYS_NO_PATHCONV=1 docker compose exec -T k1 /opt/kafka/bin/"$1" --bootstrap-server k1:9092,k2:9092,k3:9092 "${@:2}"; }
kt kafka-topics.sh --create --topic orders --partitions 3 --replication-factor 3 --config min.insync.replicas=2
kt kafka-topics.sh --describe --topic orders
```

## 2. Producer đếm
Dự án Maven, `org.apache.kafka:kafka-clients:3.9.0`, `org.slf4j:slf4j-simple`.
```java
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.common.serialization.StringSerializer;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

public class CountingProducer {
    public static void main(String[] args) throws Exception {
        Properties config = new Properties();
        config.put("bootstrap.servers", "localhost:19092,localhost:29092,localhost:39092");
        config.put("key.serializer", StringSerializer.class);
        config.put("value.serializer", StringSerializer.class);
        config.put("acks", args[1]);
        config.put("enable.idempotence", args[1].equals("all"));
        config.put("retries", args[1].equals("all") ? Integer.MAX_VALUE : 0);
        config.put("delivery.timeout.ms", 20_000);
        config.put("request.timeout.ms", 5_000);
        AtomicInteger ok = new AtomicInteger(), failed = new AtomicInteger();
        try (Producer<String, String> producer = new KafkaProducer<>(config)) {
            for (int i = 0; i < 60_000; i++) {
                producer.send(new ProducerRecord<>(args[0], "k" + i, "v" + i),
                        (metadata, error) -> (error == null ? ok : failed).incrementAndGet());
                if (i % 100 == 0) Thread.sleep(50);                  // khoảng 2.000 tin/giây
            }
        }
        System.out.println("báo thành công=" + ok + ", báo lỗi=" + failed);
    }
}
```

## 3. Thí nghiệm
Mỗi lần: topic mới, chạy producer, sau 10 giây `docker compose kill k2` (chọn broker đang là leader của ít nhất một partition), rồi đếm:
```bash
kt kafka-get-offsets.sh --topic orders      # cộng offset cuối của các partition
```

| Cấu hình | Dự đoán | Báo thành công | Có trong Kafka | Mất / thừa |
| :--- | :--- | ---: | ---: | ---: |
| acks=1 | | | | |
| acks=all, min ISR=2 | | | | |
| acks=all, giết **hai** broker | | | | |

Với cụm này giết hai node cũng làm controller mất đa số: phân biệt lỗi do ISR với lỗi do controller trong log.

## 4. Quan sát
- `--describe` trước, ngay sau, và 1 phút sau khi giết: Leader và Isr đổi thế nào? Bật lại k2: khi nào nó về ISR, và leader có tự trở lại k2 không?
- `ls -la` thư mục log trong container: segment, index.

## 5. Dọn dẹp
`docker compose down -v`

## 6. Khi gặp lỗi
- `UnknownHostException: k1` từ host: client đang nhận địa chỉ INTERNAL; phải nối vào cổng 19092/29092/39092.
- Producer treo lúc bắt đầu: topic chưa có (`auto.create` đã tắt).
- Tiến trình bị giết (137): tăng `mem_limit`.
