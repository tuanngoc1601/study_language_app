# Quy tắc Git

## Tên nhánh

Định dạng: `<type>/<short-description>` — **chỉ tiếng Anh**, chữ thường, kebab-case, không dấu,
không khoảng trắng, tối đa ~50 ký tự.

| `type` | Dùng khi |
|---|---|
| `feat` | Thêm tính năng / thực hiện một kế hoạch trong lộ trình |
| `fix` | Sửa lỗi |
| `refactor` | Đổi cấu trúc code, không đổi hành vi |
| `chore` | Cấu hình, dependency, công cụ, CI |
| `docs` | Chỉ tài liệu |
| `test` | Chỉ thêm / sửa test |

- Nhánh thực hiện kế hoạch trong `docs/superpowers/plans/`: `feat/plan-<NN>-<topic>`
  (ví dụ `feat/plan-01-foundation`, `feat/plan-02-identity`, `feat/plan-03-vocabulary`).
- Ví dụ khác: `fix/practice-retry-queue`, `chore/upgrade-spring-boot`, `docs/google-oauth-setup`.
- Sai: `recallo-01-nen-mong` (thiếu type, có tiếng Việt), `feat/Plan_01` (hoa, gạch dưới).
- Tạo nhánh từ `main` mới nhất. Không commit thẳng lên `main`.

## Commit message

Theo **Conventional Commits** (<https://www.conventionalcommits.org>), **chỉ tiếng Anh**:

```
<type>(<scope>): <subject>

<body — tùy chọn: vì sao thay đổi, ảnh hưởng gì>

<footer — tùy chọn: BREAKING CHANGE: ..., Refs: #12, Co-Authored-By: ...>
```

- `type`: `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `style`, `build`, `ci`, `chore`, `revert`.
- `scope` (tùy chọn): `backend`, `frontend`, `docker`, `ci`, `db`, hoặc tên module (`identity`,
  `vocabulary`, `practice`, `stats`).
- `subject`: thể mệnh lệnh ("add", không phải "added" / "adds"), chữ thường ở đầu, không dấu chấm cuối,
  ≤ 72 ký tự.
- Thay đổi phá vỡ tương thích: thêm `!` sau type/scope (`feat(api)!: ...`) và footer `BREAKING CHANGE:`.
- Mỗi commit một thay đổi có nghĩa; không gộp việc không liên quan.
- Ví dụ: `feat(identity): add email verification endpoint`,
  `fix(practice): requeue near answers on retry`, `chore(docker): bump postgres to 18.2`.
- Sai: `Thêm tính năng đăng nhập` (tiếng Việt, thiếu type), `feat: Added login.` (quá khứ, hoa, dấu chấm).

## Pull request

- Mỗi nhánh hoàn thành → push và mở PR vào `main`. Chỉ push / mở PR / merge khi người dùng yêu cầu.
- Tiêu đề PR bằng tiếng Anh theo dạng `<type>: <summary>` (ví dụ `feat: plan 01 foundation`).
- Mô tả PR: tóm tắt thay đổi, cách kiểm tra, các quyết định (rulings) và việc để lại (deferred).
- Không force-push lên nhánh đã có PR trừ khi người dùng yêu cầu.
