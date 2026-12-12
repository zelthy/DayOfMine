import { reactive } from 'vue'

export interface NoteRecord {
  id: number
  title: string
  body: string
  pinned: boolean
  archived: boolean
  deleted: boolean
  sortOrder?: number
  version: number
  createdAt: string
  updatedAt: string
}
export function noteInput(note: NoteRecord) {
  return { title: note.title, body: note.body, pinned: note.pinned,
    archived: note.archived, deleted: note.deleted, version: note.version }
}
type SaveInput = ReturnType<typeof noteInput>
export function createNoteSync(find: (id: number) => NoteRecord | undefined,
  persist: (id: number, input: SaveInput) => Promise<NoteRecord>) {
  const dirty = reactive(new Set<number>()), saving = reactive(new Set<number>())
  const errors = reactive(new Map<number, { message: string; conflict: boolean }>())
  const tasks = new Map<number, Promise<boolean>>(), timers = new Map<number, ReturnType<typeof setTimeout>>()
  async function run(id: number): Promise<boolean> {
    while (dirty.has(id)) {
      const note = find(id)
      if (!note) { dirty.delete(id); return true }
      const input = noteInput(note)
      dirty.delete(id); saving.add(id)
      try {
        const saved = await persist(id, input)
        // Keep edits made while the request was in flight; only adopt server metadata.
        note.version = saved.version; note.updatedAt = saved.updatedAt
        errors.delete(id)
      } catch (error: any) {
        dirty.add(id)
        const conflict = error?.response?.status === 409
        errors.set(id, { conflict, message: conflict ? '笔记已在其他窗口更新，请导出当前内容后重新载入。'
          : error?.response?.data?.message || '保存失败，内容仍在编辑区，请重试或导出备份。' })
        return false
      } finally { saving.delete(id) }
    }
    return true
  }
  function save(id: number): Promise<boolean> {
    clearTimeout(timers.get(id)); timers.delete(id)
    const existing = tasks.get(id)
    if (existing) return existing
    const task = run(id).finally(() => tasks.delete(id))
    tasks.set(id, task)
    return task
  }
  function markDirty(id: number) {
    dirty.add(id); clearTimeout(timers.get(id))
    if (!errors.get(id)?.conflict) timers.set(id, setTimeout(() => { void save(id) }, 600))
  }
  async function flush() {
    const ids = new Set([...dirty, ...tasks.keys()])
    return (await Promise.all([...ids].map(save))).every(Boolean)
  }
  function dispose() { timers.forEach(clearTimeout); timers.clear() }
  return { dirty, saving, errors, markDirty, save, flush, dispose }
}
