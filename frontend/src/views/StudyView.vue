<script setup lang="ts">
import './study.css'
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import type Sortable from 'sortablejs'
import { ElMessage } from 'element-plus'
import { ArrowDown, Check, MoreFilled, Search } from '@element-plus/icons-vue'
import { api } from '../api/client'
import type { Direction, Plan, StudyRoadmap } from '../types'
import { createUnifiedSortable, isTouchDragDisabled } from '../utils/unifiedSortable'
import { confirmDelete } from '../utils/confirmDialog'
import { getErrorMessage, isConfirmCancelled } from '../utils/apiError'
import PencilIcon from '../components/PencilIcon.vue'

interface ResourceLink {
  label: string
  url: string
  scope?: string
}

interface QuickLink {
  label: string
  url: string
}

const ACTIVE_ROADMAP_KEY = 'dayofmine.study.activeRoadmapId'
const STAGE_COLORS = [
  '#2563eb', '#0891b2', '#059669', '#7c3aed', '#d97706',
  '#db2777', '#dc2626', '#4f46e5', '#0d9488', '#ea580c',
]

const rootEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const saving = ref(false)
const roadmaps = ref<StudyRoadmap[]>([])
const directions = ref<Direction[]>([])
const plans = ref<Plan[]>([])
const activeRoadmapId = ref<number | null>(null)

const search = ref('')
const stageFilter = ref<'all' | number>('all')
const statusFilter = ref<'all' | 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED'>('all')

let stageSortable: Sortable | null = null
let taskSortables: Sortable[] = []

// Dialogs
const roadmapDialog = ref(false)
const editingRoadmapId = ref<number | null>(null)
const roadmapForm = reactive({ name: '', template: 'blank' as 'blank' | 'clone' })
const goalDialog = ref(false)
const goalDraft = ref('')
const quickLinksDialog = ref(false)
const quickLinksDraft = ref<QuickLink[]>([])

const stageDialog = ref(false)
const editingStageId = ref<number | null>(null)
const stageForm = reactive({ stageCode: '', name: '', color: '#0891b2' })

const taskDialog = ref(false)
const editingTaskId = ref<number | null>(null)
const taskForm = reactive({
  directionId: undefined as number | undefined,
  title: '',
  resources: [] as ResourceLink[],
  status: 'NOT_STARTED',
  priority: 'MEDIUM',
  progress: 0,
  notes: '',
})

// Computed
const currentRoadmap = computed<StudyRoadmap | null>(() => {
  if (!roadmaps.value.length) return null
  return roadmaps.value.find(r => r.id === activeRoadmapId.value) || roadmaps.value[0] || null
})

const roadmapStages = computed<Direction[]>(() => {
  const rm = currentRoadmap.value
  const list = rm
    ? directions.value.filter(d => !d.archived && (d.roadmapId == null ? rm.id === roadmaps.value[0]?.id : d.roadmapId === rm.id))
    : directions.value.filter(d => !d.archived)
  return [...list].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.id - b.id)
})

function tasksForStage(stageId: number): Plan[] {
  return plans.value
    .filter(p => p.directionId === stageId)
    .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0) || a.id - b.id)
}

const roadmapTasks = computed<Plan[]>(() => {
  const ids = new Set(roadmapStages.value.map(s => s.id))
  return plans.value.filter(p => ids.has(p.directionId))
})

const totalTaskCount = computed(() => roadmapTasks.value.length)
const doneTaskCount = computed(() => roadmapTasks.value.filter(t => t.status === 'COMPLETED').length)
const totalProgressPct = computed(() =>
  totalTaskCount.value ? Math.round((doneTaskCount.value / totalTaskCount.value) * 100) : 0
)

function parseQuickLinks(raw?: string | null): QuickLink[] {
  if (!raw || !raw.trim()) return []
  try {
    const parsed = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed
      .map(item => {
        if (!item || typeof item !== 'object') return null
        const label = String((item as Record<string, unknown>).label || '').trim()
        const safeUrl = normalizeSafeUrl(String((item as Record<string, unknown>).url || ''))
        if (!label || !safeUrl) return null
        return { label, url: safeUrl }
      })
      .filter((x): x is QuickLink => Boolean(x))
  } catch {
    return []
  }
}

const currentQuickLinks = computed<QuickLink[]>(() => parseQuickLinks(currentRoadmap.value?.quickLinksJson))

function openGoalModal() {
  if (!currentRoadmap.value) return
  goalDraft.value = currentRoadmap.value.goal || ''
  goalDialog.value = true
}

async function saveGoal() {
  const rm = currentRoadmap.value
  if (!rm) return
  saving.value = true
  try {
    const { data: updated } = await api.put<StudyRoadmap>(`/study-roadmaps/${rm.id}`, {
      name: rm.name,
      goal: goalDraft.value.trim(),
    })
    roadmaps.value = roadmaps.value.map(item => (item.id === rm.id ? updated : item))
    goalDialog.value = false
    ElMessage.success('已保存路线目标')
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存路线目标失败，请稍后重试'))
  } finally {
    saving.value = false
  }
}

function openQuickLinksModal(appendEmpty = false) {
  if (!currentRoadmap.value) return
  const existing = currentQuickLinks.value.map(lk => ({ ...lk }))
  if (appendEmpty || !existing.length) {
    existing.push({ label: '', url: '' })
  }
  quickLinksDraft.value = existing
  quickLinksDialog.value = true
}

function addQuickLinkRow() {
  quickLinksDraft.value.push({ label: '', url: '' })
}

