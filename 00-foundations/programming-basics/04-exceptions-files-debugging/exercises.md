# BASE-04 · Bài tập — Exception, đọc ghi file và debugger

> Tự làm trước, chỉ mở hint khi đã thử ≥ 15 phút. Đáp án ở [solutions.md](./solutions.md).

## 🟢 L1 — Recall

### E1. Checked hay unchecked?
File không tồn tại · chia cho 0 · chuỗi không phải số · mất kết nối DB · chỉ số mảng quá lớn. Loại nào là bug trong code?

### E2. In ra gì?
```java
try { System.out.print("A"); Integer.parseInt("x"); System.out.print("B"); }
catch (NumberFormatException e) { System.out.print("C"); }
finally { System.out.print("D"); }
System.out.print("E");
```

### E3. Bắt ở đâu?
Ứng dụng web: `Controller → Service → Repository`. DB mất kết nối ở `Repository`. Tầng nào nên bắt? Hai tầng kia làm gì?

### E4. Đọc stack trace
```text
org.springframework.web.util.NestedServletException: Request processing failed
	at org.springframework.web.servlet.FrameworkServlet.processRequest(FrameworkServlet.java:1014)
	at com.shop.OrderFilter.doFilter(OrderFilter.java:22)
Caused by: java.lang.NullPointerException: Cannot invoke "String.trim()" because "phone" is null
	at com.shop.PhoneFormatter.format(PhoneFormatter.java:9)
	at com.shop.OrderService.create(OrderService.java:41)
```
Mở file nào trước? Sửa ở file nào?

## 🟡 L2 — Apply

### E5. Hoàn thành lab
- [ ] `start/ImportPayments.java` in `5/5`.

<details><summary>💡 Hint</summary>`"Chi".split(";")` cho mảng 1 phần tử. Làm `parse` xong rồi mới làm `read`.</details>

### E6. Săn lỗi bằng debugger
Chạy `BrokenAverage.java`. Nó có **hai** lỗi.
- [ ] Tìm lỗi "trung bình 35" bằng breakpoint, ghi giá trị `i` và `sum` từng vòng.
- [ ] Quyết định trung bình của "không có số nào" nên là gì, và nói lý do.

<details><summary>💡 Hint</summary>Đặt breakpoint ở `sum += values[i]`. Vòng đầu tiên `i` bằng mấy?</details>

### E7. Ghi kết quả
Mở rộng lab: ghi các dòng hỏng ra `errors.csv`, gồm số dòng, nội dung gốc, lý do.
- [ ] Không có dòng hỏng thì không tạo file.
- [ ] Chạy hai lần không làm file dài gấp đôi.

<details><summary>💡 Hint</summary>`Files.write(path, lines)` ghi đè theo mặc định. Dòng gốc có dấu `;` thì cột nào nên đặt cuối?</details>

## 🔴 L3 — Deep

### E8. Nhập file "thành công"
```java
int importFile(String path) {
    int count = 0;
    try {
        BufferedReader r = new BufferedReader(new FileReader(path));
        String line;
        while ((line = r.readLine()) != null) {
            save(parse(line));
            count++;
        }
        r.close();
    } catch (Exception e) {
        System.out.println("Lỗi: " + e.getMessage());
    }
    return count;
}
```
Đêm qua: file 10.000 dòng, màn hình in `Lỗi: null`, hàm trả `4127`, và hệ thống báo "Nhập thành công 4127 dòng".
1. Liệt kê các vấn đề, xếp theo mức gây hại.
2. Dòng nào hỏng? Lỗi loại gì? Từ dữ liệu trên bạn chắc được tới đâu?
3. Viết lại sao cho sáng hôm sau người trực biết đúng phải làm gì.
4. Chạy lại file thì 4.127 dòng đầu ra sao?
- [ ] Bản mới không bao giờ báo thành công khi chưa đọc hết file.

## 🏆 Challenge
Viết `retry(int times, Callable<T> action)`: thử lại khi gặp `IOException`, chờ lâu dần, hết lượt thì ném lỗi cuối kèm các lỗi trước (`addSuppressed`). Vì sao không thử lại với `IllegalArgumentException`? Rồi đọc [ARCH-08](../../../01-software-engineering/backend-architecture/08-timeout-retry-backoff/README.md).

---
➡️ Đáp án: [solutions.md](./solutions.md)
