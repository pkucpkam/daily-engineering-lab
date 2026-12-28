package lab.architecture.jpa;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Version;
import java.util.ArrayList;
import java.util.List;

@Entity
public class PurchaseOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;

    @Version
    private long version;

    private String status = "NEW";

    // @ManyToOne mặc định là EAGER: phải tự đặt LAZY
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Customer customer;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderLine> lines = new ArrayList<>();

    protected PurchaseOrder() { }

    public PurchaseOrder(Customer customer) { this.customer = customer; }

    public void addLine(String sku, int quantity) {
        lines.add(new OrderLine(this, sku, quantity)); // giữ hai đầu quan hệ khớp nhau
    }

    public void approve() { status = "APPROVED"; }

    public Long getId() { return id; }
    public long getVersion() { return version; }
    public String getStatus() { return status; }
    public Customer getCustomer() { return customer; }
    public List<OrderLine> getLines() { return lines; }
}
