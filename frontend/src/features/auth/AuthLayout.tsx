import { Outlet } from 'react-router'
import { Card, CardContent } from '@/components/ui/card'

export function AuthLayout() {
  return (
    <main className="flex min-h-dvh flex-col items-center justify-center gap-6 bg-background px-4 py-8">
      <header className="text-center">
        <p className="text-3xl font-semibold tracking-tight text-primary">Recallo</p>
        <p className="mt-1 text-sm text-muted-foreground">Gõ để nhớ, nhớ để dùng</p>
      </header>
      <Card className="w-full max-w-sm">
        <CardContent className="space-y-5">
          <Outlet />
        </CardContent>
      </Card>
    </main>
  )
}
