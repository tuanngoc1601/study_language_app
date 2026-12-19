# Tạo Google OAuth Client cho Recallo

Cần cho nút "Tiếp tục với Google". Làm một lần, mất khoảng 5 phút, miễn phí.
Đăng nhập Google Cloud bằng tài khoản Google bạn muốn sở hữu dự án lâu dài (ví dụ email cá nhân).

## 1. Tạo project

1. Mở <https://console.cloud.google.com/projectcreate>.
2. Project name: `recallo-app` → **Create**. Chọn project vừa tạo ở thanh trên cùng.

## 2. Cấu hình màn hình đồng ý (Google Auth Platform)

1. Mở <https://console.cloud.google.com/auth/overview> → **Get started**.
2. **App information**: App name `Recallo`, User support email = email của bạn → Next.
3. **Audience**: chọn **External** → Next.
4. **Contact information**: email của bạn → Next → đồng ý điều khoản → **Create**.
5. Vào **Audience** → mục **Test users** → **Add users** → thêm email Google bạn sẽ dùng để thử đăng nhập.
   (Ở chế độ *Testing* chỉ những email này đăng nhập được; khi triển khai thật sẽ bấm **Publish app**.)
6. Vào **Data Access** → **Add or remove scopes** → chọn `openid`, `.../auth/userinfo.email`,
   `.../auth/userinfo.profile` → **Update** → **Save**. Ba scope này không cần Google duyệt.

## 3. Tạo OAuth Client

1. Mở <https://console.cloud.google.com/auth/clients> → **Create client**.
2. Application type: **Web application**. Name: `recallo-local`.
3. **Authorized redirect URIs** → **Add URI**:
   - `http://localhost:5173/login/oauth2/code/google`
4. **Create**. Sao chép **Client ID** và **Client secret** (secret chỉ hiện đầy đủ lúc này —
   có thể tải file JSON về để giữ).

Khi triển khai lên tên miền thật, tạo thêm một client (hoặc thêm redirect URI)
`https://<tên-miền>/login/oauth2/code/google`.

## 4. Đưa vào dự án

Tạo file `.env` ở gốc repo (file này đã nằm trong `.gitignore`, **không commit**):

```
GOOGLE_CLIENT_ID=xxxxxxxx.apps.googleusercontent.com
GOOGLE_CLIENT_SECRET=GOCSPX-xxxxxxxx
```

Chạy lại `docker compose up`. Nút "Tiếp tục với Google" sẽ hiện trên trang đăng nhập.

> Không dán Client secret vào chat, issue hay commit. Nếu lỡ lộ: vào client đó → **Reset secret**.

> Nếu đã tạo theo tên cũ ("Từ Từ"): đổi App name trong **Branding** của Google Auth Platform thành `Recallo`. Client ID / secret không đổi.