function removeQuickLinkRow(idx: number) {
  quickLinksDraft.value.splice(idx, 1)
}

async function saveQuickLinks() {
  const rm = currentRoadmap.value
  if (!rm) return
  const cleaned: QuickLink[] = []
  for (const row of quickLinksDraft.value) {
    const label = row.label.trim()
    const rawUrl = row.url.trim()
    if (!label && !rawUrl) continue
    if (!label || !rawUrl) {
      return ElMessage.warning('请完整填写链接名称和网址')
    }
    const safeUrl = normalizeSafeUrl(rawUrl)
    if (!safeUrl) {
      return ElMessage.warning(`链接「${label}」的网址格式无效，请使用 http(s):// 开头`)
    }
    cleaned.push({ label, url: safeUrl })
  }
  saving.value = true
  try {
    const { data: updated } = await api.put<StudyRoadmap>(`/study-roadmaps/${rm.id}`, {
      name: rm.name,
      quickLinksJson: cleaned.length ? JSON.stringify(cleaned) : '',
    })
    roadmaps.value = roadmaps.value.map(item => (item.id === rm.id ? updated : item))
    quickLinksDialog.value = false
    ElMessage.success('已保存常用链接')
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存常用链接失败，请稍后重试'))
  } finally {
    saving.value = false
  }
}

const isContentFiltering = computed(() =>
  Boolean(search.value.trim() || statusFilter.value !== 'all')
)
const hasFilter = computed(() => isContentFiltering.value || stageFilter.value !== 'all')
const canDrag = computed(() => !loading.value && !isContentFiltering.value && !isTouchDragDisabled())

const visibleStages = computed(() => {
  return roadmapStages.value
    .filter(stage => stageFilter.value === 'all' || stageFilter.value === stage.id)
    .map((stage, index) => {
      const allTasks = tasksForStage(stage.id)
      const filteredTasks = allTasks.filter(matchesTaskFilter)
      const done = allTasks.filter(t => t.status === 'COMPLETED').length
      const pct = allTasks.length ? Math.round((done / allTasks.length) * 100) : 0
      return {
        stage,
        code: stage.stageCode?.trim() || `STAGE ${index + 1}`,
        accent: stage.color || STAGE_COLORS[index % STAGE_COLORS.length] || '#2563eb',
        allTasks,
        visibleTasks: filteredTasks,
        doneCount: done,
        pct,
      }
    })
    .filter(item => !isContentFiltering.value || item.visibleTasks.length > 0)
})

