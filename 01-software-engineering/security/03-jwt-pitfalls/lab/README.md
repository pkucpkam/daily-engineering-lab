# SEC-03 · Lab — Giả mạo token

> **Mục tiêu:** tấn công một verifier viết sai theo ba cách, rồi vá.
> **Thời lượng:** 60 phút · **Cấp:** L2 · Chỉ cần JDK 21.
> ✅ **Phần tấn công (nhiệm vụ 1, cột "Bản lỗi") đã chạy** (JDK 21, 2026-12-25): `none` và HS/RS confusion đều cho ra `ADMIN`; nhiệm vụ 2–4 chưa. Verifier cố ý sai: đừng chép vào dự án.

`JwtLab.java`:
```java
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

public class JwtLab {
    static final Base64.Encoder ENC = Base64.getUrlEncoder().withoutPadding();
    static final Base64.Decoder DEC = Base64.getUrlDecoder();
    static KeyPair keys;

    static String b64(String json) { return ENC.encodeToString(json.getBytes(StandardCharsets.UTF_8)); }

    static byte[] rsaSign(String input) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(keys.getPrivate()); s.update(input.getBytes(StandardCharsets.US_ASCII));
        return s.sign();
    }
    static boolean rsaValid(String input, byte[] signature) throws Exception {
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initVerify(keys.getPublic()); s.update(input.getBytes(StandardCharsets.US_ASCII));
        return s.verify(signature);
    }
    static byte[] hmac(String input, byte[] key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(input.getBytes(StandardCharsets.US_ASCII));
    }

    /** ❌ Verifier viết sai: làm theo "alg" trong token. */
    static String vulnerableVerify(String token) throws Exception {
        String[] part = token.split("\\.", -1);
        String header = new String(DEC.decode(part[0]), StandardCharsets.UTF_8);
        String input = part[0] + "." + part[1];
        boolean valid;
        if (header.contains("\"none\"")) valid = true;
        else if (header.contains("\"HS256\"")) valid = MessageDigest.isEqual(hmac(input, keys.getPublic().getEncoded()), DEC.decode(part[2]));
        else valid = rsaValid(input, DEC.decode(part[2]));
        return valid ? new String(DEC.decode(part[1]), StandardCharsets.UTF_8) : "BỊ TỪ CHỐI";
    }

    /** ✅ Bạn viết: chỉ chấp nhận RS256, kiểm tra cả exp và aud. */
    static String safeVerify(String token) throws Exception {
        throw new UnsupportedOperationException("phần của bạn");
    }

    public static void main(String[] args) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();

        String input = b64("{\"alg\":\"RS256\"}") + "." + b64("{\"sub\":\"an\",\"role\":\"USER\"}");
        String real = input + "." + ENC.encodeToString(rsaSign(input));
        System.out.println("token thật      -> " + vulnerableVerify(real));

        String admin = b64("{\"sub\":\"an\",\"role\":\"ADMIN\"}");
        String tampered = real.split("\\.")[0] + "." + admin + "." + real.split("\\.")[2];
        System.out.println("sửa payload     -> " + vulnerableVerify(tampered));

        String none = b64("{\"alg\":\"none\"}") + "." + admin + ".";
        System.out.println("alg=none        -> " + vulnerableVerify(none));

        String hsInput = b64("{\"alg\":\"HS256\"}") + "." + admin;
        String confused = hsInput + "." + ENC.encodeToString(hmac(hsInput, keys.getPublic().getEncoded()));   // khóa CÔNG KHAI
        System.out.println("HS/RS confusion -> " + vulnerableVerify(confused));
    }
}
```

## Nhiệm vụ
1. **Dự đoán** bốn dòng in ra, rồi chạy.

| Token | Dự đoán | Bản lỗi | Bản sửa |
| :--- | :--- | :--- | :--- |
| thật | | | |
| sửa payload | | | |
| `alg=none` | | | |
| HS/RS confusion | | | |

2. Viết `safeVerify`. Thêm token hết hạn, sai `aud`, chữ ký rỗng, thiếu phần.
3. Dò bí mật yếu: ký HS256 bằng một từ trong danh sách 1.000 mật khẩu phổ biến (tự tạo), viết vòng lặp dò. Bao nhiêu lần thử mỗi giây trên máy bạn? 256 bit ngẫu nhiên thì mất bao lâu?
4. Cùng bộ token, thử với `NimbusJwtDecoder` cấu hình như [README §4.2](../README.md).

## Khi gặp lỗi
- `Illegal base64 character`: dùng Base64 thường thay vì URL.
- So chữ ký bằng `Arrays.equals`: chạy được, nhưng dùng `MessageDigest.isEqual` để thời gian so sánh không lộ thông tin.
