import { setupServer } from 'msw/node'

/** Máy chủ MSW dùng chung cho test; mỗi test tự thêm handler bằng server.use(...). */
export const server = setupServer()
