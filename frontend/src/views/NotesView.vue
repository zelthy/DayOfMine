<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { ElMessage } from 'element-plus'
import { formatNoteFullDate as fullDate, formatNoteListDate as listDate, formatTimeHm } from '../utils/dateFormat'
import { getErrorMessage } from '../utils/apiError'
import { confirmAction, confirmDelete } from '../utils/confirmDialog'
import {
  Plus, Search, Notebook, Top, Box, Download, ArrowLeft,
  Refresh, MoreFilled, Close, Sort, FullScreen,
  Operation, Delete
} from '@element-plus/icons-vue'
import { api } from '../api/client'
import { renderNoteMarkdown } from '../utils/noteMarkdown'
import { createNoteSync, noteInput, type NoteRecord } from '../utils/noteSync'

const notes = ref<NoteRecord[]>([])
const selectedId = ref<number | null>(null)
const filter = ref('all')
const query = ref('')
const mobileEdit = ref(false)
const loading = ref(true)
const loadError = ref(false)
const creating = ref(false)
const actionBusy = ref(false)
const railCollapsed = ref(false)

const dragId = ref<number | null>(null)
const dragOffsetY = ref(0)
const noteListEl = ref<HTMLElement | null>(null)
const imageDragging = ref(false)
let imageDragDepth = 0
let uploadTokenSeq = 0

const searchInput = ref<HTMLInputElement>()
const titleInput = ref<HTMLTextAreaElement>()
const bodyInput = ref<HTMLTextAreaElement>()
const editorScroll = ref<HTMLDivElement>()

const sync = createNoteSync(
  id => notes.value.find(n => n.id === id),
  async (id, input) => (await api.put<NoteRecord>(`/notes/${id}`, input)).data
)

const current = computed(() => notes.value.find(n => n.id === selectedId.value))
const saveError = computed(() => current.value ? sync.errors.get(current.value.id) : undefined)
const editorMode = ref<'edit' | 'preview' | 'split'>('edit')
const previewHtml = computed(() =>
  editorMode.value === 'preview' || editorMode.value === 'split'
    ? renderNoteMarkdown(current.value?.body || '')
    : ''
)
watch(selectedId, () => {
  editorMode.value = 'edit'
  slashMenuOpen.value = false
})

const sortAscending = ref(false)
const focusMode = ref(false)
const DEFAULT_BODY_SIZE = 18
const APPEARANCE_KEY = 'dayofmine.notes.appearance.v2'
const LEGACY_APPEARANCE_KEY = 'dayofmine.notes.appearance.v1'
const STUDIO_PREF_KEY = 'dayofmine.notes.studio.v1'

const bodyFontSize = ref(DEFAULT_BODY_SIZE)
const paperWidth = ref<'640px' | '740px' | '920px'>('740px')

const slashMenuOpen = ref(false)
const slashMenuPos = ref({ left: 0, top: 0 })

const appearanceStyle = computed(() => ({
  '--note-body-size': `${bodyFontSize.value}px`,
  '--note-paper-width': paperWidth.value,
}))

function compareNotes(a: NoteRecord, b: NoteRecord) {
  return (
    Number(b.pinned) - Number(a.pinned) ||
    ((a.sortOrder ?? 0) - (b.sortOrder ?? 0) || Date.parse(b.updatedAt) - Date.parse(a.updatedAt) || b.id - a.id) *
      (sortAscending.value ? -1 : 1)
  )
}

const visible = computed(() =>
  notes.value
    .filter(n => {
      const state = !n.deleted && (filter.value === 'archived'
        ? n.archived
        : !n.archived && (filter.value !== 'pinned' || n.pinned))
      const search = query.value.trim().toLocaleLowerCase()
      return state && (!search || (n.title + ' ' + n.body).toLocaleLowerCase().includes(search))
    })
    .sort(compareNotes)
)

const tabs = [
  { value: 'all', label: '全部' },
  { value: 'pinned', label: '置顶' },
  { value: 'archived', label: '归档' },
]
const hasSearch = computed(() => Boolean(query.value.trim()))
const canDrag = computed(() => !loading.value && !hasSearch.value && !sortAscending.value)
const totalCount = computed(() => notes.value.filter(n => !n.deleted && !n.archived).length)

const groupedNotes = computed(() => {
  if (!visible.value.length) return []
  if (filter.value === 'all') {
    const pinned = visible.value.filter(n => n.pinned)
    const normal = visible.value.filter(n => !n.pinned)
    if (pinned.length && normal.length) {
      return [
        { label: '置顶', notes: pinned },
        { label: '全部笔记', notes: normal },
      ]
    }
    if (pinned.length) return [{ label: '置顶', notes: pinned }]
  }
  return [{ label: '', notes: visible.value }]
})

const slashItems = [
  { label: '二级标题', hint: '##', snippet: '## ' },
  { label: '待办清单', hint: '- [ ]', snippet: '- [ ] ' },
  { label: '摘录引用', hint: '>', snippet: '> ' },
  { label: '代码块', hint: '```', snippet: '```\n\n```' },
  { label: '分割线', hint: '---', snippet: '---\n' },
]

