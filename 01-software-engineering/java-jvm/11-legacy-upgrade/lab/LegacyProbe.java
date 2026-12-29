import java.io.ByteArrayOutputStream;
import java.io.OutputStreamWriter;
import java.lang.reflect.Field;
import java.nio.charset.Charset;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Viết bằng cú pháp Java 7 để cùng một file chạy được trên JDK cũ lẫn JDK mới. */
public class LegacyProbe {
    public static void main(String[] args) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        Date moment = new Date(1801378800000L);

        print("java.version", System.getProperty("java.version"));
        print("default charset", Charset.defaultCharset().name());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        OutputStreamWriter writer = new OutputStreamWriter(bytes);
        writer.write("\u0110\u01a1n h\u00e0ng");
        writer.close();
        print("bytes of 'Don hang' (co dau)", String.valueOf(bytes.size()));

        print("date en_US", DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.US).format(moment));
        print("date vi_VN", DateFormat.getDateInstance(DateFormat.SHORT, new Locale("vi", "VN")).format(moment));
        print("money vi_VN", NumberFormat.getCurrencyInstance(new Locale("vi", "VN")).format(1234567));

        print("javax.xml.bind", present("javax.xml.bind.JAXBContext"));
        print("sun.misc.BASE64Encoder", present("sun.misc.BASE64Encoder"));
        print("Thread.stop()", stopThread());
        print("reflect String.value", readPrivateField());
    }

    private static String present(String className) {
        try {
            Class.forName(className);
            return "present";
        } catch (ClassNotFoundException missing) {
            return "MISSING";
        }
    }

    private static String readPrivateField() {
        try {
            Field field = String.class.getDeclaredField("value");
            field.setAccessible(true);
            return "allowed";
        } catch (Exception refused) {
            return refused.getClass().getSimpleName();
        }
    }

    private static String stopThread() {
        try {
            Thread idle = new Thread();
            Thread.class.getMethod("stop").invoke(idle);
            return "works";
        } catch (NoSuchMethodException removed) {
            return "REMOVED";
        } catch (Exception refused) {
            return String.valueOf(refused.getCause());
        }
    }

    /** In ký tự ngoài ASCII dưới dạng mã, để khác biệt không bị console che mất. */
    private static void print(String name, String value) {
        StringBuilder visible = new StringBuilder();
        for (char c : value.toCharArray()) {
            visible.append(c >= 32 && c < 127 ? String.valueOf(c) : String.format("\\u%04x", (int) c));
        }
        System.out.printf("%-30s %s%n", name, visible);
    }
}
