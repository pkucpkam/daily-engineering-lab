package lab.architecture.restapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class OrdersApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired OrderStore store;
    @Autowired PaymentGateway payments;

    static final String BODY = "{\"customerId\":\"c-1\",\"amount\":250000}";

    @BeforeEach
    void reset() {
        store.clear();
        payments.setLatencyMs(5);
    }

    private MvcResult postOrder(String key, String body) throws Exception {
        var req = post("/orders").contentType(MediaType.APPLICATION_JSON).content(body);
        if (key != null) req.header(OrdersController.IDEMPOTENCY_KEY, key);
        return mvc.perform(req).andReturn();
    }

    @Test
    void withoutKey_aRetryCreatesADuplicateAndChargesTwice() throws Exception {
        int before = payments.charges();
        postOrder(null, BODY);
        postOrder(null, BODY);                                    // client timeout → retry
        assertThat(payments.charges() - before).isEqualTo(2);
        assertThat(store.pageByOffset(0, 10)).hasSize(2);
    }

    @Test
    void withKey_aRetryReplaysTheSameResponseAndChargesOnce() throws Exception {
        int before = payments.charges();
        String key = UUID.randomUUID().toString();
        MvcResult first = postOrder(key, BODY);
        MvcResult retry = postOrder(key, BODY);

        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(retry.getResponse().getStatus()).isEqualTo(201);
        assertThat(retry.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(id(retry)).isEqualTo(id(first));
        assertThat(retry.getResponse().getHeader("Location")).isEqualTo("/orders/" + id(first));
        assertThat(payments.charges() - before).isEqualTo(1);
    }

    @Test
    void sameKeyWithADifferentBodyIsRejected() throws Exception {
        String key = UUID.randomUUID().toString();
        postOrder(key, BODY);
        MvcResult r = postOrder(key, "{\"customerId\":\"c-1\",\"amount\":999000}");
        assertThat(r.getResponse().getStatus()).isEqualTo(422);
        assertThat(r.getResponse().getContentType()).isEqualTo("application/problem+json");
    }

    @Test
    void concurrentDuplicateWhileTheFirstIsInFlightGets409() throws Exception {
        payments.setLatencyMs(300);
        String key = UUID.randomUUID().toString();
        var a = CompletableFuture.supplyAsync(() -> postStatus(key));
        Thread.sleep(50);                                         // b đến khi a đang gọi cổng thanh toán
        var b = CompletableFuture.supplyAsync(() -> postStatus(key));
        assertThat(Stream.of(a.get(), b.get()).sorted().toList()).containsExactly(201, 409);
    }

    private int postStatus(String key) {
        try {
            return postOrder(key, BODY).getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void validationErrorIs400() throws Exception {
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":\"\",\"amount\":-5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void offsetPaginationDuplicatesAnItemWhenNewDataArrives_cursorDoesNot() throws Exception {
        for (int i = 0; i < 5; i++) postOrder(null, "{\"customerId\":\"c-" + i + "\",\"amount\":1000}");

        // --- offset: trang 1, rồi có đơn mới, rồi trang 2
        List<String> offsetSeen = new ArrayList<>(ids(mvc.perform(get("/legacy/orders?offset=0&limit=2")).andReturn()));
        // --- cursor: trang 1 (cùng thời điểm)
        MvcResult c1 = mvc.perform(get("/orders?limit=2")).andReturn();
        List<String> cursorSeen = new ArrayList<>(ids(json.readTree(c1.getResponse().getContentAsString()).get("items")));
        String next = json.readTree(c1.getResponse().getContentAsString()).get("nextCursor").asText();

        postOrder(null, "{\"customerId\":\"new\",\"amount\":1000}");   // đơn mới chen lên đầu danh sách

        offsetSeen.addAll(ids(mvc.perform(get("/legacy/orders?offset=2&limit=2")).andReturn()));
        cursorSeen.addAll(ids(json.readTree(mvc.perform(get("/orders?limit=2&cursor=" + next)).andReturn()
                .getResponse().getContentAsString()).get("items")));

                // offset: phần tử cuối trang 1 bị đẩy xuống thành phần tử đầu trang 2 → trùng
        assertThat(offsetSeen.stream().distinct().count()).isEqualTo(3);
        assertThat(cursorSeen).doesNotHaveDuplicates().hasSize(4);
    }

    @Test
    void mergePatchSetsAndRemovesAField_andRejectsUnknownFields() throws Exception {
        String id = id(postOrder(null, BODY));
        mvc.perform(patch("/orders/" + id).contentType(OrdersController.MERGE_PATCH).content("{\"note\":\"giao giờ hành chính\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.note").value("giao giờ hành chính"));
        mvc.perform(patch("/orders/" + id).contentType(OrdersController.MERGE_PATCH).content("{\"note\":null}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.note").doesNotExist());
        mvc.perform(patch("/orders/" + id).contentType(OrdersController.MERGE_PATCH).content("{\"amount\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancellationIsIdempotentByOutcome() throws Exception {
        String id = id(postOrder(null, BODY));
        mvc.perform(post("/orders/" + id + "/cancellation")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(post("/orders/" + id + "/cancellation")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        mvc.perform(get("/orders/nope")).andExpect(status().isNotFound())
                .andExpect(header().string("Content-Type", "application/problem+json"));
    }

    private String id(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    private List<String> ids(MvcResult r) throws Exception {
        return ids(json.readTree(r.getResponse().getContentAsString()));
    }

    private static List<String> ids(JsonNode arr) {
        List<String> out = new ArrayList<>();
        arr.forEach(n -> out.add(n.get("id").asText()));
        return out;
    }
}
