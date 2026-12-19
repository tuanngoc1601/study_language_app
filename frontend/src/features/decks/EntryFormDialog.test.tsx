import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Providers } from '@/app/providers'
import { toast } from 'sonner'
import { server } from '@/test/server'
import type { Entry } from './api'
import { EntryFormDialog } from './EntryFormDialog'

const existing: Entry = {
  id: 'e1',
  deckId: 'd1',
  en: ['big', 'large'],
  vi: ['to', 'lớn'],
  note: 'tính từ',
  correctCount: 1,
  wrongCount: 0,
  createdAt: '',
  updatedAt: '',
}

let duplicateRequests: { en: string[]; excludeEntryId?: string }[]
let duplicates: unknown[]

function renderDialog(entry?: Entry, onDeckGone?: () => void) {
  const onOpenChange = vi.fn()
  render(
    <Providers>
      <EntryFormDialog open onOpenChange={onOpenChange} deckId="d1" entry={entry} onDeckGone={onDeckGone} />
    </Providers>,
  )
  return onOpenChange
}

beforeEach(() => {
  duplicateRequests = []
  duplicates = []
  server.use(
    http.get('*/api/v1/auth/csrf', () => HttpResponse.json({ token: 't' })),
    http.get('*/api/v1/decks', () =>
      HttpResponse.json([
        { id: 'd1', name: 'Động vật', description: '', entryCount: 3, createdAt: '', updatedAt: '' },
        { id: 'd2', name: 'Đồ ăn', description: '', entryCount: 5, createdAt: '', updatedAt: '' },
      ]),
    ),
    http.post('*/api/v1/entries/duplicates', async ({ request }) => {
      duplicateRequests.push((await request.json()) as { en: string[]; excludeEntryId?: string })
      return HttpResponse.json(duplicates)
    }),
  )
})

afterEach(() => {
  vi.useRealTimers()
  // Sonner giữ thông báo ở trạng thái toàn cục: xóa để test sau không thấy thông báo cũ.
  toast.dismiss()
})

it('thêm liên tục: giữ hộp thoại, xóa ô, focus "Tiếng Anh"', async () => {
  const bodies: unknown[] = []
  server.use(
    http.post('*/api/v1/entries', async ({ request }) => {
      bodies.push(await request.json())
      return HttpResponse.json({ ...existing, id: 'new' }, { status: 201 })
    }),
  )
  const user = userEvent.setup()
  const onOpenChange = renderDialog()
  expect(screen.getByRole('dialog', { name: 'Thêm từ' })).toBeInTheDocument()
  expect(screen.queryByRole('combobox', { name: 'Bộ từ' })).not.toBeInTheDocument()
  await user.type(screen.getByLabelText('Tiếng Anh'), 'big;  large ')
  await user.type(screen.getByLabelText('Tiếng Việt'), 'to; lớn')
  await user.type(screen.getByLabelText('Ghi chú'), 'tính từ')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  expect(await screen.findByText('Đã thêm từ')).toBeInTheDocument()
  expect(bodies[0]).toEqual({ deckId: 'd1', en: ['big', 'large'], vi: ['to', 'lớn'], note: 'tính từ' })
  expect(screen.getByRole('dialog')).toBeInTheDocument()
  expect(onOpenChange).not.toHaveBeenCalledWith(false)
  await waitFor(() => expect(screen.getByLabelText('Tiếng Anh')).toHaveValue(''))
  expect(screen.getByLabelText('Tiếng Việt')).toHaveValue('')
  expect(screen.getByLabelText('Ghi chú')).toHaveValue('')
  await waitFor(() => expect(screen.getByLabelText('Tiếng Anh')).toHaveFocus())

  await user.type(screen.getByLabelText('Tiếng Anh'), 'cat')
  await user.type(screen.getByLabelText('Tiếng Việt'), 'con mèo')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  await waitFor(() => expect(bodies).toHaveLength(2))
  expect(bodies[1]).toEqual({ deckId: 'd1', en: ['cat'], vi: ['con mèo'] })
})

