package lab.architecture.restapi;

import java.time.Instant;

/** Tài nguyên "order". amount tính bằng VND (số nguyên — không dùng double cho tiền). */
public record Order(String id, String customerId, long amount, String status, String note, Instant createdAt) {

    public Order withNote(String newNote) {
        return new Order(id, customerId, amount, status, newNote, createdAt);
    }

    public Order withStatus(String newStatus) {
        return new Order(id, customerId, amount, newStatus, note, createdAt);
    }
}
