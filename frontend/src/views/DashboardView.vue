<script setup lang="ts">
import './dashboard.css'
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import type Sortable from 'sortablejs'
import { createUnifiedSortable, isTouchDragDisabled } from '../utils/unifiedSortable'
import { businessDateString } from '../utils/businessDate'
import { ElMessage } from 'element-plus'
import { addDaysToYmd, formatMonthDay as formatDate, formatShortRelativeYmd as shortRelativeDate, formatYmd, nextMondayYmd, parseYmd, weekdayLabel } from '../utils/dateFormat'
import { getErrorMessage, isConfirmCancelled } from '../utils/apiError'
import { confirmDelete } from '../utils/confirmDialog'
import { Check, Delete } from '@element-plus/icons-vue'
import PencilIcon from '../components/PencilIcon.vue'
import { api } from '../api/client'
import type { Direction, Plan, TodoItem, TodoRepeatRule, TodoRepeatUnit } from '../types'


const loading = ref(true)
const todoSaving = ref(false)
const todoDialog = ref(false)
const allTodoDialog = ref(false)
const editingTodoId = ref<number | null>(null)
const data = ref<any>({ jobFunnel: {} })
const directions = ref<Direction[]>([])
const plans = ref<Plan[]>([])
const todoItems = ref<TodoItem[]>([])
const DEFAULT_TOP_LEVEL_CARD_ORDER = ['stats-learning', 'stats-applications', 'stats-interview', 'learning', 'todo']
type DashboardLayout = { learningOrder: number[]; todoSectionOrder: string[]; topLevelCardOrder: string[] }
const dashboardLayout = ref<DashboardLayout>({ learningOrder: [], todoSectionOrder: ['TODAY', 'UPCOMING', 'PENDING'], topLevelCardOrder: DEFAULT_TOP_LEVEL_CARD_ORDER })
type TodoSectionKey = 'TODAY' | 'UPCOMING' | 'PENDING'
const dashboardRootEl = ref<HTMLElement | null>(null)
let dashboardSortables: Sortable[] = []

type TodoForm = { title: string; dueDate: string; dueTime: string; repeatRule: TodoRepeatRule; repeatInterval: number; repeatUnit: TodoRepeatUnit }
type TodoScheduleMode = 'TODAY' | 'DATE' | 'PENDING'
const todoForm = ref<TodoForm>({ title: '', dueDate: '', dueTime: '', repeatRule: 'NONE', repeatInterval: 1, repeatUnit: 'NONE' })
const scheduleMode = ref<TodoScheduleMode>('TODAY')
const editingTodoAnchorDate = ref('')
const interviewCount = computed(() => ['WRITTEN_TEST', 'INTERVIEW_1', 'INTERVIEW_2', 'FINAL_INTERVIEW', 'HR_INTERVIEW'].reduce((sum, code) => sum + Number(data.value.jobFunnel?.[code] || 0), 0))
const funnel = computed(() => [
  { key: 'waiting', label: '待投递', value: Number(data.value.jobFunnel?.BOARD_WAITING || 0) },
  { key: 'submitted', label: '已投递', value: Number(data.value.jobFunnel?.BOARD_SUBMITTED || 0) },
  { key: 'interviewing', label: '面试中', value: Number(data.value.jobFunnel?.BOARD_INTERVIEWING || 0) },
  { key: 'hired', label: '已录取', value: Number(data.value.jobFunnel?.BOARD_HIRED || 0) },
])
const planCount = computed(() => plans.value.length)
const activePlanCount = computed(() => plans.value.filter(plan => plan.status === 'IN_PROGRESS').length)
const showCompletedTodos = ref(false)
const completedTodos = computed(() => todoItems.value.filter(item => item.completed && item.section !== 'UPCOMING'))
const todayTodos = computed(() => todoItems.value.filter(item => item.section === 'TODAY' && !item.completed))
const upcomingTodos = computed(() => todoItems.value.filter(item => item.section === 'UPCOMING'))
const pendingTodos = computed(() => todoItems.value.filter(item => item.section === 'PENDING' && !item.completed))
const visiblePendingTodos = computed(() => pendingTodos.value.slice(0, 4))
const remainingPendingCount = computed(() => Math.max(0, pendingTodos.value.length - visiblePendingTodos.value.length))
const isEditingTodo = computed(() => editingTodoId.value !== null)
const isCustomRepeat = computed(() => todoForm.value.repeatRule === 'CUSTOM')

