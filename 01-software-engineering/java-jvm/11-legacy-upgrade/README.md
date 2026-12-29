---
id: JVM-11
title: "Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta"
domain: 01-software-engineering/java-jvm
phase: Y1Q1
kind: lesson
status: draft
prerequisites: [JVM-01, CQ-04]
related_lessons: [JVM-01, JVM-03, JVM-06, CQ-04, CQ-05, CICD-07, CICD-09]
related_existing: []
last_updated: 2026-12-29
---

# JVM-11 · Nâng cấp hệ thống legacy: Java 7/8 → 21, javax → jakarta

> **TL;DR** — Nâng cấp là bài toán **quản lý rủi ro**, không phải bài toán sửa lỗi biên dịch.
> - Có bốn trục: JDK, thư viện/framework, `javax → jakarta`, app server. **Mỗi lần chỉ đổi một trục**, rồi lên production.
> - Lỗi biên dịch là lỗi *dễ*. Lỗi khó là code vẫn chạy nhưng ra kết quả khác: encoding, định dạng ngày và tiền, thứ tự.
> - Cùng một file `.class`, bốn JDK, lab cho ra định dạng ngày `vi_VN` khác nhau: `31/01/2027` và `31/1/27`.
> - Chạy bytecode cũ trên JDK mới **trước**, biên dịch lại **sau**.

## 🧭 Brief

| | |
| :--- | :--- |
| **Loại** | Bài học |
| **Giai đoạn** | Năm 1 · Q1 |
| **Chủ đề** | Java hiện đại & JVM Internals |
| **Tiên quyết** | [JVM-01](../01-java-8-to-21-bridge/README.md), [CQ-04](../../code-quality/04-legacy-characterization-tests/README.md) |

**Phạm vi bắt buộc**
- bốn trục nâng cấp và thứ tự
- thứ bị gỡ, thứ bị khóa, thứ đổi hành vi âm thầm
- javax → jakarta
- chứng minh hai bản cho cùng kết quả
- triển khai dần và đường lùi

**Câu hỏi sâu — nội dung phải giúp trả lời được**
- Vì sao không nhảy thẳng Java 7 → 21 cùng Spring Boot 3 trong một lần? → §3.1
- Loại thay đổi nào không có công cụ nào báo cho bạn? → §3.4
- Vì sao `javax → jakarta` không làm dần từng class được? → §3.5
- Làm sao tự tin là bản mới tính đúng như bản cũ? → §3.6

