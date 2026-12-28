package lab.distributed.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.apache.avro.AvroTypeException;
import org.apache.avro.Schema;
import org.apache.avro.generic.GenericData;
import org.apache.avro.generic.GenericRecord;
import org.junit.jupiter.api.Test;

class SchemaEvolutionTest {
    private final Schema v1 = AvroCodec.load("order-v1");
    private final Schema v2 = AvroCodec.load("order-v2-optional");

    private GenericRecord orderV1() {
        GenericRecord record = new GenericData.Record(v1);
        record.put("orderId", "DH-1001");
        record.put("amount", 250_000L);
        return record;
    }

    private GenericRecord orderV2() {
        GenericRecord record = new GenericData.Record(v2);
        record.put("orderId", "DH-1002");
        record.put("amount", 90_000L);
        record.put("coupon", "TET");
        return record;
    }

    @Test
    void binaryCarriesNoFieldNames() {
        byte[] avro = AvroCodec.encode(orderV1());
        byte[] json = "{\"orderId\":\"DH-1001\",\"amount\":250000}".getBytes(StandardCharsets.UTF_8);
        System.out.println("Avro " + avro.length + " byte, JSON " + json.length + " byte");
        assertThat(avro).hasSize(11);
        assertThat(json).hasSize(37);
        assertThat(new String(avro, StandardCharsets.ISO_8859_1)).doesNotContain("amount");
    }

    @Test
    void newReaderReadsOldDataUsingDefault() {
        assertThat(AvroCodec.decode(AvroCodec.encode(orderV1()), v1, v2).get("coupon")).isNull();
    }

    @Test
    void oldReaderSkipsUnknownField() {
        GenericRecord seen = AvroCodec.decode(AvroCodec.encode(orderV2()), v2, v1);
        assertThat(seen.get("amount")).isEqualTo(90_000L);
        assertThat(seen.getSchema().getField("coupon")).isNull();
    }

    @Test
    void requiredFieldWithoutDefaultBreaksNewReader() {
        Schema required = AvroCodec.load("order-bad-required");
        assertThatThrownBy(() -> AvroCodec.decode(AvroCodec.encode(orderV1()), v1, required))
                .isInstanceOf(AvroTypeException.class).hasMessageContaining("channel");
        assertThat(MiniRegistry.canRead(v1, required)).isTrue(); // chiều còn lại vẫn ổn: FORWARD
    }

    @Test
    void renameBreaksBothWaysAndAliasFixesOnlyNewReader() {
        Schema renamed = AvroCodec.load("order-bad-rename");
        assertThat(MiniRegistry.canRead(renamed, v1)).isFalse();
        assertThat(MiniRegistry.canRead(v1, renamed)).isFalse();

        Schema aliased = AvroCodec.load("order-rename-alias");
        assertThat(AvroCodec.decode(AvroCodec.encode(orderV1()), v1, aliased).get("totalAmount")).isEqualTo(250_000L);
        assertThat(MiniRegistry.canRead(v1, aliased)).isFalse(); // consumer cũ vẫn chết
    }

    @Test
    void typeChangeIsIncompatible() {
        assertThat(MiniRegistry.canRead(AvroCodec.load("order-bad-type"), v1)).isFalse();
    }

    @Test
    void guessingTheWriterSchemaCorruptsSilentlyOrFails() {
        // Ghi bằng schema có thêm quantity đứng TRƯỚC amount, nhưng người đọc tưởng là v1: không có gì trong byte để phát hiện
        Schema swapped = new Schema.Parser().parse("""
                {"type":"record","name":"OrderPlaced","namespace":"shop.events","fields":[
                 {"name":"orderId","type":"string"},{"name":"quantity","type":"long"},{"name":"amount","type":"long"}]}""");
        GenericRecord record = new GenericData.Record(swapped);
        record.put("orderId", "DH-1003");
        record.put("quantity", 2L);
        record.put("amount", 500_000L);
        GenericRecord wrong = AvroCodec.decode(AvroCodec.encode(record), v1, v1);
        assertThat(wrong.get("amount")).isEqualTo(2L); // đơn 500.000đ thành 2đ, không có exception
    }
}
