<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import type Sortable from 'sortablejs'
import { createUnifiedSortable } from '../utils/unifiedSortable'
import { ElMessage } from 'element-plus'
import { confirmDelete } from '../utils/confirmDialog'
import { api } from '../api/client'
import type { Job, Status } from '../types'
import { boardStageGroups as stageGroups, builtInStatusLabels, recruitmentLabels, type BoardStageKey as StageKey } from '../utils/jobApplications'
import { isConfirmCancelled, notifyApiError } from '../utils/apiError'
import StatusManagerDialog from '../components/StatusManagerDialog.vue'
import EmptyState from '../components/EmptyState.vue'
import { moveBoardOptimistically } from '../utils/board'
import ActionButton from '../components/ActionButton.vue'

const props = defineProps<{ refreshKey?: number; search?: string }>()
const emit = defineEmits<{ changed: [] }>()


const statuses = ref<Status[]>([])
const jobs = ref<Job[]>([])
const loading = ref(true)
const lists = ref<HTMLElement[]>([])
const instances: Sortable[] = []
const statusDialog = ref(false)
const editDialog = ref(false)
const editingJob = ref<number | null>(null)
const previousEditStatus = ref('')
const editForm = reactive<any>({})
const manageStatusValue = '__MANAGE_STATUSES__'
const moveDialog = ref(false)
const moving = ref(false)
const savingEdit = ref(false)
const moveListStatus = ref('')
const pendingMove = ref<{
  job: Job; stage: StageKey; previousStage: StageKey; rollback: () => Job[]
} | null>(null)

const statusMap = computed(() => new Map(statuses.value.map((status) => [status.code, status])))

function statusLabel(code: string) { return builtInStatusLabels[code] || statusMap.value.get(code)?.name || code }
function statusColor(code: string) { return statusMap.value.get(code)?.color || 'var(--accent)' }

function stageForStatus(status?: Status): StageKey {
  if (!status) return 'submitted'
  const code = status.code.toUpperCase()
  const text = `${code} ${status.name}`.toLowerCase()
  if (code === 'FAVORITE' || code === 'WAITING' || /待投|等待|收藏/.test(text)) return 'waiting'
  if (code === 'OFFER' || /录用|已录取|offer/.test(text)) return 'hired'
  if (/INTERVIEW|面试|一面|二面|终面|hr 面|技术面/.test(text)) return 'interviewing'
  return 'submitted'
}

function isStageKey(value?: string): value is StageKey {
  return value === 'waiting' || value === 'submitted' || value === 'interviewing' || value === 'hired'
}
function stageForJob(job: Job): StageKey {
  return isStageKey(job.boardStage) ? job.boardStage : stageForStatus(statusMap.value.get(job.statusCode))
}
function effectiveStatusStage(status: Status): StageKey {
  return isStageKey(status.boardStage) ? status.boardStage : stageForStatus(status)
}
const moveStatuses = computed(() => pendingMove.value
  ? statuses.value.filter((status) => effectiveStatusStage(status) === pendingMove.value?.stage)
  : [])
function matchesSearch(job: Job) {
  const query = (props.search || '').trim().toLocaleLowerCase()
  return !query || `${job.companyName} ${job.companyShortName || ''} ${job.positionName}`.toLocaleLowerCase().includes(query)
}
function grouped(stage: StageKey) {
  return jobs.value
    .filter((job) => stageForJob(job) === stage && matchesSearch(job))
    .sort((left, right) => (left.boardSortOrder ?? Number.MAX_SAFE_INTEGER) - (right.boardSortOrder ?? Number.MAX_SAFE_INTEGER))
}
function countFor(stage: StageKey) { return grouped(stage).length }

function stageLabel(stage: StageKey) { return stageGroups.find((item) => item.key === stage)?.label || stage }

async function load() {
  loading.value = true
  try {
    const [statusResponse, jobResponse] = await Promise.all([
      api.get('/application-statuses'), api.get('/job-applications', { params: { size: 100 } }),
    ])
    statuses.value = statusResponse.data
    jobs.value = jobResponse.data.content
    await nextTick()
    setupSortable()
  } finally { loading.value = false }
}

function setupSortable() {
  instances.splice(0).forEach((instance) => instance.destroy())
  lists.value.forEach((element) => {
    if (!element) return
    instances.push(createUnifiedSortable(element, {
      group: 'jobs', disabled: Boolean(props.search?.trim()), onEnd: updateBoardStage,
    }))
  })
}

async function persistBoardOrder(jobIds: number[]) {
  await api.put('/job-applications/board-order', { jobIds })
}

