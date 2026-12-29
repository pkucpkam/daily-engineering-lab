# DIST-16 · Đáp án — Tìm kiếm với Elasticsearch và đồng bộ từ database

> ⚠️ Chỉ mở sau khi đã tự làm.

### E1
<details><summary>Xem đáp án</summary>

`giay → 1, 2` · `chay → 1` · `bo → 1` · `nam → 1, 2` · `da → 2`.

"giầy nam" qua analyzer thành `giay`, `nam`: ra **cả hai**, vì bỏ dấu làm "giầy" và "giày" thành một. Bỏ dấu tình cờ sửa luôn lỗi chính tả này. Nhưng "dày" thì thành `day`, không ra.
</details>

### E2
<details><summary>Xem đáp án</summary>

(a) PostgreSQL. (b) Elasticsearch. (c) Kho log chuyên dụng (Elasticsearch, Loki), không phải DB nghiệp vụ. (d) PostgreSQL full-text: 400.000 là nhỏ và cần nhất quán ngay.
</details>

### E3
<details><summary>Xem đáp án</summary>

Kết quả tìm: index. Giá khi thanh toán: DB. Chi tiết: DB. "Vừa tạo": DB. Gợi ý: index.
</details>

### E4
<details><summary>Xem đáp án</summary>

Tạo → ghi song song → chép → đối chiếu → đổi alias → (vài ngày) xóa index cũ. Đổi chỗ *ghi song song* và *chép* làm mất thay đổi xảy ra trong lúc chép. Xóa index cũ ngay thì không mất dữ liệu nhưng mất đường lùi.
</details>

### E5
<details><summary>Xem đáp án</summary>

"áo đỏ" (sai); "áo xanh"; trống; "áo đỏ" (sai); "áo xanh" và không có quần.

Đổi thành `>`: **không test nào đỏ**. Sự kiện trùng cùng phiên bản được ghi lại lần nữa với cùng nội dung: kết quả vẫn đúng, chỉ tốn công. Elasticsearch có cả hai kiểu: `external` (phải lớn hơn) và `external_gte` (lớn hơn hoặc bằng). Kiểu sau hữu ích khi muốn ghi đè lại nội dung cùng phiên bản, ví dụ sau khi sửa bug của indexer.
</details>

### E6
<details><summary>Xem đáp án</summary>

```java
while (db.hasNext() || index.hasNext()) {
    if (indexId > dbId)      { missing.add(dbId);  /* tiến DB */ }
    else if (indexId < dbId) { extra.add(indexId); /* tiến index */ }
    else { if (indexVersion < dbVersion) stale.add(dbId); /* tiến cả hai */ }
}
```
Bên đã hết coi như id vô cùng. Trường hợp `indexVersion > dbVersion` không nên có: nếu gặp, có thể DB vừa được khôi phục từ backup, và phải báo động chứ không tự sửa.

Chú ý: hai bên phải sắp theo **cùng một thứ tự**. Id dạng chuỗi trong Elasticsearch sắp "10" trước "9".
</details>

### E7
<details><summary>Xem đáp án</summary>

Kịch bản: xóa với phiên bản 3 → dọn → sự kiện sửa phiên bản 2 tới → tài liệu sống lại. Thời gian chờ phải dài hơn *độ trễ tối đa của một sự kiện còn có thể được xử lý*: thời gian giữ của topic cộng thời gian consumer có thể dừng. Giữ 7 ngày thì dọn sau 8 ngày. Lọc `deleted` khi tìm nên giữ lâu không ảnh hưởng người dùng.
</details>

### E8
<details><summary>Xem đáp án</summary>