function plainExcerpt(body: string) {
  const cleaned = body
    .replace(/```[\s\S]*?```/g, ' [代码块] ')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, ' [图片] ')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/^>\s?/gm, '')
    .replace(/^\s*-\s+\[[ xX]\]\s+/gm, '')
    .replace(/^\s*[-*+]\s+/gm, '')
    .replace(/[*_`~]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
  return cleaned || '还没有正文，写下第一个想法…'
}

function dayLabel(value: string) {
  const now = new Date()
  const day = new Date(value)
  if (day.toDateString() === now.toDateString()) return '今天'
  now.setDate(now.getDate() - 1)
  return day.toDateString() === now.toDateString() ? '昨天' : '更早'
}

function relativeDate(value: string) {
  const label = dayLabel(value)
  return label === '更早' ? date(value) : `${label} ${formatTimeHm(value)}`
}

function date(value: string, full = false) {
  const updated = new Date(value)
  const options: Intl.DateTimeFormatOptions = { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false }
  if (full || updated.getFullYear() !== new Date().getFullYear()) options.year = 'numeric'
  if (full) options.second = '2-digit'
  return new Intl.DateTimeFormat('zh-CN', options).format(updated)
}

function normalizeBodySize(value: unknown) {
  const size = Number(value)
  return Number.isFinite(size) && size > 0 ? Math.min(32, Math.max(12, Math.round(size))) : DEFAULT_BODY_SIZE
}

function rememberAppearance() {
  bodyFontSize.value = normalizeBodySize(bodyFontSize.value)
  try {
    localStorage.setItem(APPEARANCE_KEY, JSON.stringify({ size: bodyFontSize.value }))
  } catch { /* Display settings remain usable if storage is unavailable. */ }
}

function rememberStudioPref() {
  try {
    localStorage.setItem(STUDIO_PREF_KEY, JSON.stringify({ width: paperWidth.value }))
  } catch { /* Ignore storage errors. */ }
}

function setPaperWidth(width: '640px' | '740px' | '920px') {
  paperWidth.value = width
  rememberStudioPref()
}

function resetAppearance() {
  bodyFontSize.value = DEFAULT_BODY_SIZE
  paperWidth.value = '740px'
  rememberAppearance()
  rememberStudioPref()
}

function restoreAppearance() {
  try {
    const saved = localStorage.getItem(APPEARANCE_KEY)
    const value = JSON.parse(saved ?? localStorage.getItem(LEGACY_APPEARANCE_KEY) ?? 'null')
    if (value) {
      bodyFontSize.value = saved === null && Number(value.size) === 16
        ? DEFAULT_BODY_SIZE
        : normalizeBodySize(value.size)
      rememberAppearance()
    }
  } catch { /* Ignore invalid display preferences. */ }
  try {
    const pref = JSON.parse(localStorage.getItem(STUDIO_PREF_KEY) ?? 'null')
    if (pref?.width === '640px' || pref?.width === '740px' || pref?.width === '920px') paperWidth.value = pref.width
  } catch { /* Ignore invalid studio preferences. */ }
}

function toggleFocus() {
  focusMode.value = !focusMode.value
  if (focusMode.value) mobileEdit.value = true
}

let editorObserver: ResizeObserver | undefined
let observedWidth = 0
watch(editorScroll, element => {
  editorObserver?.disconnect()
  observedWidth = 0
  if (!element || typeof ResizeObserver === 'undefined') return
  editorObserver = new ResizeObserver(entries => {
    const width = entries[0]?.contentRect.width || 0
    if (width && width !== observedWidth) {
      observedWidth = width
      resizeWindow()
    }
  })
  editorObserver.observe(element)
}, { flush: 'post' })

const noNotes = computed(() => notes.value.every(note => note.deleted))
const emptyText = computed(() =>
  hasSearch.value
    ? '没有找到匹配的笔记'
    : filter.value === 'archived'
      ? '还没有归档笔记'
      : filter.value === 'pinned'
        ? '还没有置顶笔记'
        : '暂无笔记'
)

function clearSearch() { query.value = ''; selectFirst() }
function viewAll() { filter.value = 'all'; clearSearch() }

function resizeEditors() {
  for (const element of [titleInput.value, bodyInput.value]) {
    if (!element || !element.offsetWidth) continue
    element.style.height = 'auto'
    element.style.height = `${element.scrollHeight + 2}px`
  }
  for (const element of [titleInput.value, bodyInput.value]) {
    if (element?.offsetWidth && element.scrollHeight > element.clientHeight) {
      element.style.height = `${element.scrollHeight + 2}px`
    }
  }
}
function resizeWindow() { void nextTick(resizeEditors) }

watch(
  () => [current.value?.id, current.value?.title, current.value?.body, mobileEdit.value, bodyFontSize.value, paperWidth.value, focusMode.value, editorMode.value, railCollapsed.value],
  resizeWindow,
  { flush: 'post' }
)

function selectFirst() { selectedId.value = visible.value[0]?.id ?? null; mobileEdit.value = false }
function selectNote(id: number) { selectedId.value = id; mobileEdit.value = true }
function setFilter(value: string) { filter.value = value; selectFirst() }

// Smooth pointer-based live drag-and-drop note reordering (within same pinned/archived section)
interface PointerDragState {
  noteId: number
  pinned: boolean
  archived: boolean
  startX: number
  startY: number
  grabOffsetY: number
  cardHeight: number
  active: boolean
  swapPending: boolean
  initialOrderIds: number[]
  prevOrders: Map<number, number | undefined>
}

let pointerDrag: PointerDragState | null = null
let suppressNextClick = false
let autoScrollRaf: number | null = null
let latestPointerY = 0

function clearDragListeners() {
  window.removeEventListener('pointermove', onWindowPointerMove)
  window.removeEventListener('pointerup', onWindowPointerUp)
  window.removeEventListener('pointercancel', onWindowPointerCancel)
  window.removeEventListener('keydown', onDragKeyDown)
  if (autoScrollRaf !== null) {
    cancelAnimationFrame(autoScrollRaf)
    autoScrollRaf = null
  }
  document.body.style.userSelect = ''
  document.body.style.cursor = ''
}

function getCardEl(noteId: number): HTMLElement | null {
  return noteListEl.value?.querySelector<HTMLElement>(`.note-card[data-note-id="${noteId}"]`) ?? null
}

function getCardLayoutRect(el: HTMLElement) {
  const listEl = noteListEl.value
  if (!listEl) {
    const r = el.getBoundingClientRect()
    return { top: r.top, height: r.height }
  }
  const listRect = listEl.getBoundingClientRect()
  return {
    top: listRect.top + el.offsetTop - listEl.scrollTop,
    height: el.offsetHeight,
  }
}

function getSectionSortedNotes(pinned: boolean, archived: boolean): NoteRecord[] {
  return visible.value.filter(n => n.pinned === pinned && n.archived === archived)
}

function syncDraggedCardOffset(clientY: number) {
  if (!pointerDrag || !pointerDrag.active) return
  const cardEl = getCardEl(pointerDrag.noteId)
  if (!cardEl) return
  const { top: layoutTop } = getCardLayoutRect(cardEl)
  dragOffsetY.value = (clientY - pointerDrag.grabOffsetY) - layoutTop
}

function animateDisplacedCards(oldTops: Map<number, number>, draggedId: number) {
  const listEl = noteListEl.value
  if (!listEl) return
  listEl.querySelectorAll<HTMLElement>('.note-card[data-note-id]').forEach(el => {
    const id = Number(el.dataset.noteId)
    if (!Number.isFinite(id) || id === draggedId) return
    const oldTop = oldTops.get(id)
    if (oldTop === undefined) return
    const newTop = getCardLayoutRect(el).top
    const delta = oldTop - newTop
    if (Math.abs(delta) < 0.5) return
    el.style.transition = 'none'
    el.style.transform = `translateY(${delta}px)`
    void el.offsetHeight
    el.style.transition = 'transform 180ms cubic-bezier(0.2, 0.8, 0.2, 1)'
    el.style.transform = ''
    const cleanup = () => {
      el.style.transition = ''
      el.removeEventListener('transitionend', cleanup)
    }
    el.addEventListener('transitionend', cleanup)
  })
}

function tryLiveSwap(clientY: number) {
  if (!pointerDrag || !pointerDrag.active || pointerDrag.swapPending) return
  const sectionNotes = getSectionSortedNotes(pointerDrag.pinned, pointerDrag.archived)
  const curIdx = sectionNotes.findIndex(n => n.id === pointerDrag!.noteId)
  if (curIdx < 0) return

  const draggedVisualTop = clientY - pointerDrag.grabOffsetY
  const draggedCenterY = draggedVisualTop + pointerDrag.cardHeight / 2

  let swapWithIdx = -1
  if (curIdx < sectionNotes.length - 1) {
    const nextNote = sectionNotes[curIdx + 1]
    const nextEl = nextNote ? getCardEl(nextNote.id) : null
    if (nextEl) {
      const nextRect = getCardLayoutRect(nextEl)
      if (draggedCenterY >= nextRect.top + nextRect.height * 0.3) {
        swapWithIdx = curIdx + 1
      }
    }
  }
  if (swapWithIdx < 0 && curIdx > 0) {
    const prevNote = sectionNotes[curIdx - 1]
    const prevEl = prevNote ? getCardEl(prevNote.id) : null
    if (prevEl) {
      const prevRect = getCardLayoutRect(prevEl)
      if (draggedCenterY <= prevRect.top + prevRect.height * 0.7) {
        swapWithIdx = curIdx - 1
      }
    }
  }

  if (swapWithIdx < 0) return

  const listEl = noteListEl.value
  const oldTops = new Map<number, number>()
  listEl?.querySelectorAll<HTMLElement>('.note-card[data-note-id]').forEach(el => {
    const id = Number(el.dataset.noteId)
    if (Number.isFinite(id)) oldTops.set(id, el.getBoundingClientRect().top)
  })

  const allSorted = [...notes.value.filter(n => !n.deleted)].sort(compareNotes)
  const draggedNote = sectionNotes[curIdx]
  const targetNote = sectionNotes[swapWithIdx]
  if (!draggedNote || !targetNote) return
  const fromAllIdx = allSorted.findIndex(n => n.id === draggedNote.id)
  const toAllIdx = allSorted.findIndex(n => n.id === targetNote.id)
  if (fromAllIdx < 0 || toAllIdx < 0) return

  const [moved] = allSorted.splice(fromAllIdx, 1)
  if (!moved) return
  allSorted.splice(toAllIdx, 0, moved)
  allSorted.forEach((n, index) => {
    n.sortOrder = index
  })

  pointerDrag.swapPending = true
  const activeDraggedId = pointerDrag.noteId

  void nextTick(() => {
    if (!pointerDrag || !pointerDrag.active) return
    syncDraggedCardOffset(latestPointerY)
    animateDisplacedCards(oldTops, activeDraggedId)
    pointerDrag.swapPending = false
    tryLiveSwap(latestPointerY)
  })
}

function tickAutoScroll() {
  if (!pointerDrag || !pointerDrag.active || !noteListEl.value) {
    autoScrollRaf = null
    return
  }
  const listRect = noteListEl.value.getBoundingClientRect()
  const edge = 36
  let delta = 0
  if (latestPointerY < listRect.top + edge) {
    delta = -Math.ceil(((listRect.top + edge - latestPointerY) / edge) * 8)
  } else if (latestPointerY > listRect.bottom - edge) {
    delta = Math.ceil(((latestPointerY - (listRect.bottom - edge)) / edge) * 8)
  }
  if (delta !== 0) {
    const before = noteListEl.value.scrollTop
    noteListEl.value.scrollTop += delta
    if (noteListEl.value.scrollTop !== before) {
      syncDraggedCardOffset(latestPointerY)
      tryLiveSwap(latestPointerY)
    }
    autoScrollRaf = requestAnimationFrame(tickAutoScroll)
  } else {
    autoScrollRaf = null
  }
}

function onNotePointerDown(note: NoteRecord, event: PointerEvent) {
  if (!canDrag.value || event.button !== 0 || event.pointerType === 'touch') return
  const cardEl = event.currentTarget as HTMLElement | null
  if (!cardEl) return
  const rect = cardEl.getBoundingClientRect()
  const allSorted = [...notes.value.filter(n => !n.deleted)].sort(compareNotes)
  const prevOrders = new Map<number, number | undefined>()
  notes.value.forEach(n => prevOrders.set(n.id, n.sortOrder))

  pointerDrag = {
    noteId: note.id,
    pinned: note.pinned,
    archived: note.archived,
    startX: event.clientX,
    startY: event.clientY,
    grabOffsetY: event.clientY - rect.top,
    cardHeight: rect.height,
    active: false,
    swapPending: false,
    initialOrderIds: allSorted.map(n => n.id),
    prevOrders,
  }
  latestPointerY = event.clientY

  window.addEventListener('pointermove', onWindowPointerMove)
  window.addEventListener('pointerup', onWindowPointerUp)
  window.addEventListener('pointercancel', onWindowPointerCancel)
  window.addEventListener('keydown', onDragKeyDown)
}

function onWindowPointerMove(event: PointerEvent) {
  if (!pointerDrag) return
  latestPointerY = event.clientY
  if (!pointerDrag.active) {
    const dx = event.clientX - pointerDrag.startX
    const dy = event.clientY - pointerDrag.startY
    if (Math.hypot(dx, dy) < 5) return
    pointerDrag.active = true
    suppressNextClick = true
    dragId.value = pointerDrag.noteId
    dragOffsetY.value = 0
    document.body.style.userSelect = 'none'
    document.body.style.cursor = 'grabbing'
    const allSorted = [...notes.value.filter(n => !n.deleted)].sort(compareNotes)
    allSorted.forEach((n, index) => {
      n.sortOrder = index
    })
  }
  syncDraggedCardOffset(event.clientY)
  tryLiveSwap(event.clientY)
  if (autoScrollRaf === null) {
    autoScrollRaf = requestAnimationFrame(tickAutoScroll)
  }
}

async function finishPointerDrag(cancelled: boolean) {
  const state = pointerDrag
  pointerDrag = null
  clearDragListeners()

  if (!state) return
  const wasActive = state.active
  dragId.value = null
  dragOffsetY.value = 0

  if (wasActive) {
    window.setTimeout(() => {
      suppressNextClick = false
    }, 0)
  }

  if (!wasActive) return

  if (cancelled) {
    notes.value.forEach(n => {
      n.sortOrder = state.prevOrders.get(n.id)
    })
    return
  }

  const allSorted = [...notes.value.filter(n => !n.deleted)].sort(compareNotes)
  const orderedIds = allSorted.map(n => n.id)
  const changed =
    orderedIds.length === state.initialOrderIds.length &&
    orderedIds.some((id, idx) => id !== state.initialOrderIds[idx])

  if (!changed) {
    notes.value.forEach(n => {
      n.sortOrder = state.prevOrders.get(n.id)
    })
    return
  }

  try {
    const updated = (await api.put<NoteRecord[]>('/notes/reorder', { orderedIds })).data
    const orderMap = new Map(updated.map(n => [n.id, n.sortOrder]))
    notes.value.forEach(n => {
      if (orderMap.has(n.id)) n.sortOrder = orderMap.get(n.id)
    })
  } catch {
    notes.value.forEach(n => {
      n.sortOrder = state.prevOrders.get(n.id)
    })
    ElMessage.error('排序保存失败，请重试')
  }
}

function onWindowPointerUp() {
  void finishPointerDrag(false)
}

function onWindowPointerCancel() {
  void finishPointerDrag(true)
}

function onDragKeyDown(event: KeyboardEvent) {
  if (event.key === 'Escape' && pointerDrag?.active) {
    event.preventDefault()
    void finishPointerDrag(true)
  }
}

function onNoteCardClick(noteId: number) {
  if (suppressNextClick) {
    suppressNextClick = false
    return
  }
  selectNote(noteId)
}

async function load() {
  loading.value = true
  loadError.value = false
  try {
    notes.value = (await api.get<NoteRecord[]>('/notes')).data
    selectFirst()
  } catch {
    loadError.value = true
  } finally {
    loading.value = false
  }
}

async function newNote() {
  if (creating.value || loading.value || loadError.value) return
  creating.value = true
  try {
    const note = (await api.post<NoteRecord>('/notes', { title: '', body: '', pinned: false, archived: false, deleted: false })).data
    notes.value.unshift(note)
    filter.value = 'all'
    query.value = ''
    selectedId.value = note.id
    mobileEdit.value = true
    setTimeout(() => titleInput.value?.focus(), 0)
  } catch { /* API client reports error. */ }
  finally { creating.value = false }
}

function edit() {
  if (current.value && !current.value.deleted) sync.markDirty(current.value.id)
}

function onBodyInput() {
  edit()
  const el = bodyInput.value
  if (!el) return
  const pos = el.selectionStart
  const before = el.value.slice(0, pos)
  if (/(^|\n)\/$/.test(before)) {
    const rect = el.getBoundingClientRect()
    slashMenuPos.value = {
      left: Math.max(24, Math.min(rect.left + 20, window.innerWidth - 250)),
      top: Math.max(72, Math.min(rect.top + 56, window.innerHeight - 260)),
    }
    slashMenuOpen.value = true
  } else {
    slashMenuOpen.value = false
  }
}

function insertSnippet(snippet: string, replaceSlash = false) {
  const note = current.value
  const el = bodyInput.value
  if (!note || !el || note.deleted || actionBusy.value) return
  let start = el.selectionStart ?? note.body.length
  const end = el.selectionEnd ?? start
  if (replaceSlash && start > 0 && note.body[start - 1] === '/') start -= 1
  note.body = note.body.slice(0, start) + snippet + note.body.slice(end)
  slashMenuOpen.value = false
  edit()
  void nextTick(() => {
    el.focus()
    const cursor = start + snippet.length
    el.setSelectionRange(cursor, cursor)
    resizeEditors()
  })
}

function isSupportedImage(file: File) {
  if (file.type === 'image/svg+xml') return false
  if (file.type.startsWith('image/')) return true
  return /\.(png|jpe?g|webp|gif)$/i.test(file.name)
}

function sanitizeAlt(filename: string) {
  const base = filename.replace(/\.[^.]+$/, '').replace(/[\[\]\r\n]/g, '').trim()
  return !base || /^image$/i.test(base) ? '图片' : base.slice(0, 60)
}

function insertTextAtCursor(note: NoteRecord, text: string) {
  const el = bodyInput.value
  if (el && document.activeElement === el) {
    const start = el.selectionStart ?? note.body.length
    const end = el.selectionEnd ?? start
    note.body = note.body.slice(0, start) + text + note.body.slice(end)
    void nextTick(() => {
      const pos = start + text.length
      el.setSelectionRange(pos, pos)
      resizeEditors()
    })
  } else {
    const prefix = note.body && !note.body.endsWith('\n') ? '\n\n' : ''
    note.body = note.body + prefix + text
    resizeWindow()
  }
}

async function uploadAndInsertImages(rawFiles: File[], targetNote: NoteRecord) {
  const files = rawFiles.filter(isSupportedImage)
  if (!files.length) {
    ElMessage.warning('仅支持上传 PNG、JPG、WebP 或 GIF 图片')
    return
  }
  const noteId = targetNote.id
  let successCount = 0
  for (const file of files) {
    if (file.size > 10 * 1024 * 1024) {
      ElMessage.error(`${file.name || '图片'} 超过 10 MB 限制`)
      continue
    }
    const token = `![正在上传图片…](#uploading-${++uploadTokenSeq})`
    const liveNote = notes.value.find(n => n.id === noteId)
    if (!liveNote || liveNote.deleted) return
    insertTextAtCursor(liveNote, token)
    try {
      const formData = new FormData()
      formData.append('file', file)
      const { data } = await api.post<{ id: string; url: string }>('/notes/images', formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
      const md = `![${sanitizeAlt(file.name)}](${data.url})`
      const latest = notes.value.find(n => n.id === noteId)
      if (latest) {
        latest.body = latest.body.includes(token) ? latest.body.replace(token, md) : `${latest.body}\n${md}`
        sync.markDirty(noteId)
        resizeWindow()
      }
      successCount++
    } catch (error: unknown) {
      const latest = notes.value.find(n => n.id === noteId)
      if (latest) {
        latest.body = latest.body.replace(token, '')
        resizeWindow()
      }
      const msg = getErrorMessage(error, '')
      ElMessage.error(msg || '图片上传失败，请重试')
    }
  }
  if (successCount > 0) {
    ElMessage.success(successCount > 1 ? `已上传 ${successCount} 张图片` : '图片已上传')
  }
}

function onBodyPaste(event: ClipboardEvent) {
  const note = current.value
  if (!note || note.deleted || actionBusy.value) return
  const dt = event.clipboardData
  if (!dt) return
  const files: File[] = []
  for (const item of Array.from(dt.items || [])) {
    if (item.kind === 'file' && item.type.startsWith('image/')) {
      const f = item.getAsFile()
      if (f) files.push(f)
    }
  }
  if (!files.length && dt.files?.length) {
    for (const f of Array.from(dt.files)) {
      if (isSupportedImage(f)) files.push(f)
    }
  }
  if (!files.length) return
  event.preventDefault()
  void uploadAndInsertImages(files, note)
}

function hasDraggedFiles(event: DragEvent) {
  if (dragId.value !== null) return false
  return Array.from(event.dataTransfer?.types || []).includes('Files')
}

function onEditorDragEnter(event: DragEvent) {
  if (!current.value || current.value.deleted || editorMode.value === 'preview' || !hasDraggedFiles(event)) return
  event.preventDefault()
  imageDragDepth++
  imageDragging.value = true
}

function onEditorDragOver(event: DragEvent) {
  if (!current.value || current.value.deleted || editorMode.value === 'preview' || !hasDraggedFiles(event)) return
  event.preventDefault()
  if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy'
}

function onEditorDragLeave(event: DragEvent) {
  if (!imageDragging.value || !hasDraggedFiles(event)) return
  imageDragDepth = Math.max(0, imageDragDepth - 1)
  if (imageDragDepth === 0) imageDragging.value = false
}

function onEditorDrop(event: DragEvent) {
  const wasDragging = imageDragging.value
  imageDragDepth = 0
  imageDragging.value = false
  if (!wasDragging && !hasDraggedFiles(event)) return
  const note = current.value
  if (!note || note.deleted || editorMode.value === 'preview' || actionBusy.value) return
  event.preventDefault()
  const files = Array.from(event.dataTransfer?.files || [])
  if (!files.length) return
  void uploadAndInsertImages(files, note)
}

async function action(kind: 'pin' | 'archive') {
  const note = current.value
  if (!note || actionBusy.value) return
  actionBusy.value = true
  try {
    if (!(await sync.save(note.id))) return
    const input = noteInput(note)
    if (kind === 'pin') input.pinned = !note.pinned
    if (kind === 'archive') input.archived = !note.archived
    const result = (await api.put<NoteRecord>(`/notes/${note.id}`, input)).data
    Object.assign(note, result)
    ElMessage.success(
      kind === 'pin'
        ? (note.pinned ? '笔记已置顶' : '已取消置顶')
        : (note.archived ? '已归档' : '已取消归档')
    )
    if (!visible.value.some(n => n.id === note.id)) selectFirst()
  } catch (error: unknown) {
    const status = (error as { response?: { status?: number } })?.response?.status
    if (status === 409) {
      sync.dirty.add(note.id)
      sync.errors.set(note.id, { message: '笔记已在其他窗口更新，请导出当前内容后重新载入。', conflict: true })
    }
  } finally {
    actionBusy.value = false
  }
}

async function deleteNote() {
  const note = current.value
  if (!note || actionBusy.value) return
  try {
    await confirmDelete(
      '删除笔记',
      `确定要永久删除「${note.title.trim() || '未命名笔记'}」吗？删除后无法恢复。`
    )
  } catch {
    return
  }
  actionBusy.value = true
  try {
    if (!(await sync.save(note.id))) return
    const markDeleted = (await api.put<NoteRecord>(`/notes/${note.id}`, {
      ...noteInput(note),
      pinned: false,
      archived: false,
      deleted: true,
    })).data
    await api.delete(`/notes/${note.id}`, { params: { version: markDeleted.version } })
    notes.value = notes.value.filter(n => n.id !== note.id)
    sync.dirty.delete(note.id)
    sync.errors.delete(note.id)
    selectFirst()
    ElMessage.success('笔记已删除')
  } catch (error: unknown) {
    const status = (error as { response?: { status?: number } })?.response?.status
    if (status === 409) {
      sync.dirty.add(note.id)
      sync.errors.set(note.id, { message: '笔记已在其他窗口更新，请导出当前内容后重新载入。', conflict: true })
    } else {
      ElMessage.error('删除失败，请重试')
    }
  } finally {
    actionBusy.value = false
  }
}

function exportNote() {
  const note = current.value
  if (!note) return
  const title = note.title.trim() || '未命名笔记'
  const url = URL.createObjectURL(new Blob(['# ' + title + '\n\n' + note.body + '\n'], { type: 'text/markdown;charset=utf-8' }))
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = Array.from(title, ch => ch.charCodeAt(0) < 32 ? '_' : ch).join('').replace(/[<>:"/\\|?*]/g, '_').slice(0, 80) + '.md'
  document.body.append(anchor)
  anchor.click()
  anchor.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

async function reloadNote() {
  const note = current.value
  if (!note) return
  try {
    await confirmAction(
      '重新载入笔记',
      '重新载入会替换当前编辑内容，建议先导出当前笔记备份。',
      '重新载入',
      '保留编辑内容'
    )
    const latest = (await api.get<NoteRecord[]>('/notes')).data.find(n => n.id === note.id)
    if (!latest) {
      ElMessage.error('笔记不存在，当前内容已保留')
      return
    }
    Object.assign(note, latest)
    sync.dirty.delete(note.id)
    sync.errors.delete(note.id)
  } catch { /* Preserve editor on cancel/error. */ }
}

function beforeUnload(event: BeforeUnloadEvent) {
  if (sync.dirty.size || sync.saving.size) {
    event.preventDefault()
    event.returnValue = ''
  }
}

function closeSlashOnClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (slashMenuOpen.value && !target?.closest('.slash-menu')) slashMenuOpen.value = false
}

function shortcut(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    slashMenuOpen.value = false
    focusMode.value = false
  }
  if (
    event.key.toLowerCase() === 'n' &&
    !event.ctrlKey && !event.metaKey && !event.altKey &&
    !['INPUT', 'TEXTAREA', 'SELECT'].includes((event.target as HTMLElement)?.tagName) &&
    !document.querySelector('[aria-modal="true"]')
  ) {
    event.preventDefault()
    void newNote()
  }
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 's') {
    event.preventDefault()
    if (current.value) void sync.save(current.value.id)
  }
  if (event.key === '/' && !['INPUT', 'TEXTAREA', 'SELECT'].includes((event.target as HTMLElement)?.tagName)) {
    event.preventDefault()
    searchInput.value?.focus()
  }
}

onBeforeRouteLeave(async () => {
  if (await sync.flush()) return true
  try {
    await confirmAction(
      '笔记尚未保存',
      '仍有笔记未保存，离开后当前编辑内容可能丢失。',
      '离开页面',
      '继续编辑'
    )
    return true
  } catch {
    return false
  }
})

onMounted(() => {
  restoreAppearance()
  void load()
  window.addEventListener('beforeunload', beforeUnload)
  window.addEventListener('resize', resizeWindow)
  document.addEventListener('keydown', shortcut)
  document.addEventListener('click', closeSlashOnClick)
})

onBeforeUnmount(() => {
  clearDragListeners()
  editorObserver?.disconnect()
  sync.dispose()
  window.removeEventListener('beforeunload', beforeUnload)
  window.removeEventListener('resize', resizeWindow)
  document.removeEventListener('keydown', shortcut)
  document.removeEventListener('click', closeSlashOnClick)
})
</script>

<template>
  <section
    class="page notes-page notes-studio workspace-page"
    :class="{ 'focus-mode': focusMode, 'rail-collapsed': railCollapsed }"
    :style="appearanceStyle"
  >
    <div v-if="loadError" class="load-error" role="alert">
      <span>笔记加载失败，请重试。</span>
      <button class="btn small" type="button" @click="load">重新加载</button>
    </div>

    <div
      v-else
      class="workspace"
      :class="{ 'mobile-edit': mobileEdit, 'is-empty': noNotes && filter === 'all' && !hasSearch }"
      :aria-busy="loading"
    >
      <!-- Left Floating Note Rail -->
      <aside class="note-list-panel" aria-label="笔记列表">
        <div class="list-top">
          <div class="list-title">
            <h1>我的笔记</h1>
            <span class="total-count">{{ totalCount }}</span>
          </div>
          <div class="list-top-actions">
            <button
              class="icon-btn"
              type="button"
              aria-label="切换排序"
              :title="sortAscending ? '恢复自定义顺序' : '倒序查看'"
              :aria-pressed="sortAscending"
              @click="sortAscending = !sortAscending"
            >
              <el-icon><Sort /></el-icon>
            </button>
            <button
              class="btn primary new-note"
              type="button"
              :disabled="creating || loading || loadError"
              @click="newNote"
            >
              <el-icon><Plus /></el-icon>
              <span>{{ creating ? '创建中…' : '新建' }}</span>
            </button>
          </div>
        </div>

        <div class="search-field">
          <el-icon><Search /></el-icon>
          <input
            ref="searchInput"
            v-model="query"
            type="search"
            placeholder="搜索标题或正文"
            aria-label="搜索笔记"
            @input="selectFirst"
          />
          <button v-if="query" class="clear-search" type="button" aria-label="清除搜索" @click="clearSearch">
            <el-icon><Close /></el-icon>
          </button>
          <kbd v-else>/</kbd>
        </div>

        <div class="tabs" role="tablist" aria-label="笔记状态">
          <button
            v-for="tab in tabs"
            :key="tab.value"
            type="button"
            role="tab"
            :aria-selected="filter === tab.value"
            @click="setFilter(tab.value)"
          >{{ tab.label }}</button>
        </div>

        <div ref="noteListEl" class="note-list">
          <div v-if="loading" class="list-empty" role="status">正在加载笔记…</div>
          <template v-else>
            <template v-for="group in groupedNotes" :key="group.label || 'default'">
              <h3 v-if="group.label" class="group-label">{{ group.label }}</h3>
              <button
                v-for="note in group.notes"
                :key="note.id"
                :data-note-id="note.id"
                type="button"
                class="note-card"
                :class="{
                  selected: selectedId === note.id,
                  'is-draggable': canDrag,
                  'is-dragging': dragId === note.id
                }"
                :style="dragId === note.id ? { transform: `translateY(${dragOffsetY}px)` } : undefined"
                :aria-pressed="selectedId === note.id"
                @click="onNoteCardClick(note.id)"
                @pointerdown="onNotePointerDown(note, $event)"
              >
                <div class="note-card-heading">
                  <div class="note-card-title">
                    <span>{{ note.title.trim() || '未命名笔记' }}</span>
                    <el-icon v-if="note.pinned" class="pin-indicator" aria-label="已置顶"><Top /></el-icon>
                    <span v-if="sync.dirty.has(note.id) || sync.saving.has(note.id)" class="unsaved-dot" aria-label="尚未保存">●</span>
                  </div>
                  <time class="note-card-time" :datetime="note.updatedAt" :title="date(note.updatedAt, true)">
                    {{ listDate(note.updatedAt) }}
                  </time>
                </div>
                <div class="note-card-excerpt">{{ plainExcerpt(note.body) }}</div>
              </button>
            </template>
            <div v-if="!visible.length" class="list-empty">
              <el-icon><Search v-if="hasSearch" /><Notebook v-else /></el-icon>
              <span>{{ emptyText }}</span>
              <button v-if="hasSearch" class="text-button" type="button" @click="clearSearch">清除搜索条件</button>
            </div>
          </template>
        </div>
      </aside>

      <!-- Right Floating Writing Sheet -->
      <section class="editor-stage" aria-label="笔记编辑区">
        <div
          class="editor-panel"
          :class="{ 'is-image-dragging': imageDragging }"
          @dragenter="onEditorDragEnter"
          @dragover="onEditorDragOver"
          @dragleave="onEditorDragLeave"
          @drop="onEditorDrop"
        >
          <div v-if="imageDragging" class="image-drop-overlay" aria-hidden="true">
            <div class="image-drop-card">
              <strong>松开鼠标上传图片</strong>
              <span>支持 PNG、JPG、WebP、GIF，单张最大 10 MB</span>
            </div>
          </div>
          <template v-if="current">
            <header class="editor-toolbar">
              <div class="document-identity">
                <button
                  class="icon-btn back-list"
                  type="button"
                  aria-label="返回笔记列表"
                  title="返回笔记列表"
                  @click="mobileEdit = false"
                >
                  <el-icon><ArrowLeft /></el-icon>
                </button>
                <button
                  v-if="focusMode"
                  class="focus-exit-btn"
                  type="button"
                  @click="focusMode = false"
                >
                  <el-icon><ArrowLeft /></el-icon>
                  <span>退出专注</span>
                </button>
                <button
                  v-else
                  class="icon-btn rail-toggle"
                  type="button"
                  :aria-label="railCollapsed ? '展开笔记列表' : '收起笔记列表'"
                  :title="railCollapsed ? '展开笔记列表' : '收起笔记列表'"
                  :aria-pressed="railCollapsed"
                  @click="railCollapsed = !railCollapsed"
                >
                  <el-icon><Operation /></el-icon>
                </button>
                <span class="document-name">{{ current.title.trim() || '未命名笔记' }}</span>
              </div>

              <div class="editor-controls-right">
                <div class="note-mode-switch" role="group" aria-label="笔记显示模式">
                  <button type="button" :aria-pressed="editorMode === 'edit'" @click="editorMode = 'edit'">编辑</button>
                  <button type="button" :aria-pressed="editorMode === 'preview'" @click="editorMode = 'preview'">预览</button>
                  <button type="button" class="split-tab" :aria-pressed="editorMode === 'split'" @click="editorMode = 'split'">分屏</button>
                </div>

                <div class="editor-actions">
                  <button
                    v-if="!current.deleted"
                    class="icon-btn"
                    type="button"
                    :class="{ 'is-on': current.pinned }"
                    :aria-label="current.pinned ? '取消置顶' : '置顶笔记'"
                    :title="current.pinned ? '取消置顶' : '置顶笔记'"
                    :aria-pressed="current.pinned"
                    :disabled="actionBusy"
                    @click="action('pin')"
                  >
                    <el-icon><Top /></el-icon>
                  </button>

                  <el-popover trigger="click" placement="bottom-end" :width="264" popper-class="notes-appearance-popper">
                    <template #reference>
                      <button class="icon-btn type-trigger" type="button" aria-label="排版设置" title="排版设置">Aa</button>
                    </template>
                    <div class="appearance-panel">
                      <div class="appearance-head">
                        <h3>阅读与排版</h3>
                        <button class="reset-appearance" type="button" @click="resetAppearance">恢复默认</button>
                      </div>
                      <label>
                        <span>正文字号</span>
                        <strong>{{ bodyFontSize }}px</strong>
                        <input
                          v-model.number="bodyFontSize"
                          type="range"
                          min="12"
                          max="32"
                          step="1"
                          aria-label="正文字号"
                          @input="rememberAppearance"
                        />
                      </label>
                      <div class="width-setting">
                        <span>纸面栏宽</span>
                        <div class="width-pills">
                          <button type="button" :class="{ active: paperWidth === '640px' }" @click="setPaperWidth('640px')">窄栏</button>
                          <button type="button" :class="{ active: paperWidth === '740px' }" @click="setPaperWidth('740px')">舒适</button>
                          <button type="button" :class="{ active: paperWidth === '920px' }" @click="setPaperWidth('920px')">宽幅</button>
                        </div>
                      </div>
                      <div class="appearance-footer">
                        <small>12–32px · 默认 {{ DEFAULT_BODY_SIZE }}px，仅调整显示</small>
                      </div>
                    </div>
                  </el-popover>

                  <button
                    class="icon-btn focus-trigger"
                    type="button"
                    :aria-label="focusMode ? '退出专注模式' : '进入专注模式'"
                    :title="focusMode ? '退出专注模式 · Esc' : '专注模式'"
                    :aria-pressed="focusMode"
                    @click="toggleFocus"
                  >
                    <el-icon><FullScreen /></el-icon>
                  </button>

                  <el-dropdown trigger="click" placement="bottom-end" :disabled="actionBusy" popper-class="notes-actions-popper">
                    <button class="icon-btn more-trigger" type="button" aria-label="更多笔记操作" title="更多操作" :disabled="actionBusy">
                      <el-icon><MoreFilled /></el-icon>
                    </button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-if="!current.deleted" :icon="Box" @click="action('archive')">
                          {{ current.archived ? '取消归档' : '归档笔记' }}
                        </el-dropdown-item>
                        <el-dropdown-item :icon="Download" @click="exportNote">导出 Markdown</el-dropdown-item>
                        <el-dropdown-item v-if="!current.deleted" :icon="Delete" divided class="danger-menu-item" @click="deleteNote">
                          删除笔记
                        </el-dropdown-item>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </div>
            </header>

            <div v-if="saveError" class="save-error" role="alert">
              <span>{{ saveError.message }}</span>
              <button v-if="saveError.conflict" class="btn small" type="button" @click="reloadNote">重新载入</button>
              <button v-else class="btn small" type="button" :disabled="sync.saving.has(current.id)" @click="sync.save(current.id)">
                <el-icon><Refresh /></el-icon>重试保存
              </button>
            </div>

            <div class="editor-viewport" :class="{ 'is-split': editorMode === 'split' }">
              <div ref="editorScroll" class="editor-scroll">
                <article class="editor-paper">
                  <textarea
                    v-show="editorMode !== 'preview'"
                    ref="titleInput"
                    v-model="current.title"
                    class="note-title"
                    rows="1"
                    aria-label="笔记标题"
                    maxlength="180"
                    placeholder="无标题笔记"
                    :disabled="current.deleted || actionBusy"
                    @input="edit"
                  />
                  <h2 v-if="editorMode === 'preview'" class="note-preview-title">
                    {{ current.title.trim() || '无标题笔记' }}
                  </h2>

                  <div class="note-meta">
                    <time :datetime="current.createdAt">{{ fullDate(current.createdAt) }}</time>
                    <span class="meta-dot" aria-hidden="true">·</span>
                    <span>编辑于 {{ relativeDate(current.updatedAt) }}</span>
                    <span v-if="current.pinned" class="meta-pill pin">已置顶</span>
                    <span v-if="current.archived" class="meta-pill">已归档</span>
                  </div>

                  <div class="paper-rule" />

                  <textarea
                    v-show="editorMode !== 'preview'"
                    ref="bodyInput"
                    v-model="current.body"
                    class="note-body"
                    rows="1"
                    aria-label="笔记内容"
                    maxlength="100000"
                    placeholder="从一个想法开始，支持粘贴或拖入图片，行首输入 / 快捷插入…"
                    spellcheck="false"
                    :disabled="current.deleted || actionBusy"
                    @input="onBodyInput"
                    @paste="onBodyPaste"
                  />
                  <div v-if="editorMode === 'preview'" class="note-preview" role="region" aria-label="Markdown 预览" tabindex="0">
                    <div v-if="current.body.trim()" class="note-markdown" v-html="previewHtml" />
                    <p v-else class="note-preview-empty">还没有正文，切换到编辑写下第一个想法。</p>
                  </div>
                </article>
              </div>

              <!-- Split Live Preview Column -->
              <div v-if="editorMode === 'split'" class="editor-scroll split-preview-pane">
                <article class="editor-paper split-paper">
                  <div class="split-label">实时预览</div>
                  <h2 class="note-preview-title split-title">{{ current.title.trim() || '无标题笔记' }}</h2>
                  <div class="paper-rule" />
                  <div class="note-preview" role="region" aria-label="分屏 Markdown 预览">
                    <div v-if="current.body.trim()" class="note-markdown" v-html="previewHtml" />
                    <p v-else class="note-preview-empty">开始在左侧输入 Markdown 内容…</p>
                  </div>
                </article>
              </div>
            </div>
          </template>

          <div v-else class="editor-empty">
            <template v-if="loading"><h2>正在加载笔记…</h2></template>
            <template v-else-if="noNotes && filter === 'all' && !hasSearch">
              <h2>给想法一点空间</h2>
              <p>从一篇笔记开始，记录值得留下的内容。</p>
              <button class="btn primary" type="button" :disabled="creating" @click="newNote">
                <el-icon><Plus /></el-icon>创建第一篇笔记
              </button>
            </template>
            <template v-else-if="hasSearch">
              <h2>试试其他关键词</h2>
              <p>搜索会同时查找标题和正文，试试更简短的关键词。</p>
            </template>
            <template v-else-if="filter === 'archived' || filter === 'pinned'">
              <h2>{{ filter === 'archived' ? '归档是空的' : '暂无置顶笔记' }}</h2>
              <p>{{ filter === 'archived' ? '告一段落的笔记，可以归档在这里。' : '把重要的想法置顶，方便下次找到。' }}</p>
              <button class="btn" type="button" @click="viewAll">查看全部笔记</button>
            </template>
            <template v-else>
              <h2>选择一篇笔记</h2>
              <p>选择一篇笔记，或开始记录新的想法。</p>
              <button class="btn" type="button" :disabled="creating" @click="newNote">新建笔记</button>
            </template>
          </div>
        </div>
      </section>
    </div>

    <!-- Slash Command Palette -->
    <div
      v-if="slashMenuOpen"
      class="slash-menu"
      :style="{ left: `${slashMenuPos.left}px`, top: `${slashMenuPos.top}px` }"
    >
      <div class="slash-head">快捷插入</div>
      <button
        v-for="item in slashItems"
        :key="item.label"
        type="button"
        class="slash-item"
        @click="insertSnippet(item.snippet, true)"
      >
        <span>{{ item.label }}</span>
        <code>{{ item.hint }}</code>
      </button>
    </div>
  </section>
</template>

<style src="./notes.css" scoped></style>
