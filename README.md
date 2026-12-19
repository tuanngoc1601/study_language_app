# Recallo

> Gõ để nhớ, nhớ để dùng.

Recallo là webapp giúp người Việt tự học từ vựng / câu tiếng Anh: người dùng tự nhập từ kèm nghĩa,
chia vào các bộ từ theo mục đích riêng, rồi luyện tập bằng cách gõ đáp án; app chấm điểm
(đúng / gần đúng / sai), hỏi lại câu sai và lưu lịch sử. Mỗi người có tài khoản riêng, dữ liệu
đồng bộ trên mọi thiết bị.

## Yêu cầu

- Docker (Docker Desktop trên macOS / Windows).
- Tùy chọn: JDK 25 (để mở backend bằng IDE), Node.js ≥ 22.12 (để chạy test frontend ngoài Docker).

## Chạy local

```bash
cp .env.example .env
docker compose up -d --wait
```

| Địa chỉ | Là gì |
|---|---|
| <http://localhost:5173> | Ứng dụng |
| <http://localhost:8125> | Mailpit — xem email app gửi ra (xác minh, đặt lại mật khẩu) |
| <http://localhost:8081/actuator/health> | Tình trạng backend |

Lần đầu khởi động mất vài phút để tải thư viện. Cổng có thể đổi trong `.env`.
Đăng nhập Google: làm theo [docs/setup/google-oauth.md](docs/setup/google-oauth.md).

## Tài khoản dev

1. Mở <http://localhost:5173/register>, đăng ký bằng email bất kỳ (ví dụ `ban@example.com`). Mật khẩu 8–128 ký tự
   và không quá 72 byte (ký tự có dấu chiếm nhiều byte hơn).
2. Mở Mailpit <http://localhost:8125>, mở email "Xác minh email của bạn — Recallo" và bấm liên kết trong email.
3. Bạn được đăng nhập luôn. "Quên mật khẩu" cũng gửi email về Mailpit.

Đăng nhập Google cần cấu hình riêng, xem [docs/setup/google-oauth.md](docs/setup/google-oauth.md).

Dừng: `docker compose down` (thêm `-v` để xóa cả dữ liệu).

## Cấu hình khi deploy

Backend đọc cấu hình từ biến môi trường (mặc định hợp với Mailpit khi dev):

| Biến | Ý nghĩa |
|---|---|
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_FROM` | Máy chủ SMTP và địa chỉ gửi |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | Tài khoản SMTP (để trống nếu không cần) |
| `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS` | `true` khi SMTP yêu cầu đăng nhập / STARTTLS (mặc định `false`) |
| `COOKIE_SECURE` | `true` khi chạy HTTPS |
| `APP_BASE_URL` | Địa chỉ app, dùng trong liên kết email |

## Test

```bash
backend/scripts/gradle-docker.sh test      # backend, không cần JDK (hoặc: cd backend && ./gradlew test)
cd frontend && npm install && npm test # frontend
```

## Tài liệu

- Thiết kế hệ thống: [docs/superpowers/specs/2026-12-19-recallo-design.md](docs/superpowers/specs/2026-12-19-recallo-design.md)
- Lộ trình triển khai: [docs/superpowers/plans/2026-12-19-recallo-roadmap.md](docs/superpowers/plans/2026-12-19-recallo-roadmap.md)
