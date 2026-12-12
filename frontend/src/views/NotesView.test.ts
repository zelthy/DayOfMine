import { flushPromises, mount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import NotesView from './NotesView.vue'

vi.mock('vue-router', () => ({ onBeforeRouteLeave: vi.fn() }))
const trashNote = {id:9,title:'回收站笔记',body:'保留的内容',pinned:false,archived:false,deleted:true,version:4,createdAt:'2026-10-12T02:00:00Z',updatedAt:'2026-10-12T02:00:00Z'}
let wrapper: ReturnType<typeof mount>
beforeEach(() => {
  localStorage.removeItem('dayofmine.notes.appearance.v1')
  localStorage.removeItem('dayofmine.notes.appearance.v2')
  vi.spyOn(api,'get').mockResolvedValue({data:[{...trashNote}]})
})
afterEach(() => { wrapper?.unmount(); document.body.innerHTML=''; vi.restoreAllMocks() })
async function openNotes() {
  wrapper=mount(NotesView,{attachTo:document.body,global:{plugins:[ElementPlus]}})
  await flushPromises()
}
describe('notes workspace states', () => {
  it('creates a note without a classification field', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[]})
    const creation=vi.spyOn(api,'post').mockResolvedValue({data:{...trashNote,id:12,title:'',body:'',deleted:false,version:0}})
    await openNotes()
    await wrapper.get('.new-note').trigger('click');await flushPromises()
    expect(creation).toHaveBeenCalledWith('/notes',{title:'',body:'',pinned:false,archived:false,deleted:false})
    expect(wrapper.find('.note-title').exists()).toBe(true)
  })
  it('distinguishes first-use and archive empty states', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[]})
    await openNotes()
    expect(wrapper.get('.editor-empty').text()).toContain('给想法一点空间')
    expect(wrapper.get('.editor-empty').text()).toContain('创建第一篇笔记')
    await wrapper.findAll('[role="tab"]').find(tab => tab.text().startsWith('归档'))!.trigger('click')
    expect(wrapper.get('.editor-empty').text()).toContain('归档是空的')
    expect(wrapper.get('.editor-empty').text()).not.toContain('创建第一篇笔记')
  })
  it('clears a search and restores a selected note', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false}]})
    await openNotes()
    await wrapper.get('[aria-label="搜索笔记"]').setValue('不存在的关键词')
    expect(wrapper.find('.note-card').exists()).toBe(false)
    expect(wrapper.get('.list-empty').text()).toContain('没有找到匹配的笔记')
    expect(wrapper.get('.editor-empty').text()).not.toContain('没有找到匹配的笔记')
    await wrapper.get('.list-empty button').trigger('click')
    expect((wrapper.get('[aria-label="搜索笔记"]').element as HTMLInputElement).value).toBe('')
    expect(wrapper.get('.note-card').attributes('aria-pressed')).toBe('true')
  })
  it('keeps multiline plain text, word count and explicit save working', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false}]})
    const saving=vi.spyOn(api,'put').mockImplementation(async (_url,input) => ({data:{...trashNote,...input as object,version:5}}))
    await openNotes()
    await wrapper.get('[aria-label="笔记标题"]').setValue('长标题\n第二行')
    await wrapper.get('[aria-label="笔记内容"]').setValue('正文\n保留空格 与换行')
    document.dispatchEvent(new KeyboardEvent('keydown',{key:'s',ctrlKey:true,bubbles:true}))
    await flushPromises()
    expect(saving).toHaveBeenCalledWith('/notes/9',expect.objectContaining({title:'长标题\n第二行',body:'正文\n保留空格 与换行',version:4}))
    expect(saving.mock.calls[0]?.[1]).not.toHaveProperty('category')
  })
})

describe('notes display controls', () => {
  it('keeps selection and server data unchanged when sorting and changing appearance', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false},{...trashNote,id:10,title:'更新的笔记',deleted:false,updatedAt:'2026-10-13T02:00:00Z'}]})
    const saving=vi.spyOn(api,'put')
    await openNotes()
    expect(wrapper.findAll('.note-card')[0]!.text()).toContain('更新的笔记')
    await wrapper.get('[aria-label="切换排序"]').trigger('click')
    expect(wrapper.findAll('.note-card')[0]!.text()).toContain('回收站笔记')
    expect((wrapper.get('.note-title').element as HTMLTextAreaElement).value).toBe('更新的笔记')
    await wrapper.get('.type-trigger').trigger('click');await flushPromises()
    const slider=document.querySelector<HTMLInputElement>('.appearance-panel input[type="range"]')!
    expect([slider.min,slider.max,slider.step]).toEqual(['12','32','1'])
    slider.value='32';slider.dispatchEvent(new Event('input',{bubbles:true}));await flushPromises()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 32px')
    expect(JSON.parse(localStorage.getItem('dayofmine.notes.appearance.v2')!)).toEqual({size:32})
    slider.value='12';slider.dispatchEvent(new Event('input',{bubbles:true}));await flushPromises()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 12px')
    document.querySelector<HTMLButtonElement>('.reset-appearance')!.click();await flushPromises()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 18px')
    expect(JSON.parse(localStorage.getItem('dayofmine.notes.appearance.v2')!)).toEqual({size:18})
    expect(saving).not.toHaveBeenCalled()
    expect((wrapper.get('.note-body').element as HTMLTextAreaElement).value).toBe('保留的内容')
  })
  it('ignores the old serif preference while retaining a supported text size', async () => {
    localStorage.setItem('dayofmine.notes.appearance.v1',JSON.stringify({serif:true,size:27}))
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false,pinned:true}]})
    await openNotes()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 27px')
    expect(wrapper.attributes('style')).not.toContain('--note-body-font')
    expect(JSON.parse(localStorage.getItem('dayofmine.notes.appearance.v2')!)).toEqual({size:27})
    expect(wrapper.get('[aria-label="取消置顶"]').findComponent({name:'Top'}).exists()).toBe(true)
    await wrapper.get('.type-trigger').trigger('click');await flushPromises()
    expect(document.querySelector('.appearance-panel')?.textContent).not.toContain('书卷')
    expect(document.querySelector('.font-options')).toBeNull()
  })
  it('exits focus mode with Escape without changing the note', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false}]})
    await openNotes()
    await wrapper.get('.focus-trigger').trigger('click')
    expect(wrapper.classes()).toContain('focus-mode')
    document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true}));await flushPromises()
    expect(wrapper.classes()).not.toContain('focus-mode')
    expect((wrapper.get('.note-body').element as HTMLTextAreaElement).value).toBe('保留的内容')
  })
})

