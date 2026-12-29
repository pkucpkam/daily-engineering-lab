/** Chương trình có lỗi. Đọc stack trace, tìm nguyên nhân bằng debugger. Chạy: java BrokenAverage.java */
public class BrokenAverage {
    public static void main(String[] args) {
        String[] customers = {"An", "Bình", "Chi"};
        int[][] payments = {{50, 70}, {30}, {}};
        for (int i = 0; i < customers.length; i++) {
            System.out.println(customers[i] + ": trung bình " + average(payments[i]));
        }
    }

    static int average(int[] values) {
        int sum = 0;
        for (int i = 1; i < values.length; i++) {
            sum += values[i];
        }
        return sum / values.length;
    }
}
