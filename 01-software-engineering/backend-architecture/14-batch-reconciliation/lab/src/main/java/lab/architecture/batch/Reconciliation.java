package lab.architecture.batch;

import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Đối soát: so kết quả với NGUỒN, không so với bộ đếm mà chính job tự báo. */
@Component
public class Reconciliation {
    private final JdbcTemplate jdbc;

    public Reconciliation(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Report(List<Long> missing, List<Long> duplicated) {
        public boolean isClean() {
            return missing.isEmpty() && duplicated.isEmpty();
        }
    }

    public Report check(LocalDate businessDate) {
        List<Long> missing = jdbc.queryForList("""
                SELECT c.id FROM contract c
                WHERE NOT EXISTS (SELECT 1 FROM fee f WHERE f.contract_id = c.id AND f.business_date = ?)
                ORDER BY c.id""", Long.class, businessDate);
        List<Long> duplicated = jdbc.queryForList("""
                SELECT contract_id FROM fee WHERE business_date = ?
                GROUP BY contract_id HAVING count(*) > 1 ORDER BY contract_id""", Long.class, businessDate);
        return new Report(missing, duplicated);
    }
}
