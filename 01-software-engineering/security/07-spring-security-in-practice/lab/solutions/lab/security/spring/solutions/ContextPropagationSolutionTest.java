package lab.security.spring.solutions;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.core.context.SecurityContextHolder;

/** E7: bọc executor để mỗi task mang theo SecurityContext của nơi submit. */
class ContextPropagationSolutionTest {
    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void delegatingExecutorCarriesContextAndDoesNotLeakIt() throws Exception {
        try (ExecutorService raw = Executors.newFixedThreadPool(1)) {
            ExecutorService secured = new DelegatingSecurityContextExecutorService(raw);
            SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("an", null, List.of()));
            assertThat(secured.submit(this::currentUser).get()).isEqualTo("an");
            SecurityContextHolder.clearContext();
            assertThat(raw.submit(this::currentUser).get()).isNull(); // thread dùng lại không giữ người cũ
        }
    }

    private String currentUser() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
