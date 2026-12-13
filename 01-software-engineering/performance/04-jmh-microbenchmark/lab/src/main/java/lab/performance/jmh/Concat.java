package lab.performance.jmh;

import java.util.List;
import java.util.stream.Collectors;

/** Bốn cách nối một danh sách chuỗi bằng dấu phẩy — cùng kết quả, chi phí khác nhau. */
public final class Concat {

    /** ❌ `+=` trong vòng lặp: mỗi vòng tạo String mới và copy toàn bộ phần đã có → O(n²) ký tự được copy. */
    public static String plusInLoop(List<String> items) {
        String s = "";
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) s += ",";
            s += items.get(i);
        }
        return s;
    }

    /** StringBuilder một lần, mảng nội bộ nhân đôi khi đầy → O(n) khấu hao. */
    public static String builder(List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    /** StringBuilder với capacity tính trước — không phải resize. */
    public static String builderPresized(List<String> items) {
        int len = Math.max(0, items.size() - 1);
        for (String it : items) len += it.length();
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    /** String.join → StringJoiner (JDK 17+: tính tổng độ dài rồi copy một lần). */
    public static String join(List<String> items) {
        return String.join(",", items);
    }

    public static String streamJoining(List<String> items) {
        return items.stream().collect(Collectors.joining(","));
    }

    private Concat() {
    }
}
