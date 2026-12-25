# AI-02 · Lab — Embedding trong Java thuần

> **Mục tiêu:** tải một model nhỏ, tính vector trong JVM, quan sát điểm mạnh và yếu.
> **Thời lượng:** 90 phút · **Cấp:** L2
> ⚠️ **Chưa chạy kiểm chứng.** Tải khoảng 500 MB; cần khoảng 2 GB RAM trống.

## 1. Model
Từ [intfloat/multilingual-e5-small](https://huggingface.co/intfloat/multilingual-e5-small/tree/main) tải `tokenizer.json` và file ONNX trong thư mục `onnx/` vào `model/`. **Không commit** model; thêm `model/` vào `.gitignore`.

## 2. Phụ thuộc
```xml
<dependency><groupId>com.microsoft.onnxruntime</groupId><artifactId>onnxruntime</artifactId><version>1.20.0</version></dependency>
<dependency><groupId>ai.djl.huggingface</groupId><artifactId>tokenizers</artifactId><version>0.31.1</version></dependency>
```
Kiểm tra phiên bản mới nhất trên Maven Central trước khi dùng.

## 3. Chương trình
Dùng `LocalEmbedder` ở [README §4.1](../README.md):
```java
List<String> sentences = List.of(
        "Tôi quên mật khẩu", "Đặt lại mật khẩu khi không đăng nhập được", "How do I reset my password?",
        "Sản phẩm này được hoàn tiền", "Sản phẩm này không được hoàn tiền",
        "Lỗi ORA-00054 khi khóa bảng", "Lỗi ORA-01555 khi đọc dữ liệu",
        "Hôm nay trời mưa ở Hà Nội", "Consumer bị rebalance liên tục", "Kafka group mất ổn định");
try (LocalEmbedder embedder = new LocalEmbedder(Path.of("model/model.onnx"), Path.of("model/tokenizer.json"))) {
    List<float[]> vectors = new ArrayList<>();
    for (String sentence : sentences) vectors.add(embedder.embedPassage(sentence));
    for (int i = 0; i < vectors.size(); i++) {
        for (float[] other : vectors) System.out.printf("%.2f ", dot(vectors.get(i), other));
        System.out.println(" " + sentences.get(i));
    }
}
```

## 4. Dự đoán trước
| Cặp | Dự đoán (cao/thấp) | Cosine |
| :--- | :--- | ---: |
| quên mật khẩu – đặt lại mật khẩu | | |
| quên mật khẩu – reset my password | | |
| được hoàn tiền – **không** được hoàn tiền | | |
| ORA-00054 – ORA-01555 | | |
| quên mật khẩu – trời mưa | | |

## 5. Thí nghiệm
1. Kiểm tra độ dài vector ≈ 1 trước và sau `normalize`.
2. Bỏ tiền tố: thứ hạng có đổi không?
3. Gõ "hòa" dạng NFD (`Normalizer.Form.NFD`), bỏ bước NFC: vector có khác không?
4. Đo thời gian 200 đoạn ~300 token; suy ra thời gian cho toàn repo.

## Khi gặp lỗi
- `Unexpected input`/thiếu đầu vào: in `session.getInputNames()`; mỗi bản xuất ONNX đòi tập đầu vào khác nhau.
- `ClassCastException` ở `getValue()`: đầu ra đầu tiên không phải `[batch][token][chiều]`; in `session.getOutputInfo()`.
- `ARRAY_BOUNDS` khi quá 512 token: cắt đoạn nhỏ hơn.