describe('Markdown preview mode', () => {
  it('previews unsaved text and preserves the editor and raw save payload', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false}]})
    const saving = vi.spyOn(api,'put').mockImplementation(async (_url,input) => ({data:{...trashNote,...input as object,deleted:false,version:5}}))
    await openNotes()
    const source = '## 新内容\n\n**尚未保存**\n\n```js\nconst x = "<script>"\n```'
    const editor = wrapper.get<HTMLTextAreaElement>('.note-body').element
    await wrapper.get('.note-body').setValue(source)
    await wrapper.get('.note-mode-switch button:nth-child(2)').trigger('click')
    expect(wrapper.get('.note-preview h2').text()).toBe('新内容')
    expect(wrapper.get('.note-preview strong').text()).toBe('尚未保存')
    expect(wrapper.get('.note-preview-title').text()).toBe(trashNote.title)
    expect(wrapper.get('.note-body').isVisible()).toBe(false)
    document.dispatchEvent(new KeyboardEvent('keydown',{key:'s',ctrlKey:true,bubbles:true}))
    await flushPromises()
    expect(saving).toHaveBeenCalledWith('/notes/9',expect.objectContaining({body:source,version:4}))
    await wrapper.get('.note-mode-switch button:first-child').trigger('click')
    expect(wrapper.get('.note-body').element).toBe(editor)
    expect(editor.value).toBe(source)
    expect(wrapper.get('.note-body').isVisible()).toBe(true)
  })

  it('does not save on mode switches and returns to editing for another note', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote,deleted:false},{...trashNote,id:10,title:'另一篇',body:'',deleted:false}]})
    const saving = vi.spyOn(api,'put')
    await openNotes()
    await wrapper.get('.note-mode-switch button:nth-child(2)').trigger('click')
    expect(wrapper.get('.note-preview-empty').text()).toContain('还没有正文')
    await wrapper.findAll('.note-card')[1]!.trigger('click')
    expect(wrapper.get('.note-mode-switch button:first-child').attributes('aria-pressed')).toBe('true')
    expect(wrapper.find('.note-preview').exists()).toBe(false)
    expect(saving).not.toHaveBeenCalled()
  })


})

describe('readable note font preferences', () => {
  it('uses 18px by default without changing server note data', async () => {
    const saving = vi.spyOn(api, 'put')
    await openNotes()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 18px')
    expect(saving).not.toHaveBeenCalled()
  })
  it('upgrades the legacy 16px default to 18px once', async () => {
    localStorage.setItem('dayofmine.notes.appearance.v1', JSON.stringify({size:16}))
    const saving = vi.spyOn(api, 'put')
    await openNotes()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 18px')
    expect(JSON.parse(localStorage.getItem('dayofmine.notes.appearance.v2')!)).toEqual({size:18})
    expect(saving).not.toHaveBeenCalled()
  })
  it('retains an explicit new 16px preference ahead of legacy settings', async () => {
    localStorage.setItem('dayofmine.notes.appearance.v1', JSON.stringify({size:27}))
    localStorage.setItem('dayofmine.notes.appearance.v2', JSON.stringify({size:16}))
    await openNotes()
    expect(wrapper.attributes('style')).toContain('--note-body-size: 16px')
    expect(JSON.parse(localStorage.getItem('dayofmine.notes.appearance.v2')!)).toEqual({size:16})
  })
})

describe('minimal notes workspace', () => {
  it('keeps deleted records hidden without deleting or modifying stored notes', async () => {
    vi.mocked(api.get).mockResolvedValue({data:[{...trashNote},{...trashNote,id:10,title:'保留的笔记',deleted:false}]})
    const saving = vi.spyOn(api, 'put')
    const deletion = vi.spyOn(api, 'delete')
    await openNotes()
    expect(wrapper.findAll('[role="tab"]').map(tab => tab.text())).toEqual(['全部','置顶','归档'])
    expect(wrapper.findAll('.note-card')).toHaveLength(1)
    expect(wrapper.get('.note-card').text()).toContain('保留的笔记')
    expect(wrapper.get('.note-meta').text()).not.toContain('分钟阅读')
    await wrapper.get('.more-trigger').trigger('click'); await flushPromises()
    const menu = document.querySelector('.notes-actions-popper')!
    expect(menu.textContent).toContain('归档笔记')
    expect(menu.textContent).toContain('导出 Markdown')
    expect(menu.textContent).not.toContain('回收站')
    expect(menu.textContent).toContain('删除笔记')
    expect(saving).not.toHaveBeenCalled()
    expect(deletion).not.toHaveBeenCalled()
  })
  it('offers a new note when only previously deleted records exist', async () => {
    await openNotes()
    expect(wrapper.find('.note-card').exists()).toBe(false)
    expect(wrapper.get('.editor-empty').text()).toContain('创建第一篇笔记')
  })
})
