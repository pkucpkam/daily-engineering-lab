package lab.architecture.errors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Mỗi test = một loại lỗi. Mọi lỗi đều phải ra CÙNG một định dạng: application/problem+json. */
@SpringBootTest
@AutoConfigureMockMvc
class ErrorModelTest {

    static final MediaType PROBLEM = MediaType.APPLICATION_PROBLEM_JSON;
    static final String P = "https://api.example.com/problems/";

    @Autowired MockMvc mvc;
    @Autowired OrderService service;

    @BeforeEach
    void reset() {
        service.reset();
    }

    private MvcResult postV2(String body) throws Exception {
        return mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
    }

    @Test
    void validationErrors_listEveryFieldWithAPointerAndAStableCode() throws Exception {
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"","lines":[{"sku":"SKU-1","quantity":0},{"sku":"","quantity":500}],"couponCode":"sale!"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value(P + "validation-error"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.instance").value("/v2/orders"))
                // MỘT response liệt kê TẤT CẢ lỗi — client không phải sửa-gửi-sửa-gửi từng trường
                .andExpect(jsonPath("$.errors", hasSize(5)))
                .andExpect(jsonPath("$.errors[*].pointer").value(containsInAnyOrder(
                        "#/couponCode", "#/customerId", "#/lines/0/quantity", "#/lines/1/quantity", "#/lines/1/sku")))
                .andExpect(jsonPath("$.errors[*].code").value(containsInAnyOrder(
                        "Pattern", "NotBlank", "Positive", "Max", "NotBlank")))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void wrongJsonType_isReportedOnThatField_withoutLeakingJavaInternals() throws Exception {
        MvcResult r = postV2("""
                {"customerId":"c-1","lines":[{"sku":"SKU-1","quantity":"two"}]}""");
        assertThat(r.getResponse().getStatus()).isEqualTo(400);
        String body = r.getResponse().getContentAsString();
        assertThat(body).contains("\"pointer\":\"#/lines/0/quantity\"", "\"code\":\"InvalidFormat\"", "số nguyên");
        // Message gốc của Jackson chứa "lab.architecture.errors.OrderLine", "Cannot deserialize value of type `int`"…
        assertThat(body).doesNotContain("lab.architecture", "Cannot deserialize", "jackson");
    }

    @Test
    void malformedJson_isA400MalformedRequest() throws Exception {
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content("{\"customerId\": \"c-1\","))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value(P + "malformed-request"));
    }

    @Test
    void constraintOnQueryParam_isValidatedByBuiltInMethodValidation() throws Exception {
        mvc.perform(get("/v2/orders").param("limit", "500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(P + "validation-error"))
                .andExpect(jsonPath("$.errors[0].parameter").value("limit"))
                .andExpect(jsonPath("$.errors[0].code").value("Max"))
                .andExpect(jsonPath("$.errors[0].pointer").doesNotExist());
    }

    @Test
    void businessRuleViolation_is422_withDataTheClientCanActOn() throws Exception {
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content("""
                        {"customerId":"c-1","lines":[{"sku":"SKU-2","quantity":5}]}"""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value(P + "insufficient-stock"))
                .andExpect(jsonPath("$.sku").value("SKU-2"))
                .andExpect(jsonPath("$.requested").value(5))
                .andExpect(jsonPath("$.available").value(3));
    }

    @Test
    void domainNotFound_and_unknownRoute_bothAreProblemDetails() throws Exception {
        mvc.perform(get("/v2/orders/ord_nope"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value(P + "order-not-found"));
        // 404 của chính Spring (NoResourceFoundException, Spring 6.1+) cũng cùng định dạng, cũng có traceId
        mvc.perform(get("/v3/orderz"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void methodNotAllowed_carriesAllowHeader() throws Exception {
        mvc.perform(delete("/v2/orders/ord_000001"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(header().string("Allow", "GET"));
    }

    @Test
    void unexpectedBug_is500_withTraceIdOnly_noInternalDetails() throws Exception {
        MvcResult r = mvc.perform(post("/v2/orders").header(RequestIdFilter.HEADER, "req-12345678")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"c-1\",\"lines\":[{\"sku\":\"CRASH\",\"quantity\":1}]}"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(PROBLEM))
                .andExpect(jsonPath("$.type").value(P + "internal-error"))
                // traceId = id mà gateway/client gửi vào → nối được log của cả chuỗi
                .andExpect(jsonPath("$.traceId").value("req-12345678"))
                .andExpect(header().string(RequestIdFilter.HEADER, "req-12345678"))
                .andReturn();
        assertThat(r.getResponse().getContentAsString())
                .doesNotContain("IllegalStateException", "price_rules", "jdbc:", "10.0.3.7", "lab.architecture");
    }

    @Test
    void temporaryFailure_is503_withRetryAfter() throws Exception {
        service.setPricingAvailable(false);
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":\"c-1\",\"lines\":[{\"sku\":\"SKU-1\",\"quantity\":1}]}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.type").value(P + "dependency-unavailable"));
    }

    @Test
    void untrustedRequestIdIsReplaced() throws Exception {
        MvcResult r = mvc.perform(get("/v2/orders/ord_nope").header(RequestIdFilter.HEADER, "evil\r\nX-Admin: true"))
                .andReturn();
        assertThat(r.getResponse().getHeader(RequestIdFilter.HEADER)).doesNotContain("evil").hasSize(36);
    }
}
