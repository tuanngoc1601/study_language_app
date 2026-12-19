---
paths:
  - "backend/**"
---

# Quy tắc backend (Spring Boot, `backend/`)

- Package gốc `app.recallo`. Mỗi module nghiệp vụ là một package con trực tiếp (`identity`, `vocabulary`,
  `practice`, `stats`); `shared` là module mở dùng chung.
- Module chỉ gọi nhau qua bean công khai ở package gốc của module (ví dụ `VocabularyApi`) hoặc sự kiện
  (`ApplicationEvent`). Không import repository / entity / package con của module khác.
  `ModularityTests` (Spring Modulith `verify()`) phải luôn xanh.
- Trong module: `web` (controller + DTO) → `application` (service, `@Transactional`) → `domain`
  (entity, logic thuần) ← `persistence` (repository).
- **Mọi truy vấn dữ liệu người dùng đều lọc theo `user_id` của người đang đăng nhập**
  (`findByIdAndUserId`…). Không tìm thấy hoặc không thuộc người đó → `NotFoundException` (404).
  Mỗi endpoint mới có test: người dùng B truy cập tài nguyên của A nhận 404.
- Lỗi trả Problem Details qua `ApiException` / `ApiProblem` (`code` IN_HOA), không tự dựng JSON lỗi.
- ID mới dùng `Ids.newId()` (UUIDv7). Thời gian dùng `Instant` / `timestamptz`.
- TDD: viết test trước. Logic thuần test bằng JUnit thường; tầng DB / API test với
  `@Import(TestcontainersConfig.class)` (Postgres thật, không dùng H2).
- Chạy test: `./gradlew test` (có JDK 25) hoặc `backend/scripts/gradle-docker.sh test` (không cần JDK).
