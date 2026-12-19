---
paths:
  - "backend/src/main/resources/db/**"
  - "backend/src/main/java/**/domain/**"
---

# Quy tắc cơ sở dữ liệu

- Schema chỉ thay đổi bằng migration Flyway trong `backend/src/main/resources/db/migration`.
  `spring.jpa.hibernate.ddl-auto=validate` — entity phải khớp schema.
- **Không sửa migration đã commit.** Mỗi thay đổi là file mới, đánh số theo lộ trình:
  `V1__extensions.sql` (01), `V2__identity.sql` (02), `V3__vocabulary.sql` (03), `V4__practice.sql` (05),
  sau đó số tiếp theo.
- Bảng chứa dữ liệu người dùng có cột `user_id uuid not null references users on delete cascade` và index
  bắt đầu bằng `user_id`.
- Khóa chính `uuid` (sinh ở ứng dụng bằng `Ids.newId()`), thời gian `timestamptz`, email `citext`.
- Ghi nhiều bảng trong cùng một nghiệp vụ → một transaction.
