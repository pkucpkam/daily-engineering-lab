package lab.security.audit;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Mỗi khách một khóa dữ liệu, khóa đó được bọc bằng khóa chủ. Xóa khóa của một khách
 * là mọi bản mã của người đó, kể cả trong backup cũ, không còn đọc được.
 */
public final class CustomerVault {
    private static final int NONCE_BYTES = 12;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SecretKey masterKey;
    private final SecretKeySpec lookupKey;
    private final Map<Long, byte[]> wrappedKeys = new HashMap<>();

    public CustomerVault(byte[] masterKey, byte[] lookupKey) {
        this.masterKey = new SecretKeySpec(masterKey, "AES");
        this.lookupKey = new SecretKeySpec(lookupKey, "HmacSHA256");
    }

    public byte[] encrypt(long customerId, String plainText) {
        byte[] wrapped = wrappedKeys.computeIfAbsent(customerId, id -> crypt(Cipher.ENCRYPT_MODE, masterKey, randomBytes(32), id));
        SecretKey dataKey = new SecretKeySpec(crypt(Cipher.DECRYPT_MODE, masterKey, wrapped, customerId), "AES");
        return crypt(Cipher.ENCRYPT_MODE, dataKey, plainText.getBytes(StandardCharsets.UTF_8), customerId);
    }

    public Optional<String> decrypt(long customerId, byte[] cipherText) {
        return Optional.ofNullable(wrappedKeys.get(customerId))
                .map(wrapped -> new SecretKeySpec(crypt(Cipher.DECRYPT_MODE, masterKey, wrapped, customerId), "AES"))
                .map(dataKey -> new String(crypt(Cipher.DECRYPT_MODE, dataKey, cipherText, customerId), StandardCharsets.UTF_8));
    }

    public void forget(long customerId) {
        wrappedKeys.remove(customerId);
    }

    /** Dùng để tìm theo số điện thoại mà không giải mã cả bảng. Cùng đầu vào thì cùng kết quả. */
    public String lookupHash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(lookupKey);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    /** Bản mã = nonce + AES-GCM. Mã khách nằm trong AAD: chép bản mã sang khách khác thì giải mã lỗi. */
    private static byte[] crypt(int mode, SecretKey key, byte[] input, long customerId) {
        try {
            boolean encrypting = mode == Cipher.ENCRYPT_MODE;
            byte[] nonce = encrypting ? randomBytes(NONCE_BYTES) : Arrays.copyOf(input, NONCE_BYTES);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(Long.toString(customerId).getBytes(StandardCharsets.UTF_8));
            if (!encrypting) {
                return cipher.doFinal(input, NONCE_BYTES, input.length - NONCE_BYTES);
            }
            byte[] encrypted = cipher.doFinal(input);
            byte[] output = Arrays.copyOf(nonce, NONCE_BYTES + encrypted.length);
            System.arraycopy(encrypted, 0, output, NONCE_BYTES, encrypted.length);
            return output;
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("Không giải mã được: sai khóa, sai khách hoặc dữ liệu bị sửa", failure);
        }
    }

    private static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
