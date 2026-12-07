import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Reference production pattern for JDK 21 Virtual Threads:
 * 1. Backpressure downstream DB access with a bounded Semaphore (not relying on unbounded VTs).
 * 2. Replace synchronized blocks around blocking IO with ReentrantLock to avoid carrier pinning.
 * 3. Pass explicit shared/immutable helpers instead of ThreadLocal caching per virtual thread.
 *
 * Run standalone: java DbRateLimitedVirtualThreadService.java
 */
public class DbRateLimitedVirtualThreadService {

    private final Semaphore dbPermit = new Semaphore(20);
    private final ReentrantLock auditLock = new ReentrantLock();
    private long auditedCount = 0;

    public String handleRequest(int requestId) throws InterruptedException {
        dbPermit.acquire();
        try {
            Thread.sleep(15); // Simulated non-pinning DB IO while holding permit <= 20
        } finally {
            dbPermit.release();
        }

        auditLock.lock();
        try {
            auditedCount++;
        } finally {
            auditLock.unlock();
        }
        return "ok-" + requestId + "@vt=" + Thread.currentThread().isVirtual();
    }

    public static void main(String[] args) throws Exception {
        DbRateLimitedVirtualThreadService service = new DbRateLimitedVirtualThreadService();
        int requests = 200;
        long start = System.currentTimeMillis();
        List<Future<String>> futures = new ArrayList<>(requests);

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < requests; i++) {
                final int id = i;
                futures.add(executor.submit(() -> service.handleRequest(id)));
            }
        }
        long elapsedMs = System.currentTimeMillis() - start;
        System.out.println("Handled " + futures.size() + " VT requests via Semaphore(20) in "
                + elapsedMs + " ms | sample=" + futures.get(0).get()
                + " | auditedCount=" + service.auditedCount);
    }
}
