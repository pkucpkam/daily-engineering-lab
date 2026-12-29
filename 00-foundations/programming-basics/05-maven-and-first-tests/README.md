---
id: BASE-05
title: "Maven và bài test đầu tiên"
domain: 00-foundations/programming-basics
phase: Q0
kind: lesson
status: draft
prerequisites: [BASE-04]
related_lessons: [BASE-04, CQ-06, CQ-07, CICD-01]
related_existing: []
last_updated: 2026-12-29
---

# BASE-05 · Maven và bài test đầu tiên

> **TL;DR** — Test là chương trình nhỏ kiểm chương trình của bạn, chạy lại được mãi mãi.
> - Maven lo ba việc: tải thư viện, biên dịch, chạy test. Mọi thứ khai báo trong `pom.xml`.
> - Test theo ba bước: chuẩn bị, gọi, so kết quả.
> - Lỗi hay nằm ở **ranh giới**: thử ngay trước, đúng, và ngay sau.
> - Test chưa từng đỏ thì chưa chứng minh được gì. Hãy phá code để xem nó có báo không.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Quý 0 · Nhập môn |
| **Chủ đề** | Nhập môn lập trình Java & Backend |
| **Tiên quyết** | [BASE-04](../04-exceptions-files-debugging/README.md) |

**Phạm vi bắt buộc**
- cấu trúc project Maven, pom.xml, vòng đời lệnh
- JUnit 5, AssertJ
- chọn ca kiểm thử
- viết test trước khi sửa bug

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- `mvn verify` làm những gì, theo thứ tự nào? → §3.2
- Thư viện nằm ở đâu, ai tải thư viện của thư viện? → §3.3
- Chọn những giá trị nào để test? → §3.5
- Độ phủ 100% có nghĩa là hết bug không? → §3.6

**Ý tưởng lab / demo**
- Hàm tính phí giao hàng có 8 test; tự phá code để xem test nào bắt được

**Gói đầu ra**
- [x] `README.md` — lý thuyết theo [lesson-template](../../../docs/templates/lesson-template.md)
- [x] `exercises.md` — bài tập L1/L2/L3 theo [exercises-template](../../../docs/templates/exercises-template.md)
- [x] `solutions.md` — đáp án theo [solutions-template](../../../docs/templates/solutions-template.md)
- [x] `lab/` — theo [lab-template](../../../docs/templates/lab-template.md)
- [ ] _(người học)_ `my-notes.md` — **agent không tạo**

---

<!-- Nội dung bắt đầu từ đây -->

## 🗓️ Lộ trình học bài này (3 buổi)

