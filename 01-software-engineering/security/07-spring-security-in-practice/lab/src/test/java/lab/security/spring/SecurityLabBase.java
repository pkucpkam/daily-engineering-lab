package lab.security.spring;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Dùng token ký thật chứ không dùng @WithMockUser: như vậy decoder, validator và converter đều được kiểm tra. */
@SpringBootTest(classes = SecurityLabApp.class)
@AutoConfigureMockMvc
public abstract class SecurityLabBase {
    @Autowired protected MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @Autowired OrderService service;

    @BeforeEach
    void reset() { service.reset(); }

    protected String token(String user, Consumer<JwtClaimsSet.Builder> changes) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(KeyConfig.ISSUER).audience(List.of(KeyConfig.AUDIENCE)).subject(user)
                .issuedAt(now).expiresAt(now.plusSeconds(300))
                .claim("scope", "orders:read orders:write").claim("branch", "HN");
        changes.accept(claims);
        return encoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }

    protected String user(String name) { return token(name, c -> { }); }

    protected String manager(String name) { return token(name, c -> c.claim("roles", List.of("MANAGER"))); }

    protected int getStatus(String url, String token) throws Exception { return status(get(url), token); }

    protected int postStatus(String url, String token) throws Exception { return status(post(url), token); }

    private int status(MockHttpServletRequestBuilder request, String token) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }
}