type DirectionSummary = { direction: Direction; plans: Plan[]; status: 'IN_PROGRESS' | 'NOT_STARTED' | 'COMPLETED'; focusPlan?: Plan; progress: number }
function timestamp(value?: string) { return value ? new Date(value).getTime() : 0 }
function planProgress(plan: Plan) { return plan.status === 'COMPLETED' ? 100 : plan.status === 'NOT_STARTED' ? 0 : Math.max(0, Math.min(100, Number(plan.progress) || 0)) }
function plansFor(directionId: number) { return plans.value.filter(plan => plan.directionId === directionId).sort((left, right) => (left.sortOrder ?? left.id) - (right.sortOrder ?? right.id) || left.id - right.id) }
function summarizeDirection(direction: Direction): DirectionSummary {
  const directionPlans = plansFor(direction.id)
  const status = directionPlans.some(plan => plan.status === 'IN_PROGRESS') ? 'IN_PROGRESS' : directionPlans.some(plan => plan.status === 'NOT_STARTED') || !directionPlans.length ? 'NOT_STARTED' : 'COMPLETED'
  const focusPlan = [...directionPlans].sort((left, right) => {
    const rank = (plan: Plan) => plan.status === 'IN_PROGRESS' ? 0 : plan.status === 'NOT_STARTED' ? 1 : 2
    return rank(left) - rank(right) || timestamp((right as any).updatedAt) - timestamp((left as any).updatedAt) || (left.sortOrder ?? left.id) - (right.sortOrder ?? right.id)
  })[0]
  const progress = directionPlans.length ? Math.round(directionPlans.reduce((sum, plan) => sum + planProgress(plan), 0) / directionPlans.length) : 0
  return { direction, plans: directionPlans, status, focusPlan, progress }
}
const learningSummaries = computed(() => {
  const items = directions.value.map(summarizeDirection)
  const maxOrder = Number.MAX_SAFE_INTEGER
  const customOrder = (id: number) => {
    const index = dashboardLayout.value.learningOrder.indexOf(id)
    return index === -1 ? maxOrder : index
  }
  return items.sort((left, right) => {
    const leftOrder = customOrder(left.direction.id)
    const rightOrder = customOrder(right.direction.id)
    if (leftOrder !== rightOrder && (leftOrder !== maxOrder || rightOrder !== maxOrder)) {
      return leftOrder - rightOrder
    }
    const rank = (summary: DirectionSummary) => summary.status === 'IN_PROGRESS' ? 0 : summary.status === 'NOT_STARTED' ? 1 : 2
    if (rank(left) !== rank(right)) return rank(left) - rank(right)
    if (left.status === 'IN_PROGRESS') {
      const leftRecent = Math.max(timestamp((left.direction as any).updatedAt), ...left.plans.map(plan => timestamp((plan as any).updatedAt)))
      const rightRecent = Math.max(timestamp((right.direction as any).updatedAt), ...right.plans.map(plan => timestamp((plan as any).updatedAt)))
      if (leftRecent !== rightRecent) return rightRecent - leftRecent
    }
    return (left.direction.sortOrder ?? left.direction.id) - (right.direction.sortOrder ?? right.direction.id)
  })
})
const currentLearning = computed(() => learningSummaries.value.filter(item => item.status !== 'COMPLETED').slice(0, 3))
const completedLearning = computed(() => learningSummaries.value.filter(item => item.status === 'COMPLETED'))
const showCompletedLearning = ref(false)

const DEFAULT_STAT_KEYS = ['stats-learning', 'stats-applications', 'stats-interview'] as const
const DEFAULT_TODO_SECTIONS: TodoSectionKey[] = ['TODAY', 'UPCOMING', 'PENDING']

const orderedStatCards = computed(() => {
  const valid = dashboardLayout.value.topLevelCardOrder.filter(k =>
    (DEFAULT_STAT_KEYS as readonly string[]).includes(k)
  )
  return [...new Set([...valid, ...DEFAULT_STAT_KEYS])]
})

const orderedTodoSections = computed(() => {
  const valid = dashboardLayout.value.todoSectionOrder.filter((k): k is TodoSectionKey =>
    DEFAULT_TODO_SECTIONS.includes(k as TodoSectionKey)
  )
  return [...new Set([...valid, ...DEFAULT_TODO_SECTIONS])]
})

function destroyDashboardSortables() {
  dashboardSortables.splice(0).forEach(instance => instance.destroy())
}

function setupDashboardSortables() {
  destroyDashboardSortables()
  const root = dashboardRootEl.value
  if (!root || isTouchDragDisabled()) return

  // 1. Stat cards (top-level grid)
  const statGrid = root.querySelector<HTMLElement>('.dashboard-stat-grid')
  if (statGrid) {
    dashboardSortables.push(createUnifiedSortable(statGrid, {
      draggable: '.dashboard-top-level-card',
      onEnd: async event => {
        if (event.oldIndex == null || event.newIndex == null || event.oldIndex === event.newIndex) return
        const statOrder = [...statGrid.querySelectorAll<HTMLElement>(':scope > [data-top-level-key]')]
          .map(card => card.dataset.topLevelKey || '')
          .filter(Boolean)
        if (!statOrder.length) return
        const rest = dashboardLayout.value.topLevelCardOrder.filter(k => !statOrder.includes(k))
        const nextLayout = { ...dashboardLayout.value, topLevelCardOrder: [...statOrder, ...rest] }
        await saveDashboardLayout(nextLayout, '首页卡片顺序保存失败，已恢复服务器顺序')
        void nextTick(setupDashboardSortables)
      },
    }))
  }

  // 2. Current learning list
  const learningList = root.querySelector<HTMLElement>('.current-learning-list')
  if (learningList) {
    dashboardSortables.push(createUnifiedSortable(learningList, {
      draggable: '.current-learning-item',
      onEnd: async event => {
        if (event.oldIndex == null || event.newIndex == null || event.oldIndex === event.newIndex) return
        const visibleOrder = [...learningList.querySelectorAll<HTMLElement>(':scope > [data-direction-id]')]
          .map(card => Number(card.dataset.directionId))
          .filter(id => Number.isFinite(id))
        if (!visibleOrder.length) return
        const tail = dashboardLayout.value.learningOrder.filter(id => !visibleOrder.includes(id))
        const nextLayout = { ...dashboardLayout.value, learningOrder: [...visibleOrder, ...tail] }
        await saveDashboardLayout(nextLayout, '学习安排顺序保存失败，已恢复服务器顺序')
        void nextTick(setupDashboardSortables)
      },
    }))
  }

  // 3. Todo sections (TODAY / UPCOMING / PENDING)
  const todoCard = root.querySelector<HTMLElement>('.todo-card')
  if (todoCard) {
    dashboardSortables.push(createUnifiedSortable(todoCard, {
      draggable: '.todo-sortable-section',
      filter: '.todo-row, .completed-todos, .section-heading, .todo-more-row',
      onEnd: async event => {
        if (event.oldIndex == null || event.newIndex == null || event.oldIndex === event.newIndex) return
        const order = [...todoCard.querySelectorAll<HTMLElement>(':scope > .todo-sortable-section')]
          .map(section => section.dataset.sectionKey || '')
          .filter(Boolean)
        if (!order.length) return
        const nextLayout = { ...dashboardLayout.value, todoSectionOrder: order }
        await saveDashboardLayout(nextLayout, '待办区块顺序保存失败，已恢复服务器顺序')
        void nextTick(setupDashboardSortables)
      },
    }))
  }

  // 4. Todo items within each section
  root.querySelectorAll<HTMLElement>('.todo-section[data-section-key] > .todo-list').forEach(list => {
    const section = list.closest<HTMLElement>('.todo-section')?.dataset.sectionKey as TodoSectionKey | undefined
    if (!section) return
    dashboardSortables.push(createUnifiedSortable(list, {
      draggable: '.todo-row',
      onEnd: async event => {
        const dragged = event.item as HTMLElement | null
        if (!dragged) return
        const rows = [...list.querySelectorAll<HTMLElement>(':scope > .todo-row')]
        const todoId = Number(dragged.dataset.todoId)
        const sortOrder = rows.indexOf(dragged)
        if (!Number.isFinite(todoId) || sortOrder < 0) return
        if (event.oldIndex != null && event.newIndex != null && event.oldIndex === event.newIndex && sortOrder === event.oldIndex) return
        try {
          const visibleIds = new Set(rows.map(row => Number(row.dataset.todoId)))
          const sectionItems = todoItems.value.filter(item => item.section === section)
          const slots = sectionItems.flatMap((item, index) => visibleIds.has(item.id) ? [index] : [])
          await api.patch('/todos/' + todoId + '/move', { sortOrder: slots[sortOrder] ?? sortOrder })
          await load()
        } catch (error: any) {
          try { await load() } catch { /* 保留原有错误提示 */ }
          ElMessage.error(getErrorMessage(error, '待办顺序保存失败，已恢复服务器顺序'))
        }
      },
    }))
  })
}

