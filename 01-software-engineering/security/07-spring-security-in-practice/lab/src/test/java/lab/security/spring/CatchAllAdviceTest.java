package lab.security.spring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "lab.catch-all=true")
class CatchAllAdviceTest extends SecurityLabBase {
    @Test
    void catchAllTurnsMethodLevel403Into500ButNotUrlLevel403() throws Exception {
        assertThat(postStatus("/orders/1/approve", user("an"))).isEqualTo(500);          // ném từ service
        assertThat(getStatus("/reports/revenue", user("an"))).isEqualTo(403);            // chặn ở filter, advice không thấy
    }
}