**Ý tưởng lab / demo**
- Biên dịch một file kiểu Java 7, chạy nguyên bytecode đó trên nhiều JDK và so kết quả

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
| 1 (60') | §1–§3.2 | E1, E2 | vẽ được bốn trục và thứ tự cho hệ của bạn |
| 2 (75') | §3.3–§3.4 | E3–E5; chạy [lab/](./lab/README.md) | kể được ba thay đổi âm thầm và cách chặn |
| 3 (90') | §3.5–§8 | E6–E8 | viết được kế hoạch có cổng dừng và đường lùi |

**Hướng tiếp cận:** với mỗi bước, hỏi: *nếu bước này hỏng trên production, tôi quay lại trong bao lâu, và tôi biết là do cái gì không?* Bước nào trả lời "không biết do cái gì" thì đang gộp quá nhiều thứ.

## 1. Vấn đề: tại sao phải biết cái này?

Một hệ chạy Java 7 trên JBoss AS 7.1.1, mười hai năm tuổi, 400.000 dòng. Không còn bản vá bảo mật, thư viện mới không chạy, tuyển người khó. Ai cũng đồng ý phải nâng cấp.

Đội lập nhánh `upgrade`, đổi mọi thứ một lượt: JDK 21, Spring Boot 3, Hibernate 6, `jakarta`. Sau bốn tháng: 3.000 lỗi biên dịch đã sửa, 200 test đỏ, và nhánh `main` đã đi xa 600 commit. Một test đỏ có thể do bất kỳ thứ nào trong bốn thứ kia. Dự án dừng.

Công việc nâng cấp thất bại hiếm khi vì khó về kỹ thuật. Nó thất bại vì **không có điểm giao hàng ở giữa**.

## 2. Mô hình tư duy (mental model)

**Ẩn dụ:** qua sông bằng những tảng đá. Mỗi tảng đá là một trạng thái *chạy được trên production*. Chỉ nhấc một chân mỗi lần.

```mermaid
flowchart LR
    A["Java 7<br/>JBoss AS 7<br/>javax"] --> T["Lưới an toàn:<br/>characterization test,<br/>build lặp lại được"]
    T --> B["Java 8<br/>cùng app server"]
    B --> C["App server / Spring<br/>bản cuối còn javax"]
    C --> D["Java 17 hoặc 21<br/>vẫn javax"]
    D --> E["jakarta +<br/>framework mới"]
    E --> F["Dùng tính năng mới<br/>record, virtual thread"]
```

**Chỗ ẩn dụ không còn đúng:** qua sông rồi thì không cần quay lại. Ở đây mỗi bước phải quay lại được vài tuần sau khi đã lên, nên dữ liệu ghi bởi bản mới phải *đọc được bằng bản cũ*.

## 3. Cơ chế bên trong

### 3.1 Bốn trục, và vì sao đi từng trục

| Trục | Ví dụ | Kiểu hỏng đặc trưng |
| :--- | :--- | :--- |
| JDK | 7 → 8 → 17/21 | API bị gỡ, reflection bị chặn, định dạng đổi |
| Framework, thư viện | Spring 4 → 5 → 6, Hibernate 5 → 6 | SQL sinh ra khác, mặc định khác |
| Namespace | `javax.*` → `jakarta.*` | `ClassNotFoundException`, `ClassCastException` |
| App server / cách đóng gói | JBoss AS 7 → WildFly, hoặc jar chạy độc lập | JNDI, datasource, classloading |

Các trục **ràng buộc nhau**, nên thứ tự không tùy ý:
- Spring Boot 3 đòi Java 17 trở lên *và* `jakarta`. Vì vậy Boot 3 phải đứng sau JDK 17.
- Spring Boot 2.7 chạy từ Java 8 và còn dùng `javax`. Nó là *tảng đá* giữa sông: đứng ở đó để đổi JDK mà không đụng namespace.
- WildFly 26 là dòng cuối còn hỗ trợ đầy đủ Java EE 8 (`javax`); từ 27 là `jakarta`. Vai trò giống hệt Boot 2.7.
- JDK 21 vẫn *chạy* class biên dịch cho Java 7, nhưng `javac` từ JDK 20 không còn nhận `--release 7`. Mã nguồn phải lên ít nhất mức 8.

Bốn trục, mỗi trục hỏng độc lập. Gộp cả bốn thì khi có lỗi bạn có bốn nghi phạm; tách ra thì mỗi lúc chỉ có một.

### 3.2 Thứ biến mất và thứ bị khóa

| Từ JDK | Thay đổi | Dấu hiệu | Cách xử lý |
| :---: | :--- | :--- | :--- |
| 9 | hệ thống module (JPMS) | `illegal reflective access` (cảnh báo) | cập nhật thư viện |
| 11 | gỡ JAXB, JAX-WS, CORBA, `javax.annotation` (JEP 320) | `NoClassDefFoundError: javax/xml/bind/…` | thêm dependency tường minh |
| 17 | khóa hẳn API nội bộ (JEP 403) | `InaccessibleObjectException` | nâng thư viện; `--add-opens` chỉ để tạm |
| 18 | UTF-8 là charset mặc định (JEP 400) | **không có lỗi nào** | §3.4 |
| 24 | Security Manager bị vô hiệu vĩnh viễn (JEP 486) | lỗi khi bật nó | bỏ phần phụ thuộc |

Thủ phạm thường là thư viện, không phải code của bạn: bản cũ của ASM, CGLIB, Mockito, Lombok không đọc được class file phiên bản mới (`Unsupported class file major version 65`; 65 là Java 21). Vì vậy **nâng thư viện công cụ trước khi nâng JDK**.

### 3.3 Chạy trước, biên dịch sau

Có hai việc khác nhau hay bị gộp:
1. **Chạy** bytecode cũ trên JVM mới. Không sửa một dòng code nào.
2. **Biên dịch** bằng JDK mới với `--release` cao hơn.

Làm việc 1 trước. JVM giữ tương thích với class file cũ rất tốt, nên bạn cô lập được phần "hành vi runtime đổi". Khi đã ổn định mới tăng `--release`. Tăng nó là quyết định riêng, và là **điểm khó quay lại**: jar biên dịch `--release 21` không chạy trên JVM cũ.

Dò trước khi chạy:
```bash
jdeps --jdk-internals --multi-release 21 -recursive app.jar   # dùng API nội bộ ở đâu
jdeprscan --release 21 app.jar                                # dùng API sắp gỡ ở đâu
```
Hai công cụ đọc bytecode nên không thấy reflection theo chuỗi (`Class.forName("sun.…")`). Muốn thấy thì phải chạy thật.

### 3.4 Thay đổi âm thầm: phần nguy hiểm nhất

Lab biên dịch **một** file bằng JDK 7 rồi chạy nguyên file `.class` đó trên bốn JVM, cùng máy Windows:

| | 7u80, 8u241 | 18.0.2 | 26.0.1 |
| :--- | :--- | :--- | :--- |
| charset mặc định | `windows-1252` | `UTF-8` | `UTF-8` |
| ghi "Đơn hàng" không nêu charset | 8 byte, `Đ` và `ơ` thành `?` | 11 byte, đúng | 11 byte, đúng |
| ngày giờ `en_US` | `1/31/27 2:00 PM` | `1/31/27, 2:00 PM` | `1/31/27, 2:00⍽PM` |
| ngày `vi_VN` | `31/01/2027` | `31/01/2027` | **`31/1/27`** |
| tiền `vi_VN` | `1.234.567 đ` | `1.234.567⍽₫` | `1.234.567⍽₫` |
| JAXB | có | thiếu | thiếu |
| đọc `String.value` bằng reflection | được | bị chặn | bị chặn |
| `Thread.stop()` | được | được | đã gỡ |

(`⍽` là khoảng trắng không ngắt: mắt nhìn như dấu cách nhưng là ký tự khác.)

Ba dòng cuối ném lỗi: *dễ*. Bốn dòng giữa **không ném gì cả**:

- **Charset.** File đối tác gửi bằng `windows-1252` trước đọc đúng, nay đọc bằng UTF-8 thành ký tự lạ. Ngược lại cũng vậy. JEP 400 đổi mặc định; `-Dfile.encoding=COMPAT` quay về cách cũ để mua thời gian.
- **Ngày và tiền.** Từ JDK 9 dữ liệu locale mặc định lấy từ Unicode CLDR (JEP 252), và CLDR *đổi theo từng bản JDK*. File CSV gửi đối tác đổi từ `31/01/2027` thành `31/1/27`, dài khác nhau, và hệ bên kia cắt chuỗi theo vị trí.
- **Khoảng trắng.** `split(" ")` hoặc `parse` trên `2:00⍽PM` hỏng, và nhìn log không thấy gì sai.

Quy tắc rút ra: **đầu ra cho máy đọc không bao giờ dùng định dạng theo locale**. Nêu rõ charset và mẫu ngày ngay ở JDK cũ, *trước khi* nâng cấp:

```java
new OutputStreamWriter(out, StandardCharsets.UTF_8);      // có từ Java 7
new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT);          // Java 7; từ 8 dùng DateTimeFormatter
```

Những thay đổi âm thầm khác nên có trong danh sách: TLS 1.0/1.1 bị tắt mặc định (đối tác cũ không kết nối được), GC mặc định đổi từ Parallel sang G1 từ JDK 9 ([JVM-06](../06-gc-fundamentals-g1/README.md)), JVM hiểu giới hạn bộ nhớ của container, và cờ dòng lệnh cũ như `-XX:MaxPermSize`, `-XX:+PrintGCDetails` bị bỏ qua hoặc làm JVM không khởi động.

### 3.5 `javax → jakarta`: vì sao không làm dần được?

Java EE chuyển sang Eclipse Foundation, tên `javax` không được mang theo để phát triển tiếp. Từ Jakarta EE 9, `javax.servlet.Filter` thành `jakarta.servlet.Filter`. Nội dung gần như y hệt, nhưng với JVM đó là **hai kiểu hoàn toàn khác nhau**.

Vì vậy một thư viện viết cho `javax.servlet` không cắm được vào server `jakarta`: filter của nó không phải là `jakarta.servlet.Filter`. Trong một ứng dụng, mọi thứ chạm vào servlet, JPA, validation, JMS phải đổi **cùng lúc**. Đây là lý do nó phải là một bước riêng, chỉ có nó.

- Không phải mọi `javax` đều đổi. `javax.sql`, `javax.crypto`, `javax.net`, `javax.naming`, `javax.management` thuộc JDK và **giữ nguyên**. Tìm-thay-thế mù là hỏng ngay.
- Nhớ cả chỗ không phải code: `persistence.xml`, `web.xml`, `validation.xml`, file trong `META-INF/services`, chuỗi `"javax.persistence.lock.timeout"`.
- Công cụ: OpenRewrite có sẵn recipe đổi mã nguồn; Eclipse Transformer đổi cả jar của thư viện đã ngừng phát triển.

### 3.6 Chứng minh hai bản giống nhau

Test có sẵn thường không đủ. Ba lớp, từ rẻ tới đắt:

1. **Characterization test** ([CQ-04](../../code-quality/04-legacy-characterization-tests/README.md)): chụp kết quả bản cũ làm chuẩn, chạy trên cả hai JDK trong CI.
2. **So sánh kết quả đầu ra:** cho hai bản chạy cùng một bộ đầu vào thật đã ẩn danh; so *byte* của file CSV, PDF, XML, message. Đây là lớp bắt được mọi dòng trong bảng §3.4.
3. **Shadow traffic:** nhân đôi request *đọc* sang bản mới, bỏ câu trả lời, chỉ ghi khác biệt. Request ghi thì không nhân đôi, trừ khi bản mới dùng DB riêng.

Khác biệt nào cũng phải được phân loại: *lỗi*, *chấp nhận được*, hay *bản cũ mới là sai*. Loại thứ ba nhiều hơn bạn nghĩ.

### 3.7 Lên production và đường lùi

- Lên một instance trước (canary, [CICD-07](../../../02-devops-and-cloud/ci-cd-pipelines/07-deployment-strategies/README.md)), so lỗi, p99, GC, bộ nhớ với các instance cũ trong ít nhất một chu kỳ nghiệp vụ. Có job cuối tháng thì phải qua một lần cuối tháng.
- **Trong thời gian chạy lẫn, hai bản dùng chung dữ liệu.** Chỗ hay gãy: HTTP session hoặc cache dùng Java serialization (class đổi thì `InvalidClassException`), message trên JMS, và định dạng ngày lưu dạng chuỗi.
- Không dùng tính năng mới của Java cho tới khi hết đường lùi. Viết `record` ngay tuần đầu là tự khóa cửa phía sau.

## 4. Code minh họa

### 4.1 Sai: nâng cấp kèm dọn dẹp
```java
// Cùng một PR: đổi JDK, đổi Date thành LocalDate, đổi for thành stream, đổi tên class.
// Khi kết quả lệch 1 đồng, không ai biết do đâu.
```

### 4.2 Đúng: một PR làm cho tường minh, *ở JDK cũ*
```java
// trước: phụ thuộc máy và phiên bản JDK
String line = DateFormat.getDateInstance(DateFormat.SHORT, new Locale("vi", "VN")).format(date);
Writer writer = new FileWriter(file);

// sau: cùng kết quả ở mọi JDK. Lên production ngay ở Java 7, rồi mới đổi JDK.
String line = new SimpleDateFormat("dd/MM/yyyy", Locale.ROOT).format(date);
Writer writer = new OutputStreamWriter(new FileOutputStream(file), Charset.forName("windows-1252"));
```
Giữ `windows-1252` nếu đó là thứ đối tác đang nhận. Đổi sang UTF-8 là một thay đổi *nghiệp vụ*, cần báo đối tác, và làm riêng.

### 4.3 Legacy corner
Ở máy công ty không gọi được ra ngoài: phần dò (`jdeps`, `jdeprscan`) nằm sẵn trong JDK, không cần mạng. Bước có ích nhất có thể làm ngay hôm nay mà không xin phép ai: tìm `new FileReader(`, `new FileWriter(`, `getBytes()`, `new String(bytes)`, `DateFormat.get`, `toLowerCase()` không có tham số charset hoặc locale. Mỗi chỗ là một thay đổi âm thầm đang chờ.

## 5. Quan sát & đo đạc

- Trước và sau mỗi bước: tỉ lệ lỗi, p50/p99, thời gian khởi động, heap sau full GC, thời gian pause, CPU.
- Log của `-Xlog:gc*` thay cho cờ GC cũ ([JVM-08](../08-gc-log-analysis/README.md)).
- Số khác biệt chưa phân loại của bước so sánh đầu ra. Con số này phải về 0 trước khi tăng tỉ lệ canary.
- Số lượng `--add-opens` còn trong lệnh khởi động: mỗi cái là một khoản nợ có tên.

## 6. Trade-offs & khi nào KHÔNG dùng

| Lựa chọn | Được gì | Mất gì | Dùng khi |
| :--- | :--- | :--- | :--- |
| Nâng từng trục tại chỗ | rủi ro nhỏ, luôn giao được | lâu, phải chạm nhiều lần | hệ còn phát triển |
| Strangler: tách dần sang hệ mới ([CQ-05](../../code-quality/05-seams-strangler/README.md)) | hệ mới sạch | hai hệ sống song song nhiều năm | cần đổi cả nghiệp vụ |
| Viết lại | tự do | rủi ro cao nhất, mất tri thức ẩn trong code | hệ nhỏ, có người hiểu trọn |
| Để yên, cô lập mạng | rẻ | nợ tăng, không vá bảo mật | sắp ngừng dùng, có ngày cụ thể |

Dừng ở 17 hay 21? Cả hai là LTS. Thư viện đã sẵn sàng thì lên thẳng 21; đang kẹt một thư viện thì 17 là tảng đá tốt.

## 7. Cạm bẫy production

1. **File gửi đối tác đổi định dạng ngày** → không test nào đỏ → định dạng theo locale → mẫu tường minh, so byte đầu ra.
2. **Rollback xong thì người dùng bị đăng xuất hoặc lỗi 500** → session serialize bởi bản mới → xóa vùng session khi đổi phiên bản, hoặc lưu JSON.
3. **`--add-opens` thêm vào rồi quên** → bản JDK sau gãy → mỗi cờ kèm ticket và tên thư viện gây ra.
4. **Không kết nối được một đối tác cũ** → họ chỉ có TLS 1.0 → liệt kê mọi đích gọi ra và thử bắt tay TLS từ JDK mới trước ngày lên.
5. **Thay `javax` hàng loạt** → `jakarta.sql.DataSource` không tồn tại → dùng recipe có danh sách, không dùng tìm-thay-thế.

## 8. Liên hệ thực tế công việc

Viết một trang: hệ bạn đang ở điểm nào của bốn trục, tảng đá kế tiếp là gì, cần chứng minh gì để bước sang. Mang trang đó đi thảo luận thay cho câu "mình nên nâng Java". Người quyết định cần thấy rủi ro của *không làm* (không vá bảo mật, không tuyển được người) cạnh chi phí của từng bước nhỏ.

## 9. Self-check — Explain-back

1. Kể bốn trục nâng cấp và giải thích vì sao không gộp.
2. Vì sao nên chạy bytecode cũ trên JDK mới trước khi biên dịch lại?
3. Kể ba thay đổi hành vi không gây lỗi nào khi lên JDK mới, và cách chặn từng cái.
4. Vì sao `javax → jakarta` phải đổi cùng lúc trong một ứng dụng? Những `javax` nào giữ nguyên?
5. Trong thời gian bản cũ và bản mới chạy song song, thứ gì dễ gãy nhất?

## 10. Cheatsheet 1 trang

- Một trục mỗi lần; mỗi bước lên production được.
- Lưới an toàn trước, tường minh hóa charset/ngày/locale trước, rồi mới đổi JDK.
- Chạy → ổn định → tăng `--release` → dùng tính năng mới.
- Tảng đá giữa sông: Boot 2.7 hoặc WildFly 26, còn `javax`, chạy được JDK mới.
- `jdeps --jdk-internals`, `jdeprscan`, rồi chạy thật.
- So *byte* đầu ra. Khác biệt nào cũng phải có tên.

## 11. Tài liệu tham khảo

- [Oracle JDK Migration Guide](https://docs.oracle.com/en/java/javase/21/migrate/getting-started.html).
- JEP [320](https://openjdk.org/jeps/320), [403](https://openjdk.org/jeps/403), [400](https://openjdk.org/jeps/400), [252](https://openjdk.org/jeps/252), [486](https://openjdk.org/jeps/486).
- [Spring Boot 3.0 Migration Guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-3.0-Migration-Guide).
- [OpenRewrite: migrate to Java 21](https://docs.openrewrite.org/recipes/java/migrate/upgradetojava21) · [Eclipse Transformer](https://github.com/eclipse/transformer).

---
➡️ Tiếp theo: [exercises.md](./exercises.md) · [lab/](./lab/README.md)
