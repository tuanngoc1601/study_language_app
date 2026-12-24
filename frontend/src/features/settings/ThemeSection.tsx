import { Label } from '@/components/ui/label'
import { RadioGroup, RadioGroupItem } from '@/components/ui/radio-group'
import { useTheme, type Theme } from '@/app/theme'

const OPTIONS: { value: Theme; label: string }[] = [
  { value: 'light', label: 'Sáng' },
  { value: 'dark', label: 'Tối' },
  { value: 'system', label: 'Theo hệ thống' },
]

export function ThemeSection() {
  const { theme, setTheme } = useTheme()
  return (
    <section aria-labelledby="settings-theme" className="space-y-4">
      <h2 id="settings-theme" className="text-lg font-semibold">
        Giao diện
      </h2>
      <RadioGroup aria-label="Giao diện" value={theme} onValueChange={(v) => setTheme(v as Theme)}>
        {OPTIONS.map((option) => (
          <div key={option.value} className="flex min-h-11 items-center gap-3">
            <RadioGroupItem value={option.value} id={`theme-${option.value}`} />
            <Label htmlFor={`theme-${option.value}`} className="min-h-11 flex-1 items-center">
              {option.label}
            </Label>
          </div>
        ))}
      </RadioGroup>
    </section>
  )
}
