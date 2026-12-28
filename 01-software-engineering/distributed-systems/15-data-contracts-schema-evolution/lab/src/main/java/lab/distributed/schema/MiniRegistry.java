package lab.distributed.schema;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.avro.Schema;
import org.apache.avro.SchemaCompatibility;
import org.apache.avro.SchemaCompatibility.SchemaCompatibilityType;
import org.apache.avro.generic.GenericRecord;

/** Schema Registry thu nhỏ: cấp id, giữ lịch sử, từ chối phiên bản phá tương thích. */
public final class MiniRegistry {
    public enum Mode { BACKWARD, FORWARD, FULL, FULL_TRANSITIVE }

    private static final byte MAGIC = 0;
    private final Mode mode;
    private final List<Schema> byId = new ArrayList<>();
    private final Map<String, List<Schema>> subjects = new HashMap<>();

    public MiniRegistry(Mode mode) { this.mode = mode; }

    public int register(String subject, Schema candidate) {
        List<Schema> history = subjects.computeIfAbsent(subject, s -> new ArrayList<>());
        List<Schema> toCheck = history.isEmpty() ? List.of()
                : mode == Mode.FULL_TRANSITIVE ? history : List.of(history.getLast());
        for (Schema old : toCheck) {
            if (mode != Mode.FORWARD && !canRead(candidate, old)) {
                throw new IllegalArgumentException("schema mới không đọc được dữ liệu cũ");
            }
            if (mode != Mode.BACKWARD && !canRead(old, candidate)) {
                throw new IllegalArgumentException("schema cũ không đọc được dữ liệu mới");
            }
        }
        history.add(candidate);
        byId.add(candidate);
        return byId.size();
    }

    public static boolean canRead(Schema reader, Schema writer) {
        return SchemaCompatibility.checkReaderWriterCompatibility(reader, writer).getType()
                == SchemaCompatibilityType.COMPATIBLE;
    }

    /** Khung giống Confluent: 1 byte magic + 4 byte schema id + dữ liệu Avro. */
    public byte[] serialize(int schemaId, GenericRecord record) {
        byte[] body = AvroCodec.encode(record);
        return ByteBuffer.allocate(5 + body.length).put(MAGIC).putInt(schemaId).put(body).array();
    }

    public GenericRecord deserialize(byte[] message, Schema reader) {
        ByteBuffer buffer = ByteBuffer.wrap(message);
        if (buffer.get() != MAGIC) throw new IllegalArgumentException("không phải tin có schema id");
        Schema writer = byId.get(buffer.getInt() - 1);
        byte[] body = new byte[buffer.remaining()];
        buffer.get(body);
        return AvroCodec.decode(body, writer, reader);
    }
}
