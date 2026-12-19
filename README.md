# Từ Từ

Web app (PWA) tự học từ vựng và câu tiếng Anh: tự nhập từ kèm nghĩa, app xáo trộn, hỏi lại và chấm điểm. Không cần tài khoản, không có máy chủ; dữ liệu nằm trong trình duyệt của thiết bị.

## Chạy trên máy tính

Cần Node.js bản LTS mới (22.12 trở lên).

```bash
npm install
```

```bash
npm run dev
```

Mở địa chỉ hiện ra trong terminal, thường là <http://localhost:5173>. Chế độ này không chạy offline.

## Test

```bash
npm test
```

## Build

```bash
npm run build
```

Kết quả nằm trong thư mục `dist`. Xem thử bản build, có cả chế độ offline:

```bash
npm run preview
```

Mở <http://localhost:4173>. Dữ liệu ở hai địa chỉ (5173 và 4173) là riêng biệt, nên hãy chọn một địa chỉ để dùng lâu dài.

## Cài lên màn hình chính điện thoại

Để cài app và dùng offline, điện thoại phải mở app qua **HTTPS**. Hãy đưa nội dung thư mục `dist` lên một dịch vụ lưu trữ trang tĩnh có HTTPS, đặt ở gốc tên miền (không đặt trong thư mục con). Sau đó mở địa chỉ đó trên điện thoại:

- **iPhone (Safari):** bấm nút Chia sẻ → **Thêm vào MH chính** → Thêm.
- **Android (Chrome):** bấm menu ⋮ → **Thêm vào màn hình chính** hoặc **Cài đặt ứng dụng**.

Mở app một lần khi có mạng; từ lần sau app chạy được khi offline.

Chỉ muốn xem thử trên điện thoại cùng Wi-Fi thì chạy `npm run preview -- --host` và mở địa chỉ "Network". Cách này dùng HTTP nên không cài được như app và không chạy offline.

## Sao lưu

Vào **Danh sách → Sao lưu** để xuất hoặc nhập file JSON. Nhập file sẽ thay toàn bộ dữ liệu đang có (app hỏi xác nhận trước).

Nên xuất file định kỳ: xóa dữ liệu trình duyệt hoặc gỡ app sẽ mất hết từ đã lưu. Trên iPhone, hãy thêm app vào màn hình chính **trước khi** nhập từ, vì Safari có thể tự xóa dữ liệu của trang lâu không mở, và bản trên màn hình chính dùng bộ nhớ riêng với Safari.

## Mã nguồn

- `src/lib`: hàm thuần kèm test — chấm điểm (`grading.ts`), tách dòng nhập (`entries.ts`), phiên luyện tập (`session.ts`), sao lưu (`backup.ts`).
- `src/db.ts`: lưu trữ bằng Dexie (IndexedDB).
- `src/components`: giao diện.