async function updateBoardStage(event: Sortable.SortableEvent) {
  const id = Number((event.item as HTMLElement).dataset.id)
  const stage = String((event.to as HTMLElement).dataset.stage) as StageKey
  const job = jobs.value.find((item) => item.id === id)
  if (!job || !isStageKey(stage)) return
  const previousStage = stageForJob(job)
  if (pendingMove.value) {
    await nextTick()
    setupSortable()
    return
  }
  if (previousStage === stage) {
    const orderIds = Array.from(event.to.querySelectorAll<HTMLElement>('[data-id]'))
      .map((element) => Number(element.dataset.id))
      .filter((id) => Number.isFinite(id))
    try {
      await persistBoardOrder(orderIds)
      jobs.value = jobs.value.map((item) => {
        const order = orderIds.indexOf(item.id)
        return order >= 0 ? { ...item, boardSortOrder: order } : item
      })
    } catch (error) {
      notifyApiError(error, '看板排序保存失败')
      await load()
    }
    await nextTick()
    setupSortable()
    return
  }
  const move = moveBoardOptimistically(jobs.value, id, stage)
  jobs.value = move.next
  pendingMove.value = { job, stage, previousStage, rollback: move.rollback }
  const legalStatuses = statuses.value.filter((status) => effectiveStatusStage(status) === stage)
  moveListStatus.value = legalStatuses.some((status) => status.code === job.statusCode)
    ? job.statusCode
    : legalStatuses[0]?.code || ''
  moveDialog.value = true
  await nextTick(); setupSortable()
}
function cancelBoardMove() {
  if (pendingMove.value) jobs.value = pendingMove.value.rollback()
  pendingMove.value = null
  moveListStatus.value = ''
  moveDialog.value = false
  nextTick(setupSortable)
}
async function confirmBoardMove() {
  if (moving.value) return
  const pending = pendingMove.value
  if (!pending || !moveListStatus.value) return ElMessage.warning('请选择列表视图中的进度')
  moving.value = true
  try {
    const response = await api.patch(`/job-applications/${pending.job.id}/status`, {
      statusCode: moveListStatus.value, boardStage: pending.stage, version: pending.job.version,
    })
    jobs.value = jobs.value.map((item) => item.id === pending.job.id ? response.data : item)
    const selectedStatus = statuses.value.find((status) => status.code === moveListStatus.value)
    ElMessage.success(`已移动到「${stageLabel(pending.stage)}」，列表进度为「${selectedStatus?.name || moveListStatus.value}」`)
    pendingMove.value = null; moveListStatus.value = ''; moveDialog.value = false
    emit('changed')
  } catch (error) {
    jobs.value = pending.rollback(); pendingMove.value = null; moveListStatus.value = ''; moveDialog.value = false
    await nextTick(); setupSortable(); notifyApiError(error, '状态更新失败，已恢复原位置')
  } finally {
    moving.value = false
  }
}

function clearEditForm() {
  Object.keys(editForm).forEach((key) => delete editForm[key])
}
function openEdit(job: Job) {
  clearEditForm()
  editingJob.value = job.id
  previousEditStatus.value = job.statusCode
  Object.assign(editForm, {
    companyName: job.companyName, companyShortName: job.companyShortName || '', positionName: job.positionName,
    recruitmentType: job.recruitmentType, statusCode: job.statusCode, priority: job.priority || 'MEDIUM',
    location: job.location || '', appliedDate: job.appliedDate || '', followUpDate: job.followUpDate || '',
    deadline: job.deadline || '', jdText: job.jdText || '', jdUrl: job.jdUrl || '', boardStage: job.boardStage,
    salaryRange: job.salaryRange || '', channel: job.channel || '', resumeVersion: job.resumeVersion || '',
    contactName: job.contactName || '', contactDetails: job.contactDetails || '', notes: job.notes || '', version: job.version,
  })
  editDialog.value = true
}
function onEditStatusChange(value: string) {
  if (value !== manageStatusValue) {
    previousEditStatus.value = value
    return
  }
  editForm.statusCode = previousEditStatus.value
  openStatusManager()
}

async function saveEdit() {
  if (savingEdit.value) return
  const jobId = editingJob.value
  if (jobId === null) return
  if (!editForm.companyName || !editForm.positionName) return ElMessage.warning('请填写公司和岗位名称')
  savingEdit.value = true
  try {
    const response = await api.put('/job-applications/' + jobId, editForm)
    jobs.value = jobs.value.map((job) => job.id === jobId ? response.data : job)
    editDialog.value = false
    ElMessage.success('岗位信息已保存')
    emit('changed')
  } catch (error) { notifyApiError(error, '保存失败，请稍后重试') }
  finally { savingEdit.value = false }
}

async function removeJob(job: Job) {
  try {
    await confirmDelete('删除岗位', `确定删除「${job.companyName} · ${job.positionName}」吗？`)
    await api.delete(`/job-applications/${job.id}`)
    jobs.value = jobs.value.filter((item) => item.id !== job.id)
    await nextTick()
    setupSortable()
    ElMessage.success('岗位已删除')
    emit('changed')
  } catch (error: any) {
    if (!isConfirmCancelled(error)) notifyApiError(error, '删除失败，请稍后重试')
  }
}

function openStatusManager() { statusDialog.value = true }

watch(() => props.search, () => nextTick(setupSortable))
onMounted(load)
watch(() => props.refreshKey, (value, previous) => { if (value !== previous) load() })
onUnmounted(() => { instances.forEach((instance) => instance.destroy()) })
</script>

