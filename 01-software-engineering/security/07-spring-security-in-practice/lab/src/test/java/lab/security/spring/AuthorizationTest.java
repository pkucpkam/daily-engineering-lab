package lab.security.spring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

class AuthorizationTest extends SecurityLabBase {

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void scopeAloneLeaksOtherPeoplesOrders() throws Exception {
        assertThat(getStatus("/orders/insecure/2", user("an"))).isEqualTo(200); // đơn của Bình!
        assertThat(getStatus("/orders/2", user("an"))).isEqualTo(404);
        assertThat(getStatus("/orders/2", manager("lan"))).isEqualTo(200);      // quản lý cùng chi nhánh
        assertThat(getStatus("/orders/3", manager("lan"))).isEqualTo(404);      // khác chi nhánh
    }

    @Test
    void approveNeedsRoleAndRecordLevelPolicy() throws Exception {
        assertThat(postStatus("/orders/1/approve", user("an"))).isEqualTo(403);      // không có vai trò
        assertThat(postStatus("/orders/2/approve", manager("lan"))).isEqualTo(403);  // vượt hạn mức
        assertThat(postStatus("/orders/1/approve", manager("an"))).isEqualTo(403);   // tự duyệt
        assertThat(postStatus("/orders/1/approve", manager("lan"))).isEqualTo(200);
    }

    @Test
    void selfInvocationSkipsPreAuthorize() {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("an", null, List.of()));
        assertThatThrownBy(() -> service.purge()).isInstanceOf(AuthorizationDeniedException.class);
        assertThat(service.nightlyCleanup()).isEqualTo(3); // xóa sạch dù không phải ADMIN
    }

    @Test
    void securityContextDoesNotFollowToAnotherThread() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("an", null, List.of()));
        Object[] seen = new Object[1];
        Thread worker = new Thread(() -> seen[0] = SecurityContextHolder.getContext().getAuthentication());
        worker.start();
        worker.join();
        assertThat(seen[0]).isNull();
    }
}
