import java.util.concurrent.Callable;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Legacy corner (Java 7 / JBoss AS 7.1.1 before CompletableFuture in Java 8):
 * Parallel 3-service fan-out using ExecutorService + Future.get(remainingBudget, MILLISECONDS).
 * Note the verbosity & blocking caller thread compared to CompletableFuture composition.
 *
 * Run standalone: java Java7CompletionServiceComparison.java
 */
public class Java7CompletionServiceComparison {

    public static void main(String[] args) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        long totalBudgetMs = 90L;
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(totalBudgetMs);

        try {
            Future<String> inventoryFuture = executor.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    Thread.sleep(40);
                    return "INV:OK";
                }
            });
            Future<String> pricingFuture = executor.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    Thread.sleep(50);
                    return "PRICE:240";
                }
            });
            Future<String> fraudFuture = executor.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    Thread.sleep(200); // Slow call exceeding 90ms global budget
                    return "FRAUD:LOW";
                }
            });

            String inv = getWithFallback(inventoryFuture, deadlineNanos, "INV:FALLBACK");
            String price = getWithFallback(pricingFuture, deadlineNanos, "PRICE:FALLBACK");
            String fraud = getWithFallback(fraudFuture, deadlineNanos, "FRAUD:TIMEOUT_FALLBACK");

            System.out.println("Java 7 Future result -> " + inv + " | " + price + " | " + fraud);

            // CompletionService retrieves results in completion order (Java 7 alternative to anyOf)
            CompletionService<String> ecs = new ExecutorCompletionService<String>(executor);
            ecs.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    Thread.sleep(80);
                    return "region-sg";
                }
            });
            ecs.submit(new Callable<String>() {
                @Override
                public String call() throws Exception {
                    Thread.sleep(15);
                    return "region-vn";
                }
            });
            String fastest = ecs.take().get();
            System.out.println("Java 7 ExecutorCompletionService first-done -> " + fastest);
        } catch (ExecutionException e) {
            throw new RuntimeException(e);
        } finally {
            executor.shutdownNow();
        }
    }

    private static String getWithFallback(Future<String> f, long deadlineNanos, String fallback)
            throws InterruptedException {
        long remainingNanos = Math.max(0L, deadlineNanos - System.nanoTime());
        try {
            return f.get(remainingNanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException | ExecutionException e) {
            f.cancel(true);
            return fallback;
        }
    }
}