function openAllTodos() { allTodoDialog.value = true }

async function saveDashboardLayout(nextLayout: DashboardLayout, failureMessage: string) {
  dashboardLayout.value = nextLayout
  try {
    const { data: saved } = await api.put<DashboardLayout>('/dashboard/layout', nextLayout)
    dashboardLayout.value = {
      ...saved,
      topLevelCardOrder: saved.topLevelCardOrder || DEFAULT_TOP_LEVEL_CARD_ORDER,
    }
  } catch (error: any) {
    try { await load() } catch { /* 保留保存失败的提示 */ }
    ElMessage.error(getErrorMessage(error, failureMessage))
  }
}

async function loadTodos() { const response = await api.get('/todos'); todoItems.value = response.data; void nextTick(setupDashboardSortables) }
async function load() {
  loading.value = true
  try {
    const [dashboardResponse, directionResponse, planResponse, todoResponse, layoutResponse] = await Promise.all([api.get('/dashboard', { params: { includeDetails: false } }), api.get('/study-directions'), api.get('/study-plans'), api.get('/todos'), api.get('/dashboard/layout')])
    data.value = dashboardResponse.data; directions.value = directionResponse.data; plans.value = planResponse.data; todoItems.value = todoResponse.data
      dashboardLayout.value = { ...layoutResponse.data, topLevelCardOrder: layoutResponse.data.topLevelCardOrder }
  } catch { ElMessage.error('仪表盘加载失败，请稍后重试') } finally { loading.value = false; void nextTick(setupDashboardSortables) }
}

function isOverdueTodo(todo: TodoItem) {
  return todo.section === 'TODAY' && !todo.completed && todo.repeatRule === 'NONE' && Boolean(todo.dueDate) && String(todo.dueDate) < businessDateString()
}

function scheduleModeFor(item?: TodoItem): TodoScheduleMode {
  if (!item?.dueDate) return 'PENDING'
  if (item.section === 'TODAY') return 'TODAY'
  return item.dueDate === businessDateString() ? 'TODAY' : 'DATE'
}

function scheduleModeChanged(value: TodoScheduleMode) {
  scheduleMode.value = value
  const today = businessDateString()
  if (value === 'TODAY') {
    const keepAnchor = Boolean(editingTodoId.value && editingTodoAnchorDate.value && editingTodoAnchorDate.value < today && todoForm.value.repeatRule !== 'NONE')
    todoForm.value.dueDate = keepAnchor ? editingTodoAnchorDate.value : today
  } else if (value === 'DATE') {
    if (!todoForm.value.dueDate || todoForm.value.dueDate === today) {
      todoForm.value.dueDate = addDaysToYmd(today, 1)
    }
  } else {
    todoForm.value.dueDate = ''
    todoForm.value.dueTime = ''
    todoForm.value.repeatRule = 'NONE'
    todoForm.value.repeatInterval = 1
    todoForm.value.repeatUnit = 'NONE'
  }
}

function pickQuickDate(kind: 'TODAY' | 'TOMORROW' | 'AFTER_TOMORROW' | 'NEXT_MONDAY') {
  const today = businessDateString()
  if (kind === 'TODAY') todoForm.value.dueDate = today
  else if (kind === 'TOMORROW') todoForm.value.dueDate = addDaysToYmd(today, 1)
  else if (kind === 'AFTER_TOMORROW') todoForm.value.dueDate = addDaysToYmd(today, 2)
  else todoForm.value.dueDate = nextMondayYmd(today)
}

