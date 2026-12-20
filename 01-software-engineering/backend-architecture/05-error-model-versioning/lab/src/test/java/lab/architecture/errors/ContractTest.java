package lab.architecture.errors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lab.architecture.errors.contract.BreakingChangeDetector;
import lab.architecture.errors.contract.BreakingChangeDetector.Finding;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@SpringBootTest
@AutoConfigureMockMvc
class ContractTest {

    static final Path CONTRACT = Path.of("contract/orders-api.yaml");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private static List<String> lines(List<Finding> fs) {
        return fs.stream().map(Finding::toString).toList();
    }

    /**
     * Contract-first: contract viết tay là "bản đã hứa", tài liệu sinh từ code là "bản thực tế".
     * Code không được phá vỡ contract → dùng chính detector với (contract, code).
     */
    @Test
    void implementationConformsToTheContract() throws Exception {
        String generated = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        List<Finding> findings = BreakingChangeDetector.compare(BreakingChangeDetector.load(CONTRACT), json.readTree(generated));
        findings.forEach(System.out::println);
        assertThat(BreakingChangeDetector.breaking(findings)).isEmpty();
    }

    @Test
    void additiveProposal_hasNoBreakingChanges() throws Exception {
        List<Finding> f = BreakingChangeDetector.compare(BreakingChangeDetector.load(CONTRACT),
                BreakingChangeDetector.load(Path.of("src/test/resources/proposals/additive.yaml")));
        assertThat(f).isEmpty();
    }

    @Test
    void breakingProposal_everyChangeIsCaught() throws Exception {
        List<Finding> f = BreakingChangeDetector.compare(BreakingChangeDetector.load(CONTRACT),
                BreakingChangeDetector.load(Path.of("src/test/resources/proposals/breaking.yaml")));
        f.forEach(System.out::println);
        List<String> breaking = lines(BreakingChangeDetector.breaking(f));
        assertThat(breaking).anySatisfy(s -> assertThat(s).contains("POST /v1/orders 201.amount", "đổi kiểu integer → object"));  // (1)
        assertThat(breaking).anySatisfy(s -> assertThat(s).contains("GET /v2/orders/{id} 200.status", "bị xóa"));               // (2)
        assertThat(breaking).anySatisfy(s -> assertThat(s).contains("POST /v2/orders request.channel"));                        // (3)
        assertThat(breaking).anySatisfy(s -> assertThat(s).contains("param limit", "maximum 100 → 50"));                         // (4)
        assertThat(breaking).anySatisfy(s -> assertThat(s).contains("GET /v1/orders/{id}", "operation bị xóa"));                // (5)
        assertThat(lines(f)).anySatisfy(s -> assertThat(s).startsWith("WARNING").contains("thêm giá trị enum ON_HOLD"));         // (6)
    }

    @Test
    void contractAgainstItself_isClean() throws Exception {
        JsonNode c = BreakingChangeDetector.load(CONTRACT);
        assertThat(BreakingChangeDetector.compare(c, c)).isEmpty();
    }
}
