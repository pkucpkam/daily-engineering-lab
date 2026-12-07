package com.lab.conc;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Child-JVM incident simulator producing authentic production symptoms for jcmd Thread.print:
 * 1. HikariPool-like pool exhaustion: 2 holders sleep inside DB query while 12 HTTP threads are WAITING.
 * 2. Monitor BLOCKED chain: 1 owner holds lock while 4 payment threads are BLOCKED waiting to lock.
 * 3. CPU-spinning RUNNABLE worker thread.
 */
public final class StarvationIncidentSimulator {

    private static final Object ORDER_MONITOR = new Object();

    private StarvationIncidentSimulator() {
    }

    public static final class SimulatedHikariPool {
        private final Semaphore permits = new Semaphore(2, true);

        public void getConnectionAndQuery(long queryMs) throws InterruptedException {
            permits.acquire(); // Simulates threads WAITING on HikariPool / Semaphore.acquire
            try {
                executeSlowJdbcQuery(queryMs);
            } finally {
                permits.release();
            }
        }

        private void executeSlowJdbcQuery(long queryMs) throws InterruptedException {
            Thread.sleep(queryMs);
        }
    }

    public static void runIncidentUntilDestroyed() throws InterruptedException {
        SimulatedHikariPool hikariPool = new SimulatedHikariPool();
        CountDownLatch dbHoldersEntered = new CountDownLatch(2);
        CountDownLatch monitorOwnerEntered = new CountDownLatch(1);
        AtomicBoolean keepSpinning = new AtomicBoolean(true);

        // 2 threads acquire the 2 DB permits and stall inside simulated slow JDBC query
        for (int i = 1; i <= 2; i++) {
            Thread holder = new Thread(() -> {
                try {
                    dbHoldersEntered.countDown();
                    hikariPool.getConnectionAndQuery(15_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "db-leak-worker-" + i);
            holder.setDaemon(true);
            holder.start();
        }
        dbHoldersEntered.await();
        Thread.sleep(50);

        // 12 HTTP threads stack up WAITING on SimulatedHikariPool.getConnectionAndQuery -> Semaphore.acquire
        for (int i = 1; i <= 12; i++) {
            Thread http = new Thread(() -> {
                try {
                    hikariPool.getConnectionAndQuery(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "http-nio-8080-exec-" + i);
            http.setDaemon(true);
            http.start();
        }

        // 1 lock owner + 4 BLOCKED payment threads
        Thread lockOwner = new Thread(() -> {
            synchronized (ORDER_MONITOR) {
                monitorOwnerEntered.countDown();
                try {
                    Thread.sleep(15_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "order-lock-owner");
        lockOwner.setDaemon(true);
        lockOwner.start();
        monitorOwnerEntered.await();

        for (int i = 1; i <= 4; i++) {
            Thread blocked = new Thread(() -> {
                synchronized (ORDER_MONITOR) {
                    System.out.println("Acquired");
                }
            }, "payment-blocked-" + i);
            blocked.setDaemon(true);
            blocked.start();
        }

        // 1 CPU-spinning RUNNABLE thread
        Thread spinner = new Thread(() -> {
            long x = 1;
            while (keepSpinning.get()) {
                x = (x * 6364136223846793005L) + 1;
                if (x == 0) {
                    System.out.print("");
                }
            }
        }, "regex-cpu-spinner");
        spinner.setDaemon(true);
        spinner.start();

        Thread.sleep(200);
        System.out.println("INCIDENT_READY_PID=" + ProcessHandle.current().pid());
        System.out.flush();
        Thread.sleep(20_000);
    }
}