| Buổi | Đọc | Làm | Biết mình đã xong khi |
| :---: | :--- | :--- | :--- |
| 1 (75') | §1–§3.3 | cài Maven, chạy [lab/](./lab/README.md), E1, E2 | `mvn verify` chạy được từ terminal |
| 2 (75') | §3.4–§3.6 | phá code trong lab, E3, E4 | giải thích được vì sao có đúng ba giá trị quanh 500.000 |
| 3 (90') | §4–§8 | E5–E8 | sửa một bug bằng cách viết test đỏ trước |

**Hướng tiếp cận:** viết test như viết ví dụ cho người mới vào đội: "đơn 499.999 đ thì phí 20.000 đ". Ví dụ rõ là test tốt.

## 1. Vấn đề: tại sao phải biết cái này?

Bạn sửa cách tính phí giao hàng, chạy thử hai trường hợp, thấy ổn. Một tháng sau, người khác sửa lần nữa và làm hỏng trường hợp của bạn. Không ai biết cho tới khi khách gọi.

Thử bằng tay kiểm *một lần*, vào lúc bạn nhớ. Test tự động kiểm *mọi lần*, kể cả khi người sửa không biết quy tắc đó tồn tại.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** Maven là người quản đốc có quy trình cố định; `pom.xml` là bản yêu cầu vật tư. Test là máy kiểm hàng cuối dây chuyền.

```mermaid
flowchart LR
    V[validate] --> C["compile<br/>src/main/java"] --> T["test<br/>src/test/java"] --> P["package<br/>file .jar"] --> VE[verify] --> I["install<br/>vào ~/.m2"]
```
Gọi một bước thì mọi bước trước nó cũng chạy. Test đỏ thì dừng, không có file `.jar`.

**Chỗ ẩn dụ không còn đúng:** máy kiểm hàng thật kiểm mọi khía cạnh nó được lắp để đo. Test chỉ kiểm đúng những ví dụ bạn nghĩ ra.

## 3. Cơ chế bên trong

### 3.1 Cấu trúc thư mục
```text
pom.xml
src/main/java/lab/basics/ShippingFee.java          code chạy thật
src/test/java/lab/basics/ShippingFeeTest.java      test, không vào file .jar
target/                                            kết quả build, xóa được, không commit
```
Maven *quy ước* sẵn các chỗ này, nên `pom.xml` không phải khai báo. **Package** (`lab.basics`) phải khớp thư mục.

### 3.2 Lệnh hay dùng
| Lệnh | Làm gì |
| :--- | :--- |
| `mvn test` | biên dịch, chạy test |
| `mvn verify` | thêm đóng gói và kiểm tích hợp: dùng trước khi push |
| `mvn clean verify` | xóa `target/` trước, khi nghi kết quả cũ |
| `mvn test -Dtest=ShippingFeeTest` | chỉ một class |

### 3.3 Thư viện
```xml
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>5.12.2</version>
    <scope>test</scope>
</dependency>
```
Ba dòng đầu là địa chỉ. Maven tải từ Maven Central về `~/.m2/repository` một lần, rồi tải luôn *thư viện mà thư viện đó cần*. Hai thư viện cần hai phiên bản của cùng một thứ thì Maven chọn bản *gần gốc nhất*, không phải bản mới nhất; xem bằng `mvn dependency:tree`. `scope` là `test` nghĩa là không đi kèm sản phẩm.

### 3.4 Hình dạng một test
```java
@Test
void firstKilogramCostsTheBaseFee() {
    long fee = ShippingFee.of(100_000, 1);     // chuẩn bị và gọi

    assertThat(fee).isEqualTo(20_000);         // so kết quả
}
```
- Tên nói *quy tắc*, không nói tên hàm. Khi đỏ, đọc tên là biết luật nào vỡ.
- Mỗi test tự đứng được: không dựa vào test khác chạy trước, vì JUnit không hứa thứ tự.
- Không đọc giờ hệ thống, không gọi mạng thật, không dùng số ngẫu nhiên. Test lúc xanh lúc đỏ thì chẳng bao lâu không ai tin.

Nhiều ví dụ cùng một luật thì dùng `@ParameterizedTest`:
```java
@CsvSource({"499999, 20000", "500000, 0", "500001, 0"})
```

### 3.5 Chọn ví dụ nào?
Không thể thử mọi số. Chọn theo thứ tự:
1. **Trường hợp thường:** đơn 100.000 đ, 1 kg.
2. **Ranh giới:** luật đổi ở 500.000, vậy thử 499.999, 500.000, 500.001. Nhầm `>` với `>=` là lỗi phổ biến nhất, và chỉ giá trị *đúng bằng* mới lộ ra.
3. **Trống và cực đoan:** 0, rất lớn, danh sách rỗng, chuỗi trống.
4. **Không hợp lệ:** cân nặng 0 phải bị từ chối, không phải tính ra một con số.
5. **Bug đã từng gặp:** mỗi bug một test.

### 3.6 Test tốt là test bắt được lỗi
Trong lab, đổi `>=` thành `>`: đúng một trong 8 test đỏ, `500000, 0`. Nếu người viết chỉ thử 100.000 và 600.000 thì mọi test vẫn xanh, và **độ phủ vẫn 100%**. Độ phủ nói dòng nào *đã chạy*, không nói kết quả *đã được kiểm*. Con số thấp là cảnh báo thật; con số cao không phải bằng chứng.

### 3.7 Sửa bug bằng test
1. Viết test tái hiện bug. Chạy, thấy **đỏ**.
2. Sửa code tới khi xanh.
3. Chạy toàn bộ.

Bước 1 mà không đỏ thì bạn chưa hiểu bug, hoặc test không kiểm đúng chỗ.

## 4. Code minh họa

### 4.1 Test không kiểm gì
```java
@Test
void test1() {
    ShippingFee.of(100_000, 1);                       // không so kết quả
    System.out.println(ShippingFee.of(600_000, 1));   // người phải đọc
}
```

### 4.2 Đúng
[ShippingFeeTest.java](./lab/src/test/java/lab/basics/ShippingFeeTest.java).

### 4.3 Legacy corner
JUnit 4 dùng `org.junit.Test` và `@RunWith`; JUnit 5 dùng `org.junit.jupiter.api.Test`. Import nhầm `@Test` của bản kia thì test **không chạy mà không báo gì**: luôn nhìn dòng `Tests run:`. Hệ cũ dùng Ant hoặc jar chép tay trong `lib/` vẫn viết JUnit được. Java 7 dùng JUnit 4.

## 5. Quan sát & đo đạc

```text
[INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
```
`Failures`: so kết quả thất bại. `Errors`: test ném lỗi ngoài dự kiến. `Tests run: 0` cũng xanh! Tên class phải kết thúc bằng `Test` thì Maven mới tìm thấy.

## 6. Trade-offs & khi nào KHÔNG dùng

| Viết test cho | Bỏ qua |
| :--- | :--- |
| quy tắc nghiệp vụ, tính tiền, ranh giới | getter, code framework sinh ra |
| bug đã xảy ra | thứ sẽ bị xóa tuần sau |
| code nhiều người sẽ sửa | giao diện đang thử nghiệm |

Test cũng là code phải nuôi. Test dính vào *cách làm* thay vì *kết quả* sẽ đỏ mỗi lần dọn dẹp ([CQ-07](../../../01-software-engineering/code-quality/07-test-pyramid-mocking/README.md)).

## 7. Cạm bẫy production

1. **CI xanh nhưng test không chạy** → sai tên class hoặc nhầm JUnit 4/5 → xem số `Tests run`.
2. **"Máy tôi chạy được"** → jar chép tay, hoặc `~/.m2` có bản sửa riêng → mọi thứ khai trong `pom.xml`, CI build từ đầu.
3. **`NoSuchMethodError` khi chạy thật** → hai thư viện kéo hai phiên bản → `dependency:tree`, ghim phiên bản.
4. **Test đỏ vào ngày cuối tháng** → code đọc `LocalDate.now()` → truyền ngày hoặc `Clock` vào.

## 8. Liên hệ thực tế công việc

Chọn bug gần nhất bạn sửa. Viết một test tái hiện nó. Không viết được vì hàm vừa tính toán vừa gọi DB? Đó là phát hiện quan trọng: phần tính toán nên tách riêng.

## 9. Self-check — Explain-back

1. Chạy `mvn verify` thì những bước nào chạy, và chuyện gì xảy ra khi một test đỏ?
2. Maven lấy thư viện từ đâu, để ở đâu? `scope` test nghĩa là gì?
3. Luật "miễn phí từ 500.000 đ": bạn thử những giá trị nào, vì sao?
4. Vì sao độ phủ 100% vẫn có thể sót lỗi?
5. Vì sao khi sửa bug nên viết test đỏ trước?

## 10. Cheatsheet 1 trang

- `mvn verify` trước khi push. Nhìn `Tests run`.
- Tên test là một câu luật.
- Ranh giới: ngay trước, đúng, ngay sau.
- Bug → test đỏ → sửa → xanh.
- Không giờ hệ thống, không ngẫu nhiên, không mạng.

## 11. Tài liệu tham khảo

- [Maven in 5 Minutes](https://maven.apache.org/guides/getting-started/maven-in-five-minutes.html), [Build Lifecycle](https://maven.apache.org/guides/introduction/introduction-to-the-lifecycle.html), [Dependency Mechanism](https://maven.apache.org/guides/introduction/introduction-to-dependency-mechanism.html).
- [JUnit 5 User Guide](https://junit.org/junit5/docs/5.12.2/user-guide/), [AssertJ](https://assertj.github.io/doc/).
- *Unit Testing Principles, Practices, and Patterns* (Khorikov), phần 1.

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
