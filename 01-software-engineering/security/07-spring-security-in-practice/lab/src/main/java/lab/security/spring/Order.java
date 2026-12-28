package lab.security.spring;

public record Order(long id, String ownerId, String branch, long amount, String status) {
    Order withStatus(String newStatus) { return new Order(id, ownerId, branch, amount, newStatus); }
}
