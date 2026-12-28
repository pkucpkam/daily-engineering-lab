package lab.architecture.ddd.anemic;

import java.util.ArrayList;
import java.util.List;

/** SAI có chủ đích: túi dữ liệu. Luật nghiệp vụ nằm rải ở mọi service gọi tới nó. */
public class AnemicOrder {
    private String status = "DRAFT";
    private long total;
    private List<Long> lineAmounts = new ArrayList<>();

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public long getTotal() { return total; }
    public void setTotal(long total) { this.total = total; }
    public List<Long> getLineAmounts() { return lineAmounts; }
    public void setLineAmounts(List<Long> lineAmounts) { this.lineAmounts = lineAmounts; }
}
