import { zodResolver } from '@hookform/resolvers/zod'
import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { toast } from 'sonner'
import { Button } from '@/components/ui/button'
import { TextField } from '@/features/auth/fields'
import type { Me } from '@/features/auth/use-me'
import { ApiError } from '@/lib/api/errors'
import { useUpdateProfile } from './api'
import { profileSchema, type ProfileValues } from './schemas'

export function ProfileSection({ me }: { me: Me }) {
  const update = useUpdateProfile()
  const form = useForm<ProfileValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: { displayName: me.displayName },
  })
  const { errors, isDirty } = form.formState
  const { reset } = form

  // Đồng bộ lại khi tên trên máy chủ đổi (sau khi lưu).
  useEffect(() => reset({ displayName: me.displayName }), [me.displayName, reset])

  function submit(values: ProfileValues) {
    update.mutate(values, {
      onSuccess: (saved) => {
        reset({ displayName: saved.displayName })
        toast.success('Đã lưu tên hiển thị')
      },
      onError: (error) => {
        if (error instanceof ApiError && error.fieldErrors.displayName) {
          form.setError('displayName', { message: error.fieldErrors.displayName })
        } else {
          toast.error(error.message)
        }
      },
    })
  }

  return (
    <section aria-labelledby="settings-profile" className="space-y-4">
      <h2 id="settings-profile" className="text-lg font-semibold">
        Hồ sơ
      </h2>
      <form noValidate onSubmit={form.handleSubmit(submit)} className="space-y-4">
        <TextField
          label="Tên hiển thị"
          autoComplete="name"
          className="text-base"
          error={errors.displayName?.message}
          {...form.register('displayName')}
        />
        <Button type="submit" className="h-11" disabled={!isDirty || update.isPending}>
          {update.isPending ? 'Đang lưu…' : 'Lưu'}
        </Button>
      </form>
      <dl className="space-y-1">
        <dt className="text-sm font-medium">Email</dt>
        <dd className="text-base">{me.email}</dd>
        {me.providers.includes('google') && (
          <dd className="text-sm text-muted-foreground">Đã liên kết Google</dd>
        )}
      </dl>
    </section>
  )
}
