package lab.performance.queueing;

import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * Mô phỏng hàng đợi M/M/1 (đến ngẫu nhiên Poisson, thời gian phục vụ mũ, 1 server, FIFO) bằng thời gian ảo.
 * Với FIFO một server: departure_i = max(arrival_i, departure_{i-1}) + service_i — không cần event queue.
 */
public final class MM1Simulator {

    public record Result(double utilization, double lambda, double meanServiceTime,
                         double meanResponseTime, double p99ResponseTime,
                         double timeAvgInSystem, double littleL) {

        /** Lý thuyết M/M/1: W = S / (1 − ρ). */
        public double theoryMeanResponse() {
            return meanServiceTime / (1 - utilization);
        }
    }

    static double exp(SplittableRandom r, double mean) {
        return -mean * Math.log(1 - r.nextDouble());
    }

    /**
     * @param utilization ρ = λ·S (0 < ρ < 1)
     * @param serviceMs   thời gian phục vụ trung bình S (ms)
     */
    public static Result simulate(double utilization, double serviceMs, int n, long seed) {
        SplittableRandom r = new SplittableRandom(seed);
        double lambda = utilization / serviceMs;               // request/ms
        double[] arrival = new double[n];
        double[] departure = new double[n];
        double[] response = new double[n];
        double t = 0;
        double prevDeparture = 0;
        double sumService = 0;
        for (int i = 0; i < n; i++) {
            t += exp(r, 1 / lambda);
            double s = exp(r, serviceMs);
            sumService += s;
            double start = Math.max(t, prevDeparture);
            arrival[i] = t;
            departure[i] = start + s;
            response[i] = departure[i] - t;
            prevDeparture = departure[i];
        }
        // Bỏ 10% đầu (hệ chưa ổn định — "warmup" của hàng đợi)
        int from = n / 10;
        double sumW = 0;
        for (int i = from; i < n; i++) sumW += response[i];
        int m = n - from;
        double meanW = sumW / m;
        double[] sorted = Arrays.copyOfRange(response, from, n);
        Arrays.sort(sorted);
        double p99 = sorted[(int) Math.ceil(0.99 * m) - 1];

        // Đo L ĐỘC LẬP với Little: tích phân số request trong hệ theo thời gian (quét sự kiện đến/đi)
        double windowStart = arrival[from];
        double windowEnd = arrival[n - 1];
        double area = 0;
        for (int i = 0; i < n; i++) {
            double a = Math.max(arrival[i], windowStart);
            double d = Math.min(departure[i], windowEnd);
            if (d > a) area += d - a;                           // request i có mặt trong [a, d)
        }
        double timeAvgL = area / (windowEnd - windowStart);
        double measuredLambda = (n - 1 - from) / (windowEnd - windowStart);
        return new Result(utilization, measuredLambda, sumService / n, meanW, p99, timeAvgL, measuredLambda * meanW);
    }

    private MM1Simulator() {
    }
}
