package lab.performance.queueing;

import java.util.PriorityQueue;

/**
 * 10.000 request đến cùng lúc → HTTP thread pool (T thread) → mỗi request: CPU 2ms rồi giữ 1 DB connection 10ms.
 * DB pool có C connection. Request ở đâu khi chờ?
 *   - chờ worker thread  = accept queue / backlog (không hiện trên metric của app!)
 *   - chờ DB connection  = pool pending (Hikari: threadsAwaitingConnection)
 */
public final class HiddenQueues {

    public record Result(int threads, int connections, double avgWaitThreadMs, double avgWaitConnMs,
                         double avgResponseMs, double makespanMs, int peakWaitingForThread,
                         int peakWaitingForConn, double throughputPerSec) {
    }

    public static Result simulate(int requests, int threads, int connections, double cpuMs, double dbMs) {
        PriorityQueue<Double> freeThreads = new PriorityQueue<>();
        PriorityQueue<Double> freeConns = new PriorityQueue<>();
        for (int i = 0; i < threads; i++) freeThreads.add(0.0);
        for (int i = 0; i < connections; i++) freeConns.add(0.0);

        double[] threadStart = new double[requests];
        double[] connStart = new double[requests];
        double[] cpuEnd = new double[requests];
        double[] done = new double[requests];
        double sumWaitThread = 0, sumWaitConn = 0, sumResp = 0, makespan = 0;

        for (int i = 0; i < requests; i++) {                   // tất cả đến lúc t = 0, xử lý FIFO
            double ts = freeThreads.poll();
            double ce = ts + cpuMs;
            double cs = Math.max(ce, freeConns.poll());
            double d = cs + dbMs;
            freeConns.add(d);
            freeThreads.add(d);                                // thread bị giữ trong lúc chờ + dùng connection
            threadStart[i] = ts;
            cpuEnd[i] = ce;
            connStart[i] = cs;
            done[i] = d;
            sumWaitThread += ts;
            sumWaitConn += cs - ce;
            sumResp += d;
            makespan = Math.max(makespan, d);
        }

        // Đỉnh hàng đợi: lấy mẫu mỗi 1ms
        int peakT = 0, peakC = 0;
        for (double t = 0; t < makespan; t += 1.0) {
            int wt = 0, wc = 0;
            for (int i = 0; i < requests; i++) {
                if (threadStart[i] > t) wt++;
                else if (cpuEnd[i] <= t && connStart[i] > t) wc++;
            }
            peakT = Math.max(peakT, wt);
            peakC = Math.max(peakC, wc);
            if (t > 50) break;                                 // đỉnh luôn nằm ở đầu (burst)
        }
        return new Result(threads, connections, sumWaitThread / requests, sumWaitConn / requests,
                sumResp / requests, makespan, peakT, peakC, requests / makespan * 1000);
    }

    private HiddenQueues() {
    }
}
