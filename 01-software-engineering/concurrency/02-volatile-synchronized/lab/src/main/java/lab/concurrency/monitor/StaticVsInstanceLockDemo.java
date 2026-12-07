package lab.concurrency.monitor;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Minh họa 2 đặc tính cốt lõi của intrinsic lock (synchronized):
 * 1) Reentrancy: cùng 1 thread đã giữ monitor của object có thể bước tiếp vào method synchronized khác
 *    trên chính object đó (tăng recursion count) mà không bị self-deadlock.
 * 2) static synchronized khóa Class object (StaticVsInstanceLockDemo.class), hoàn toàn KHÁC với
 *    instance synchronized khóa `this` -> hai lời gọi không hề chặn lẫn nhau!
 */
public final class StaticVsInstanceLockDemo {

    private int reentrantValue = 0;

    public synchronized int outerReentrant(int delta) {
        return innerReentrant(delta);
    }

    public synchronized int innerReentrant(int delta) {
        reentrantValue += delta;
        return reentrantValue;
    }

    public static synchronized boolean holdStaticClassLockAndAwait(
            CountDownLatch staticEntered,
            CountDownLatch instanceEntered) throws InterruptedException {
        staticEntered.countDown();
        // Đợi xem instance synchronized có vào được song song khi đang giữ Class lock không!
        return instanceEntered.await(500, TimeUnit.MILLISECONDS);
    }

    public synchronized void enterInstanceLock(CountDownLatch instanceEntered) {
        instanceEntered.countDown();
    }
}
