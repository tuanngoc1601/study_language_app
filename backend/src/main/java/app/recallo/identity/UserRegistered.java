package app.recallo.identity;

import java.util.UUID;

/** Phát khi tạo tài khoản mới (email hoặc Google); module khác lắng nghe để khởi tạo dữ liệu cho người dùng. */
public record UserRegistered(UUID userId) {
}
