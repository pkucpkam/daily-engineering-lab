package lab.incident.nplus1;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "purchase_order")
public class PurchaseOrder {
    @Id
    Long id;
    LocalDate createdOn;
    BigDecimal total;
    String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    Customer customer;

    protected PurchaseOrder() {
    }

    public PurchaseOrder(Long id, LocalDate createdOn, BigDecimal total, String status, Customer customer) {
        this.id = id;
        this.createdOn = createdOn;
        this.total = total;
        this.status = status;
        this.customer = customer;
    }

    public Long getId() {
        return id;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public String getStatus() {
        return status;
    }

    public Customer getCustomer() {
        return customer;
    }
}
