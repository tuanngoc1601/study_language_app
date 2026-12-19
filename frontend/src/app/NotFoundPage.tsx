import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { PageHeader } from './layout/PageHeader'

export function NotFoundPage() {
  return (
    <>
      <PageHeader title="Không tìm thấy trang" />
      <p className="mb-6 text-muted-foreground">Đường dẫn này không tồn tại hoặc đã bị đổi.</p>
      <Button asChild>
        <Link to="/">Về Tổng quan</Link>
      </Button>
    </>
  )
}