<template>
  <div v-loading="loading" class="board-page board-page-embedded">
    <div class="embedded-board-heading"><div><h2>投递看板</h2><p>{{ props.search?.trim() ? '清除搜索后可拖动排序；看板状态与列表进度分别管理。' : '拖动卡片调整看板状态，列表进度可独立管理。' }}</p></div><el-button @click="openStatusManager">管理进度</el-button></div>
    <section class="board-grid" role="region" aria-label="岗位阶段看板" tabindex="0">
      <article v-for="(stage, index) in stageGroups" :key="stage.key" class="board-column">
        <header><span><i class="status-dot" :style="{ background: stage.color }" />{{ stage.label }}</span><b>{{ countFor(stage.key) }}</b></header>
        <p class="board-column-hint">{{ stage.hint }}</p>
        <div :ref="(element) => { if (element) lists[index] = element as HTMLElement }" class="board-list" :data-stage="stage.key">
          <article v-for="job in grouped(stage.key)" :key="job.id" class="job-card" :data-id="job.id">
            <div class="job-card-head"><div><span class="job-company">{{ job.companyShortName || job.companyName }}</span><h3>{{ job.positionName }}</h3></div><span class="job-type">{{ recruitmentLabels[job.recruitmentType] || job.recruitmentType }}</span></div>
            <div class="job-status-line"><span class="status-pill" :data-status="job.statusCode"><i :style="{ background: statusColor(job.statusCode) }" />{{ statusLabel(job.statusCode) }}</span><span v-if="job.location" class="job-location">{{ job.location }}</span></div>
            <div class="job-card-links"><span v-if="job.jdUrl">岗位链接</span><span v-if="job.jdText">JD</span></div>
            <footer><span v-if="job.followUpDate" class="job-follow-up">跟进 {{ job.followUpDate }}</span><span class="action-group"><ActionButton compact kind="edit" @click.stop="openEdit(job)" /><ActionButton compact kind="delete" @click.stop="removeJob(job)" /></span></footer>
          </article>
          <EmptyState v-if="!grouped(stage.key).length" variant="compact" class="board-empty" title="拖动岗位到这里" />
        </div>
      </article>
    </section>

    <StatusManagerDialog v-model="statusDialog" v-model:statuses="statuses" @changed="emit('changed')" @reload="load" />

    <el-dialog v-model="moveDialog" title="更新列表进度" width="440" :close-on-click-modal="false" :close-on-press-escape="false" @closed="pendingMove && cancelBoardMove()">
      <p class="dialog-hint">岗位已移动到「{{ pendingMove ? stageLabel(pendingMove.stage) : '' }}」。看板状态与列表进度独立，请重新选择列表视图中的进度。</p>
      <el-form label-position="top"><el-form-item label="列表视图进度"><el-select v-model="moveListStatus" style="width:100%" placeholder="请选择列表进度"><el-option v-for="status in moveStatuses" :key="status.code" :label="statusLabel(status.code)" :value="status.code" /></el-select></el-form-item></el-form>
      <template #footer><el-button :disabled="moving" @click="cancelBoardMove">取消移动</el-button><el-button type="primary" :loading="moving" @click="confirmBoardMove">确认更新</el-button></template>
    </el-dialog>

    <el-dialog v-model="editDialog" title="编辑岗位投递" width="720">
      <el-form :model="editForm" label-position="top"><div class="form-two-col"><el-form-item label="公司名称" required><el-input v-model="editForm.companyName" /></el-form-item><el-form-item label="岗位名称" required><el-input v-model="editForm.positionName" /></el-form-item><el-form-item label="招聘类型"><el-select v-model="editForm.recruitmentType" style="width:100%"><el-option v-for="(label, code) in recruitmentLabels" :key="code" :label="label" :value="code" /><el-option label="校招 / 实习" value="CAMPUS" /></el-select></el-form-item><el-form-item label="当前进度"><el-select v-model="editForm.statusCode" style="width:100%" @change="onEditStatusChange"><el-option v-for="status in statuses" :key="status.code" :label="statusLabel(status.code)" :value="status.code" /><el-option key="manage-status" value="__MANAGE_STATUSES__" label="⚙ 管理进度" /></el-select></el-form-item><el-form-item label="工作地点"><el-input v-model="editForm.location" /></el-form-item><el-form-item label="跟进日期"><el-date-picker v-model="editForm.followUpDate" value-format="YYYY-MM-DD" style="width:100%" /></el-form-item></div><el-form-item label="岗位链接"><el-input v-model="editForm.jdUrl" /></el-form-item><el-form-item label="岗位描述 / JD"><el-input v-model="editForm.jdText" type="textarea" :autosize="{ minRows: 6, maxRows: 14 }" /></el-form-item></el-form>
      <template #footer><el-button :disabled="savingEdit" @click="editDialog = false">取消</el-button><el-button type="primary" :loading="savingEdit" @click="saveEdit">保存岗位</el-button></template>
    </el-dialog>
  </div>
</template>
