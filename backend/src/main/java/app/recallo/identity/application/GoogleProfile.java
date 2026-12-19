package app.recallo.identity.application;

/** Thông tin lấy từ ID token Google (claim {@code sub}, {@code email}, {@code email_verified}, {@code name}). */
public record GoogleProfile(String subject, String email, boolean emailVerified, String name) {
}
