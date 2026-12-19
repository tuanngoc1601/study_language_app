import { useRef, useState } from 'react'
import { readAll, replaceAll } from '../db'
import { parseBackup, serializeBackup, type BackupData } from '../lib/backup'
import { ConfirmDialog, Notice, SAVE_ERROR } from './ui'

const describe = ({ entries, sessions }: BackupData) => `${entries.length} mục và ${sessions.length} phiên`

export function Backup({ onImported }: { onImported: () => void }) {
  const fileInput = useRef<HTMLInputElement>(null)
  const [pending, setPending] = useState<{ current: BackupData; incoming: BackupData } | null>(null)
  const [message, setMessage] = useState<{ kind: 'success' | 'error'; text: string } | null>(null)

  async function exportFile() {
    setMessage(null)
    try {
      const now = new Date()
      const json = serializeBackup(await readAll(), now.getTime())
      const url = URL.createObjectURL(new Blob([json], { type: 'application/json' }))
      const link = document.createElement('a')
      link.href = url
      link.download = `hoc-tu-vung-${now.toLocaleDateString('sv-SE')}.json`
      link.click()
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
    } catch {
      setMessage({ kind: 'error', text: 'Không xuất được dữ liệu. Hãy thử lại.' })
    }
  }

  async function chooseFile(file: File) {
    setMessage(null)
    try {
      const incoming = parseBackup(await file.text())
      setPending({ current: await readAll(), incoming })
    } catch (error) {
      setMessage({ kind: 'error', text: `Không nhập được. ${(error as Error).message}` })
    }
  }

  async function confirmImport(incoming: BackupData) {
    setPending(null)
    try {
      await replaceAll(incoming)
      onImported()
      setMessage({ kind: 'success', text: `Đã nhập ${describe(incoming)}.` })
    } catch {
      setMessage({ kind: 'error', text: `${SAVE_ERROR} Dữ liệu cũ vẫn còn nguyên.` })
    }
  }

  return (
    <section className="space-y-3 border-t border-stone-200 pt-6">
      <h2 className="text-lg font-semibold">Sao lưu</h2>
      <p className="text-stone-600">
        Dữ liệu chỉ nằm trên thiết bị này. Xuất ra file JSON để giữ bản dự phòng hoặc chuyển sang máy khác.
      </p>
      <div className="flex flex-wrap gap-2">
        <button type="button" className="btn-secondary flex-1" onClick={exportFile}>
          Xuất dữ liệu
        </button>
        <button type="button" className="btn-secondary flex-1" onClick={() => fileInput.current!.click()}>
          Nhập dữ liệu
        </button>
      </div>
      <input
        ref={fileInput}
        type="file"
        accept=".json,application/json"
        aria-label="Chọn file sao lưu"
        className="hidden"
        onChange={(event) => {
          const file = event.target.files?.[0]
          event.target.value = '' // để chọn lại cùng một file vẫn chạy
          if (file) void chooseFile(file)
        }}
      />
      {message && <Notice kind={message.kind}>{message.text}</Notice>}
      {pending && (
        <ConfirmDialog
          title="Ghi đè dữ liệu hiện tại?"
          confirmLabel="Ghi đè"
          onCancel={() => setPending(null)}
          onConfirm={() => confirmImport(pending.incoming)}
        >
          Dữ liệu đang có ({describe(pending.current)}) sẽ bị thay bằng dữ liệu trong file (
          {describe(pending.incoming)}).
        </ConfirmDialog>
      )}
    </section>
  )
}
