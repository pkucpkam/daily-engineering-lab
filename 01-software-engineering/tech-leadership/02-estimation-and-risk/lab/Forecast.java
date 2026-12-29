import java.util.Arrays;
import java.util.Random;

/** Dự báo ngày xong từ số việc hoàn thành mỗi tuần trong quá khứ. Chạy: java Forecast.java */
public class Forecast {
    /** Số việc xong mỗi tuần trong 12 tuần gần nhất. Thay bằng số của đội bạn. */
    static final int[] DONE_PER_WEEK = {5, 3, 6, 0, 4, 7, 2, 5, 1, 6, 4, 5};
    static final int RUNS = 100_000;

    /** Mỗi lần mô phỏng: bốc ngẫu nhiên một tuần trong quá khứ, lặp tới khi hết việc. */
    static int[] weeksNeeded(int items, double minGrowth, double maxGrowth, long seed) {
        Random random = new Random(seed);
        int[] weeks = new int[RUNS];
        for (int run = 0; run < RUNS; run++) {
            double remaining = items * (minGrowth + random.nextDouble() * (maxGrowth - minGrowth));
            while (remaining > 0) {
                remaining -= DONE_PER_WEEK[random.nextInt(DONE_PER_WEEK.length)];
                weeks[run]++;
            }
        }
        Arrays.sort(weeks);
        return weeks;
    }

    static int percentile(int[] sorted, int percent) {
        return sorted[(int) Math.ceil(percent / 100.0 * sorted.length) - 1];
    }

    static void print(String name, int[] weeks, int promise) {
        int onTime = 0;
        for (int w : weeks) if (w <= promise) onTime++;
        System.out.printf("%-34s P50 = %d tuần, P85 = %d, P95 = %d; hứa %d tuần thì kịp %d%%%n",
                name, percentile(weeks, 50), percentile(weeks, 85), percentile(weeks, 95), promise, Math.round(100.0 * onTime / weeks.length));
    }

    public static void main(String[] args) {
        int items = 40;
        double average = Arrays.stream(DONE_PER_WEEK).average().orElseThrow();
        int naive = (int) Math.ceil(items / average);
        System.out.printf("%d việc / trung bình %.1f việc mỗi tuần = %d tuần%n", items, average, naive);
        print("phạm vi không đổi", weeksNeeded(items, 1.0, 1.0, 42), naive);
        print("phạm vi phình thêm 10-40%", weeksNeeded(items, 1.1, 1.4, 42), naive);
    }
}
