import { afterEach, describe, expect, it, vi } from 'vitest'
import { createNoteSync, type NoteRecord } from './noteSync'

const makeNote = (): NoteRecord => ({id:1,title:'想法',body:'初稿',pinned:false,archived:false,deleted:false,version:0,createdAt:'2026-10-12T02:00:00Z',updatedAt:'2026-10-12T02:00:00Z'})
afterEach(() => vi.useRealTimers())
describe('note auto-save', () => {
  it('serializes saves and preserves edits made while a request is pending', async () => {
    vi.useFakeTimers()
    const note = makeNote()
    let release!: (value: NoteRecord) => void
    const persist = vi.fn().mockImplementationOnce(() => new Promise<NoteRecord>(resolve => {release=resolve}))
      .mockImplementationOnce(async (_id, input) => ({...note,...input,version:2}))
    const sync = createNoteSync(() => note, persist)
    sync.markDirty(1); const task=sync.save(1)
    note.body='请求中追加的内容';sync.markDirty(1)
    release({...makeNote(),version:1})
    expect(await task).toBe(true)
    expect(persist).toHaveBeenCalledTimes(2)
    expect(persist.mock.calls[1][1]).toMatchObject({body:'请求中追加的内容',version:1})
    expect(note.body).toBe('请求中追加的内容');expect(note.version).toBe(2);expect(sync.dirty.size).toBe(0)
    sync.dispose()
  })
  it('retains failed edits and uses the same version when retrying', async () => {
    const note=makeNote(), persist=vi.fn().mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({...note,version:1})
    const sync=createNoteSync(() => note,persist)
    sync.markDirty(1);expect(await sync.save(1)).toBe(false)
    expect(sync.dirty.has(1)).toBe(true);expect(note.body).toBe('初稿');expect(note.version).toBe(0)
    expect(await sync.save(1)).toBe(true);expect(sync.errors.size).toBe(0)
    sync.dispose()
  })
  it('stops automatic retries after a version conflict and keeps the draft', async () => {
    vi.useFakeTimers()
    const note=makeNote(),persist=vi.fn().mockRejectedValue({response:{status:409}}),sync=createNoteSync(() => note,persist)
    sync.markDirty(1);await sync.save(1);note.body='保留草稿';sync.markDirty(1)
    await vi.advanceTimersByTimeAsync(1000)
    expect(persist).toHaveBeenCalledTimes(1);expect(sync.errors.get(1)?.conflict).toBe(true);expect(note.body).toBe('保留草稿')
    sync.dispose()
  })
})
