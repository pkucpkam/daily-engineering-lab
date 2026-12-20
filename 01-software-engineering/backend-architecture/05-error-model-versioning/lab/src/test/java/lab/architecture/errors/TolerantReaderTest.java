package lab.architecture.errors;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Góc nhìn CLIENT: một app đã phát hành, đọc response bằng DTO viết lúc v1.
 * "Thay đổi có phá vỡ không" phụ thuộc vào cả cách client đọc — server không kiểm soát được.
 */
class TolerantReaderTest {

    enum Status { PLACED, PAID, SHIPPED, CANCELLED }

    enum TolerantStatus { PLACED, PAID, SHIPPED, CANCELLED, @JsonEnumDefaultValue UNKNOWN }

    record ClientOrder(String id, long amount, Status status) {
    }

    record TolerantClientOrder(String id, long amount, TolerantStatus status) {
    }

    record SafeClientOrder(String id, Long amount, TolerantStatus status) {        // Long: thiếu = null, không phải 0
    }

    static final ObjectMapper STRICT = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    static final ObjectMapper TOLERANT = new ObjectMapper()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE);

    static final String V1 = """
            {"id":"ord_1","amount":240000,"status":"PLACED"}""";
    static final String V1_PLUS_FIELD = """
            {"id":"ord_1","amount":240000,"status":"PLACED","createdAt":"2026-12-20T10:00:00Z"}""";
    static final String V1_PLUS_ENUM = """
            {"id":"ord_1","amount":240000,"status":"ON_HOLD"}""";
    static final String RENAMED = """
            {"id":"ord_1","total":{"amount":240000,"currency":"VND"},"status":"PLACED"}""";

    @Test
    void addingAResponseField_breaksStrictClients_only() throws Exception {
        assertThatThrownBy(() -> STRICT.readValue(V1_PLUS_FIELD, ClientOrder.class))
                .isInstanceOf(UnrecognizedPropertyException.class);
        assertThat(TOLERANT.readValue(V1_PLUS_FIELD, TolerantClientOrder.class).amount()).isEqualTo(240_000);
    }

    @Test
    void addingAnEnumValue_breaksClientsWithoutAFallback() throws Exception {
        assertThatThrownBy(() -> TOLERANT.readValue(V1_PLUS_ENUM, ClientOrder.class))
                .isInstanceOf(InvalidFormatException.class);                       // enum đóng → nổ
        assertThat(TOLERANT.readValue(V1_PLUS_ENUM, TolerantClientOrder.class).status())
                .isEqualTo(TolerantStatus.UNKNOWN);                                // có nhánh UNKNOWN → sống
    }

    @Test
    void renamingAField_isSilentDataCorruption_forTolerantClients() throws Exception {
        // Tolerant reader KHÔNG cứu được breaking change: "amount" biến mất → primitive long = 0. Không exception nào.
        TolerantClientOrder o = TOLERANT.readValue(RENAMED, TolerantClientOrder.class);
        assertThat(o.amount()).isZero();
        // Kiểu wrapper + kiểm tra null ít nhất biến "số sai âm thầm" thành "lỗi phát hiện được"
        assertThat(TOLERANT.readValue(RENAMED, SafeClientOrder.class).amount()).isNull();
        // Hoặc bắt buộc trường bằng FAIL_ON_NULL_CREATOR_PROPERTIES / FAIL_ON_MISSING_CREATOR_PROPERTIES
        ObjectMapper strictMissing = TOLERANT.copy().enable(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES);
        assertThatThrownBy(() -> strictMissing.readValue(RENAMED, TolerantClientOrder.class))
                .isInstanceOf(MismatchedInputException.class);
    }

    @Test
    void baseline_v1ReadsFineEverywhere() throws Exception {
        assertThat(STRICT.readValue(V1, ClientOrder.class).status()).isEqualTo(Status.PLACED);
    }
}
