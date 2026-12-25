---
id: CICD-08
title: "Feature flags"
domain: 02-devops-and-cloud/ci-cd-pipelines
phase: Y2Q2
kind: lesson
status: draft
prerequisites: [CICD-07]
related_lessons: []
related_existing: []
last_updated: 2026-12-25
---

# CICD-08 · Feature flags

> **TL;DR** — Feature flag tách **deploy** (mã lên máy) khỏi **release** (người dùng thấy). Nhờ đó gộp mã sớm mà không ai thấy, và tắt được trong vài giây mà không deploy.
> - Bốn loại flag, bốn vòng đời: release (tuần), experiment (tuần), ops (năm), permission (năm).
> - Bật theo %: `hash(tênFlag + userId) % 100 < n`. Cùng người luôn cùng kết quả; tăng n chỉ thêm người.
> - Flag không thay canary: nó không bảo vệ khỏi lỗi ở mã *không nằm trong flag*.
> - Mỗi flag là một nhánh `if` phải test. Có chủ và ngày hết hạn từ lúc tạo.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 2 · Q2 |
| **Chủ đề** | CI/CD & Delivery |
| **Tiên quyết** | [CICD-07](../07-deployment-strategies/README.md) |

**Phạm vi bắt buộc**
- release toggle vs ops toggle
- tách deploy và release
- nợ kỹ thuật từ flag
- OpenFeature

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Feature flag thay thế được canary không? → §3.4
- Dọn flag cũ thế nào? → §3.5

**Ý tưởng lab / demo**
- Flag bật tính năng theo % user