it('gợi ý nhiều đáp án ngăn bằng dấu ;', () => {
  renderDialog()
  expect(screen.getByLabelText('Tiếng Việt')).toHaveAccessibleDescription('Nhiều đáp án ngăn bằng dấu ;')
})

it('chỉ nhập dấu câu → lỗi client dưới ô, không gửi', async () => {
  let calls = 0
  server.use(
    http.post('*/api/v1/entries', () => {
      calls++
      return HttpResponse.json(existing, { status: 201 })
    }),
  )
  const user = userEvent.setup()
  renderDialog()
  await user.type(screen.getByLabelText('Tiếng Anh'), '...; !')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  expect(await screen.findByText('Cần ít nhất một đáp án tiếng Anh')).toBeInTheDocument()
  expect(screen.getByLabelText('Tiếng Anh')).toHaveAccessibleDescription('Cần ít nhất một đáp án tiếng Anh')
  expect(screen.getByLabelText('Tiếng Việt')).toHaveAccessibleDescription('Cần ít nhất một nghĩa tiếng Việt')
  expect(calls).toBe(0)
})

it('giới hạn độ dài đáp án, số đáp án và ghi chú như backend', async () => {
  const user = userEvent.setup()
  renderDialog()
  await user.click(screen.getByLabelText('Tiếng Anh'))
  await user.paste('a'.repeat(201))
  await user.click(screen.getByLabelText('Tiếng Việt'))
  await user.paste(Array.from({ length: 21 }, (_, i) => `n${i}`).join(';'))
  await user.click(screen.getByLabelText('Ghi chú'))
  await user.paste('x'.repeat(1001))
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  expect(await screen.findByText('Mỗi đáp án tối đa 200 ký tự')).toBeInTheDocument()
  expect(screen.getByText('Tối đa 20 đáp án mỗi bên')).toBeInTheDocument()
  expect(screen.getByLabelText('Ghi chú')).toHaveAccessibleDescription('Ghi chú tối đa 1000 ký tự')
})

it('đếm giới hạn 20 đáp án sau khi bỏ đáp án trùng (như máy chủ)', async () => {
  const bodies: { en: string[] }[] = []
  server.use(
    http.post('*/api/v1/entries', async ({ request }) => {
      bodies.push((await request.json()) as { en: string[] })
      return HttpResponse.json({ ...existing, id: 'new' }, { status: 201 })
    }),
  )
  const user = userEvent.setup()
  renderDialog()
  await user.click(screen.getByLabelText('Tiếng Anh'))
  // 21 đáp án, "W0!" trùng "w0" sau chuẩn hóa.
  await user.paste([...Array.from({ length: 20 }, (_, i) => `w${i}`), 'W0!'].join('; '))
  await user.type(screen.getByLabelText('Tiếng Việt'), 'nghĩa')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  await waitFor(() => expect(bodies).toHaveLength(1))
  expect(screen.queryByText('Tối đa 20 đáp án mỗi bên')).not.toBeInTheDocument()
})

it('thêm vào bộ đã bị xóa (404) báo cho trang để rời bộ từ', async () => {
  server.use(
    http.post('*/api/v1/entries', () =>
      HttpResponse.json({ status: 404, code: 'DECK_NOT_FOUND', detail: 'Không tìm thấy' }, { status: 404 }),
    ),
  )
  const onDeckGone = vi.fn()
  const user = userEvent.setup()
  renderDialog(undefined, onDeckGone)
  await user.type(screen.getByLabelText('Tiếng Anh'), 'cat')
  await user.type(screen.getByLabelText('Tiếng Việt'), 'mèo')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  await waitFor(() => expect(onDeckGone).toHaveBeenCalledTimes(1))
  expect(screen.queryByText('Không tìm thấy')).not.toBeInTheDocument()
})

