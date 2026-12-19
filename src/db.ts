import Dexie, { liveQuery, type EntityTable, type Table } from 'dexie'
import { useEffect, useState } from 'react'
import type { BackupData } from './lib/backup'
import type { Entry, Grade, Lang, SessionRecord } from './lib/types'

const db = new Dexie('hoc-tu-vung') as Dexie & {
  entries: EntityTable<Entry, 'id'>
  sessions: Table<SessionRecord, number>
}
db.version(1).stores({ entries: '++id', sessions: 'at' })

export type EntryInput = Pick<Entry, 'en' | 'vi' | 'note'>

export async function addEntries(inputs: EntryInput[]) {
  const createdAt = Date.now()
  await db.entries.bulkAdd(inputs.map((input) => ({ ...input, createdAt, correct: 0, wrong: 0 })))
}

export async function updateEntry(id: number, input: EntryInput) {
  await db.entries.update(id, input)
}

export async function deleteEntry(id: number) {
  await db.entries.delete(id)
}

/** Ghi lần trả lời đầu tiên của một câu cùng trạng thái mới của phiên. */
export async function recordFirstAnswer(entryId: number, grade: Grade, session: SessionRecord) {
  await db.transaction('rw', db.entries, db.sessions, async () => {
    await db.entries.where('id').equals(entryId).modify((entry) => {
      if (grade === 'correct') entry.correct++
      if (grade === 'wrong') entry.wrong++
    })
    await db.sessions.put(session)
  })
}

/** "Tính là đúng": thêm đáp án; nếu là lần trả lời đầu thì sửa cả bộ đếm và điểm. */
export async function recordAccepted(
  entryId: number,
  lang: Lang,
  answer: string,
  first: { previous: Grade; session: SessionRecord } | null,
) {
  await db.transaction('rw', db.entries, db.sessions, async () => {
    await db.entries.where('id').equals(entryId).modify((entry) => {
      entry[lang] = [...entry[lang], answer]
      if (first) {
        entry.correct++
        if (first.previous === 'wrong') entry.wrong = Math.max(0, entry.wrong - 1)
      }
    })
    if (first) await db.sessions.put(first.session)
  })
}

export function readAll(): Promise<BackupData> {
  return db.transaction('r', db.entries, db.sessions, async () => ({
    entries: await db.entries.toArray(),
    sessions: await db.sessions.toArray(),
  }))
}

export async function replaceAll(data: BackupData) {
  await db.transaction('rw', db.entries, db.sessions, async () => {
    await db.entries.clear()
    await db.sessions.clear()
    await db.entries.bulkAdd(data.entries)
    await db.sessions.bulkAdd(data.sessions)
  })
}

/** Toàn bộ dữ liệu, tự cập nhật khi cơ sở dữ liệu thay đổi. */
export function useData() {
  const [data, setData] = useState<BackupData | null>(null)
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    const subscription = liveQuery(readAll).subscribe({
      next: setData,
      error: (error) => {
        console.error(error)
        setFailed(true)
      },
    })
    return () => subscription.unsubscribe()
  }, [])
  return { data, failed }
}