**Tài liệu gốc gợi ý**
- Continuous Delivery (Humble, Farley)
- GitHub Actions docs
- Jenkins docs
- Argo CD docs
- DORA research (dora.dev)

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — code demo chạy được + `lab/README.md` theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (2 buổi + lab)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (45') | §1–§3.3 | E1, E2, E3 | tính tay được một người dùng có thấy tính năng không |
| 2 (45') | §3.4–§6 | E4, E5 | nói được khi nào flag, khi nào canary, khi nào cả hai |
| 3 (60') | §7–§10 | [lab/](./lab/README.md), E6–E8 | tự viết được bộ đánh giá % và chứng minh phân bố đều |

**Hướng tiếp cận:** tự viết một bản 40 dòng trước khi dùng dịch vụ. Hiểu bản 40 dòng rồi thì mọi sản phẩm chỉ là giao diện quản trị quanh nó.

## 1. Vấn đề: tại sao phải biết cái này?

Nhánh "giỏ hàng mới" sống ba tháng, ngày gộp có 200 xung đột. Hoặc: tính năng mới gây lỗi lúc 20:00, quay lại bản cũ kéo theo cả bản vá bảo mật cùng lên hôm đó. Cả hai vì *đưa mã lên* và *cho khách dùng* bị dính làm một.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** đi dây điện sẵn trong tường, công tắc để tắt. Thợ xong việc từ lâu; bật đèn là quyết định của chủ nhà, và tắt đi không cần gọi thợ.

```mermaid
flowchart LR
    R["Request<br/>userId, plan, country"] --> E{"Bộ đánh giá<br/>(trong app)"}
    CFG["Cấu hình flag"] -->|"đẩy hoặc kéo mỗi 30s"| E
    E -->|"luật khớp / % trúng"| N["đường mới"]
    E -->|còn lại| O["đường cũ"]
    E -->|"lỗi, không có cấu hình"| D["giá trị mặc định an toàn"]
```
**Chỗ ẩn dụ không còn đúng:** công tắc bỏ quên không hại ai. Flag bỏ quên là một nhánh mã không ai chạy, vẫn ở đó, và có thể bị bật nhầm. Knight Capital năm 2012 mất khoảng 440 triệu USD trong 45 phút khi một cờ cũ được dùng lại và kích hoạt mã chết từ nhiều năm trước.

## 3. Cơ chế bên trong

### 3.1 Bốn loại
| Loại | Mục đích | Sống | Ai bật | Quyết định theo |
| :--- | :--- | :--- | :--- | :--- |
| **Release** | giấu tính năng chưa xong, mở dần | ngày–tuần | dev/PM | người dùng, % |
| **Experiment** | A/B test | tới khi đủ mẫu | PM/phân tích | người dùng, ổn định |
| **Ops** (kill switch) | tắt phần nặng khi quá tải | lâu dài | người trực | toàn hệ |
| **Permission** | gói trả phí, khách beta | lâu dài | kinh doanh | khách hàng |

Trộn lẫn là nguồn nợ: flag release sống ba năm vì nay nó *thành* phân quyền mà không ai đổi tên.

### 3.2 Bật theo %
```text
bucket = hash(flagKey + ":" + userId) mod 10000        → 0..9999
bật khi bucket < percent × 100
```
- **Ổn định:** cùng người, cùng flag → cùng kết quả, không cần lưu gì.
- **Đơn điệu:** tăng 10% lên 25% thì 10% cũ vẫn nằm trong.
- **Có tên flag trong hash:** không có nó, *cùng một nhóm* 5% người chịu trận ở mọi thí nghiệm.
- Hash phải phân bố đều và giống nhau giữa các ngôn ngữ: MurmurHash3, hoặc vài byte đầu của SHA-256. `String.hashCode()` của Java phân bố kém với chuỗi gần giống nhau, và `% 100` với số âm ra số âm.

Dùng `Math.random()` mỗi request: người dùng thấy giao diện nhấp nháy.

### 3.3 Đánh giá ở đâu, cấu hình tới bằng cách nào
Đánh giá *trong tiến trình*, từ cấu hình đã tải sẵn: dưới micro giây, không phụ thuộc mạng. Hỏi dịch vụ từ xa ở mỗi `if` thêm vài mili giây và một điểm hỏng.

Dịch vụ flag chết → dùng cấu hình cuối cùng đã biết. Chưa từng có → giá trị mặc định *trong mã*, và mặc định đó phải là đường an toàn. Các máy cập nhật lệch nhau vài giây: trong một giao dịch, **đánh giá một lần rồi truyền kết quả đi**, đừng hỏi lại giữa chừng.

**OpenFeature** là chuẩn API trung lập (CNCF): mã gọi `client.getBooleanValue("new-cart", false, ctx)`, phía sau cắm nhà cung cấp nào cũng được (flagd, Unleash, LaunchDarkly…).

### 3.4 Feature flag thay thế được canary không?
Không. Chúng bảo vệ khỏi những thứ khác nhau:

| | Canary | Flag |
| :--- | :--- | :--- |
| Đơn vị thay đổi | cả bản build: thư viện, JDK, cấu hình | một nhánh mã |
| Bắt được | rò bộ nhớ, dependency lỗi, app không khởi động | lỗi của tính năng đó |
| Nhóm người | ngẫu nhiên theo request/pod | chọn được: nội bộ, một nước, gói trả phí |
| Tắt | chuyển traffic, giây–phút | giây |
| Thời gian thử | phút–giờ | ngày–tuần |

Nâng Spring Boot không bọc được trong `if`. Ngược lại, "xem giỏ hàng mới có tăng đơn không" cần hai tuần, canary không giữ được lâu thế. Dùng cả hai: canary bản build với flag *tắt*, rồi mở flag dần.

Điểm hay quên: bản thân việc *bật flag* là một thay đổi production. Nó cần tăng dần, theo dõi, và ghi lại ai bật lúc nào, như một lần deploy.

### 3.5 Dọn flag cũ thế nào?
Với n flag độc lập có 2ⁿ tổ hợp; 10 flag là 1.024. Không ai test hết.

1. **Lúc tạo:** bắt buộc có chủ, loại, ngày hết hạn, và *ticket gỡ* tạo sẵn.
2. **Tự nhắc:** test hoặc job CI đọc danh sách flag; quá hạn → cảnh báo, quá hạn 30 ngày → build đỏ.
3. **Tìm flag chết:** metric số lần đánh giá theo kết quả. 100% về một phía trong 30 ngày → ứng viên. 0 lần đánh giá → mã chết.
4. **Gỡ theo thứ tự:** xóa `if` và nhánh thua trong mã → deploy → *rồi mới* xóa cấu hình. Làm ngược: mã cũ còn chạy nhận giá trị mặc định, có thể là "tắt", và tính năng biến mất.
5. **Giới hạn số lượng:** ví dụ tối đa 15 flag release mỗi service. Muốn thêm thì gỡ bớt.
6. **Không bao giờ dùng lại tên flag cũ.**

### 3.6 Đặt `if` ở đâu
Một chỗ, càng gần rìa càng tốt: chọn *chiến lược* một lần, phần còn lại không biết có flag ([mẫu Strategy](../../../01-software-engineering/patterns/README.md)). `if (flag)` rải ở 14 file là 14 chỗ phải gỡ.

## 4. Code minh họa

### 4.1 Sai
```java
if (Math.random() < 0.1) return newCheckout(cart);           // mỗi request một kiểu
if (flagClient.fetch("new_checkout")) { … }                  // gọi HTTP ở mỗi if; dịch vụ flag chết là checkout chết
```

### 4.2 Đúng: bộ đánh giá
```java
public record FlagRule(String key, boolean enabled, double percent, Set<String> allowUsers) {}

public final class FlagEvaluator {
    private static final int BUCKETS = 10_000;
    private final Supplier<Map<String, FlagRule>> snapshot;      // bản cấu hình bất biến, thay cả cụm

    public FlagEvaluator(Supplier<Map<String, FlagRule>> snapshot) { this.snapshot = snapshot; }

    public boolean isOn(String key, String userId, boolean safeDefault) {
        FlagRule rule = snapshot.get().get(key);
        if (rule == null) return safeDefault;
        if (!rule.enabled()) return false;                       // công tắc tổng thắng mọi luật
        if (rule.allowUsers().contains(userId)) return true;     // nhân viên thử trước
        return bucket(key, userId) < rule.percent() * BUCKETS / 100;
    }

    static int bucket(String key, String userId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((key + ":" + userId).getBytes(StandardCharsets.UTF_8));
            return Integer.remainderUnsigned(ByteBuffer.wrap(digest).getInt(), BUCKETS);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

### 4.3 Chọn chiến lược ở rìa
```java
@Service
class CheckoutFacade {
    CheckoutResult checkout(Cart cart, String userId) {
        Checkout strategy = flags.isOn("new-checkout", userId, false) ? newCheckout : oldCheckout;
        return strategy.process(cart);            // từ đây trở đi không ai hỏi flag nữa
    }
}
```

| Quyết định | Lý do nghiệp vụ | Lý do kỹ thuật |
| :--- | :--- | :--- |
| Mặc định an toàn trong lời gọi | dịch vụ flag chết, khách vẫn mua được | không phụ thuộc mạng |
| 10.000 ô | mở được 0,5% | chia mịn hơn 1% |
| `enabled` thắng mọi luật | người trực tắt được ngay, không cần hiểu luật | một kiểm tra đầu tiên |

### 4.4 Legacy corner
Java 7: bộ đánh giá trên viết lại được trong 50 dòng, cấu hình là một bảng DB đọc lại mỗi 30 giây. Với hệ deploy mỗi quý, đây là công cụ có lợi nhất: bản deploy lớn mang theo tính năng ở trạng thái tắt, bật lần lượt từng cái trong các tuần sau. Kết hợp [Strangler Fig](../../../01-software-engineering/patterns/strangler-fig.md) để chuyển dần từng luồng sang hệ mới.

## 5. Quan sát & đo đạc
- Đếm `flag_evaluations_total{flag,result}`; đưa kết quả flag vào *trace/log* của request để so hai nhóm.
- Metric nghiệp vụ tách theo nhóm: tỉ lệ lỗi, tỉ lệ đặt hàng.
- Nhật ký thay đổi flag, và đánh dấu nó trên dashboard như một lần deploy.
- Số flag release quá hạn.

## 6. Trade-offs & khi nào KHÔNG dùng
| Cách làm | Hợp khi |
| :--- | :--- |
| Biến cấu hình, deploy lại để đổi | 1–2 flag ops, không cần % |
| Bảng DB + bộ đánh giá tự viết | một service, đội nhỏ |
| Unleash, flagd tự chạy | nhiều service, cần giao diện |
| Dịch vụ trả tiền | cần thí nghiệm, phân quyền, kiểm toán |

Không dùng flag cho: thay đổi schema (dùng [expand–contract](../10-db-migration-expand-contract/README.md)), sửa lỗi nhỏ, bí mật, bản vá bảo mật (cứ đưa lên).

## 7. Cạm bẫy production
1. **Dùng lại tên flag cũ.**
2. **Mặc định là "bật"** → dịch vụ flag hỏng thì tính năng dở dang lộ ra cho mọi người.
3. **Đánh giá lại giữa giao dịch** → nửa đường mới, nửa đường cũ.
4. **Hai đường ghi dữ liệu khác nhau** → tắt flag thì đường cũ không đọc được dữ liệu đường mới. Tắt được *mã* không có nghĩa tắt được *dữ liệu*.
5. **Kiểm tra quyền chỉ ở giao diện** bằng flag → API vẫn mở.
6. **Chỉ test với flag bật.** Tối thiểu: test cả hai giá trị của từng flag, và tổ hợp *đang chạy ở production*.

## 8. Liên hệ thực tế công việc
- Tính năng nào ở chỗ bạn đang nằm trên nhánh dài? Nếu bọc trong flag, gộp được từ khi nào?

## 9. Self-check — Explain-back
1. Deploy khác release thế nào?
2. Vì sao tên flag phải nằm trong hash?
3. Canary bắt được gì mà flag không?
4. Thứ tự gỡ một flag, và vì sao?
5. Flag bảo vệ được mã; vì sao chưa chắc bảo vệ được dữ liệu?

## 10. Cheatsheet 1 trang
- `hash(flag:user) % 10000 < %×100`.
- Đánh giá tại chỗ, một lần mỗi request, mặc định an toàn.
- Tạo flag = chủ + hạn + ticket gỡ.
- Gỡ mã trước, xóa cấu hình sau, không dùng lại tên.
- Bật flag cũng là một lần thay đổi production.

## 11. Tài liệu tham khảo
- Pete Hodgson, [Feature Toggles](https://martinfowler.com/articles/feature-toggles.html).
- [OpenFeature](https://openfeature.dev/docs/reference/intro) · [Unleash docs](https://docs.getunleash.io/).
- SEC, [Order về Knight Capital, 2013](https://www.sec.gov/litigation/admin/2013/34-70694.pdf).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md) · [CICD-09](../09-automated-rollback/README.md)