function isQuickDateActive(kind: 'TODAY' | 'TOMORROW' | 'AFTER_TOMORROW' | 'NEXT_MONDAY') {
  const today = businessDateString()
  const target = kind === 'TODAY' ? today : kind === 'TOMORROW' ? addDaysToYmd(today, 1) : kind === 'AFTER_TOMORROW' ? addDaysToYmd(today, 2) : nextMondayYmd(today)
  return todoForm.value.dueDate === target
}

function resetTodoForm() {
  editingTodoId.value = null
  editingTodoAnchorDate.value = ''
  scheduleMode.value = 'TODAY'
  todoForm.value = { title: '', dueDate: businessDateString(), dueTime: '', repeatRule: 'NONE', repeatInterval: 1, repeatUnit: 'NONE' }
}

function openTodoDialog(todo?: TodoItem) {
  if (todo) {
    const item = todo as TodoItem & Record<string, any>
    editingTodoId.value = Number(item.id)
    editingTodoAnchorDate.value = item.dueDate || ''
    todoForm.value = {
      title: item.title || '',
      dueDate: item.dueDate || '',
      dueTime: item.dueTime || '',
      repeatRule: item.repeatRule || 'NONE',
      repeatInterval: Number(item.repeatInterval) || 1,
      repeatUnit: item.repeatUnit && item.repeatUnit !== 'NONE' ? item.repeatUnit : 'NONE',
    }
    scheduleMode.value = scheduleModeFor(item)
  } else {
    resetTodoForm()
    }
  todoDialog.value = true
}

const repeatAnchorNote = computed(() => {
  const today = businessDateString()
  if (editingTodoId.value && editingTodoAnchorDate.value && editingTodoAnchorDate.value < today && scheduleMode.value === 'TODAY' && todoForm.value.repeatRule !== 'NONE') {
    return `起始于 ${editingTodoAnchorDate.value}`
  }
  return ''
})

const todoProjection = computed(() => {
  const today = businessDateString()
  if (scheduleMode.value === 'PENDING') {
    return { tag: '待推进', detail: '不设固定日期，随时可一键排入今天' }
  }
  const effectiveDate = scheduleMode.value === 'TODAY'
    ? (editingTodoId.value && editingTodoAnchorDate.value && editingTodoAnchorDate.value < today && todoForm.value.repeatRule !== 'NONE' ? editingTodoAnchorDate.value : today)
    : (todoForm.value.dueDate || addDaysToYmd(today, 1))
  const rule = todoForm.value.repeatRule
  const unit = rule === 'DAILY' ? 'DAY' : rule === 'WEEKLY' ? 'WEEK' : rule === 'MONTHLY' ? 'MONTH' : rule === 'CUSTOM' ? (todoForm.value.repeatUnit === 'NONE' ? 'WEEK' : todoForm.value.repeatUnit) : 'NONE'
  const interval = rule === 'CUSTOM' ? Math.max(1, Number(todoForm.value.repeatInterval) || 1) : 1
  const unitLabels: Record<string, string> = { DAY: '天', WEEK: '周', MONTH: '个月', YEAR: '年' }
  const repeatText = unit === 'NONE' ? '仅此一次' : (interval === 1 ? ({ DAY: '每天', WEEK: '每周', MONTH: '每月', YEAR: '每年' }[unit] + '重复') : `每 ${interval} ${unitLabels[unit]}重复`)

  let section = 'TODAY'
  let occ = effectiveDate
  if (unit === 'NONE') {
    section = effectiveDate > today ? 'UPCOMING' : 'TODAY'
  } else if (effectiveDate > today) {
    section = 'UPCOMING'
  } else {
    let cur = effectiveDate
    const anchorDay = parseYmd(effectiveDate).getDate()
    const step = (src: string) => {
      const d = parseYmd(src)
      if (unit === 'DAY') d.setDate(d.getDate() + interval)
      else if (unit === 'WEEK') d.setDate(d.getDate() + 7 * interval)
      else if (unit === 'MONTH') {
        const tm = d.getMonth() + interval
        const ty = d.getFullYear() + Math.floor(tm / 12)
        const m = ((tm % 12) + 12) % 12
        const maxD = new Date(ty, m + 1, 0).getDate()
        return formatYmd(new Date(ty, m, Math.min(anchorDay, maxD)))
      } else if (unit === 'YEAR') {
        const ty = d.getFullYear() + interval
        const m = d.getMonth()
        const maxD = new Date(ty, m + 1, 0).getDate()
        return formatYmd(new Date(ty, m, Math.min(anchorDay, maxD)))
      }
      return formatYmd(d)
    }
    let next = cur
    let guard = 0
    while (next <= today && guard < 2000) {
      cur = next
      next = step(cur)
      guard++
    }
    if (cur === today) {
      section = 'TODAY'
      occ = today
    } else {
      section = 'UPCOMING'
      occ = next
    }
  }
  const tag = section === 'TODAY' ? '今天' : '接下来'
  const parts = [`${shortRelativeDate(occ)} (${weekdayLabel(occ)})`]
  if (todoForm.value.dueTime) parts.push(todoForm.value.dueTime)
  parts.push(repeatText)
  return { tag, detail: parts.join(' · ') }
})