// Parsing helpers
function normalizeSafeUrl(url: string): string | null {
  const v = url.trim()
  if (!v || v.startsWith('//') || v === '#checklist') return null
  if (v.startsWith('/')) return v
  try {
    const u = new URL(/^https?:\/\//i.test(v) ? v : `https://${v}`)
    return u.protocol === 'http:' || u.protocol === 'https:' ? u.href : null
  } catch {
    return null
  }
}

function parseResources(raw?: string | null): ResourceLink[] {
  if (!raw || !raw.trim()) return []
  const trimmed = raw.trim()
  if (trimmed.startsWith('[')) {
    try {
      const arr = JSON.parse(trimmed)
      if (Array.isArray(arr)) {
        return arr
          .map((item: any) => {
            const url = normalizeSafeUrl(String(item?.url || ''))
            const label = String(item?.label || item?.title || url || '').trim()
            const scope = String(item?.scope || '').trim()
            return url && label ? (scope ? { label, url, scope } : { label, url }) : null
          })
          .filter((x): x is ResourceLink => Boolean(x))
      }
    } catch {
      // fallback to plain-text parsing
    }
  }
  return trimmed
    .split(/\r?\n/)
    .map(line => line.trim())
    .filter(Boolean)
    .map(line => {
      const parts = line.split('|').map(s => s.trim())
      if (parts.length >= 2) {
        const url = normalizeSafeUrl(parts[1] || '')
        return url && parts[0] ? { label: parts[0], url } : null
      }
      const url = normalizeSafeUrl(line)
      return url ? { label: line.replace(/^https?:\/\//i, '').slice(0, 36), url } : null
    })
    .filter((x): x is ResourceLink => Boolean(x))
}

function pickDistinctAccent(): string {
  const used = new Set(roadmapStages.value.map(s => s.color))
  const avail = STAGE_COLORS.filter(c => !used.has(c))
  if (avail.length) return avail[0] ?? '#2563eb'
  return STAGE_COLORS[roadmapStages.value.length % STAGE_COLORS.length] ?? '#2563eb'
}

function matchesTaskFilter(task: Plan): boolean {
  if (statusFilter.value !== 'all' && task.status !== statusFilter.value) return false
  const q = search.value.trim().toLowerCase()
  if (q) {
    const hay = [
      task.title,
      ...parseResources(task.resources).map(r => `${r.label} ${r.scope || ''}`),
    ]
      .join(' ')
      .toLowerCase()
    if (!hay.includes(q)) return false
  }
  return true
}

function statusLabel(st?: string): string {
  if (st === 'COMPLETED') return '已完成'
  if (st === 'IN_PROGRESS') return '进行中'
  return '未开始'
}

function statusPillClass(st?: string): string {
  if (st === 'COMPLETED') return 'is-done'
  if (st === 'IN_PROGRESS') return 'is-doing'
  return 'is-todo'
}

function clearFilters() {
  search.value = ''
  stageFilter.value = 'all'
  statusFilter.value = 'all'
}

// Data loading
async function loadData(preserveActive = true) {
  loading.value = true
  try {
    const [rmRes, dirRes, planRes] = await Promise.all([
      api.get<StudyRoadmap[]>('/study-roadmaps'),
      api.get<Direction[]>('/study-directions'),
      api.get<Plan[]>('/study-plans'),
    ])
    roadmaps.value = rmRes.data
    directions.value = dirRes.data
    plans.value = planRes.data

    if (!preserveActive || !roadmaps.value.some(r => r.id === activeRoadmapId.value)) {
      const saved = Number(localStorage.getItem(ACTIVE_ROADMAP_KEY))
      const matched = roadmaps.value.find(r => r.id === saved)
      activeRoadmapId.value = matched ? matched.id : roadmaps.value[0]?.id ?? null
    }
    if (stageFilter.value !== 'all' && !roadmapStages.value.some(s => s.id === stageFilter.value)) {
      stageFilter.value = 'all'
    }
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '学习路线加载失败，请稍后重试'))
  } finally {
    loading.value = false
    void nextTick(setupSortables)
  }
}

// Scheme B Drag-and-Drop (aligned with site-wide optimistic glide)
function resetDragBodyState() {
  document.body.style.userSelect = ''
  document.body.style.cursor = ''
}

function restoreSortableDom(event: Sortable.SortableEvent) {
  const item = event.item as HTMLElement | null
  const from = event.from as HTMLElement | null
  const oldIndex = event.oldIndex
  if (!item || !from || oldIndex == null) return
  if (item.parentElement) item.parentElement.removeChild(item)
  const refNode = from.children[oldIndex] ?? null
  from.insertBefore(item, refNode)
}

function destroySortables() {
  resetDragBodyState()
  stageSortable?.destroy()
  stageSortable = null
  taskSortables.splice(0).forEach(inst => inst.destroy())
}

function setupSortables() {
  destroySortables()
  const root = rootEl.value
  if (!root || !canDrag.value) return

  const stageList = root.querySelector<HTMLElement>('[data-roadmap-list]')
  if (stageList && stageFilter.value === 'all') {
    stageSortable = createUnifiedSortable(stageList, {
      group: { name: 'study-roadmap-stages', pull: false, put: false },
      draggable: '.sr-stage-group',
      handle: '.sr-stage-head',
      filter: '.sr-stage-actions, .sr-task-rows',
      swapThreshold: 0.45,
      invertSwap: true,
      invertedSwapThreshold: 0.45,
      onStart: () => {
        document.body.style.userSelect = 'none'
        document.body.style.cursor = 'grabbing'
        stageList.classList.add('is-stage-dragging')
        taskSortables.forEach(inst => inst.option('disabled', true))
      },
      onEnd: async event => {
        resetDragBodyState()
        stageList.classList.remove('is-stage-dragging')
        taskSortables.forEach(inst => inst.option('disabled', false))
        if (event.from !== event.to) return
        const item = event.item as HTMLElement | null
        if (!item) return
        const stageId = Number(item.dataset.stageId)
        const stageEls = [...stageList.querySelectorAll<HTMLElement>(':scope > .sr-stage-group')]
        const targetIndex = stageEls.indexOf(item)
        const orderedBefore = roadmapStages.value.slice()
        const oldStageIndex = orderedBefore.findIndex(st => st.id === stageId)
        if (!Number.isFinite(stageId) || targetIndex < 0 || oldStageIndex < 0 || targetIndex === oldStageIndex) {
          restoreSortableDom(event)
          return
        }

        // Restore DOM before Vue reactive patch so keyed diff stays 100% in sync (zero flash)
        restoreSortableDom(event)

        const prevStates = new Map<number, { sortOrder: number; stageCode?: string }>()
        directions.value.forEach(d => prevStates.set(d.id, { sortOrder: d.sortOrder, stageCode: d.stageCode }))

        const reordered = orderedBefore.slice()
        const [moved] = reordered.splice(oldStageIndex, 1)
        if (!moved) return
        reordered.splice(targetIndex, 0, moved)
        const autoCodeRe = /^STAGE\s+\d+$/i
        const nextStateMap = new Map<number, { sortOrder: number; stageCode?: string }>()
        reordered.forEach((st, idx) => {
          const curCode = st.stageCode?.trim() || ''
          const nextCode = !curCode || autoCodeRe.test(curCode) ? `STAGE ${idx + 1}` : curCode
          nextStateMap.set(st.id, { sortOrder: idx, stageCode: nextCode })
        })
        directions.value = directions.value.map(d => {
          const next = nextStateMap.get(d.id)
          return next ? { ...d, sortOrder: next.sortOrder, stageCode: next.stageCode } : d
        })

        try {
          await api.patch(`/study-directions/${stageId}/move`, { sortOrder: targetIndex })
        } catch (error) {
          directions.value = directions.value.map(d => {
            const prev = prevStates.get(d.id)
            return prev ? { ...d, sortOrder: prev.sortOrder, stageCode: prev.stageCode } : d
          })
          ElMessage.error(getErrorMessage(error, '阶段顺序保存失败，已恢复原顺序'))
        }
      },
    })
  }

  root.querySelectorAll<HTMLElement>('.sr-task-rows[data-stage-id]').forEach(list => {
    taskSortables.push(
      createUnifiedSortable(list, {
        group: { name: 'study-roadmap-tasks', pull: true, put: ['study-roadmap-tasks'] },
        draggable: '.sr-task-row',
        filter: '.sr-check, .sr-status-pill, .sr-res-link, .sr-row-more',
        onStart: () => {
          document.body.style.userSelect = 'none'
          document.body.style.cursor = 'grabbing'
          stageSortable?.option('disabled', true)
        },
        onEnd: async event => {
          resetDragBodyState()
          stageSortable?.option('disabled', false)
          const item = event.item as HTMLElement | null
          const targetList = event.to as HTMLElement | null
          if (!item || !targetList) return
          const planId = Number(item.dataset.planId)
          const targetStageId = Number(targetList.dataset.stageId)
          const taskEls = [...targetList.querySelectorAll<HTMLElement>(':scope > .sr-task-row')]
          const targetIndex = taskEls.indexOf(item)
          const existing = plans.value.find(p => p.id === planId)
          if (!existing || !Number.isFinite(targetStageId) || targetIndex < 0) {
            restoreSortableDom(event)
            return
          }
          const sourceStageId = existing.directionId
          const sourceListBefore = tasksForStage(sourceStageId)
          const oldTaskIndex = sourceListBefore.findIndex(p => p.id === planId)
          if (sourceStageId === targetStageId && targetIndex === oldTaskIndex) {
            restoreSortableDom(event)
            return
          }

          // Restore DOM before Vue reactive patch so cross-stage moves never throw DOMException
          restoreSortableDom(event)

          const prevPlans = plans.value.map(p => ({ ...p }))
          const sourceRemaining = sourceListBefore.filter(p => p.id !== planId)
          const targetBase = sourceStageId === targetStageId
            ? sourceRemaining.slice()
            : tasksForStage(targetStageId).filter(p => p.id !== planId)
          const clampedIndex = Math.max(0, Math.min(targetIndex, targetBase.length))
          targetBase.splice(clampedIndex, 0, { ...existing, directionId: targetStageId })

          const updates = new Map<number, { directionId: number; sortOrder: number }>()
          if (sourceStageId !== targetStageId) {
            sourceRemaining.forEach((p, idx) => updates.set(p.id, { directionId: sourceStageId, sortOrder: idx }))
          }
          targetBase.forEach((p, idx) => updates.set(p.id, { directionId: targetStageId, sortOrder: idx }))

          plans.value = plans.value.map(p => {
            const upd = updates.get(p.id)
            return upd ? { ...p, directionId: upd.directionId, sortOrder: upd.sortOrder } : p
          })

          try {
            await api.patch(`/study-plans/${planId}/move`, { directionId: targetStageId, sortOrder: clampedIndex })
          } catch (error) {
            plans.value = prevPlans
            ElMessage.error(getErrorMessage(error, '任务顺序保存失败，已恢复原顺序'))
          }
        },
      }),
    )
  })
}

watch([activeRoadmapId, stageFilter, isContentFiltering], () => {
  if (activeRoadmapId.value != null) {
    localStorage.setItem(ACTIVE_ROADMAP_KEY, String(activeRoadmapId.value))
  }
  void nextTick(setupSortables)
})

// Roadmap actions
function onRoadmapCommand(cmd: string) {
  if (cmd.startsWith('switch:')) {
    const id = Number(cmd.slice(7))
    if (Number.isFinite(id)) {
      activeRoadmapId.value = id
      clearFilters()
    }
    return
  }
  if (cmd === 'new') {
    editingRoadmapId.value = null
    roadmapForm.name = ''
    roadmapForm.template = 'blank'
    roadmapDialog.value = true
  } else if (cmd === 'rename' && currentRoadmap.value) {
    editingRoadmapId.value = currentRoadmap.value.id
    roadmapForm.name = currentRoadmap.value.name
    roadmapDialog.value = true
  } else if (cmd === 'delete' && currentRoadmap.value) {
    void deleteCurrentRoadmap(currentRoadmap.value)
  }
}

async function saveRoadmap() {
  const name = roadmapForm.name.trim()
  if (!name) return ElMessage.warning('请填写路线名称')
  saving.value = true
  try {
    if (editingRoadmapId.value != null) {
      await api.put(`/study-roadmaps/${editingRoadmapId.value}`, { name })
      ElMessage.success('已更新路线名称')
    } else {
      const payload =
        roadmapForm.template === 'clone' && currentRoadmap.value
          ? { name, cloneFromRoadmapId: currentRoadmap.value.id }
          : { name, createDefaultStage: true }
      const { data: created } = await api.post<StudyRoadmap>('/study-roadmaps', payload)
      activeRoadmapId.value = created.id
      clearFilters()
      ElMessage.success(`已新建路线「${name}」`)
    }
    roadmapDialog.value = false
    await loadData(true)
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存路线失败，请稍后重试'))
  } finally {
    saving.value = false
  }
}

async function deleteCurrentRoadmap(rm: StudyRoadmap) {
  if (roadmaps.value.length <= 1) return ElMessage.warning('至少保留一条学习路线')
  try {
    await confirmDelete('删除学习路线', `确定删除路线「${rm.name}」吗？该路线下的阶段与任务将一并删除且无法恢复。`)
    await api.delete(`/study-roadmaps/${rm.id}`)
    ElMessage.success('已删除路线')
    activeRoadmapId.value = null
    clearFilters()
    await loadData(false)
  } catch (error) {
    if (!isConfirmCancelled(error)) ElMessage.error(getErrorMessage(error, '删除路线失败，请稍后重试'))
  }
}

// Stage actions
function openStageModal(stage?: Direction) {
  if (stage) {
    editingStageId.value = stage.id
    stageForm.stageCode = stage.stageCode || ''
    stageForm.name = stage.name
    stageForm.color = stage.color || '#0891b2'
  } else {
    editingStageId.value = null
    stageForm.stageCode = `STAGE ${roadmapStages.value.length + 1}`
    stageForm.name = ''
    stageForm.color = pickDistinctAccent()
  }
  stageDialog.value = true
}

function onStageCommand(cmd: string, stage: Direction) {
  if (cmd === 'edit') openStageModal(stage)
  else if (cmd === 'delete') void deleteStage(stage)
}

async function saveStage() {
  const name = stageForm.name.trim()
  const stageCode = stageForm.stageCode.trim()
  if (!name) return ElMessage.warning('请填写阶段标题')
  saving.value = true
  try {
    if (editingStageId.value != null) {
      const orig = directions.value.find(d => d.id === editingStageId.value)
      await api.put(`/study-directions/${editingStageId.value}`, {
        name,
        stageCode: stageCode || orig?.stageCode || 'STAGE 1',
        color: stageForm.color,
        goal: orig?.goal ?? null,
        status: orig?.status || 'ACTIVE',
        sortOrder: orig?.sortOrder ?? 0,
        archived: orig?.archived ?? false,
        roadmapId: orig?.roadmapId ?? currentRoadmap.value?.id ?? null,
      })
      ElMessage.success('已更新阶段')
    } else {
      await api.post('/study-directions', {
        name,
        stageCode: stageCode || `STAGE ${roadmapStages.value.length + 1}`,
        color: stageForm.color,
        status: 'ACTIVE',
        roadmapId: currentRoadmap.value?.id ?? null,
      })
      ElMessage.success('已新增阶段')
    }
    stageDialog.value = false
    await loadData(true)
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存阶段失败，请稍后重试'))
  } finally {
    saving.value = false
  }
}

async function deleteStage(stage: Direction) {
  try {
    await confirmDelete('删除学习阶段', `确定删除阶段「${stage.name}」吗？阶段内任务也将一并删除。`)
    await api.delete(`/study-directions/${stage.id}`)
    if (stageFilter.value === stage.id) stageFilter.value = 'all'
    ElMessage.success('已删除阶段')
    await loadData(true)
  } catch (error) {
    if (!isConfirmCancelled(error)) ElMessage.error(getErrorMessage(error, '删除阶段失败，请稍后重试'))
  }
}

// Task actions
function openTaskModal(stageId: number, task?: Plan) {
  if (!roadmapStages.value.length) return ElMessage.warning('请先新增一个阶段')
  if (task) {
    editingTaskId.value = task.id
    taskForm.directionId = task.directionId
    taskForm.title = task.title
    const parsed = parseResources(task.resources)
    taskForm.resources = parsed.length ? parsed.map(r => ({ ...r })) : [{ label: '', url: '', scope: '' }]
    taskForm.status = task.status
    taskForm.priority = task.priority || 'MEDIUM'
    taskForm.progress = task.progress ?? 0
    taskForm.notes = task.notes || ''
  } else {
    editingTaskId.value = null
    taskForm.directionId = stageId || roadmapStages.value[0]?.id || undefined
    taskForm.title = ''
    taskForm.resources = [{ label: '', url: '', scope: '' }]
    taskForm.status = 'NOT_STARTED'
    taskForm.priority = 'MEDIUM'
    taskForm.progress = 0
    taskForm.notes = ''
  }
  taskDialog.value = true
}

function addResourceRow() {
  taskForm.resources.push({ label: '', url: '', scope: '' })
}

function removeResourceRow(idx: number) {
  taskForm.resources.splice(idx, 1)
}

function onTaskCommand(cmd: string, task: Plan) {
  if (cmd === 'edit') openTaskModal(task.directionId, task)
  else if (cmd === 'delete') void deleteTask(task)
}

async function saveTask() {
  const title = taskForm.title.trim()
  if (!title || !taskForm.directionId) return ElMessage.warning('请填写所属阶段与任务名称')

  const cleanedResources = taskForm.resources
    .map(r => {
      const scope = (r.scope || '').trim()
      const base = { label: r.label.trim(), url: r.url.trim() }
      return scope ? { ...base, scope } : base
    })
    .filter(r => r.label && r.url)

  const payload = {
    directionId: taskForm.directionId,
    title,
    status: taskForm.status,
    priority: taskForm.priority,
    progress: taskForm.progress,
    resources: cleanedResources.length ? JSON.stringify(cleanedResources) : null,
    notes: taskForm.notes || null,
  }

  saving.value = true
  try {
    if (editingTaskId.value != null) {
      await api.put(`/study-plans/${editingTaskId.value}`, payload)
      ElMessage.success('已更新任务')
    } else {
      await api.post('/study-plans', payload)
      ElMessage.success('已新增任务')
    }
    taskDialog.value = false
    await loadData(true)
  } catch (error) {
    ElMessage.error(getErrorMessage(error, '保存任务失败，请稍后重试'))
  } finally {
    saving.value = false
  }
}

async function persistTaskStatus(task: Plan, nextStatus: string, nextProgress: number) {
  const prevStatus = task.status
  const prevProgress = task.progress
  task.status = nextStatus
  task.progress = nextProgress
  try {
    await api.put(`/study-plans/${task.id}`, {
      directionId: task.directionId,
      title: task.title,
      startDate: task.startDate ?? null,
      targetDate: task.targetDate ?? null,
      status: nextStatus,
      priority: task.priority || 'MEDIUM',
      progress: nextProgress,
      resources: task.resources ?? null,
      notes: task.notes ?? null,
    })
  } catch (error) {
    task.status = prevStatus
    task.progress = prevProgress
    ElMessage.error(getErrorMessage(error, '状态更新失败，请重试'))
  }
}

function toggleTaskDone(task: Plan, event: Event) {
  const checked = (event.target as HTMLInputElement).checked
  void persistTaskStatus(task, checked ? 'COMPLETED' : 'NOT_STARTED', checked ? 100 : 0)
}

function cycleTaskStatus(task: Plan) {
  if (task.status === 'NOT_STARTED') void persistTaskStatus(task, 'IN_PROGRESS', 50)
  else if (task.status === 'IN_PROGRESS') void persistTaskStatus(task, 'COMPLETED', 100)
  else void persistTaskStatus(task, 'NOT_STARTED', 0)
}

async function deleteTask(task: Plan) {
  try {
    await confirmDelete('删除学习任务', `确定删除任务「${task.title}」吗？删除后无法恢复。`)
    await api.delete(`/study-plans/${task.id}`)
    ElMessage.success('已删除任务')
    await loadData(true)
  } catch (error) {
    if (!isConfirmCancelled(error)) ElMessage.error(getErrorMessage(error, '删除任务失败，请稍后重试'))
  }
}

onMounted(() => void loadData(false))
onUnmounted(destroySortables)
</script>

<template>
  <div v-loading="loading" ref="rootEl" class="page study-roadmap-page workspace-page">
    <!-- 1. Workspace Header Card -->
    <header class="sr-header-card">
      <div class="sr-header-row">
        <el-dropdown trigger="click" placement="bottom-start" @command="onRoadmapCommand">
          <button type="button" class="sr-roadmap-trigger">
            <span>{{ currentRoadmap?.name || '学习路线' }}</span>
            <el-icon class="sr-roadmap-chevron"><ArrowDown /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <div class="sr-rm-menu-label">切换路线</div>
              <el-dropdown-item
                v-for="rm in roadmaps"
                :key="rm.id"
                :command="`switch:${rm.id}`"
              >
                <span class="sr-rm-menu-item" :class="{ 'is-active': rm.id === currentRoadmap?.id }">
                  <span>{{ rm.name }}</span>
                  <el-icon v-if="rm.id === currentRoadmap?.id"><Check /></el-icon>
                </span>
              </el-dropdown-item>
              <el-dropdown-item divided command="new">+ 新建自定义路线</el-dropdown-item>
              <el-dropdown-item command="rename" :disabled="!currentRoadmap">重命名当前路线</el-dropdown-item>
              <el-dropdown-item
                command="delete"
                class="sr-danger-item"
                :disabled="roadmaps.length <= 1"
              >
                删除当前路线
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <div class="sr-header-actions">
          <el-button type="primary" @click="openStageModal()">+ 新增阶段</el-button>
        </div>
      </div>

      <div class="sr-goal-row">
        <p v-if="currentRoadmap?.goal" class="sr-goal-text">
          <span class="sr-goal-tag">目标</span>
          <span>{{ currentRoadmap.goal }}</span>
        </p>
        <button v-else type="button" class="sr-goal-placeholder" @click="openGoalModal">
          + 添加路线目标
        </button>
        <button
          v-if="currentRoadmap?.goal"
          type="button"
          class="sr-goal-edit-btn"
          title="编辑路线目标"
          @click="openGoalModal"
        >
          <el-icon :size="13"><PencilIcon /></el-icon>
          <span>编辑目标</span>
        </button>
      </div>

      <div class="sr-header-progress">
        <span class="sr-progress-meta">{{ doneTaskCount }} / {{ totalTaskCount }}</span>
        <div class="sr-progress-track">
          <div class="sr-progress-fill" :style="{ width: `${totalProgressPct}%` }" />
        </div>
        <span class="sr-progress-meta">{{ totalProgressPct }}%</span>
      </div>

      <div class="sr-quick-bar">
        <div class="sr-quick-list">
          <span class="sr-quick-label">常用链接</span>
          <template v-if="currentQuickLinks.length">
            <a
              v-for="(lk, lIdx) in currentQuickLinks"
              :key="`${lk.url}-${lIdx}`"
              class="sr-ql-chip"
              :href="lk.url"
              target="_blank"
              rel="noopener noreferrer"
            >
              <span>{{ lk.label }}</span>
              <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                <path d="M5 11L11 5M6 5h5v5" />
              </svg>
            </a>
          </template>
          <span v-else class="sr-quick-empty">暂无常用链接</span>
        </div>

        <div class="sr-quick-actions">
          <button type="button" class="sr-quick-action-btn" @click="openQuickLinksModal(true)">+ 添加</button>
          <button
            v-if="currentQuickLinks.length"
            type="button"
            class="sr-quick-action-btn"
            @click="openQuickLinksModal(false)"
          >
            管理
          </button>
        </div>
      </div>
    </header>

    <!-- 2. Compact Stage Navigation Rail -->
    <nav class="sr-stage-nav" aria-label="阶段导航">
      <button
        type="button"
        class="sr-stage-pill"
        :class="{ 'is-active': stageFilter === 'all' }"
        @click="stageFilter = 'all'"
      >
        <span>全部</span>
        <span class="sr-stage-count">{{ doneTaskCount }}/{{ totalTaskCount }}</span>
      </button>

      <button
        v-for="(stage, idx) in roadmapStages"
        :key="stage.id"
        type="button"
        class="sr-stage-pill"
        :class="{ 'is-active': stageFilter === stage.id }"
        :title="stage.name"
        @click="stageFilter = stage.id"
      >
        <span class="sr-stage-dot" :style="{ background: stage.color || STAGE_COLORS[idx % STAGE_COLORS.length] || '#2563eb' }" />
        <span>{{ stage.name }}</span>
        <span class="sr-stage-count">
          {{ tasksForStage(stage.id).filter(t => t.status === 'COMPLETED').length }}/{{ tasksForStage(stage.id).length }}
        </span>
      </button>
    </nav>

    <!-- 3. Lightweight Filter Row -->
    <section class="sr-filter-row">
      <div class="sr-search-wrap">
        <el-input
          v-model="search"
          clearable
          placeholder="搜索任务或资料..."
          :prefix-icon="Search"
        />
      </div>

      <div class="sr-filter-controls">
        <el-select v-model="statusFilter" class="sr-filter-select" aria-label="按状态筛选">
          <el-option label="全部状态" value="all" />
          <el-option label="未开始" value="NOT_STARTED" />
          <el-option label="进行中" value="IN_PROGRESS" />
          <el-option label="已完成" value="COMPLETED" />
        </el-select>


        <el-button v-if="hasFilter" text @click="clearFilters">重置筛选</el-button>
      </div>
    </section>

    <!-- 4. Unified Roadmap Stage Cards -->
    <main v-if="visibleStages.length" class="sr-roadmap-list" data-roadmap-list>
      <section
        v-for="item in visibleStages"
        :key="item.stage.id"
        class="sr-stage-group"
        :data-stage-id="item.stage.id"
      >
        <div class="sr-stage-head" :style="{ '--stage-accent': item.accent }">
          <div class="sr-stage-head-left">
            <span class="sr-stage-badge">{{ item.code }}</span>
            <h2 class="sr-stage-title">{{ item.stage.name }}</h2>
          </div>

          <div class="sr-stage-head-right">
            <div class="sr-mini-progress" :title="`阶段完成进度 ${item.pct}%`">
              <div class="sr-mini-rail">
                <span :style="{ width: `${item.pct}%` }" />
              </div>
              <span class="sr-stage-progress-text">{{ item.doneCount }}/{{ item.allTasks.length }}</span>
            </div>

            <div class="sr-stage-actions">
              <button type="button" class="sr-add-task-btn" @click="openTaskModal(item.stage.id)">
                + 新增任务
              </button>
              <el-dropdown trigger="click" @command="(cmd: string) => onStageCommand(cmd, item.stage)">
                <button type="button" class="sr-icon-btn" aria-label="阶段操作" @click.stop>
                  <el-icon><MoreFilled /></el-icon>
                </button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="edit">编辑阶段</el-dropdown-item>
                    <el-dropdown-item divided command="delete" class="sr-danger-item">删除阶段</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </div>
        </div>

        <div class="sr-task-rows" :data-stage-id="item.stage.id">
          <div v-if="!item.visibleTasks.length" class="sr-stage-empty">本阶段暂无任务</div>
          <article
            v-for="task in item.visibleTasks"
            :key="task.id"
            class="sr-task-row"
            :class="{ 'is-done': task.status === 'COMPLETED' }"
            :data-plan-id="task.id"
          >
            <div class="sr-task-left">
              <input
                type="checkbox"
                class="sr-check"
                :checked="task.status === 'COMPLETED'"
                aria-label="完成任务"
                @change="toggleTaskDone(task, $event)"
              />
              <div class="sr-task-body">
                <div class="sr-task-title-line">
                  <h3 class="sr-task-name">{{ task.title }}</h3>
                </div>

                <div v-if="parseResources(task.resources).length" class="sr-task-resources">
                  <div v-for="(res, rIdx) in parseResources(task.resources)" :key="`${res.url}-${rIdx}`" class="sr-res-item">
                    <a
                      class="sr-res-link"
                      :href="res.url"
                      target="_blank"
                      rel="noopener noreferrer"
                    >
                      <span>{{ res.label }}</span>
                      <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
                        <path d="M5 11L11 5M6 5h5v5" />
                      </svg>
                    </a>
                    <span v-if="res.scope" class="sr-res-scope">{{ res.scope }}</span>
                  </div>
                </div>
              </div>
            </div>

            <div class="sr-task-right">
              <button
                type="button"
                class="sr-status-pill"
                :class="statusPillClass(task.status)"
                title="点击切换状态"
                @click="cycleTaskStatus(task)"
              >
                <span class="sr-status-dot" />
                <span>{{ statusLabel(task.status) }}</span>
              </button>

              <div class="sr-row-more">
                <el-dropdown trigger="click" @command="(cmd: string) => onTaskCommand(cmd, task)">
                  <button type="button" class="sr-icon-btn" aria-label="更多操作" @click.stop>
                    <el-icon><MoreFilled /></el-icon>
                  </button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="edit">编辑任务</el-dropdown-item>
                      <el-dropdown-item divided command="delete" class="sr-danger-item">删除任务</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>
            </div>
          </article>
        </div>
      </section>
    </main>

    <div v-else-if="!loading" class="app-empty">
      <strong>{{ roadmapStages.length ? '没有匹配的任务' : '还没有学习阶段' }}</strong>
      <span>{{ roadmapStages.length ? '尝试调整搜索词或清除筛选条件。' : '点击右上角「+ 新增阶段」开始规划你的学习路线。' }}</span>
      <el-button v-if="hasFilter" @click="clearFilters">重置筛选</el-button>
      <el-button v-else type="primary" @click="openStageModal()">+ 新增阶段</el-button>
    </div>

    <!-- Modal: Add / Edit Task -->
    <el-dialog
      v-model="taskDialog"
      :title="editingTaskId != null ? '编辑任务' : '新增任务'"
      width="720px"
      append-to-body
      destroy-on-close
    >
      <form class="sr-dialog-form" @submit.prevent="saveTask">
        <div class="sr-field">
          <label>所属阶段</label>
          <el-select v-model="taskForm.directionId" style="width: 100%" placeholder="选择所属阶段">
            <el-option
              v-for="(st, idx) in roadmapStages"
              :key="st.id"
              :label="`${st.stageCode || `STAGE ${idx + 1}`} · ${st.name}`"
              :value="st.id"
            />
          </el-select>
        </div>

        <div class="sr-field">
          <label>任务名称</label>
          <el-input v-model="taskForm.title" placeholder="输入任务标题" />
        </div>


        <div class="sr-field">
          <div class="sr-field-head">
            <label>参考链接</label>
            <el-button text size="small" @click="addResourceRow">+ 添加链接</el-button>
          </div>
          <div class="sr-res-rows">
            <div v-for="(res, idx) in taskForm.resources" :key="idx" class="sr-res-row">
              <el-input v-model="res.label" placeholder="名称" />
              <el-input v-model="res.url" placeholder="https://..." />
              <el-input v-model="res.scope" placeholder="学习范围（选填，如 仅看 P1–20）" />
              <button type="button" class="sr-res-del" aria-label="移除链接" @click="removeResourceRow(idx)">×</button>
            </div>
          </div>
        </div>
      </form>
      <template #footer>
        <el-button @click="taskDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveTask">保存</el-button>
      </template>
    </el-dialog>

    <!-- Modal: Add / Edit Stage -->
    <el-dialog
      v-model="stageDialog"
      :title="editingStageId != null ? '编辑阶段' : '新增阶段'"
      width="440px"
      append-to-body
      destroy-on-close
    >
      <form class="sr-dialog-form" @submit.prevent="saveStage">
        <div class="sr-field">
          <label>阶段代号</label>
          <el-input v-model="stageForm.stageCode" placeholder="例如：STAGE 4" />
        </div>
        <div class="sr-field">
          <label>阶段标题</label>
          <el-input v-model="stageForm.name" placeholder="例如：多智能体编排与评测" />
        </div>
        <div class="sr-field">
          <label>强调色</label>
          <div class="sr-color-swatches">
            <button
              v-for="color in STAGE_COLORS"
              :key="color"
              type="button"
              class="sr-color-swatch"
              :class="{ 'is-active': stageForm.color === color }"
              :style="{ background: color }"
              :aria-label="`选择颜色 ${color}`"
              @click="stageForm.color = color"
            />
          </div>
        </div>
      </form>
      <template #footer>
        <el-button @click="stageDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveStage">保存</el-button>
      </template>
    </el-dialog>

    <!-- Modal: Add / Rename Roadmap -->
    <el-dialog
      v-model="roadmapDialog"
      :title="editingRoadmapId != null ? '重命名当前路线' : '新建自定义路线'"
      width="440px"
      append-to-body
      destroy-on-close
    >
      <form class="sr-dialog-form" @submit.prevent="saveRoadmap">
        <div class="sr-field">
          <label>路线名称</label>
          <el-input v-model="roadmapForm.name" placeholder="例如：智驾感知与端到端学习路线" />
        </div>
        <div v-if="editingRoadmapId == null" class="sr-field">
          <label>初始化方式</label>
          <el-select v-model="roadmapForm.template" style="width: 100%">
            <el-option label="空白自定义路线" value="blank" />
            <el-option label="复制当前路线作为模板" value="clone" />
          </el-select>
        </div>
      </form>
      <template #footer>
        <el-button @click="roadmapDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRoadmap">保存</el-button>
      </template>
    </el-dialog>
    <!-- Modal: Edit Roadmap Goal -->
    <el-dialog
      v-model="goalDialog"
      title="编辑路线目标"
      width="600px"
      append-to-body
      destroy-on-close
    >
      <form class="sr-dialog-form" @submit.prevent="saveGoal">
        <div class="sr-field">
          <label>路线目标</label>
          <el-input
            v-model="goalDraft"
            type="textarea"
            :autosize="{ minRows: 5, maxRows: 10 }"
            placeholder="写下这条学习路线的阶段目标、核心方向或求职冲刺计划..."
          />
        </div>
      </form>
      <template #footer>
        <el-button @click="goalDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveGoal">保存</el-button>
      </template>
    </el-dialog>

    <!-- Modal: Manage Quick Links -->
    <el-dialog
      v-model="quickLinksDialog"
      title="管理常用链接"
      width="580px"
      append-to-body
      destroy-on-close
    >
      <form class="sr-dialog-form" @submit.prevent="saveQuickLinks">
        <div class="sr-field">
          <div class="sr-field-head">
            <label>常用链接列表</label>
            <el-button text size="small" @click="addQuickLinkRow">+ 添加链接</el-button>
          </div>
          <div class="sr-ql-rows">
            <div v-for="(lk, idx) in quickLinksDraft" :key="idx" class="sr-ql-edit-row">
              <el-input v-model="lk.label" placeholder="名称（如 LeetCode）" />
              <el-input v-model="lk.url" placeholder="https://..." />
              <button type="button" class="sr-res-del" aria-label="移除链接" @click="removeQuickLinkRow(idx)">×</button>
            </div>
          </div>
        </div>
      </form>
      <template #footer>
        <el-button @click="quickLinksDialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveQuickLinks">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
