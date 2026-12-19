# Quy tắc đặt tên

**Mọi định danh trong code viết bằng tiếng Anh**, không dấu, không tiếng Việt không dấu ("ten_bo_tu", "xoaTu"):

- Class, interface, record, enum, hàm / method (kể cả **method test**), biến, tham số, hằng số.
- Tên file và thư mục code, component React, hook (`useDecks`), khóa TanStack Query (`['decks']`).
- Bảng / cột DB, đường dẫn API (`/api/v1/decks`), tên field JSON, mã lỗi (`DECK_NAME_TAKEN`), tên sự kiện.

Theo quy ước từng ngôn ngữ:

| Ngữ cảnh | Kiểu | Ví dụ |
|---|---|---|
| Java class / record | PascalCase | `DeckService`, `EntryResponse` |
| Java method, biến | camelCase | `findByIdAndUserId`, `entryCount` |
| Java method test | camelCase mô tả hành vi | `rejectsDuplicateDeckNameIgnoringCase`, `returns404ForAnotherUsersDeck` |
| Hằng số / enum | UPPER_SNAKE_CASE | `MAX_BULK_ROWS`, `RESET_PASSWORD` |
| TS hàm, biến, hook | camelCase | `parseBulk`, `useEntries` |
| React component | PascalCase | `DeckDetailPage` |
| Cột / bảng DB | snake_case | `deck_id`, `correct_count` |

**Tiếng Việt chỉ nằm trong chuỗi và comment**, không bao giờ trong định danh:

- Chữ hiển thị cho người dùng (UI, `detail` lỗi, thông báo validation, email).
- Comment, Javadoc / TSDoc.
- Mô tả test dạng chuỗi: `it('hiện lỗi khi tên trùng', …)` (Vitest) và `@DisplayName("Tên trùng không phân biệt hoa thường trả 409")` (JUnit, tùy chọn).
