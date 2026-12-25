# ARCH-06 · Bài tập — Redis & caching strategies

> Làm theo thứ tự. **Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút.** Đáp án ở [solutions.md](./solutions.md).
> E1–E4, E8, E9 làm được trên giấy, không cần cài gì. E5–E7 cần [lab/](./lab/README.md).

| Cấp | Bài | Thời gian gợi ý | Học trước |
| :--- | :--- | :---: | :--- |
| 🟢 L1 — Recall | E1–E4 | 15' mỗi bài | §3.1–§3.5 |
| 🟡 L2 — Apply | E5–E8 | 60–90' mỗi bài | §3.3–§4 |
| 🔴 L3 — Deep | E9 | 2h | cả bài |

---

## 🟢 L1 — Recall

### E1. Chọn cấu trúc dữ liệu
**Yêu cầu:** với mỗi nhu cầu, chọn kiểu dữ liệu Redis, viết 1–2 lệnh chính, và nêu một rủi ro:
1. Lưu JSON chi tiết sản phẩm, luôn đọc cả object.
2. Đếm lượt xem của 100.000 sản phẩm để gom lô ghi xuống DB.
3. Top 10 sản phẩm bán chạy hôm nay.
4. Kiểm tra một user đã bấm "thích" bài viết chưa.
5. Ước lượng số khách khác nhau vào trang mỗi ngày, sai 1% cũng được, 50 triệu khách.
6. 20 sản phẩm một user xem gần nhất.

**Tiêu chí hoàn thành:**
- [ ] Đúng ≥ 5/6, mỗi câu có lý do gắn với *cách truy cập*, không chỉ "vì nó phù hợp".

### E2. Vẽ các khe hở
**Bối cảnh:** giá trong DB và cache đang là 100. Writer đổi thành 200.
**Yêu cầu:** với mỗi thứ tự, viết một bảng theo thời gian (cột: Writer, Reader, Cache, DB) dẫn tới cache = 100, DB = 200 sau khi mọi người đã xong. Nếu không thể, giải thích vì sao.
1. Xóa cache → update DB → commit.
2. Update DB → commit → xóa cache, key **đang có** trong cache, chỉ **một** writer.
3. Update DB → commit → xóa cache, key **đang trống**.
4. Update DB → xóa cache → commit (xóa trong transaction).
5. Như (3) nhưng reader ghi bằng "chỉ ghi nếu version mới hơn", writer ghi bản mới vào cache thay vì xóa.

**Tiêu chí hoàn thành:**
- [ ] Bốn bảng đan xen đúng hoặc lời giải thích không thể xảy ra.
- [ ] Với mỗi trường hợp có lỗi, ghi rõ sai lệch kéo dài bao lâu.

<details><summary>💡 Hint</summary>

Reader làm ba việc rời nhau: GET, SELECT, SET. Thử "đóng băng" reader ngay trước SET rồi cho writer chạy hết. Có thể có một trường hợp mà reader không bao giờ thực hiện SET.
</details>

### E3. Chọn chiến lược theo nghiệp vụ
**Yêu cầu:** với mỗi dữ liệu, chọn: cache-aside + xóa / write-through có version / write-behind / chỉ TTL / không cache. Ghi TTL và lý do nghiệp vụ.
1. Danh sách tỉnh/thành.
2. Giá sản phẩm hiển thị trên trang danh mục.
3. Giá dùng để tính tiền lúc thanh toán.
4. Số lượt xem video.
5. Số dư ví khi kiểm tra trước lúc trừ tiền.
6. Tỉ giá lấy từ đối tác, đối tác cập nhật mỗi 5 phút, không báo khi đổi.
7. Hồ sơ cá nhân: user sửa xong phải thấy ngay bản mới của chính mình.

**Tiêu chí hoàn thành:**
- [ ] Phân biệt được (2) với (3), và nói rõ vì sao cùng một con số lại xử lý khác nhau.

### E4. Tính trước khi bật
**Bối cảnh:** API 8.000 đọc/s, hit-rate 96%. Một lần gọi Redis 0,7 ms, một lần đọc DB 3,2 ms. DB chịu tối đa 3.000 đọc/s.
**Yêu cầu:**
1. DB nhận bao nhiêu đọc/s? Độ trễ trung bình của một lần đọc?
2. Hit-rate xuống 90%: tải DB tăng mấy lần? Độ trễ trung bình tăng bao nhiêu phần trăm?
3. Hit-rate thấp nhất mà DB còn chịu được?
4. Một key được đọc 2 lần/giây. TTL 5 giây cho hit-rate khoảng bao nhiêu? Muốn 95% thì TTL bao nhiêu?
5. Có người đề nghị `FLUSHALL` giữa giờ cao điểm "cho sạch". Dự đoán điều gì xảy ra trong những giây đầu.