**1.**
- **Ghi song song bật sau khi đã chép 35 phút:** sửa đổi trong 09:05–09:40 trên những dòng *đã chép qua* không vào v2 → giá cũ. Sản phẩm *mới* thì khác: id lớn nên nằm ở cuối, thường vẫn được chép; nếu câu SELECT chốt `max(id)` từ đầu thì chúng cũng mất.
- **Không đọc lỗi từng mục của bulk:** tài liệu không parse được `weight` bị bỏ → *thiếu hẳn*. Đây là nguồn chính của 880 tài liệu thiếu lúc 10:28.
- **Không có phiên bản:** sau 09:40, một lô chép mang dữ liệu đọc từ trước có thể ghi đè lên bản mới do ghi song song vừa ghi → giá cũ, ngẫu nhiên, không tái hiện được.
- Quy trình: đổi alias dù số lượng lệch 880, rồi xóa v1 ngay, bỏ mất đường lùi.

**2.** 35 phút × 60 × 25 = **52.500** thay đổi. Không phải tất cả đều hỏng: chỉ những thay đổi rơi vào dòng đã được chép qua. Lúc 09:40 đã chép khoảng 35/83 ≈ 42%; trung bình trong cửa sổ khoảng 21% bảng đã qua. Nếu thay đổi rải đều: cỡ **11.000** sản phẩm mang dữ liệu cũ. Nhiều hơn hẳn 1.200 mà khách hay đếm số lượng thấy được.

**3.** Tổng chỉ đếm *có hay không*, không thấy *cũ hay mới*. Ví dụ tổng bằng nhau: thiếu 500 sản phẩm mới, thừa 500 sản phẩm đã xóa. Phải so `(id, version)`.

**4.** Không ngừng tìm kiếm:
1. Thêm phiên bản vào indexer và deploy trước. Tài liệu cũ trong v2 mang phiên bản nội bộ nhỏ (thường là 1, 2…) nên cần kiểm: cột `version` của DB phải lớn hơn, hoặc dùng `updated_at` tính bằng mili giây làm phiên bản để chắc chắn lớn hơn.
2. Sửa nguyên nhân `weight` (đổi mapping hoặc làm sạch dữ liệu; kiểu trường không đổi được trên v2 nên có thể cần v3).
3. Phát lại từ DB mọi sản phẩm có `updated_at` từ 09:00 tới giờ, trước tiên: sửa phần khách thấy trong vài phút.
4. Tạo v3 theo đúng quy trình, đối chiếu, đổi alias. Trong lúc đó v2 vẫn phục vụ.

**5.** Tạo v_next (cổng: ghi thử 1.000 tài liệu thật, 0 lỗi) → bật ghi song song có phiên bản (cổng: 10 phút không lỗi) → chép, dừng ngay khi có mục lỗi vượt ngưỡng (cổng: 0 mục lỗi chưa giải thích) → đối chiếu `(id, version)` (cổng: 0 lệch ngoài các dòng sửa trong 5 phút gần đây) → đổi alias → theo dõi 3–7 ngày, *vẫn ghi vào bản cũ* → xóa.
</details>

---

## Self-check (từ README) — đáp án gợi ý
<details><summary>Xem</summary>

1. Bản đồ từ → danh sách tài liệu, nên tìm không phải đọc văn bản. Lúc ghi và lúc tìm phải tạo ra cùng dạng token, nếu không tra không trúng.
2. A ghi DB trước B, nhưng lời gọi index của A tới sau B: DB giữ bản B, index giữ bản A, cả hai trả 200.
3. Index chỉ nhận phiên bản lớn hơn; trùng và cũ đều bị từ chối nên thứ tự tới không ảnh hưởng kết quả cuối. 409: ghi nhận là xong, đếm, không retry.
4. Để không thay đổi nào rơi vào khe giữa lúc chụp và lúc bắt đầu ghi. Hai luồng đè nhau thì phiên bản quyết định.
5. Dữ liệu tới vài triệu dòng, tìm theo từ hoặc gần đúng, cần nhất quán ngay, không cần đếm nhóm phức tạp hay tinh chỉnh xếp hạng nhiều.
</details>
