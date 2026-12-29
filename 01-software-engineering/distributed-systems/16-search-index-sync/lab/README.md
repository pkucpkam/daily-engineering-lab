# DIST-16 · Lab — Hai bản sao, một sự thật

> **Mục tiêu:** làm index lệch mà không có lỗi nào, rồi dùng phiên bản và ghi song song để nó không thể lệch.
> **Thời lượng:** 45 phút · **Cấp:** L2
> ✅ Đã chạy ngày 29/12/2026: 5/5 test xanh (JDK 26 với `--release 21`, Windows 11, khoảng 10 giây). Lab **mô phỏng** phiên bản và alias của Elasticsearch trong bộ nhớ; chưa chạy với Elasticsearch thật.

## 0. Yêu cầu môi trường
JDK 21 trở lên, Maven 3.9+. Không cần Docker.

## 1. Cấu trúc
```text
lab/src/
├── main/java/lab/distributed/search/
│   ├── SearchCluster.java     # index, alias, chỉ nhận phiên bản mới hơn
│   └── ProductIndexer.java    # áp sự kiện, ghi song song, chép lại từ ảnh chụp
└── test/java/lab/distributed/search/SearchSyncTest.java
```
Mô phỏng để bạn điều khiển được *thứ tự tới*, thứ mà cụm thật không cho bạn chọn.

## 2. Các bước thí nghiệm

### Bước 1 — Dự đoán
Với mỗi test, che phần `assertThat` và **ghi dự đoán** kết quả tìm.

### Bước 2 — Chạy
```bash
mvn -B clean verify
```

### Bước 3 — Đổi thứ tự
Trong `rebuildingWithDualWritesLosesNothing`, chuyển `indexer.alsoWriteTo(NEW)` xuống *sau* hai sự kiện. Dòng nào đỏ? Vì sao dòng còn lại cũng sai?

### Bước 4 — Bỏ dấu vết xóa
Sửa `SearchCluster.delete` để gỡ hẳn tài liệu. Test nào đỏ? Đây là điều xảy ra với Elasticsearch thật khi sự kiện trễ hơn `index.gc_deletes`.

## 3. Kết quả tham khảo

| Tình huống | Index giữ | Đúng? |
| :--- | :--- | :---: |
| Dual write, hai lời gọi đảo thứ tự | áo đỏ (cũ) | ❌ |
| Có phiên bản: tới theo thứ tự 2, 1, 2 | áo xanh | ✅ |
| Sự kiện sửa tới sau khi đã xóa | không có | ✅ |
| Dựng lại, chụp trước, không ghi song song | áo đỏ (cũ) | ❌ |
| Dựng lại, ghi song song trước | áo xanh | ✅ |

## 4. Chạy với Elasticsearch thật (tùy chọn, chưa kiểm chứng)
```bash
docker run --rm -p 9200:9200 -e discovery.type=single-node -e xpack.security.enabled=false docker.elastic.co/elasticsearch/elasticsearch:8.17.0
curl -X PUT "localhost:9200/products_v1/_doc/1?version=2&version_type=external" -H "Content-Type: application/json" -d '{"name":"áo xanh"}'
curl -X PUT "localhost:9200/products_v1/_doc/1?version=1&version_type=external" -H "Content-Type: application/json" -d '{"name":"áo đỏ"}'
```
Lệnh thứ hai phải trả 409. Cấu hình tắt bảo mật chỉ dùng trên máy cá nhân.

## 5. Dọn dẹp
```bash
mvn clean
```
