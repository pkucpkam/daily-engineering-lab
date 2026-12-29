# LEAD-07 · Gợi ý cho lab

## Đo
- **13/16 (81%)** thay đổi cần từ hai đội. Trung bình 2,7 đội mỗi thay đổi.
- **62 ngày làm, 135 ngày chờ.** Cứ 1 ngày làm thì chờ 2,2 ngày.
- Ba thay đổi chỉ cần một đội (4, 6, 9) chờ tổng cộng 1 ngày. Sự chờ gần như hoàn toàn nằm ở chỗ chuyển giao.
- Đội Lõi có mặt trong 12/16 thay đổi, đội Dữ liệu 11/16. Gần như việc gì cũng phải qua hai đội này, và chúng luôn đi cùng nhau.

| Chủ đề | Thay đổi |
| :--- | :--- |
| Đơn hàng | 3, 10, 14, 16 |
| Giá | 1, 2, 7, 13 |
| Kho | 4, 5, 8, 11, 15 |
| Tài khoản | 6, 12 |
| Khác | 9 |

## Một đề xuất
| Đội mới | Giữ từ giao diện tới dữ liệu |
| :--- | :--- |
| Đơn hàng | đặt, hủy, theo dõi, lịch sử |
| Giá | bảng giá, khuyến mãi |
| Kho | tồn, giữ hàng, kiểm kê, báo cáo kho |
| Tài khoản & Nền tảng | đăng nhập, cổng API, pipeline, công cụ di trú DB tự phục vụ |

Gán lại: chỉ còn **3/16** cần hai đội: mã giảm giá (1: Giá + Đơn hàng), giữ hàng (5: Kho + Đơn hàng), giá cho khách sỉ (7: Giá + Tài khoản, vì cần biết loại khách). Đây là ranh giới nghiệp vụ thật, nên có API rõ ràng giữa các đội.

Con số 3/16 là *dự đoán trên giấy*, tính theo chủ đề do chính ta gán. Đo lại sau ba tháng mới biết.

## Cái giá
- **Chuyên môn loãng đi.** Bốn người giỏi DB ngồi ở bốn đội. Cần nhóm trao đổi định kỳ và người review chéo cho truy vấn khó.
- **Giao diện dễ lệch.** Cần thư viện giao diện chung có chủ rõ ràng.
- **Vài tháng chậm lại** trong lúc mỗi đội học phần mình chưa biết.
- **Báo cáo xuyên nhiều miền** không còn chủ tự nhiên: phải gán tên.

Người dễ phản đối nhất là đội Dữ liệu: họ mất vai trò gác cổng và lo người khác làm hỏng schema. Lo ngại đó *đúng*. Trả lời bằng công cụ (migration có kiểm tra tự động) và vai trò mới cho họ, không phải bằng sơ đồ.

## Phương án nhỏ hơn
Chưa muốn đổi tổ chức thì cho ba đội còn lại tự viết migration, đội Dữ liệu chỉ duyệt trong ngày. Có thể cắt một phần lớn thời gian chờ với gần như không xáo trộn. Nên thử cái này **trước**, trong một tháng.
