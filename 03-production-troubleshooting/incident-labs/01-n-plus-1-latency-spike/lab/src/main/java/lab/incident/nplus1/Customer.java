package lab.incident.nplus1;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customer")
public class Customer {
    @Id
    Long id;
    String name;
    String tier;

    protected Customer() {
    }

    public Customer(Long id, String name, String tier) {
        this.id = id;
        this.name = name;
        this.tier = tier;
    }

    public String getName() {
        return name;
    }

    public String getTier() {
        return tier;
    }
}
