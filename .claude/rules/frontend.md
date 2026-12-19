---
paths:
  - "frontend/**"
---

# Quy tắc frontend (React, `frontend/`)

- Tổ chức theo tính năng: `src/features/<tính năng>/`. Tính năng không import file nội bộ của tính năng
  khác; dùng chung thì đưa vào `src/components`, `src/lib` hoặc export qua `index.ts`.
- Route mới thêm vào `appRoutes` trong `src/app/router.tsx`. Mỗi trang dùng `PageHeader` (đặt `<h1>` và
  tiêu đề tab "<Trang> · Recallo").
- Màu chỉ dùng token (`bg-primary`, `text-muted-foreground`, `text-success`, `text-warning`,
  `bg-destructive`…). Không viết mã màu trực tiếp trong component. Token nằm ở `src/styles/globals.css`.
- Thành phần giao diện dùng shadcn/ui trong `src/components/ui` (`npx shadcn@latest add <tên>`), icon dùng
  `lucide-react`. Không dùng emoji làm icon.
- **Chữ hiển thị bằng tiếng Việt.** Nhãn form luôn hiện (không chỉ placeholder), lỗi hiện ngay dưới ô.
- Mobile-first: vùng chạm ≥ 44px (`min-h-11`), ô nhập chữ 16px, tôn trọng `safe-area-inset`, không cuộn ngang
  ở 375px.
- Accessibility: nút chỉ có icon phải có `aria-label`; icon trang trí `aria-hidden`; kết quả chấm điểm không
  chỉ dựa vào màu (luôn kèm icon + chữ).
- Gọi API qua TanStack Query; không gọi `fetch` trực tiếp trong component.
- TDD với Vitest + Testing Library, truy vấn theo vai trò / nhãn (`getByRole`) thay vì class.
- Kiểm tra: `npm test`, `npm run typecheck`, `npm run lint`, `npm run build` (trong `frontend/`).
