package lab.security.spring;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Luật theo từng bản ghi. Class thường, không phụ thuộc HTTP, nên unit test được trực tiếp. */
@Component("orderPolicy")
public class OrderPolicy {
    static final long MANAGER_LIMIT = 50_000_000;

    public boolean canRead(Authentication user, Order order) {
        return order.ownerId().equals(user.getName()) || isManagerOf(user, order);
    }

    public boolean canApprove(Authentication user, Order order) {
        return isManagerOf(user, order)
                && order.amount() <= MANAGER_LIMIT
                && !order.ownerId().equals(user.getName()); // không tự duyệt đơn của mình
    }

    private boolean isManagerOf(Authentication user, Order order) {
        boolean manager = user.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_MANAGER"));
        return manager && user instanceof JwtAuthenticationToken jwt
                && order.branch().equals(jwt.getToken().getClaimAsString("branch"));
    }
}
