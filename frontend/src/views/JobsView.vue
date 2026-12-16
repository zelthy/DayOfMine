<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { confirmDelete } from '../utils/confirmDialog'
import { api } from '../api/client'
import type { Job, Status } from '../types'
import { builtInStatusLabels, recruitmentLabels } from '../utils/jobApplications'
import { businessDateString } from '../utils/businessDate'
import { isConfirmCancelled, notifyApiError } from '../utils/apiError'
import StatusManagerDialog from '../components/StatusManagerDialog.vue'
import BoardView from './BoardView.vue'
import ActionButton from '../components/ActionButton.vue'
import EmptyState from '../components/EmptyState.vue'

const items = ref<Job[]>([]); const statuses = ref<Status[]>([]); const total = ref(0)
const page = ref(1); const search = ref(''); const loading = ref(false); const saving = ref(false); const dialog = ref(false)
const boardRefreshKey = ref(0)
const viewMode = ref<'list' | 'board'>('list')
const editing = ref<number | null>(null); const form = reactive<any>({})
const statusDialog = ref(false)
const previousStatus = ref(''); const manageStatusValue = '__MANAGE_STATUSES__'
type TableRow = Job & { __jdExpanded?: boolean }
const expandedJdId = ref<number | null>(null)
const displayItems = computed<TableRow[]>(() => items.value.flatMap((item) => {
  const rows: TableRow[] = [item]
  if (expandedJdId.value === item.id) rows.push({ ...item, __jdExpanded: true })
  return rows
}))
function normalizedJobUrl(value?: string) {
  if (!value) return ''
  return /^https?:\/\//i.test(value) ? value : 'https://' + value
}
function jobUrlDomain(value?: string) {
  if (!value) return ''
  try { return new URL(normalizedJobUrl(value)).hostname.replace(/^www\./i, '') }
  catch { return value.replace(/^https?:\/\//i, '').split('/')[0] }
}
function toggleJd(row: Job) {
  expandedJdId.value = expandedJdId.value === row.id ? null : row.id
}
function tableSpanMethod({ row, columnIndex }: any) {
  if (row.__jdExpanded) return columnIndex === 0 ? [1, 6] : [0, 0]
  return [1, 1]
}
function tableRowClassName({ row }: any) {
  return row.__jdExpanded ? 'jd-expanded-row' : ''
}

const statusLabel = computed(() => Object.fromEntries(statuses.value.map(status => [status.code, status.name])))
const activeCount = computed(() => items.value.filter(item => !['OFFER', 'REJECTED', 'WITHDRAWN'].includes(item.statusCode)).length)
const offerCount = computed(() => items.value.filter(item => item.statusCode === 'OFFER').length)
function statusText(code: string) { return builtInStatusLabels[code] || statusLabel.value[code] || code }

function reset() { Object.keys(form).forEach(key => delete form[key]); Object.assign(form, { companyName: '', companyShortName: '', positionName: '', recruitmentType: 'SOCIAL', statusCode: statuses.value[0]?.code || 'WAITING', priority: 'MEDIUM', location: '', appliedDate: '', deadline: '', jdText: '', jdUrl: '',}) }
function open(job?: Job) { reset(); editing.value = job?.id || null; previousStatus.value = job?.statusCode || form.statusCode; if (job) Object.assign(form, job); dialog.value = true }
function handleStatusChange(value: string) { if (value !== manageStatusValue) { previousStatus.value = value; return } form.statusCode = previousStatus.value; openStatusManager() }
async function load() { loading.value = true; try { const [statusResponse, jobsResponse] = await Promise.all([api.get('/application-statuses'), api.get('/job-applications', { params: { search: search.value, page: page.value - 1, size: 20 } })]); statuses.value = statusResponse.data; items.value = jobsResponse.data.content; total.value = jobsResponse.data.totalElements } finally { loading.value = false } }
async function save() {
  if (saving.value) return
  if (!form.companyName || !form.positionName) return ElMessage.warning('请填写公司和岗位名称')
  saving.value = true
  try {
    if (editing.value) await api.put(`/job-applications/${editing.value}`, form); else await api.post('/job-applications', form)
    dialog.value = false; ElMessage.success('岗位已保存'); await load(); boardRefreshKey.value += 1
  } catch { /* The API client already reports the request error. */ }
  finally { saving.value = false }
}
async function remove(id: number) {
  try {
    await confirmDelete('删除岗位', '删除后无法恢复，确定删除这条岗位吗？')
    await api.delete(`/job-applications/${id}`)
    ElMessage.success('岗位已删除'); await load(); boardRefreshKey.value += 1
  } catch (error: any) {
    if (!isConfirmCancelled(error)) notifyApiError(error, '删除失败，请稍后重试')
  }
}
async function exportCsv() {
  try {
    const response = await api.get('/exports/job-applications.csv', { responseType: 'blob' })
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a')
    link.href = url
    link.download = `job-applications-${businessDateString()}.csv`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
    ElMessage.success('数据导出成功')
  } catch {
    // The API client already reports the authenticated request error.
  }
}

function openStatusManager() { statusDialog.value = true }

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="page jobs-list-page workspace-page">
    <div class="page-head"><div><h1>岗位投递</h1></div><div class="page-head-actions"><el-button @click="exportCsv">导出数据</el-button><el-button type="primary" @click="open()">新增投递</el-button></div></div>
    <section class="stat-grid compact-stats"><article class="stat-card"><span class="stat-label">全部岗位</span><strong>{{ total }}</strong></article><article class="stat-card"><span class="stat-label">当前进行中</span><strong>{{ activeCount }}</strong></article><article class="stat-card"><span class="stat-label">录用</span><strong class="success-number">{{ offerCount }}</strong></article></section>
    <div class="jobs-view-toolbar"><div class="view-switch" role="group" aria-label="岗位视图"><button type="button" :aria-pressed="viewMode === 'list'" @click="viewMode = 'list'">列表</button><button type="button" :aria-pressed="viewMode === 'board'" @click="viewMode = 'board'">看板</button></div><div class="toolbar-actions"><el-input v-model="search" clearable placeholder="搜索公司或岗位" aria-label="搜索公司或岗位" class="compact-input" @keyup.enter="page = 1; load()" @clear="page = 1; load()" /><el-button @click="page = 1; load()">查询</el-button></div></div>
    <section v-if="viewMode === 'list'" class="card table-card"><div class="table-toolbar"><div><h2>投递清单</h2><p class="section-description">{{ total }} 个机会 · 持续跟进，及时记录</p></div></div><el-table :data="displayItems" :span-method="tableSpanMethod" :row-class-name="tableRowClassName">
  <el-table-column label="公司 / 岗位" min-width="260">
    <template #default="{ row }">
      <div v-if="row.__jdExpanded" class="job-jd-expanded-cell">
        <div class="job-jd-expanded-head">
          <strong>岗位描述（JD）</strong>
          <button type="button" class="job-jd-collapse" @click.stop="toggleJd(row)">收起</button>
        </div>
        <pre class="job-jd-content">{{ row.jdText }}</pre>
      </div>
      <div v-else class="job-company-cell">
        <strong class="job-company-name">{{ row.companyName }}</strong>
        <span class="job-position-name">{{ row.positionName }}</span>
        <div v-if="row.jdUrl || row.jdText" class="job-meta-actions">
          <a v-if="row.jdUrl" class="job-meta-button" :href="normalizedJobUrl(row.jdUrl)" target="_blank" rel="noopener noreferrer" @click.stop>
            
            <span>岗位链接</span>
            <span class="job-link-domain">{{ jobUrlDomain(row.jdUrl) }}</span>
          </a>
          <button v-if="row.jdText" type="button" class="job-meta-button" @click.stop="toggleJd(row)">
            
            <span>查看 JD</span>
          </button>
        </div>
      </div>
    </template>
  </el-table-column>
  <el-table-column label="阶段" width="140">
    <template #default="{ row }">
      <span class="status-pill" :data-status="row.statusCode"><i :style="{ background: statuses.find(item => item.code === row.statusCode)?.color || 'var(--accent)' }" />{{ statusText(row.statusCode) }}</span>
    </template>
  </el-table-column>
  <el-table-column label="类型" width="120">
    <template #default="{ row }">{{ recruitmentLabels[row.recruitmentType] || row.recruitmentType }}</template>
  </el-table-column>
  <el-table-column prop="location" label="地点" width="110"><template #default="{ row }">{{ row.location || '未填写' }}</template></el-table-column>
  <el-table-column prop="appliedDate" label="投递日期" width="130">
    <template #default="{ row }">{{ row.appliedDate || '—' }}</template>
  </el-table-column>
  <el-table-column label="操作" width="105" fixed="right">
    <template #default="{ row }">
      <div v-if="!row.__jdExpanded" class="action-group">
        <ActionButton compact kind="edit" @click="open(row)" />
        <ActionButton compact kind="delete" @click="remove(row.id)" />
      </div>
    </template>
  </el-table-column>
    <template #empty>
      <EmptyState
        variant="compact"
        title="暂无岗位记录"
        description="还没有匹配的投递机会，点击右上角「新增投递」开始记录。"
      />
    </template>
  </el-table><el-pagination v-model:current-page="page" :total="total" :page-size="20" layout="prev, pager, next, total" @current-change="load" /></section>
    <div v-else id="embedded-board" class="embedded-board-shell"><BoardView :refresh-key="boardRefreshKey" :search="search" @changed="load" /></div>
    <el-dialog v-model="dialog" :title="editing ? '编辑岗位投递' : '新增岗位投递'" width="720"><el-form :model="form" label-position="top"><div class="form-two-col"><el-form-item label="公司名称" required><el-input v-model="form.companyName" placeholder="例如：字节跳动" /></el-form-item><el-form-item label="岗位名称" required><el-input v-model="form.positionName" placeholder="例如：后端开发实习生" /></el-form-item><el-form-item label="招聘类型"><el-select v-model="form.recruitmentType" style="width:100%"><el-option v-for="(label, value) in recruitmentLabels" :key="value" :label="label" :value="value" /></el-select></el-form-item><el-form-item label="当前阶段"><el-select v-model="form.statusCode" style="width:100%" @change="handleStatusChange"><el-option v-for="status in statuses" :key="status.code" :label="statusText(status.code)" :value="status.code" /><el-option key="manage-status" value="__MANAGE_STATUSES__" label="管理进度" /></el-select></el-form-item><el-form-item label="工作地点"><el-input v-model="form.location" placeholder="例如：北京" /></el-form-item><el-form-item label="投递日期"><el-date-picker v-model="form.appliedDate" value-format="YYYY-MM-DD" style="width:100%" /></el-form-item></div><el-form-item label="岗位链接"><el-input v-model="form.jdUrl" placeholder="粘贴岗位链接" /></el-form-item><el-form-item label="岗位描述（JD）"><el-input v-model="form.jdText" type="textarea" :autosize="{ minRows: 6, maxRows: 14 }" placeholder="粘贴岗位职责和任职要求" /></el-form-item></el-form><template #footer><el-button :disabled="saving" @click="dialog = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存岗位</el-button></template></el-dialog>
    <StatusManagerDialog v-model="statusDialog" v-model:statuses="statuses" @changed="boardRefreshKey += 1" @reload="load" />
  </div>
</template>
