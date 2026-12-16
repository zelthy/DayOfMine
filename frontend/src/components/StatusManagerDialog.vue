<script setup lang="ts">
import { nextTick, onUnmounted, ref, watch } from 'vue'
import type Sortable from 'sortablejs'
import { ElMessage } from 'element-plus'
import { api } from '../api/client'
import type { Status } from '../types'
import {
  boardStageGroups,
  builtInStatusLabels,
  saveApplicationStatusOrder,
  type BoardStageKey,
} from '../utils/jobApplications'
import { createUnifiedSortable } from '../utils/unifiedSortable'
import { confirmDelete } from '../utils/confirmDialog'
import { isConfirmCancelled, notifyApiError } from '../utils/apiError'
import ActionButton from './ActionButton.vue'

const props = defineProps<{
  modelValue: boolean
  statuses: Status[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  'update:statuses': [value: Status[]]
  changed: []
  reload: []
}>()

const statusListElement = ref<HTMLElement | null>(null)
let statusInstance: Sortable | null = null
const newStatusName = ref('')
const newStatusColor = ref('#64748b')
const newStatusStage = ref<BoardStageKey>('submitted')
const adding = ref(false)

function statusDisplayName(status: Status) {
  return builtInStatusLabels[status.code] || status.name || status.code
}

function stageDisplayLabel(stageKey: BoardStageKey) {
  return boardStageGroups.find(stage => stage.key === stageKey)?.label || stageKey
}

function closeStatusManager() {
  statusInstance?.destroy()
  statusInstance = null
}

function setupStatusSortable() {
  statusInstance?.destroy()
  if (!statusListElement.value) return
  statusInstance = createUnifiedSortable(statusListElement.value, {
    handle: '.status-drag-handle',
    onEnd: reorderStatuses,
  })
}

async function reorderStatuses(event: Sortable.SortableEvent) {
  if (event.oldIndex == null || event.newIndex == null || event.oldIndex === event.newIndex) return
  const next = [...props.statuses]
  const [moved] = next.splice(event.oldIndex, 1)
  if (!moved) return
  next.splice(event.newIndex, 0, moved)
  emit('update:statuses', next)
  try {
    await saveApplicationStatusOrder(next)
    ElMessage.success('进度顺序已保存')
    emit('changed')
  } catch (error) {
    notifyApiError(error, '顺序保存失败，请重试')
    emit('reload')
    void nextTick(setupStatusSortable)
  }
}

async function addStatus() {
  if (adding.value) return
  const name = newStatusName.value.trim()
  if (!name) return ElMessage.warning('请填写进度名称')
  adding.value = true
  try {
    const response = await api.post<Status>('/application-statuses', {
      code: `CUSTOM_${Date.now()}`,
      name,
      color: newStatusColor.value,
      boardStage: newStatusStage.value,
      sortOrder: props.statuses.length,
    })
    emit('update:statuses', [...props.statuses, response.data])
    newStatusName.value = ''
    newStatusColor.value = '#64748b'
    newStatusStage.value = 'submitted'
    ElMessage.success('进度已新增')
    emit('changed')
    await nextTick(setupStatusSortable)
  } catch (error) {
    notifyApiError(error, '新增进度失败，请稍后重试')
  } finally {
    adding.value = false
  }
}

async function changeStatusBoardStage(status: Status, boardStage: BoardStageKey) {
  const previousStage = status.boardStage
  status.boardStage = boardStage
  try {
    await api.put(`/application-statuses/${status.id}`, {
      code: status.code,
      name: status.name,
      color: status.color,
      boardStage: status.boardStage,
      sortOrder: status.sortOrder,
    })
    ElMessage.success(`${statusDisplayName(status)} 已归入${stageDisplayLabel(boardStage)}`)
    emit('changed')
  } catch (error) {
    status.boardStage = previousStage
    notifyApiError(error, '看板归类保存失败，请重试')
  }
}

async function removeStatus(status: Status) {
  try {
    await confirmDelete(
      '删除进度',
      `删除「${statusDisplayName(status)}」后将检查关联岗位：未使用的进度会永久删除，已使用的进度会停用并保留历史记录。确定继续吗？`
    )
    const response = await api.delete('/application-statuses/' + status.id)
    emit('update:statuses', props.statuses.filter(item => item.id !== status.id))
    ElMessage.success(response.data?.message || '进度已删除')
    emit('changed')
  } catch (error) {
    if (!isConfirmCancelled(error)) {
      notifyApiError(error, '删除进度失败，请先处理该进度下的岗位')
    }
  }
}

watch(
  () => props.modelValue,
  (open) => {
    if (open) void nextTick(setupStatusSortable)
    else closeStatusManager()
  }
)

onUnmounted(closeStatusManager)
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="管理投递进度"
    width="560"
    @update:model-value="(val: boolean) => emit('update:modelValue', val)"
    @closed="closeStatusManager"
  >
    <p class="dialog-hint">拖住左侧把手调整顺序。列表进度与看板状态独立，可为每个列表进度指定所属看板列。</p>
    <div ref="statusListElement" class="status-manager-list">
      <div v-for="status in statuses" :key="status.id" class="status-manager-row">
        <span class="status-drag-handle">⋮⋮</span>
        <i class="status-dot" :style="{ background: status.color || 'var(--accent)' }" />
        <span class="status-manager-name">{{ statusDisplayName(status) }}</span>
        <el-select
          :model-value="status.boardStage || 'submitted'"
          class="status-stage-select"
          size="small"
          @change="(value: BoardStageKey) => changeStatusBoardStage(status, value)"
        >
          <el-option v-for="stage in boardStageGroups" :key="stage.key" :label="stage.label" :value="stage.key" />
        </el-select>
        <span class="status-manager-code">{{ status.code.startsWith('CUSTOM_') ? '自定义' : '默认进度' }}</span>
        <ActionButton kind="delete" @click="removeStatus(status)" />
      </div>
    </div>
    <div class="status-add-row">
      <el-input v-model="newStatusName" placeholder="例如：终面复盘" @keyup.enter="addStatus" />
      <el-select v-model="newStatusStage" class="status-stage-select" size="small">
        <el-option v-for="stage in boardStageGroups" :key="stage.key" :label="`看板：${stage.label}`" :value="stage.key" />
      </el-select>
      <el-color-picker v-model="newStatusColor" />
      <el-button type="primary" :loading="adding" @click="addStatus">新增进度</el-button>
    </div>
  </el-dialog>
</template>
