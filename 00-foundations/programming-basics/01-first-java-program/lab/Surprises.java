/** Năm điều bất ngờ. Đoán từng dòng trước khi chạy: java Surprises.java */
public class Surprises {
    public static void main(String[] args) {
        System.out.println("1) 7 / 2            = " + 7 / 2);
        System.out.println("2) 7 / 2.0          = " + 7 / 2.0);
        System.out.println("3) 0.1 + 0.2        = " + (0.1 + 0.2));

        int price = 2_000_000_000;
        System.out.println("4) 2 tỉ + 2 tỉ      = " + (price + price));

        String typed = new String("admin");
        System.out.println("5) typed == admin   = " + (typed == "admin") + ", equals = " + typed.equals("admin"));
    }
}
