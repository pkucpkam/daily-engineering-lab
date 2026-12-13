package lab.performance.jmh;

import java.util.ArrayList;
import java.util.List;

/**
 * Các benchmark "tự viết" phổ biến — và vì sao số của chúng không đáng tin.
 * Không dùng JMH ở đây để bạn thấy rõ cái sai.
 */
public final class NaiveTiming {

    /** Hàm băm thuần Java (giống finalizer của MurmurHash3) — ~10 phép nhân/xor, không có side effect. */
    public static long mix(long v) {
        for (int r = 0; r < 4; r++) {
            v ^= v >>> 33;
            v *= 0xff51afd7ed558ccdL;
            v ^= v >>> 29;
        }
        return v;
    }

    /** ❌ Gọi mix() nhưng bỏ kết quả: sau khi inline, C2 thấy kết quả không ai dùng → xóa cả vòng lặp. */
    public static double deadLoopNsPerOp(int iterations) {
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            mix(i);
        }
        return (System.nanoTime() - t0) / (double) iterations;
    }

    /** Cùng phép tính nhưng gộp kết quả và trả ra ngoài → JIT không xóa được. */
    public static double liveLoopNsPerOp(int iterations, long[] sink) {
        long acc = 0;
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            acc ^= mix(i);
        }
        long t = System.nanoTime() - t0;
        sink[0] = acc;
        return t / (double) iterations;
    }

    /** Đo lần đầu (interpreter + class loading) rồi đo lại sau khi JIT đã nóng. */
    public static double[] coldVsWarmMicros(int size, int warmRounds) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < size; i++) items.add("item-" + i);
        long t0 = System.nanoTime();
        String r = Concat.builder(items);
        double cold = (System.nanoTime() - t0) / 1_000.0;
        int len = r.length();
        for (int i = 0; i < warmRounds; i++) len += Concat.builder(items).length();
        long t1 = System.nanoTime();
        r = Concat.builder(items);
        double warm = (System.nanoTime() - t1) / 1_000.0;
        if (len + r.length() == 42) System.out.print("");   // dùng kết quả
        return new double[]{cold, warm};
    }

    private NaiveTiming() {
    }
}
