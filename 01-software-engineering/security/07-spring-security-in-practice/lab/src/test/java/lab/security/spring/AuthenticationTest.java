package lab.security.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.FilterChainProxy;

class AuthenticationTest extends SecurityLabBase {
    @Autowired FilterChainProxy filterChainProxy;

    @Test
    void printFilterChains() {
        filterChainProxy.getFilterChains().forEach(chain -> {
            System.out.println("CHAIN " + chain.getFilters().size() + " filter");
            chain.getFilters().forEach(f -> System.out.println("  - " + f.getClass().getSimpleName()));
        });
        assertThat(filterChainProxy.getFilterChains()).hasSize(2);
    }

    @Test
    void missingTokenIs401AndMissingScopeIs403() throws Exception {
        assertThat(getStatus("/orders/1", null)).isEqualTo(401);
        assertThat(getStatus("/orders/1", token("an", c -> c.claim("scope", "profile")))).isEqualTo(403);
        assertThat(getStatus("/orders/1", user("an"))).isEqualTo(200);
    }

    @Test
    void tokenForAnotherAudienceOrIssuerIsRejected() throws Exception {
        assertThat(getStatus("/orders/1", token("an", c -> c.audience(List.of("survey-app"))))).isEqualTo(401);
        assertThat(getStatus("/orders/1", token("an", c -> c.issuer("https://evil.example")))).isEqualTo(401);
    }

    @Test
    void expiryHasSixtySecondsOfClockSkew() throws Exception {
        Instant now = Instant.now();
        assertThat(getStatus("/orders/1", token("an", c -> c.issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(30)))))
                .isEqualTo(200); // hết hạn 30 giây vẫn vào được: biên lệch đồng hồ mặc định 60 giây
        assertThat(getStatus("/orders/1", token("an", c -> c.issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(120)))))
                .isEqualTo(401);
    }

    @Test
    void publicChainNeedsNoTokenAndForgottenEndpointIsClosed() throws Exception {
        assertThat(getStatus("/public/health", null)).isEqualTo(200);
        assertThat(getStatus("/reports/revenue", manager("lan"))).isEqualTo(403);
    }

    @Test
    void badTokenOnPublicChainIsIgnoredBecauseChainHasNoBearerFilter() throws Exception {
        assertThat(getStatus("/public/health", "not-a-jwt")).isEqualTo(200);
    }
}
