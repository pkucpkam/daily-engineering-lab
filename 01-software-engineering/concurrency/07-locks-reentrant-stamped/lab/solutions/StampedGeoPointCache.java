import java.util.concurrent.locks.StampedLock;

/**
 * Reference solution: Classic JDK StampedLock pattern combining optimistic read
 * with lock upgrade (tryConvertToWriteLock) for conditional move.
 *
 * Run standalone: java StampedGeoPointCache.java
 */
public class StampedGeoPointCache {

    private double x;
    private double y;
    private final StampedLock sl = new StampedLock();

    public StampedGeoPointCache(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public double distanceFromOrigin() {
        long stamp = sl.tryOptimisticRead();
        double currentX = this.x;
        double currentY = this.y;
        if (!sl.validate(stamp)) {
            stamp = sl.readLock();
            try {
                currentX = this.x;
                currentY = this.y;
            } finally {
                sl.unlockRead(stamp);
            }
        }
        return Math.hypot(currentX, currentY);
    }

    public void move(double deltaX, double deltaY) {
        long stamp = sl.writeLock();
        try {
            x += deltaX;
            y += deltaY;
        } finally {
            sl.unlockWrite(stamp);
        }
    }

    public boolean moveIfAt(double expectedX, double expectedY, double newX, double newY) {
        long stamp = sl.readLock();
        try {
            while (this.x == expectedX && this.y == expectedY) {
                long writeStamp = sl.tryConvertToWriteLock(stamp);
                if (writeStamp != 0L) {
                    stamp = writeStamp;
                    this.x = newX;
                    this.y = newY;
                    return true;
                } else {
                    sl.unlockRead(stamp);
                    stamp = sl.writeLock();
                }
            }
            return false;
        } finally {
            sl.unlock(stamp);
        }
    }

    public static void main(String[] args) {
        StampedGeoPointCache point = new StampedGeoPointCache(3.0, 4.0);
        System.out.println("Initial distance: " + point.distanceFromOrigin());
        boolean moved = point.moveIfAt(3.0, 4.0, 6.0, 8.0);
        System.out.println("Conditional upgrade moved=" + moved + " | New distance: " + point.distanceFromOrigin());
    }
}