function todoMeta(todo: TodoItem) {
  const item = todo as TodoItem & Record<string, any>
  const rule = item.repeatRule || 'NONE'
  if (rule === 'NONE') return ''
  if (rule === 'CUSTOM') {
    const unitLabels: Record<string, string> = { DAY: '天', WEEK: '周', MONTH: '个月', YEAR: '年' }
    const unit = unitLabels[item.repeatUnit] || ''
    return unit ? '每 ' + (Number(item.repeatInterval) || 1) + ' ' + unit : ''
  }
  const labels: Record<string, string> = {
    DAILY: '每天',
    WEEK: '每周',
    WEEKLY: '每周',
    MONTH: '每月',
    MONTHLY: '每月',
    QUARTER: '每季度',
    YEAR: '每年',
    YEARLY: '每年',
  }
  return labels[rule] || ''
}

async function schedulePendingToToday(todo: TodoItem) {
  try {
    await api.put('/todos/' + todo.id, {
      title: todo.title,
      dueDate: businessDateString(),
      dueTime: todo.dueTime || null,
      repeatRule: 'NONE',
      repeatInterval: 1,
      repeatUnit: 'NONE',
    })
    await loadTodos()
    ElMessage.success('已排入「今天」')
  } catch (error: any) {
    ElMessage.error(getErrorMessage(error, '排期失败，请稍后重试'))
  }
}

async function saveTodo() {
  if (!todoForm.value.title.trim()) {
    ElMessage.warning('请输入事项内容')
    return
  }
  if (scheduleMode.value === 'DATE' && !todoForm.value.dueDate) {
    ElMessage.warning('请选择执行日期；如果暂不安排，请切换到「待推进」')
    return
  }
  const isPending = scheduleMode.value === 'PENDING'
  const today = businessDateString()
  const effectiveDueDate = isPending
    ? null
    : (scheduleMode.value === 'TODAY'
      ? (editingTodoId.value && editingTodoAnchorDate.value && editingTodoAnchorDate.value < today && todoForm.value.repeatRule !== 'NONE' ? editingTodoAnchorDate.value : today)
      : (todoForm.value.dueDate || null))

  if (!isPending && todoForm.value.repeatRule === 'CUSTOM' && (!effectiveDueDate || todoForm.value.repeatUnit === 'NONE')) {
    ElMessage.warning('自定义重复事项需要填写开始日期和时间单位')
    return
  }
  const payload = {
    title: todoForm.value.title.trim(),
    dueDate: effectiveDueDate,
    dueTime: isPending ? null : (todoForm.value.dueTime || null),
    repeatRule: isPending ? 'NONE' : todoForm.value.repeatRule,
    repeatInterval: isPending ? 1 : (todoForm.value.repeatRule === 'CUSTOM' ? Math.max(1, Number(todoForm.value.repeatInterval) || 1) : 1),
    repeatUnit: isPending ? 'NONE' : (todoForm.value.repeatRule === 'CUSTOM' ? todoForm.value.repeatUnit : 'NONE'),
  }
  const wasEditing = isEditingTodo.value
  todoSaving.value = true
  try {
    if (editingTodoId.value) await api.put('/todos/' + editingTodoId.value, payload)
    else await api.post('/todos', payload)
    todoDialog.value = false
    await loadTodos()
    ElMessage.success(wasEditing ? '事项已保存' : '事项已添加')
    resetTodoForm()
  } catch (error: any) {
    ElMessage.error(getErrorMessage(error, wasEditing ? '事项保存失败，请稍后重试' : '事项添加失败，请稍后重试'))
  } finally {
    todoSaving.value = false
  }
}

async function deleteEditingTodo() {
  if (!editingTodoId.value) return
  const target = todoItems.value.find(item => item.id === editingTodoId.value)
  if (!target) return
  try {
    await confirmDelete('删除事项', `确定删除「${target.title}」吗？`)
    await api.delete(`/todos/${target.id}`)
    todoDialog.value = false
    await loadTodos()
    ElMessage.success('事项已删除')
  } catch (error: any) {
    if (!isConfirmCancelled(error)) ElMessage.error('事项删除失败，请稍后重试')
  }
}

async function toggleTodo(todo: TodoItem) {
  try { await api.patch('/todos/' + todo.id + '/completion', { completed: !todo.completed }); await loadTodos(); ElMessage.success(todo.completed ? '事项已恢复' : '事项已完成') } catch (error: any) { ElMessage.error(getErrorMessage(error, '事项状态更新失败，请稍后重试')) }
}
async function removeTodo(todo: TodoItem) {
  try {
    await confirmDelete('删除事项', `确定删除「${todo.title}」吗？`)
    await api.delete(`/todos/${todo.id}`); await loadTodos(); ElMessage.success('事项已删除')
  } catch (error: any) { if (!isConfirmCancelled(error)) ElMessage.error('事项删除失败，请稍后重试') }
}
function studyStatusLabel(status: DirectionSummary['status']) { return status === 'IN_PROGRESS' ? '学习中' : status === 'COMPLETED' ? '已完成' : '未开始' }
function repeatRuleChanged(value: TodoRepeatRule) {
  todoForm.value.repeatRule = value
  if (value === 'CUSTOM' && todoForm.value.repeatUnit === 'NONE') todoForm.value.repeatUnit = 'WEEK'
  if (value !== 'CUSTOM') todoForm.value.repeatUnit = 'NONE'
}
onMounted(load)
onUnmounted(destroyDashboardSortables)
</script>

