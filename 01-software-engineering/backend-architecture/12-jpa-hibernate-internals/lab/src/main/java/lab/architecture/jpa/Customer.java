package lab.architecture.jpa;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE)
    private Long id;
    private String name;

    protected Customer() { } // Hibernate cần constructor không tham số để dựng entity và proxy

    public Customer(String name) { this.name = name; }

    public Long getId() { return id; }
    public String getName() { return name; }
}
