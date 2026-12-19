import { useQuery } from '@tanstack/react-query'
import { api } from '@/lib/api/client'
import { unwrap } from '@/lib/api/errors'
import { buttonVariants } from '@/components/ui/button'
import { Separator } from '@/components/ui/separator'
import { cn } from '@/lib/utils'

/** Nút Google (điều hướng cả trang) kèm dấu phân cách; ẩn khi server chưa bật Google. */
export function GoogleButton() {
  const { data } = useQuery({
    queryKey: ['auth-providers'],
    staleTime: 5 * 60_000,
    retry: false,
    queryFn: async () => unwrap(await api.GET('/api/v1/auth/providers')),
  })
  if (!data?.google) return null
  return (
    <>
      <a
        href="/oauth2/authorization/google"
        className={cn(buttonVariants({ variant: 'outline' }), 'h-11 w-full text-base')}
      >
        Tiếp tục với Google
      </a>
      <div className="flex items-center gap-3" aria-hidden="true">
        <Separator className="flex-1" />
        <span className="text-sm text-muted-foreground">hoặc</span>
        <Separator className="flex-1" />
      </div>
    </>
  )
}