**Tiêu chí hoàn thành:**
- [ ] Viết công thức trước khi thay số.
- [ ] Từ (2), giải thích vì sao alert theo độ trễ trung bình sẽ phát hiện muộn.

---

## 🟡 L2 — Apply

### E5. Đọc code, dự đoán, rồi chạy lab
**Yêu cầu:**
1. Đọc `ProductCache`, `ProductService`, `WriteStrategy` trong [lab/](./lab/README.md). Trả lời trên giấy: Redis lỗi thì exception dừng ở đâu? `evictAfterCommit` chạy khi nào nếu transaction rollback?
2. Điền cột "dự đoán" ở mục 4 của lab README, rồi mới chạy.
3. Gặp lỗi khi chạy: ghi *thông báo lỗi → giả thuyết → cách kiểm chứng → cách sửa* vào `my-notes.md` trước khi tra bảng ở mục 6 của lab README.

**Tiêu chí hoàn thành:**
- [ ] Bảng dự đoán và kết quả đầy đủ; mỗi chỗ lệch có một câu giải thích.
- [ ] Sửa `spring.data.redis.timeout` thành `2s`, dự đoán test nào đỏ và vì sao, rồi kiểm tra.

### E6. Vá khe hở bằng lease
**Bối cảnh:** bảng không có cột `version` và bạn không được sửa schema.
**Yêu cầu:** viết lớp `LeaseCache` có: `acquireLease(key)`, `putWithLease(key, value, token, ttl)`, `invalidate(key)`. Reader bị miss xin token trước khi đọc DB; writer xóa cả value lẫn token; reader chỉ ghi được khi token của mình còn nguyên.

**Làm từng bước:**
1. Vẽ lại sơ đồ phương án B (§3.5), thêm token. Chỉ ra bước nào khiến lần ghi muộn bị từ chối.
2. Quyết định token lưu ở key nào, TTL bao lâu, vì sao phải có TTL.
3. Viết test trước: reader bình thường ghi được; reader chậm bị từ chối; hai reader, reader mới thắng.
4. Viết code. Phần kiểm tra token và ghi value nằm ở đâu để không ai chen vào giữa?

**Tiêu chí hoàn thành:**
- [ ] 3 test trên pass.
- [ ] Trả lời: nếu lệnh `invalidate` thất bại vì Redis timeout thì lease có cứu được không?

<details><summary>💡 Hint</summary>

Token là UUID ở `key + ":lease"`. "So token rồi SET" phải là một Lua script. Trong Redis Cluster hai key phải cùng slot: dùng hash tag `{product:1}` và `{product:1}:lease`.
</details>

### E7. Write-behind không cộng hai lần
**Bối cảnh:** test `crashBetweenDatabaseCommitAndAcknowledgeCountsTwice` chứng minh `ViewCounter` đếm 200 khi chỉ có 100 lượt xem.
**Yêu cầu:** sửa để chạy lại một lô bao nhiêu lần cũng chỉ cộng một lần.

**Làm từng bước:**
1. Liệt kê ba thời điểm có thể chết trong `flush()`. Ở mỗi thời điểm: mất dữ liệu, cộng đôi, hay không sao?
2. Vì sao đổi thứ tự (xóa lô trên Redis *trước* khi ghi DB) không phải lời giải?
3. DB cần nhớ điều gì, và phải ghi nhớ trong cùng transaction với cái gì?
4. Viết test mô phỏng chết ở đúng thời điểm nguy hiểm.

**Tiêu chí hoàn thành:**
- [ ] Test chạy lại cùng một lô cho kết quả 100.
- [ ] Lượt xem đến *trong lúc* flush không bị mất.

<details><summary>💡 Hint</summary>

Đây chính là idempotency key của [ARCH-04](../04-rest-api-design/README.md), áp dụng cho một lô: batch id gắn vào lô ngay lúc lấy ra, `INSERT … ON CONFLICT DO NOTHING` trong cùng transaction với `UPDATE`.
</details>

### E8. Review code Spring Cache
**Bối cảnh:** đồng nghiệp gửi PR:

```java
@Configuration
@EnableCaching
class CacheConfig {
    @Bean
    RedisCacheManager cacheManager(RedisConnectionFactory cf) {
        return RedisCacheManager.create(cf);
    }
}

@Service
class CustomerService {
    @Cacheable("customers")
    public Customer find(long id) {
        return repo.find(SecurityUtils.currentTenant(), id);
    }

    @Transactional
    @CacheEvict(value = "customers", key = "#c.id")
    public void update(Customer c) {
        repo.update(c);
    }

    public void importAll(List<Customer> customers) {
        customers.forEach(this::update);
    }
}
```

**Yêu cầu:** tìm ≥ 5 vấn đề. Với mỗi vấn đề: triệu chứng người dùng thấy, nguyên nhân, cách sửa. Xếp theo mức nghiêm trọng.
**Tiêu chí hoàn thành:**
- [ ] Vấn đề xếp đầu là vấn đề **bảo mật**.
- [ ] Có ít nhất một vấn đề liên quan proxy và một liên quan transaction.

<details><summary>💡 Hint</summary>

Đọc key mà `find` sinh ra: nó có đủ thông tin để phân biệt hai khách hàng của hai công ty không? Rồi xem §4.3 của bài học.
</details>

---

## 🔴 L3 — Deep

### E9. Giá cũ không chịu biến mất
**Tình huống:** ticket #5120 (P1), 08:15:

> Từ sáng nay nhiều sản phẩm ngành hàng Gia dụng hiện giá cũ trên web. Trang quản trị hiện giá mới. Sửa tay từng sản phẩm trên trang quản trị rồi lưu lại thì web đúng ngay. CSKH đã nhận 40 cuộc gọi.

Dữ kiện thu thập được:

```text
[cron]  02:00:00 price-sync: UPDATE product SET price = price * 1.08, version = version + 1
                 WHERE category_id = 12  → 15000 rows, COMMIT 02:00:04
[redis] TTL product:v1:88123            → (integer) -1
        GET product:v1:88123            → {"id":88123,"price":100000,"version":7,...}
        INFO memory                     → used_memory_human:3.10G  maxmemory_human:4.00G
        INFO stats                      → evicted_keys:0
        SLOWLOG GET                     → (empty)
[db]    SELECT price, version FROM product WHERE id = 88123  → 108000 | 8
        replica lag                     → 40 ms
[app]   không có WARN/ERROR nào từ lớp cache từ 00:00 tới 08:15
        API: 8.000 đọc/s, hit-rate 96%; DB chịu tối đa ~3.000 đọc/s
[đếm]   trong 15.000 sản phẩm ngành 12, có 9.214 sản phẩm đang có key trong Redis, tất cả đều giá cũ
```

**Yêu cầu:**
1. Đưa ra ≥ 4 giả thuyết. Với mỗi cái, chỉ ra dữ kiện nào ủng hộ hoặc bác bỏ.
2. Kết luận root cause. Tách rõ: điều gì làm cache *sai*, và điều gì làm nó sai *mãi*.
3. Kế hoạch khắc phục trong 15 phút. Vì sao không `FLUSHALL`?
4. Phòng ngừa: ít nhất 3 việc, mỗi việc nói rõ nó chặn được phần nào của sự cố.

**Tiêu chí hoàn thành:**
- [ ] Giải thích được vì sao "sửa tay rồi lưu" lại chữa được.
- [ ] Bác bỏ replica lag và lỗi xóa cache bằng dữ kiện, không bằng cảm giác.
- [ ] Kế hoạch (3) có con số về tải DB.

<details><summary>💡 Hint</summary>

So hai đường thay đổi giá: trang quản trị và cron. Đường nào đi qua `ProductService`?
</details>

---

## 🏆 Challenge (tùy chọn)
**Gắn với:** Project 1 — Milestone 1 (API + PostgreSQL + Redis), xem [MILESTONES.md](../../../04-projects/01-distributed-backend-system/MILESTONES.md).
**Mô tả:** thêm cache-aside cho một API đọc trong project. Trước khi code, viết nửa trang trả lời quy trình 6 bước ở §6.
**Definition of Done:** có TTL, xóa sau commit, timeout ngắn; metric hit/miss/error; một test chứng minh API vẫn chạy khi Redis dừng; bảng số đo trước và sau.

---
➡️ Đáp án: [solutions.md](./solutions.md)
