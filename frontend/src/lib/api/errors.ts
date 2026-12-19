/** Lỗi API đã chuẩn hóa từ Problem Details (hoặc lỗi mạng: status 0, code "NETWORK"). */
export class ApiError extends Error {
  status: number
  code: string
  fieldErrors: Record<string, string>

  constructor(status: number, code: string, message: string, fieldErrors: Record<string, string> = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

export const NETWORK_MESSAGE = 'Không kết nối được máy chủ'

export function networkError(): ApiError {
  return new ApiError(0, 'NETWORK', NETWORK_MESSAGE)
}

interface Problem {
  detail?: unknown
  code?: unknown
  errors?: unknown
}

function toApiError(status: number, error: unknown): ApiError {
  const problem: Problem = error && typeof error === 'object' ? error : {}
  const fieldErrors: Record<string, string> = {}
  if (Array.isArray(problem.errors)) {
    for (const item of problem.errors as { field?: unknown; message?: unknown }[]) {
      if (typeof item?.field === 'string' && typeof item.message === 'string' && !(item.field in fieldErrors)) {
        fieldErrors[item.field] = item.message
      }
    }
  }
  return new ApiError(
    status,
    typeof problem.code === 'string' ? problem.code : 'UNKNOWN',
    typeof problem.detail === 'string' ? problem.detail : 'Đã có lỗi xảy ra. Vui lòng thử lại.',
    fieldErrors,
  )
}

/** Trả `data` hoặc ném ApiError. Kết quả không có nội dung (202/204) trả undefined. */
export async function unwrap<T>(res: { data?: T; error?: unknown; response: Response }): Promise<T> {
  if (res.response.ok) return res.data as T
  throw toApiError(res.response.status, res.error)
}
