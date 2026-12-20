import type { DiffView } from './api'

type Parts = NonNullable<DiffView['answer']>

/** Hiện chuỗi theo từng đoạn; đoạn khác biệt được đánh dấu bằng `<mark>`. */
export function DiffText({ parts }: { parts: Parts }) {
  return (
    <>
      {parts.map((part, index) =>
        part.changed ? (
          <mark key={index} className="rounded-sm bg-warning/15 px-0.5 font-semibold text-foreground">
            {part.text}
          </mark>
        ) : (
          <span key={index}>{part.text}</span>
        ),
      )}
    </>
  )
}
