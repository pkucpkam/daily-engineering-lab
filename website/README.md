# Web học

Đọc thẳng các file Markdown của repo, không có bản sao. Sửa bài thì web đổi theo.

## Chạy trên máy

Cần Node.js 22.18 trở lên.

```bash
cd website
npm install      # lần đầu
npm run dev      # http://localhost:5173/daily-engineering-lab/
```

| Lệnh | Việc |
| :-- | :-- |
| `npm run dev` | Xem khi đang viết bài, tự cập nhật khi lưu file |
| `npm test` | Kiểm tra lịch học, bộ thẻ, link, luật ôn thẻ |
| `npm run build` | Dựng bản tĩnh vào `.vitepress/dist` (khoảng 1 phút) |
| `npm run preview` | Xem bản đã dựng ở cổng 4173 |

## Đưa lên mạng

`.github/workflows/website.yml` tự dựng và đưa lên GitHub Pages mỗi khi `main` có thay đổi. Bật một lần ở **Settings → Pages → Source: GitHub Actions**.

Đổi tên repo hoặc chuyển sang nền tảng khác thì đặt biến `SITE_BASE` khi build, ví dụ `SITE_BASE=/`.

## Cần biết

- **Tiến độ nằm trong trình duyệt**, không gửi đi đâu. Trang Tiến độ có nút xuất và nhập file để sao lưu hoặc sang máy khác. Đánh dấu trên web **không** sửa cột trạng thái trong `CURRICULUM.md`.
- **Không đưa lên web:** `my-notes.md`, `weekly-log/`, file mẫu, và `BRIEF.md` của incident lab (lộ nguyên nhân). Danh sách ở `excludedPages` trong `.vitepress/content.ts`. Các file này vẫn xem được trên GitHub nếu repo công khai.
- **Đáp án, gợi ý** phải bấm xác nhận mới hiện và không có trong tìm kiếm. Đây là để tránh lỡ mắt, không phải bảo mật.
- **Tìm kiếm** chỉ gồm phần lý thuyết, gõ không dấu cũng ra.

## Cấu trúc

| File | Vai trò |
| :-- | :-- |
| `.vitepress/content.ts` | Đọc `CURRICULUM.md`, `STUDY-PLAN.md`, bộ thẻ; đổi link GitHub thành link web |
| `.vitepress/markdown.ts` | Công thức, sơ đồ, và các ký hiệu mà Vue hiểu nhầm |
| `.vitepress/theme/lib/schedule.ts` | Luật tính tuần và lịch ôn thẻ |
| `.vitepress/theme/lib/progress.ts` | Lưu, đọc, nhập tiến độ |
| `.vitepress/theme/components/` | Các trang và thanh đầu bài |

`content.ts` dựa vào định dạng bảng trong `CURRICULUM.md` và `STUDY-PLAN.md`. Đổi cột ở hai file đó thì chạy `npm test`.
