import { PageHeader } from '@/app/layout/PageHeader'
import { useMe } from '@/features/auth/use-me'
import { PasswordSection } from './PasswordSection'
import { ProfileSection } from './ProfileSection'
import { ThemeSection } from './ThemeSection'

export function SettingsPage() {
  const me = useMe().data
  return (
    <>
      <PageHeader title="Cài đặt" />
      {me && (
        <div className="max-w-xl space-y-8">
          <ProfileSection me={me} />
          <PasswordSection key={String(me.hasPassword)} hasPassword={me.hasPassword} />
          <ThemeSection />
          {/* TODO(Task 5): vùng nguy hiểm (xóa tài khoản) đặt ở đây. */}
        </div>
      )}
    </>
  )
}