it('lỗi field từ server hiện dưới ô tương ứng', async () => {
  server.use(
    http.post('*/api/v1/entries', () =>
      HttpResponse.json(
        {
          status: 400,
          code: 'VALIDATION_FAILED',
          detail: 'Dữ liệu không hợp lệ',
          errors: [{ field: 'vi', message: 'Nghĩa không hợp lệ (máy chủ)' }],
        },
        { status: 400 },
      ),
    ),
  )
  const user = userEvent.setup()
  renderDialog()
  await user.type(screen.getByLabelText('Tiếng Anh'), 'cat')
  await user.type(screen.getByLabelText('Tiếng Việt'), 'mèo')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  expect(await screen.findByText('Nghĩa không hợp lệ (máy chủ)')).toBeInTheDocument()
  expect(screen.getByLabelText('Tiếng Việt')).toHaveAccessibleDescription('Nghĩa không hợp lệ (máy chủ)')
})

it('cảnh báo trùng sau 400 ms, hiện tên bộ, không chặn lưu', async () => {
  duplicates = [{ id: 'x1', deckId: 'd2', deckName: 'Đồ ăn', en: ['apple'], vi: ['quả táo', 'trái táo'] }]
  let created = 0
  server.use(
    http.post('*/api/v1/entries', () => {
      created++
      return HttpResponse.json(existing, { status: 201 })
    }),
  )
  vi.useFakeTimers({ shouldAdvanceTime: true })
  const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime })
  renderDialog()
  await user.type(screen.getByLabelText('Tiếng Anh'), 'apple')
  expect(duplicateRequests).toHaveLength(0)
  act(() => {
    vi.advanceTimersByTime(400)
  })
  expect(await screen.findByText('Đã có trong bộ “Đồ ăn”: apple = quả táo; trái táo')).toBeInTheDocument()
  expect(duplicateRequests[duplicateRequests.length - 1]).toEqual({ en: ['apple'] })
  await user.type(screen.getByLabelText('Tiếng Việt'), 'táo')
  await user.click(screen.getByRole('button', { name: 'Thêm từ' }))
  await waitFor(() => expect(created).toBe(1))
})

it('sửa và chuyển sang bộ khác, đóng hộp thoại', async () => {
  let sent: unknown
  server.use(
    http.patch('*/api/v1/entries/e1', async ({ request }) => {
      sent = await request.json()
      return HttpResponse.json({ ...existing, deckId: 'd2' })
    }),
  )
  const user = userEvent.setup()
  const onOpenChange = renderDialog(existing)
  expect(screen.getByRole('dialog', { name: 'Sửa từ' })).toBeInTheDocument()
  expect(screen.getByLabelText('Tiếng Anh')).toHaveValue('big; large')
  expect(screen.getByLabelText('Tiếng Việt')).toHaveValue('to; lớn')
  expect(screen.getByLabelText('Ghi chú')).toHaveValue('tính từ')
  const deckSelect = screen.getByRole('combobox', { name: 'Bộ từ' })
  await waitFor(() => expect(deckSelect).toHaveTextContent('Động vật'))
  await user.click(deckSelect)
  await user.click(await screen.findByRole('option', { name: 'Đồ ăn' }))
  await user.clear(screen.getByLabelText('Ghi chú'))
  await user.click(screen.getByRole('button', { name: 'Lưu thay đổi' }))
  expect(await screen.findByText('Đã lưu thay đổi')).toBeInTheDocument()
  expect(sent).toEqual({ deckId: 'd2', en: ['big', 'large'], vi: ['to', 'lớn'], note: '' })
  expect(onOpenChange).toHaveBeenCalledWith(false)
})

it('kiểm tra trùng khi sửa loại trừ chính từ đang sửa', async () => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
  renderDialog(existing)
  act(() => {
    vi.advanceTimersByTime(400)
  })
  await waitFor(() => expect(duplicateRequests[0]).toEqual({ en: ['big', 'large'], excludeEntryId: 'e1' }))
})
