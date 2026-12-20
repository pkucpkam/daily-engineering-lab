package lab.architecture.errors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class VersioningTest {

    @Autowired MockMvc mvc;
    @Autowired OrderService service;

    static final String BODY = "{\"customerId\":\"c-1\",\"lines\":[{\"sku\":\"SKU-1\",\"quantity\":2}]}";

    @BeforeEach
    void reset() {
        service.reset();
    }

    @Test
    void sameOrder_twoContracts_byUri() throws Exception {
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/v2/orders/ord_000001"));

        mvc.perform(get("/v1/orders/ord_000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(240_000))           // v1: một con số, ngầm hiểu VND
                .andExpect(jsonPath("$.total").doesNotExist());
        mvc.perform(get("/v2/orders/ord_000001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.amount").value(240_000))     // v2: tiền có tiền tệ
                .andExpect(jsonPath("$.total.currency").value("VND"))
                .andExpect(jsonPath("$.amount").doesNotExist());
    }

    @Test
    void v1_announcesDeprecationSunsetAndSuccessor() throws Exception {
        mvc.perform(post("/v1/orders").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Deprecation", "@1764547200"))
                .andExpect(header().string("Sunset", "Wed, 30 Jun 2027 23:59:59 GMT"))
                .andExpect(header().string("Link", "</v2/orders>; rel=\"successor-version\""));
        mvc.perform(get("/v2/orders/ord_000001"))
                .andExpect(header().doesNotExist("Deprecation"));
    }

    @Test
    void headerVersioning_defaultsToOldest_andVariesOnTheHeader() throws Exception {
        mvc.perform(post("/v2/orders").contentType(MediaType.APPLICATION_JSON).content(BODY));
        mvc.perform(get("/orders/ord_000001"))                              // client cũ không gửi header
                .andExpect(jsonPath("$.amount").value(240_000))
                .andExpect(header().string("Vary", "API-Version"));
        mvc.perform(get("/orders/ord_000001").header("API-Version", "2"))
                .andExpect(jsonPath("$.total.currency").value("VND"))
                .andExpect(header().string("Vary", "API-Version"));
    }

    @Test
    void unknownVersion_is400_listingSupportedVersions() throws Exception {
        mvc.perform(get("/orders/ord_000001").header("API-Version", "9"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://api.example.com/problems/unsupported-api-version"))
                .andExpect(jsonPath("$.supportedVersions[0]").value("1"))
                .andExpect(jsonPath("$.supportedVersions[1]").value("2"));
    }

    @Test
    void dataThatV1CannotRepresent_failsLoudly_insteadOfReturningAWrongNumber() throws Exception {
        mvc.perform(get("/v1/orders/" + OrderService.SEEDED_USD_ORDER))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.type").value("https://api.example.com/problems/not-representable-in-version"))
                .andExpect(jsonPath("$.successor").value("/v2/orders/ord_usd_000"));
        mvc.perform(get("/v2/orders/" + OrderService.SEEDED_USD_ORDER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total.amount").value(1999))
                .andExpect(jsonPath("$.total.currency").value("USD"));
    }
}
