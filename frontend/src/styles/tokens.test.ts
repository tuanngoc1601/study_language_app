import { readFileSync } from 'node:fs'

// Vitest bỏ qua nội dung CSS khi import, nên đọc thẳng file.
const css = readFileSync('src/styles/globals.css', 'utf8')

const light = css.slice(css.indexOf(':root'), css.indexOf('.dark {'))
const dark = css.slice(css.indexOf('.dark {'))

it.each([
  ['--primary', '#4F46E5', '#818CF8'],
  ['--primary-foreground', '#FFFFFF', '#1E1B4B'],
  ['--background', '#F8FAFC', '#0B1120'],
  ['--card', '#FFFFFF', '#111827'],
  ['--foreground', '#0F172A', '#E2E8F0'],
  ['--muted-foreground', '#475569', '#94A3B8'],
  ['--border', '#E2E8F0', '#1F2937'],
  ['--success', '#15803D', '#4ADE80'],
  ['--warning', '#B45309', '#FBBF24'],
  ['--destructive', '#B91C1C', '#F87171'],
])('token %s đúng giá trị sáng / tối', (name, lightValue, darkValue) => {
  expect(light).toMatch(new RegExp(`${name}:\\s*${lightValue};`, 'i'))
  expect(dark).toMatch(new RegExp(`${name}:\\s*${darkValue};`, 'i'))
})

it('font Be Vietnam Pro có subset tiếng Việt', () => {
  expect(css).toMatch(/be-vietnam-pro\/vietnamese-400\.css/)
  expect(css).toMatch(/--font-sans:\s*['"]Be Vietnam Pro['"]/)
})