<template>
  <div v-loading="loading" ref="dashboardRootEl" class="page dashboard-page workspace-page">
    <div class="page-head"><div><h1>仪表盘</h1></div></div>
    <div class="dashboard-top-level-grid">
      <section class="stat-grid dashboard-stat-grid dashboard-top-level-contents">
        <template v-for="statKey in orderedStatCards" :key="statKey">
          <article v-if="statKey === 'stats-learning'" class="stat-card dashboard-stat-card dashboard-top-level-card" data-top-level-key="stats-learning"><span class="stat-label">学习计划</span><strong>{{ planCount }}</strong><small>{{ activePlanCount }} 个进行中</small></article>
          <article v-else-if="statKey === 'stats-applications'" class="stat-card dashboard-stat-card dashboard-top-level-card" data-top-level-key="stats-applications"><span class="stat-label">求职投递</span><strong>{{ data.applications || 0 }}</strong><small>已记录岗位</small></article>
          <article v-else class="stat-card dashboard-stat-card dashboard-top-level-card" data-top-level-key="stats-interview"><span class="stat-label">面试进行中</span><strong>{{ interviewCount }}</strong><small>{{ interviewCount }} 场面试记录</small></article>
        </template>
      </section>

    <div class="dashboard-grid dashboard-primary-grid">
      <div class="dashboard-left-column">
      <section class="card dashboard-primary-card dashboard-top-level-card" data-top-level-key="learning">
        <div class="section-heading"><div><span class="section-kicker">学习安排</span><h2>当前学习</h2></div><el-button text @click="$router.push('/study/plans')">查看全部</el-button></div>
        <div class="current-learning-card"><div v-if="currentLearning.length" class="current-learning-list"><article v-for="summary in currentLearning" :key="summary.direction.id" :data-direction-id="summary.direction.id" class="current-learning-item"><div class="current-learning-heading"><strong>{{ summary.direction.name }}</strong><span :class="['study-summary-status', `is-${summary.status.toLowerCase()}`]">{{ studyStatusLabel(summary.status) }}</span></div><div class="current-learning-plan"><span>{{ summary.focusPlan?.title || '还没有学习计划' }}</span><b>{{ summary.progress }}%</b></div><div class="current-learning-progress" role="progressbar" :aria-valuenow="summary.progress" aria-valuemin="0" aria-valuemax="100"><span :style="{ width: `${summary.progress}%` }"></span></div><small v-if="summary.status === 'COMPLETED'">全部 {{ summary.plans.length }} 个学习计划已完成</small><small v-else-if="!summary.focusPlan">添加一个学习计划，开始行动</small></article></div><div v-else class="dashboard-empty-state"><p>{{ directions.length ? '当前没有未完成的学习方向' : '还没有学习方向' }}</p><button type="button" @click="$router.push('/study/plans')">去创建学习方向</button></div><div v-if="completedLearning.length" class="completed-learning"><button type="button" class="completed-toggle" :aria-expanded="showCompletedLearning" @click="showCompletedLearning = !showCompletedLearning">{{ showCompletedLearning ? '收起' : '查看' }}已完成方向（{{ completedLearning.length }}）</button><div v-if="showCompletedLearning" class="completed-learning-list"><p v-for="summary in completedLearning" :key="summary.direction.id"><span>{{ summary.direction.name }}</span><span>已完成 · {{ summary.plans.length }} 个计划</span></p></div></div></div></section>
        <section class="card dashboard-primary-card pipeline-card"><div class="section-heading"><div><span class="section-kicker">求职概览</span><h2>投递进程</h2></div><el-button text @click="$router.push('/jobs/list')">查看岗位</el-button></div><div class="pipeline-list pipeline-summary-list"><div v-for="item in funnel" :key="item.key" class="pipeline-row"><span><i class="status-dot" :class="item.key" />{{ item.label }}</span><b>{{ item.value }}</b></div><p v-if="!data.applications" class="empty-copy">还没有岗位投递记录</p></div></section>
      </div>

      <div class="dashboard-right-column">
        <section class="card todo-card dashboard-top-level-card" data-top-level-key="todo">
          <div class="section-heading"><div><span class="section-kicker">安排</span><h2>待办与日程</h2></div><div class="todo-heading-actions"><el-button text class="todo-add-button" @click="openTodoDialog()">添加事项</el-button><el-button text @click="openAllTodos">查看全部</el-button></div></div>
          <template v-for="sectionKey in orderedTodoSections" :key="sectionKey">
              <div v-if="sectionKey === 'TODAY'" class="todo-section todo-sortable-section" data-section-key="TODAY"><div class="todo-section-heading"><strong>今天</strong><span>{{ todayTodos.length }} 项安排</span></div><div v-if="todayTodos.length" class="todo-list"><div v-for="todo in todayTodos" :key="todo.id" :data-todo-id="todo.id" :class="['todo-row', { 'is-completed': todo.completed }]"><button class="todo-check" type="button" :aria-label="todo.completed ? `标记${todo.title}为未完成` : `完成${todo.title}`" @click="toggleTodo(todo)"><el-icon v-if="todo.completed"><Check /></el-icon></button><div class="todo-copy" @click="openTodoDialog(todo)"><strong>{{ todo.title }}</strong><div v-if="todo.dueTime || todo.repeatLabel || todoMeta(todo) || isOverdueTodo(todo)" class="todo-row-pills"><span v-if="isOverdueTodo(todo)" class="todo-pill is-overdue">已逾期 ({{ shortRelativeDate(todo.dueDate) }})</span><span v-if="todo.dueTime" class="todo-pill">{{ todo.dueTime }}</span><span v-if="todo.repeatLabel || todoMeta(todo)" class="todo-pill is-repeat">{{ todo.repeatLabel || todoMeta(todo) }}</span></div></div><div class="todo-actions"><button class="todo-action" type="button" aria-label="编辑事项" @click="openTodoDialog(todo)"><el-icon><PencilIcon /></el-icon></button><button class="todo-action" type="button" aria-label="删除事项" @click="removeTodo(todo)"><el-icon><Delete /></el-icon></button></div></div></div><p v-else class="todo-empty">今天还没有安排</p></div>
              <div v-else-if="sectionKey === 'UPCOMING'" class="todo-section todo-sortable-section" data-section-key="UPCOMING"><div class="todo-section-heading"><strong>接下来</strong><span>已排期的未来事项</span></div><div v-if="upcomingTodos.length" class="todo-list todo-upcoming-list"><div v-for="todo in upcomingTodos" :key="todo.id" :data-todo-id="todo.id" class="todo-row todo-upcoming-row"><time class="todo-upcoming-time"><span>{{ formatDate(todo.occurrenceDate) }}</span><small>{{ todo.dueTime || '未设置时间' }}</small></time><div class="todo-copy" @click="openTodoDialog(todo)"><strong>{{ todo.title }}</strong><small v-if="todo.repeatDetail || todo.repeatLabel">{{ todo.repeatDetail || todo.repeatLabel }}</small></div><div class="todo-actions"><button class="todo-action" type="button" aria-label="编辑事项" @click="openTodoDialog(todo)"><el-icon><PencilIcon /></el-icon></button><button class="todo-action" type="button" aria-label="删除事项" @click="removeTodo(todo)"><el-icon><Delete /></el-icon></button></div></div></div><p v-else class="todo-empty">暂时没有已排期的事项</p></div>
              <div v-else class="todo-section todo-sortable-section" data-section-key="PENDING"><div class="todo-section-heading"><strong>待推进</strong><span>尚未排期的待办事项</span></div><div v-if="visiblePendingTodos.length" class="todo-list"><div v-for="todo in visiblePendingTodos" :key="todo.id" :data-todo-id="todo.id" :class="['todo-row', { 'is-completed': todo.completed }]"><button class="todo-check" type="button" :aria-label="todo.completed ? `标记${todo.title}为未完成` : `完成${todo.title}`" @click="toggleTodo(todo)"><el-icon v-if="todo.completed"><Check /></el-icon></button><div class="todo-copy" @click="openTodoDialog(todo)"><strong>{{ todo.title }}</strong></div><div class="todo-actions"><button class="todo-quick-today-btn" type="button" @click="schedulePendingToToday(todo)">排到今天</button><button class="todo-action" type="button" aria-label="编辑事项" @click="openTodoDialog(todo)"><el-icon><PencilIcon /></el-icon></button><button class="todo-action" type="button" aria-label="删除事项" @click="removeTodo(todo)"><el-icon><Delete /></el-icon></button></div></div></div><p v-else class="todo-empty">还没有待推进事项</p><div v-if="remainingPendingCount" class="todo-more-row"><button type="button" @click="openAllTodos">还有 {{ remainingPendingCount }} 项待推进 <span>查看全部</span></button></div></div>
            </template>
          <div v-if="completedTodos.length" class="completed-todos"><button class="completed-toggle" type="button" :aria-expanded="showCompletedTodos" @click="showCompletedTodos = !showCompletedTodos">{{ showCompletedTodos ? '收起' : '查看' }}已完成（{{ completedTodos.length }}）</button><div v-if="showCompletedTodos" class="todo-list"><div v-for="todo in completedTodos" :key="todo.id" class="todo-row is-completed"><button class="todo-check" type="button" :aria-label="`标记${todo.title}为未完成`" @click="toggleTodo(todo)"><el-icon><Check /></el-icon></button><div class="todo-copy"><strong>{{ todo.title }}</strong></div><div class="todo-actions"><button class="todo-action" type="button" aria-label="编辑事项" @click="openTodoDialog(todo)"><el-icon><PencilIcon /></el-icon></button><button class="todo-action" type="button" aria-label="删除事项" @click="removeTodo(todo)"><el-icon><Delete /></el-icon></button></div></div></div></div>
          </section>

    
    </div>
  </div>


      </div>

      <el-dialog v-model="todoDialog" :title="isEditingTodo ? '编辑事项' : '添加事项'" width="500px" class="todo-redesign-dialog" @closed="resetTodoForm">
      <div class="todo-modal-body">
        <div class="todo-field-block">
          <label class="todo-field-label">
            <span>事项内容</span>
            <small>{{ todoForm.title.length }} / 200</small>
          </label>
          <input
            v-model="todoForm.title"
            class="todo-title-input"
            type="text"
            maxlength="200"
            placeholder="例如：完成组会 PPT、晚间复盘面试题"
            @keyup.enter="saveTodo"
          />
        </div>

        <div class="todo-field-block">
          <span class="todo-field-label"><span>安排方式</span></span>
          <div class="todo-mode-segmented" role="tablist" aria-label="安排方式">
            <button type="button" class="todo-mode-option" :class="{ active: scheduleMode === 'TODAY' }" @click="scheduleModeChanged('TODAY')">今天</button>
            <button type="button" class="todo-mode-option" :class="{ active: scheduleMode === 'DATE' }" @click="scheduleModeChanged('DATE')">指定日期</button>
            <button type="button" class="todo-mode-option" :class="{ active: scheduleMode === 'PENDING' }" @click="scheduleModeChanged('PENDING')">待推进</button>
          </div>
        </div>

        <div v-if="scheduleMode === 'PENDING'" class="todo-pending-note">
          不设固定日期，将放入「待推进」清单中随时查看，之后可一键排期到今天或指定日期。
        </div>

        <div v-else class="todo-schedule-panel">
          <div v-if="scheduleMode === 'DATE'" class="todo-field-block">
            <span class="todo-field-label">
              <span>{{ todoForm.repeatRule === 'NONE' ? '执行日期' : '起始日期' }}</span>
              <small>必选</small>
            </span>
            <div class="todo-quick-date-row">
              <button type="button" class="todo-date-chip" :class="{ active: isQuickDateActive('TOMORROW') }" @click="pickQuickDate('TOMORROW')">明天</button>
              <button type="button" class="todo-date-chip" :class="{ active: isQuickDateActive('AFTER_TOMORROW') }" @click="pickQuickDate('AFTER_TOMORROW')">后天</button>
              <button type="button" class="todo-date-chip" :class="{ active: isQuickDateActive('NEXT_MONDAY') }" @click="pickQuickDate('NEXT_MONDAY')">下周一</button>
              <button type="button" class="todo-date-chip" :class="{ active: isQuickDateActive('TODAY') }" @click="pickQuickDate('TODAY')">今天</button>
            </div>
          </div>

          <div class="todo-datetime-grid" :class="{ 'time-only': scheduleMode !== 'DATE' }">
            <div v-if="scheduleMode === 'DATE'" class="todo-field-block">
              <el-date-picker
          v-model="todoForm.dueDate"
          type="date"
          value-format="YYYY-MM-DD"
          format="YYYY-MM-DD"
          placeholder="选择日期"
          :clearable="false"
          class="todo-el-picker"
          popper-class="todo-picker-popper"
        />
            </div>
            <div class="todo-field-block">
              <span v-if="scheduleMode !== 'DATE'" class="todo-field-label">
                <span>具体时间</span>
                <small>可选</small>
              </span>
              <el-time-picker
          v-model="todoForm.dueTime"
          value-format="HH:mm"
          format="HH:mm"
          placeholder="选择时间（可选）"
          clearable
          class="todo-el-picker"
          popper-class="todo-picker-popper"
        />
            </div>
          </div>

          <div class="todo-field-block">
            <span class="todo-field-label">
              <span>重复周期</span>
              <small v-if="repeatAnchorNote">{{ repeatAnchorNote }}</small>
            </span>
            <div class="todo-repeat-pills">
              <button type="button" class="todo-repeat-pill" :class="{ active: todoForm.repeatRule === 'NONE' }" @click="repeatRuleChanged('NONE')">不重复</button>
              <button type="button" class="todo-repeat-pill" :class="{ active: todoForm.repeatRule === 'DAILY' }" @click="repeatRuleChanged('DAILY')">每天</button>
              <button type="button" class="todo-repeat-pill" :class="{ active: todoForm.repeatRule === 'WEEKLY' }" @click="repeatRuleChanged('WEEKLY')">每周</button>
              <button type="button" class="todo-repeat-pill" :class="{ active: todoForm.repeatRule === 'MONTHLY' }" @click="repeatRuleChanged('MONTHLY')">每月</button>
              <button type="button" class="todo-repeat-pill" :class="{ active: todoForm.repeatRule === 'CUSTOM' }" @click="repeatRuleChanged('CUSTOM')">自定义</button>
            </div>
          </div>

          <div v-if="isCustomRepeat" class="todo-custom-repeat-row">
            <span>每</span>
            <input v-model.number="todoForm.repeatInterval" type="number" min="1" max="999" />
            <el-select v-model="todoForm.repeatUnit" class="todo-repeat-unit-select" popper-class="todo-picker-popper">
          <el-option label="天" value="DAY" />
          <el-option label="周" value="WEEK" />
          <el-option label="个月" value="MONTH" />
          <el-option label="年" value="YEAR" />
        </el-select>
            <span>重复一次</span>
          </div>
        </div>

        <div class="todo-projection-box">
          <span>保存后归入 <strong>「{{ todoProjection.tag }}」</strong> · {{ todoProjection.detail }}</span>
          <span class="todo-projection-tag">{{ todoProjection.tag }}</span>
        </div>
      </div>

      <template #footer>
        <div class="todo-dialog-footer">
          <button v-if="isEditingTodo" type="button" class="todo-modal-btn danger-ghost" @click="deleteEditingTodo">删除事项</button>
          <div class="todo-dialog-footer-right">
            <button type="button" class="todo-modal-btn" @click="todoDialog = false">取消</button>
            <button type="button" class="todo-modal-btn primary" :disabled="todoSaving" @click="saveTodo">
              {{ todoSaving ? '保存中…' : (isEditingTodo ? '保存修改' : '添加事项') }}
            </button>
          </div>
        </div>
      </template>
    </el-dialog>

<el-dialog v-model="allTodoDialog" title="全部待办与日程" width="680"><div v-if="todoItems.length" class="todo-all-list"><div v-for="todo in todoItems" :key="`${todo.id}-${todo.section}`" :class="['todo-row', { 'is-completed': todo.completed }]"><button class="todo-check" type="button" :aria-label="todo.completed ? `标记${todo.title}为未完成` : `完成${todo.title}`" @click="toggleTodo(todo)"><el-icon v-if="todo.completed"><Check /></el-icon></button><div class="todo-copy"><strong>{{ todo.title }}</strong><small>{{ todo.section === 'TODAY' ? '今天' : todo.section === 'UPCOMING' ? formatDate(todo.occurrenceDate) : '待推进' }}<template v-if="todoMeta(todo)"> · {{ todoMeta(todo) }}</template></small></div><div class="todo-actions"><button class="todo-action" type="button" aria-label="编辑事项" @click="openTodoDialog(todo)"><el-icon><PencilIcon /></el-icon></button><button class="todo-action" type="button" aria-label="删除事项" @click="removeTodo(todo)"><el-icon><Delete /></el-icon></button></div></div></div><p v-else class="todo-empty">还没有事项</p></el-dialog>

  
  </div>
</template>
