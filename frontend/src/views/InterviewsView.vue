<template>
  <div class="page interviews-page workspace-page" v-loading="loading">
    <div class="page-head">
      <div>
        <h1>面试记录</h1>
      </div>
      <div class="page-head-actions">
        <el-button type="primary" @click="openRoundDialog()">添加面试</el-button>
      </div>
    </div>

    <section class="interview-shell">
      <header class="shell-head">
        <div>
          <h2>全部岗位面试进度</h2>
          <p>{{ jobGroups.length }} 个岗位 · {{ totalRounds }} 场面试</p>
        </div>
        <div class="shell-actions" v-if="totalRounds">
          <button class="text-btn" type="button" @click="expandAll">展开全部</button>
          <button class="text-btn" type="button" @click="collapseAll">收起全部</button>
        </div>
      </header>

      <div v-if="!loading && !jobGroups.length" class="page-empty app-empty">
        <strong>为下一次面试，做好准备</strong>
        <span>添加一场面试后，在这里记录面试题和复盘。</span>
        <el-button type="primary" @click="openRoundDialog()">添加第一场面试</el-button>
      </div>

      <div v-else class="job-list">
        <article v-for="job in jobGroups" :key="job.id" class="job-block">
          <header class="job-head">
            <div class="job-title-wrap">
              <h3>{{ job.companyName }} · {{ job.positionName }}</h3>
              <p>{{ job.rounds.length }} 场面试 · {{ jobStatus(job) }} · {{ latestSchedule(job) }}</p>
            </div>
            <div class="job-actions">
              <span class="status-pill">{{ jobStatus(job) }}</span>
              <button class="secondary-btn compact" type="button" @click="goJobs">查看岗位 <span aria-hidden="true">→</span></button>
              <button class="secondary-btn compact" type="button" @click="openRoundDialog(job.id)">
                 新增一轮
              </button>
            </div>
          </header>
      <div class="round-list">
            <article v-for="round in job.rounds" :key="round.id" class="round-item">
              <div class="round-summary-row">
                <button class="round-summary" type="button" @click="toggleRound(round)">
                  <span class="round-main">
                    <strong>{{ round.roundName || ('第 ' + (round.roundNumber || 1) + ' 轮') }}</strong>
                    <span class="round-format">{{ round.interviewType || round.format || '面试' }}</span>
                  </span>
                  <span class="round-date">
                    <el-icon><Clock /></el-icon>
                    {{ formatRoundDate(round.scheduledAt) }}
                    <em v-if="round.durationMinutes"> · {{ round.durationMinutes }} 分钟</em>
                  </span>
                  <span class="round-facts">
                    <span>{{ round.questionCount || 0 }} 道面试题</span>
                    <span :class="{ done: round.reviewCompleted }">{{ round.reviewCompleted ? '复盘已完成' : '未复盘' }}</span>
                  </span>
                  <el-icon class="round-chevron" :class="{ open: round.expanded }"><ArrowDown /></el-icon>
                </button>
                <el-dropdown trigger="click" @command="(command: string) => onRoundCommand(command, round)">
                  <button class="icon-btn" type="button" aria-label="更多操作" @click.stop>
                    <el-icon><MoreFilled /></el-icon>
                  </button>
                  <template #dropdown>
                    <el-dropdown-menu>
                      <el-dropdown-item command="edit"><el-icon><Edit /></el-icon>编辑本轮</el-dropdown-item>
                      <el-dropdown-item command="delete" divided><el-icon><Delete /></el-icon>删除本轮</el-dropdown-item>
                    </el-dropdown-menu>
                  </template>
                </el-dropdown>
              </div>

              <div v-if="round.expanded" class="round-detail">
                <section class="detail-panel questions-panel">
                  <header class="detail-head">
                    <div>
                      <p class="panel-kicker">记录</p>
                      <h4>面试题记录 <span>{{ round.questionCount || 0 }}</span></h4>
                    </div>
                    <button class="small-btn" type="button" @click="openQuestionDialog(round)">
                       添加面试题
                    </button>
                  </header>

                  <div v-if="!round.questions?.length" class="detail-empty">
                    <el-icon><ChatLineSquare /></el-icon>
                    <span>还没有记录面试题</span>
                    <button class="text-btn" type="button" @click="openQuestionDialog(round)">添加第一道题</button>
                  </div>
                  <div v-else class="question-list">
                    <article v-for="question in round.questions" :key="question.id" class="question-row">
                      <div class="question-copy">
                        <div class="question-meta">
                          <span>{{ question.category }}</span>
                          <span :class="'answer-state ' + question.answerStatus">{{ answerStatusText(question.answerStatus) }}</span>
                        </div>
                        <p>{{ question.questionText }}</p>
                        <div v-if="question.answerNote" class="answer-note">补充：{{ question.answerNote }}</div>
                      </div>
                      <div class="row-actions">
                        <button class="icon-btn subtle" type="button" aria-label="编辑面试题" @click="openQuestionDialog(round, question)"><el-icon><Edit /></el-icon></button>
                        <button class="icon-btn subtle danger" type="button" aria-label="删除面试题" @click="removeQuestion(round, question)"><el-icon><Delete /></el-icon></button>
                      </div>
                    </article>
                  </div>
                </section>

                <section class="detail-panel review-panel">
                  <header class="detail-head">
                    <div>
                      <p class="panel-kicker">复盘</p>
                      <h4>本轮复盘</h4>
                    </div>
                    <button class="small-btn" type="button" @click="openReviewDialog(round)">
                      <el-icon><Edit /></el-icon>{{ round.review ? '编辑复盘' : '开始复盘' }}
                    </button>
                  </header>

                  <div v-if="round.review" class="review-content">
                    <div v-if="round.review.score !== null && round.review.score !== undefined" class="score-line"><span>面试评分</span><strong>{{ round.review.score }}<small>/10</small></strong></div>
                    <div v-if="round.review.strengths"><b>做得好的地方</b><p>{{ round.review.strengths }}</p></div>
                    <div v-if="round.review.improvements"><b>可以改进</b><p>{{ round.review.improvements }}</p></div>
                    <div v-if="round.review.nextAction"><b>下一步行动</b><p>{{ round.review.nextAction }}</p></div>
                  </div>
                  <div v-else class="detail-empty review-empty">
                    <el-icon><CircleCheck /></el-icon>
                    <span>还没有复盘内容</span>
                    <small>记录表现和下一步，让每轮面试都沉淀为经验。</small>
                    <button class="text-btn" type="button" @click="openReviewDialog(round)">开始本轮复盘</button>
                  </div>
                </section>
              </div>
            </article>
          </div>
        </article>
      </div>
    </section>

    <el-dialog
      :model-value="dialog === 'round'"
      :title="editingRound ? '编辑面试轮次' : '添加面试轮次'"
      width="600px"
      append-to-body
      destroy-on-close
      class="interview-el-dialog"
      @update:model-value="(val: boolean) => { if (!val) closeDialog() }"
    >
      <form class="interview-dialog-form" @submit.prevent="saveRound">
        <div class="form-grid">
          <div class="field full">
            <span>岗位</span>
            <el-select
              v-model="roundForm.applicationId"
              :disabled="!!editingRound || jobsLoading || !availableJobs.length"
              :placeholder="jobsLoading ? '正在加载岗位' : jobsError || (!availableJobs.length ? '暂无岗位，请先新增岗位' : '选择岗位')"
              style="width: 100%"
              @change="() => onApplicationChange()"
            >
              <el-option
                v-for="job in availableJobs"
                :key="job.id"
                :label="`${job.companyName} - ${job.positionName}（当前阶段：${job.status || '待投递'}）`"
                :value="String(job.id)"
              />
            </el-select>
            <small v-if="jobsError" class="field-hint error-text">{{ jobsError }}</small>
          </div>

          <div class="field">
            <span>本次进度</span>
            <el-select
              v-model="roundForm.roundStageCode"
              :placeholder="!roundForm.applicationId ? '请先选择岗位' : '请选择本次进度'"
              style="width: 100%"
              @change="() => updateRoundStageName()"
            >
              <el-option
                v-for="option in selectableRoundStages"
                :key="option.value"
                :label="option.label"
                :value="option.value"
              />
            </el-select>
          </div>

          <div class="field option-config-field">
            <span class="field-title">
              面试类型
              <span class="field-actions">
                <button type="button" class="field-add" @click="addInterviewOption('INTERVIEW_TYPE')">+ 添加</button>
                <button v-if="interviewTypeOptions.length > 0" type="button" class="field-manage" @click="toggleOptionManager('INTERVIEW_TYPE')">{{ optionManagerType === 'INTERVIEW_TYPE' ? '收起' : '管理' }}</button>
              </span>
            </span>
            <el-select
              v-model="roundForm.interviewTypeCode"
              placeholder="选择面试类型"
              style="width: 100%"
              @change="() => syncOptionLabels()"
            >
              <el-option
                v-for="option in interviewTypeOptions"
                :key="option.optionValue"
                :label="option.optionLabel"
                :value="option.optionValue"
              />
            </el-select>
            <div v-if="optionManagerType === 'INTERVIEW_TYPE'" class="option-manager">
              <div class="option-manager-head">自定义面试类型</div>
              <div v-for="option in interviewTypeOptions" :key="'type-manager-' + option.id" class="option-manager-row">
                <span>{{ option.optionLabel }}</span>
                <button type="button" class="option-delete" @click.stop="deleteInterviewOption(option)">删除</button>
              </div>
              <div v-if="interviewTypeOptions.length === 0" class="option-manager-empty">暂无自定义选项</div>
            </div>
          </div>

          <div class="field">
            <span>面试日期</span>
            <el-date-picker v-model="roundForm.scheduledDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" style="width: 100%" />
          </div>

          <div class="field">
            <span>面试时间</span>
            <el-time-picker v-model="roundForm.scheduledTime" value-format="HH:mm:ss" format="HH:mm" placeholder="选择时间" style="width: 100%" />
          </div>

          <div class="field">
            <span>时长（分钟）</span>
            <el-input v-model.number="roundForm.durationMinutes" type="number" min="1" max="600" placeholder="可选" />
          </div>

          <div class="field option-config-field">
            <span class="field-title">
              形式
              <span class="field-actions">
                <button type="button" class="field-add" @click="addInterviewOption('INTERVIEW_FORMAT')">+ 添加</button>
                <button v-if="formatOptions.length > 0" type="button" class="field-manage" @click="toggleOptionManager('INTERVIEW_FORMAT')">{{ optionManagerType === 'INTERVIEW_FORMAT' ? '收起' : '管理' }}</button>
              </span>
            </span>
            <el-select
              v-model="roundForm.formatCode"
              placeholder="请选择面试形式"
              style="width: 100%"
              @change="() => syncOptionLabels()"
            >
              <el-option
                v-for="option in formatOptions"
                :key="option.optionValue"
                :label="option.optionLabel"
                :value="option.optionValue"
              />
            </el-select>
            <div v-if="optionManagerType === 'INTERVIEW_FORMAT'" class="option-manager">
              <div class="option-manager-head">自定义面试形式</div>
              <div v-for="option in formatOptions" :key="'format-manager-' + option.id" class="option-manager-row">
                <span>{{ option.optionLabel }}</span>
                <button type="button" class="option-delete" @click.stop="deleteInterviewOption(option)">删除</button>
              </div>
              <div v-if="formatOptions.length === 0" class="option-manager-empty">暂无自定义选项</div>
            </div>
          </div>

          <div class="field">
            <span>地点 / 会议链接</span>
            <el-input v-model.trim="roundForm.locationOrLink" placeholder="可选" />
          </div>

          <div class="field full">
            <span>备注</span>
            <el-input v-model.trim="roundForm.notes" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder="可选，记录面试前后的补充信息" />
          </div>
        </div>
        <p v-if="formError" class="form-error">{{ formError }}</p>
      </form>
      <template #footer>
        <el-button @click="closeDialog">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveRound">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      :model-value="dialog === 'question'"
      :title="editingQuestion ? '编辑面试题' : '添加面试题'"
      width="520px"
      append-to-body
      destroy-on-close
      class="interview-el-dialog"
      @update:model-value="(val: boolean) => { if (!val) closeDialog() }"
    >
      <form class="interview-dialog-form" @submit.prevent="saveQuestion">
        <div class="field">
          <span>题目分类</span>
          <el-input v-model.trim="questionForm.category" placeholder="如：Java、项目经历、系统设计" />
        </div>
        <div class="field">
          <span>面试题</span>
          <el-input v-model.trim="questionForm.questionText" type="textarea" :autosize="{ minRows: 4, maxRows: 10 }" placeholder="记录面试官实际提问的问题" />
        </div>
        <div class="field">
          <span>回答状态</span>
          <el-select v-model="questionForm.answerStatus" style="width: 100%">
            <el-option label="待补充" value="TODO" />
            <el-option label="已回答" value="ANSWERED" />
            <el-option label="需复盘" value="NEEDS_REVIEW" />
          </el-select>
        </div>
        <div class="field">
          <span>回答 / 补充记录</span>
          <el-input v-model.trim="questionForm.answerNote" type="textarea" :autosize="{ minRows: 5, maxRows: 12 }" placeholder="补充你的回答、遗漏点或参考答案" />
        </div>
        <p v-if="formError" class="form-error">{{ formError }}</p>
      </form>
      <template #footer>
        <el-button @click="closeDialog">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveQuestion">保存题目</el-button>
      </template>
    </el-dialog>

    <el-dialog
      :model-value="dialog === 'review'"
      :title="`${activeRound?.roundName || '本轮'} · 本轮复盘`"
      width="520px"
      append-to-body
      destroy-on-close
      class="interview-el-dialog"
      @update:model-value="(val: boolean) => { if (!val) closeDialog() }"
    >
      <form class="interview-dialog-form" @submit.prevent="saveReview">
        <div class="field">
          <span>面试评分（0～10）</span>
          <el-input v-model.number="reviewForm.score" type="number" min="0" max="10" placeholder="可选" />
        </div>
        <div class="field">
          <span>做得好的地方</span>
          <el-input v-model.trim="reviewForm.strengths" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder="哪些回答或表现值得保留？" />
        </div>
        <div class="field">
          <span>可以改进</span>
          <el-input v-model.trim="reviewForm.improvements" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder="哪些问题需要补充和练习？" />
        </div>
        <div class="field">
          <span>下一步行动</span>
          <el-input v-model.trim="reviewForm.nextAction" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder="例如：补充系统设计案例" />
        </div>
        <p v-if="formError" class="form-error">{{ formError }}</p>
      </form>
      <template #footer>
        <el-button @click="closeDialog">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveReview">保存复盘</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { formatDateTimeShort, toLocalDate, toLocalTime } from '../utils/dateFormat'
import { getErrorMessage, isConfirmCancelled } from '../utils/apiError'
import { confirmDelete } from '../utils/confirmDialog'
import { ArrowDown, ChatLineSquare, CircleCheck, Delete, Edit, MoreFilled, Clock } from '@element-plus/icons-vue'
import { api } from '../api/client'

type Job = { id: number; companyName: string; positionName: string; status?: string; statusCode?: string }
type Question = { id: number; category: string; questionText: string; answerStatus: string; answerNote?: string }
type Review = { id?: number; score?: number | null; strengths?: string; improvements?: string; nextAction?: string }
type InterviewOption = { id: number; optionType: string; optionValue: string; optionLabel: string; systemOption: boolean }
type SelectOption = { value: string; label: string }
type Round = {
  id: number; applicationId: number; roundNumber?: number; roundName: string; roundStageCode?: string; interviewStatus?: string; scheduledAt?: string | null
  format?: string; formatCode?: string; interviewType?: string; interviewTypeCode?: string; durationMinutes?: number | null; locationOrLink?: string; notes?: string
  questionCount: number; reviewCompleted: boolean; expanded: boolean; questions?: Question[]; review?: Review | null; detailsLoaded?: boolean
}
type JobGroup = Job & { rounds: Round[] }

const router = useRouter()
const loading = ref(false)
const saving = ref(false)
const dialog = ref<'' | 'round' | 'question' | 'review'>('')
const formError = ref('')
const jobGroups = ref<JobGroup[]>([])
const availableJobs = ref<Job[]>([])
const jobsLoading = ref(false)
const jobsError = ref('')
const roundStageOptions = ref<SelectOption[]>([])
const selectableRoundStages = computed(() => {
  const options = [...roundStageOptions.value]
  const old = editingRound.value
  const code = old?.roundStageCode || '__LEGACY__'
  if (old && !options.some(item => item.value === code)) options.push({ value: code, label: old.roundName + '（历史进度）' })
  return options
})
const interviewTypeOptions = ref<InterviewOption[]>([])
const formatOptions = ref<InterviewOption[]>([])
const optionManagerType = ref<'INTERVIEW_TYPE' | 'INTERVIEW_FORMAT' | null>(null)
const stageLabels: Record<string, string> = {
  FAVORITE: '待关注', WAITING: '待投递', APPLIED: '已投递', WRITTEN_TEST: '笔试',
  INTERVIEW_1: '一面', INTERVIEW_2: '二面', FINAL_INTERVIEW: '终面',
  INTERVIEWING: '面试中', OFFER: '已录取', REJECTED: '拒绝', WITHDRAWN: '已放弃',
}
function stageLabel(value?: string | null) {
  const normalized = String(value || '').trim()
  return ({ '收藏': '待关注', 'Offer': '已录取', '放弃': '已放弃' } as Record<string, string>)[normalized] || stageLabels[normalized.toUpperCase()] || normalized || '待投递'
}

const activeRound = ref<Round | null>(null)
const editingRound = ref<Round | null>(null)
const editingQuestion = ref<Question | null>(null)

const roundForm = reactive({ applicationId: '', roundStageCode: '', roundName: '', interviewTypeCode: '', interviewType: '', scheduledAt: '', scheduledDate: '', scheduledTime: '', durationMinutes: null as number | null, formatCode: '', format: '', locationOrLink: '', notes: '' })
const questionForm = reactive({ category: '未分类', questionText: '', answerStatus: 'TODO', answerNote: '' })
const reviewForm = reactive({ score: null as number | null, strengths: '', improvements: '', nextAction: '' })

const totalRounds = computed(() => jobGroups.value.reduce((total, job) => total + job.rounds.length, 0))
const allRounds = computed(() => jobGroups.value.flatMap(job => job.rounds))

function arrayData(value: unknown): any[] {
  if (Array.isArray(value)) return value
 if (value && typeof value === 'object' && Array.isArray((value as any).content)) return (value as any).content
 return []
}
function cleanJob(raw: any): Job {
  return {
    id: Number(raw.id),
    companyName: raw.companyName || raw.company || '未命名公司',
    positionName: raw.positionName || raw.position || raw.jobTitle || '未命名岗位',
    statusCode: raw.statusCode || raw.status || '',
      status: stageLabel(raw.statusName || raw.statusCode || raw.status || raw.stageName || raw.stage) || '待投递',
  }
}
function cleanRound(raw: any): Round {
  return {
    ...raw,
    id: Number(raw.id),
    applicationId: Number(raw.applicationId),
    roundName: raw.roundName || '',
      roundStageCode: raw.roundStageCode || '',
      interviewTypeCode: raw.interviewTypeCode || '',
      formatCode: raw.formatCode || '',
    questionCount: Number(raw.questionCount || 0),
    reviewCompleted: Boolean(raw.reviewCompleted),
    expanded: false
  }
}
function jobStatus(job: JobGroup) {
  const statuses = job.rounds.map(round => round.interviewStatus)
  if (statuses.includes('SCHEDULED')) return '已安排'
  if (statuses.includes('WAITING')) return '待安排'
  if (statuses.includes('COMPLETED')) return '已完成'
  return job.status || '面试进度'
}
function latestSchedule(job: JobGroup) {
  const scheduled = job.rounds.map(round => round.scheduledAt).filter(Boolean).sort().reverse()[0]
  return scheduled ? formatRoundDate(scheduled) : '暂无安排时间'
}
function answerStatusText(status?: string) {
  return ({ TODO: '待补充', ANSWERED: '已回答', NEEDS_REVIEW: '需复盘' } as Record<string, string>)[status || ''] || '待补充'
}
function composeScheduledAt() {
 if (!roundForm.scheduledDate) return null
 const value = new Date(roundForm.scheduledDate + 'T' + (roundForm.scheduledTime || '00:00:00'))
 return Number.isNaN(value.getTime()) ? null : value.toISOString()
}
function formatRoundDate(value?: string | null) {
  return formatDateTimeShort(value, '时间待定')
}
function goJobs() {
  router.push('/jobs/list')
}
function groupJobs(rawJobs: any[], rawRounds: any[]) {
  const groups = new Map<number, JobGroup>()
  const rounds = rawRounds.map(cleanRound)
  const applicationIdsWithRounds = new Set(
    rounds.map(round => round.applicationId).filter(id => Number.isFinite(id)),
  )
  rawJobs.map(cleanJob)
    .filter(job => Number.isFinite(job.id) && applicationIdsWithRounds.has(job.id))
    .forEach(job => {
      groups.set(job.id, { ...job, rounds: [] })
    })
  rounds.forEach(round => {
    const group = groups.get(round.applicationId)
    if (group) group.rounds.push(round)
  })
  jobGroups.value = Array.from(groups.values())
}
async function loadRoundDetails(round: Round) {
  if (round.detailsLoaded) return
  try {
    const [questionsResponse, reviewResponse] = await Promise.all([
      api.get('/interviews/' + round.id + '/questions'),
      api.get('/interviews/' + round.id + '/review')
    ])
    round.questions = arrayData(questionsResponse.data)
    round.questionCount = round.questions.length
    round.review = reviewResponse.data || null
    round.reviewCompleted = Boolean(round.review)
    round.detailsLoaded = true
  } catch {
    round.questions = round.questions || []
    round.review = round.review || null
    round.detailsLoaded = true
  }
}
async function loadData() {
  loading.value = true
  jobsLoading.value = true
  jobsError.value = ''
  try {
    const [jobsResponse, roundsResponse, statusesResponse, optionsResponse] = await Promise.all([
        api.get('/job-applications'),
        api.get('/interviews'),
        api.get('/application-statuses'),
        api.get('/interview-options'),
      ])
    const jobs = arrayData(jobsResponse.data)
    availableJobs.value = jobs.map(cleanJob)
    const statusItems = arrayData(statusesResponse.data)
    roundStageOptions.value = statusItems.filter((item: any) => ['interviewing', 'hired'].includes(item.boardStage)).map((item: any) => ({ value: String(item.code), label: stageLabel(String(item.name)) }))
    availableJobs.value.forEach(job => {
      const status = statusItems.find((item: any) => item.code === job.statusCode)
      if (status) job.status = stageLabel(status.name)
    })
    const configuredOptions = arrayData(optionsResponse.data) as InterviewOption[]
    interviewTypeOptions.value = configuredOptions.filter(item => item.optionType === 'INTERVIEW_TYPE')
    formatOptions.value = configuredOptions.filter(item => item.optionType === 'INTERVIEW_FORMAT')
    groupJobs(jobs, arrayData(roundsResponse.data))
    const last = Number(localStorage.getItem('studytooffer:last-interview-round') || 0)
    await Promise.all(allRounds.value.map(async round => {
      await loadRoundDetails(round)
      if (round.id === last) round.expanded = true
    }))
  } catch {
    jobsError.value = '岗位加载失败，请重试'
  } finally {
    jobsLoading.value = false
    loading.value = false
  }
}
async function toggleRound(round: Round) {
  if (!round.expanded) {
    await loadRoundDetails(round)
    localStorage.setItem('studytooffer:last-interview-round', String(round.id))
  }
  round.expanded = !round.expanded
}
async function expandAll() {
  await Promise.all(allRounds.value.map(round => loadRoundDetails(round)))
  allRounds.value.forEach(round => { round.expanded = true })
}
function collapseAll() {
  allRounds.value.forEach(round => { round.expanded = false })
}
function resetRoundForm(jobId?: number, round?: Round) {
  Object.assign(roundForm, {
      applicationId: String(round?.applicationId ?? jobId ?? ''),
      roundStageCode: round ? (round.roundStageCode || '__LEGACY__') : '',
      roundName: round?.roundName ?? '',
      interviewTypeCode: round?.interviewTypeCode || interviewTypeOptions.value.find(item => item.optionLabel === round?.interviewType)?.optionValue || '',
      interviewType: round?.interviewType ?? '',
      scheduledAt: round?.scheduledAt ?? '',
      scheduledDate: toLocalDate(round?.scheduledAt),
      scheduledTime: toLocalTime(round?.scheduledAt),
      durationMinutes: round?.durationMinutes ?? null,
      formatCode: round?.formatCode || formatOptions.value.find(item => item.optionLabel === round?.format)?.optionValue || '',
      format: round?.format ?? '',
      locationOrLink: round?.locationOrLink ?? '',
      notes: round?.notes ?? ''
    })
}
function onApplicationChange(event?: Event) {
    if (editingRound.value) return
    const selectedId = (event?.target as HTMLSelectElement | null)?.value || roundForm.applicationId
    if (selectedId !== roundForm.applicationId) roundForm.applicationId = selectedId
    const job = availableJobs.value.find(item => String(item.id) === String(selectedId))
    const matched = roundStageOptions.value.find(item => item.value === job?.statusCode) || roundStageOptions.value.find(item => item.label === job?.status)
    roundForm.roundStageCode = matched?.value || ''
    updateRoundStageName()
  }
  function updateRoundStageName() {
    roundForm.roundName = editingRound.value && roundForm.roundStageCode === (editingRound.value.roundStageCode || '__LEGACY__') ? editingRound.value.roundName : (roundStageOptions.value.find(item => item.value === roundForm.roundStageCode)?.label || '')
  }
  function syncOptionLabels() {
    roundForm.interviewType = interviewTypeOptions.value.find(item => item.optionValue === roundForm.interviewTypeCode)?.optionLabel || ''
    roundForm.format = formatOptions.value.find(item => item.optionValue === roundForm.formatCode)?.optionLabel || ''
  }
  function toggleOptionManager(type: 'INTERVIEW_TYPE' | 'INTERVIEW_FORMAT') {
  optionManagerType.value = optionManagerType.value === type ? null : type
}

async function deleteInterviewOption(option: InterviewOption) {
  try {
    await confirmDelete('删除选项', `确定删除「${option.optionLabel}」吗？`)
    await api.delete('/interview-options/' + option.id)
    const target = option.optionType === 'INTERVIEW_TYPE' ? interviewTypeOptions : formatOptions
    target.value = target.value.filter((item) => item.id !== option.id)
    if (option.optionType === 'INTERVIEW_TYPE' && roundForm.interviewTypeCode === option.optionValue) {
      roundForm.interviewTypeCode = ''
      roundForm.interviewType = ''
    }
    if (option.optionType === 'INTERVIEW_FORMAT' && roundForm.formatCode === option.optionValue) {
      roundForm.formatCode = ''
      roundForm.format = ''
    }
    optionManagerType.value = null
    ElMessage.success(option.optionType === 'INTERVIEW_TYPE' ? '面试类型已删除' : '面试形式已删除')
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试'))
  }
}

async function addInterviewOption(type: 'INTERVIEW_TYPE' | 'INTERVIEW_FORMAT') {
    const label = type === 'INTERVIEW_TYPE' ? '面试类型' : '面试形式'
    try {
      const result = await ElMessageBox.prompt('输入新的' + label + '名称', '添加' + label, {
        confirmButtonText: '添加', cancelButtonText: '取消', inputPlaceholder: '最多 64 个字符',
        inputValidator: (value: string) => value.trim() ? (value.trim().length <= 64 || '不能超过 64 个字符') : '名称不能为空'
      })
      const response = await api.post('/interview-options', { optionType: type, optionLabel: String(result.value).trim() })
      const option = response.data as InterviewOption
      const target = type === 'INTERVIEW_TYPE' ? interviewTypeOptions : formatOptions
      if (!target.value.some(item => item.optionValue === option.optionValue)) target.value.push(option)
      if (type === 'INTERVIEW_TYPE') roundForm.interviewTypeCode = option.optionValue
      else roundForm.formatCode = option.optionValue
      syncOptionLabels()
      ElMessage.success(label + '已添加')
    } catch (error: any) {
      if (error === 'cancel' || error === 'close' || error?.action === 'cancel' || error?.action === 'close') return
      ElMessage.error(getErrorMessage(error, label + '添加失败'))
    }
  }
function openRoundDialog(jobId?: number) {
  editingRound.value = null
  resetRoundForm(jobId)
  if (jobId) onApplicationChange()
  formError.value = ''
  dialog.value = 'round'
}
function editRound(round: Round) {
  editingRound.value = round
  resetRoundForm(undefined, round)
  formError.value = ''
  dialog.value = 'round'
}
async function saveRound() {
  updateRoundStageName()
    syncOptionLabels()
    if (!roundForm.applicationId || !roundForm.roundStageCode || !roundForm.interviewTypeCode || !roundForm.formatCode) {
    formError.value = '请选择岗位、本次进度、面试类型和面试形式。'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload = {
      applicationId: Number(roundForm.applicationId),
      roundStageCode: roundForm.roundStageCode === '__LEGACY__' ? null : roundForm.roundStageCode,
        roundName: roundForm.roundName,
        interviewTypeCode: roundForm.interviewTypeCode,
      interviewType: roundForm.interviewType,
      interviewStatus: editingRound.value?.interviewStatus || 'WAITING',
      scheduledAt: composeScheduledAt(),
      durationMinutes: roundForm.durationMinutes || null,
      formatCode: roundForm.formatCode,
        format: roundForm.format,
      locationOrLink: roundForm.locationOrLink || null,
      notes: roundForm.notes || null
    }
    if (editingRound.value) await api.put('/interviews/' + editingRound.value.id, payload)
    else await api.post('/interviews', payload)
    ElMessage.success(editingRound.value ? '面试轮次已更新' : '面试轮次已添加')
    closeDialog()
    await loadData()
  } catch {
    formError.value = '保存失败，请稍后重试。'
  } finally {
    saving.value = false
  }
}
function openQuestionDialog(round: Round, question?: Question) {
  activeRound.value = round
  editingQuestion.value = question || null
  Object.assign(questionForm, {
    category: question?.category || '未分类',
    questionText: question?.questionText || '',
    answerStatus: question?.answerStatus || 'TODO',
    answerNote: question?.answerNote || ''
  })
  formError.value = ''
  dialog.value = 'question'
}
async function saveQuestion() {
  if (!activeRound.value || !questionForm.category || !questionForm.questionText) {
    formError.value = '请填写题目分类和面试题内容。'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    const payload = { category: questionForm.category, questionText: questionForm.questionText, answerStatus: questionForm.answerStatus, answerNote: questionForm.answerNote || null }
    if (editingQuestion.value) await api.put('/interviews/' + activeRound.value.id + '/questions/' + editingQuestion.value.id, payload)
    else await api.post('/interviews/' + activeRound.value.id + '/questions', payload)
    ElMessage.success(editingQuestion.value ? '面试题已更新' : '面试题已添加')
    const round = activeRound.value
    closeDialog()
    if (round) {
      round.detailsLoaded = false
      await loadRoundDetails(round)
    }
  } catch {
    formError.value = '保存失败，请稍后重试。'
  } finally {
    saving.value = false
  }
}
async function removeQuestion(round: Round, question: Question) {
  try {
    await confirmDelete('删除面试题', '删除后无法恢复，确定删除这道面试题吗？')
    await api.delete('/interviews/' + round.id + '/questions/' + question.id)
    ElMessage.success('面试题已删除')
    round.detailsLoaded = false
    await loadRoundDetails(round)
  } catch (error: any) {
    if (!isConfirmCancelled(error)) ElMessage.error('删除失败，请稍后重试。')
  }
}
function openReviewDialog(round: Round) {
  activeRound.value = round
  Object.assign(reviewForm, {
    score: round.review?.score ?? null,
    strengths: round.review?.strengths || '',
    improvements: round.review?.improvements || '',
    nextAction: round.review?.nextAction || ''
  })
  formError.value = ''
  dialog.value = 'review'
}
async function saveReview() {
  if (!activeRound.value) return
  if (reviewForm.score !== null && (reviewForm.score < 0 || reviewForm.score > 10)) {
    formError.value = '评分范围应为 0～10。'
    return
  }
  saving.value = true
  formError.value = ''
  try {
    await api.put('/interviews/' + activeRound.value.id + '/review', {
      score: reviewForm.score,
      strengths: reviewForm.strengths || null,
      improvements: reviewForm.improvements || null,
      nextAction: reviewForm.nextAction || null
    })
    ElMessage.success('本轮复盘已保存')
    const round = activeRound.value
    closeDialog()
    if (round) {
      round.detailsLoaded = false
      await loadRoundDetails(round)
    }
  } catch {
    formError.value = '保存失败，请稍后重试。'
  } finally {
    saving.value = false
  }
}
function onRoundCommand(command: string, round: Round) {
  if (command === 'edit') editRound(round)
  if (command === 'delete') removeRound(round)
}
async function removeRound(round: Round) {
  try {
    await confirmDelete('删除面试轮次', '删除本轮面试后，其中的面试题和复盘也会一并删除，确定继续吗？')
    await api.delete('/interviews/' + round.id)
    ElMessage.success('面试轮次已删除')
    await loadData()
  } catch (error: any) {
    if (!isConfirmCancelled(error)) ElMessage.error('删除失败，请稍后重试。')
  }
}
function closeDialog() {
  dialog.value = ''
  formError.value = ''
  activeRound.value = null
  editingRound.value = null
  editingQuestion.value = null
}
onMounted(loadData)
</script>

<style scoped>
.interviews-page { max-width: 1180px; margin: 0 auto; padding: 30px 24px 56px; color: #18181b; }
.eyebrow, .panel-kicker { margin: 0 0 7px; color: #8b95a5; font-size: 12px; letter-spacing: .08em; }
.page-desc { margin: 10px 0 0; color: #737b87; font-size: 14px; }
.interview-shell { border: 1px solid #e7e9ed; border-radius: 14px; background: #fff; box-shadow: 0 5px 18px rgba(15, 23, 42, .03); overflow: hidden; }
.shell-head { display: flex; align-items: center; justify-content: space-between; padding: 20px 22px; border-bottom: 1px solid #edf0f3; }
.shell-head h2 { margin: 0; font-size: 17px; }
.shell-head p { margin: 7px 0 0; color: #8b95a5; font-size: 13px; }
.shell-actions { display: flex; gap: 8px; }
.job-block { padding: 20px 22px 22px; border-bottom: 1px solid #edf0f3; }
.job-block:last-child { border-bottom: 0; }
.job-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 18px; }
.job-title-wrap h3 { margin: 0; font-size: 16px; letter-spacing: -.01em; }
.job-title-wrap p { margin: 7px 0 0; color: #8b95a5; font-size: 13px; }
.job-actions { display: flex; align-items: center; justify-content: flex-end; flex-wrap: wrap; gap: 8px; }
.status-pill, .round-format, .round-facts span, .answer-state { display: inline-flex; align-items: center; min-height: 24px; padding: 3px 8px; border: 1px solid #e5e7eb; border-radius: 999px; color: #69717d; background: #fafafa; font-size: 12px; line-height: 1; }
.status-pill { color: #52525b; background: #f8fafc; }
.round-list { display: flex; flex-direction: column; gap: 8px; margin-top: 18px; }
.round-item { border: 1px solid #eceff2; border-radius: 11px; background: #fff; transition: border-color 180ms ease, box-shadow 180ms ease; }
.round-item:has(.round-detail) { border-color: #dfe3e8; box-shadow: 0 3px 12px rgba(15, 23, 42, .03); }
.round-summary-row { display: flex; align-items: center; gap: 8px; padding: 8px 10px 8px 14px; }
.round-summary { display: grid; grid-template-columns: minmax(135px, 1.1fr) minmax(130px, 1fr) auto 20px; align-items: center; flex: 1; gap: 14px; min-width: 0; border: 0; background: transparent; color: inherit; text-align: left; cursor: pointer; }
.round-main { display: flex; align-items: center; gap: 9px; min-width: 0; }
.round-main strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 14px; }
.round-date { display: flex; align-items: center; gap: 5px; color: #6b7280; font-size: 13px; }
.round-date em { font-style: normal; color: #9ca3af; }
.round-facts { display: flex; justify-content: flex-end; gap: 6px; white-space: nowrap; }
.round-facts .done { color: #52525b; background: #f3f4f6; }
.round-chevron { color: #9ca3af; transition: transform 180ms ease; }
.round-chevron.open { transform: rotate(180deg); }
.icon-btn { display: inline-flex; align-items: center; justify-content: center; flex: 0 0 auto; width: 30px; height: 30px; padding: 0; border: 1px solid #e5e7eb; border-radius: 8px; color: #6b7280; background: #fff; cursor: pointer; transition: background 160ms ease, border-color 160ms ease, color 160ms ease; }
.icon-btn:hover { border-color: #d1d5db; color: #27272a; background: #f8fafc; }
.icon-btn.subtle { width: 28px; height: 28px; border-color: transparent; background: transparent; }
.icon-btn.subtle:hover { border-color: #e5e7eb; background: #f8fafc; }
.icon-btn.danger:hover { border-color: #fecaca; color: #dc2626; background: #fff7f7; }
.round-detail { display: grid; grid-template-columns: minmax(0, 3fr) minmax(280px, 2fr); gap: 16px; padding: 0 14px 14px; }
.detail-panel { min-width: 0; padding: 16px; border-top: 1px solid #edf0f3; }
.detail-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.detail-head h4 { margin: 0; font-size: 15px; }
.detail-head h4 span { margin-left: 5px; color: #9ca3af; font-size: 12px; font-weight: 500; }
.detail-head .panel-kicker { margin-bottom: 5px; }
.question-list { margin-top: 14px; }
.question-row { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; padding: 12px 0; border-bottom: 1px solid #f0f1f3; }
.question-row:last-child { border-bottom: 0; }
.question-copy { min-width: 0; }
.question-meta { display: flex; align-items: center; gap: 7px; margin-bottom: 6px; color: #858d99; font-size: 12px; }
.question-meta .answer-state { min-height: 20px; padding: 2px 7px; }
.answer-state.ANSWERED { color: #52525b; background: #f3f4f6; }
.answer-state.NEEDS_REVIEW { color: #7c5b18; background: #fffaf0; }
.question-copy > p { margin: 0; color: #30343b; font-size: 14px; line-height: 1.55; white-space: pre-wrap; }
.answer-note { margin-top: 7px; color: #8b95a5; font-size: 13px; line-height: 1.5; white-space: pre-wrap; }
.row-actions { display: flex; gap: 4px; opacity: 0; transition: opacity 160ms ease; }
.question-row:hover .row-actions { opacity: 1; }
.review-content { margin-top: 15px; color: #5f6772; font-size: 13px; line-height: 1.55; }
.review-content > div { margin-top: 13px; }
.review-content > div:first-child { margin-top: 0; }
.review-content b { display: block; margin-bottom: 4px; color: #363a41; font-size: 12px; font-weight: 600; }
.review-content p { margin: 0; white-space: pre-wrap; }
.score-line { display: flex; align-items: baseline; justify-content: space-between; padding-bottom: 12px; border-bottom: 1px solid #f0f1f3; }
.score-line strong { font-size: 22px; color: #27272a; }
.score-line small { margin-left: 2px; color: #9ca3af; font-size: 11px; font-weight: 500; }
.detail-empty, .page-empty { display: flex; align-items: center; gap: 8px; color: #8b95a5; font-size: 13px; }
.detail-empty { flex-direction: column; justify-content: center; min-height: 150px; margin-top: 10px; text-align: center; }
.detail-empty .el-icon { color: #b1b7c0; font-size: 22px; }
.detail-empty small { max-width: 250px; color: #a0a7b1; line-height: 1.5; }
.page-empty { flex-direction: column; justify-content: center; gap: 10px; min-height: 260px; }
.page-empty .el-icon { color: #b2b8c1; font-size: 28px; }
.secondary-btn, .small-btn, .text-btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; min-height: 36px; padding: 0 14px; border: 1px solid transparent; border-radius: 10px; font: inherit; font-size: 13px; font-weight: 500; cursor: pointer; transition: all 160ms ease; }
.secondary-btn:disabled { cursor: not-allowed; opacity: .55; }
.secondary-btn { border-color: #e2e5e9; color: #3f4650; background: #fff; }
.secondary-btn:hover, .small-btn:hover { border-color: #d1d5db; background: #f8fafc; }
.secondary-btn.compact { min-height: 32px; padding: 0 10px; font-size: 12px; }
.small-btn { min-height: 30px; padding: 0 10px; border-color: #e5e7eb; color: #52525b; background: #fff; font-size: 12px; }
.text-btn { min-height: 28px; padding: 0 7px; border-color: transparent; color: #5f6772; background: transparent; }
.text-btn:hover { background: #f5f6f8; color: #27272a; }
.form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.field { display: flex; flex-direction: column; gap: 7px; margin-top: 14px; color: #616975; font-size: 13px; }
.form-grid .field { margin-top: 0; }
.field.full { grid-column: 1 / -1; }
.form-error { margin: 14px 0 0; color: #b42318; font-size: 13px; }
@media (max-width: 840px) {
  .round-summary { grid-template-columns: minmax(130px, 1fr) auto 20px; }
  .round-date { grid-column: 1 / 2; grid-row: 2; }
  .round-facts { grid-column: 2 / 3; grid-row: 2; }
  .round-detail { grid-template-columns: 1fr; }
}
@media (max-width: 620px) {
  .interviews-page { padding: 22px 14px 40px; }
  .job-head, .shell-head { align-items: stretch; flex-direction: column; }
  .job-actions { justify-content: flex-start; }
  .round-summary-row { align-items: flex-start; }
  .round-summary { grid-template-columns: 1fr 20px; gap: 8px; }
  .round-date, .round-facts { grid-column: 1 / 2; grid-row: auto; justify-content: flex-start; }
  .round-chevron { grid-column: 2; grid-row: 1; }
  .round-summary-row > .el-dropdown { margin-top: 2px; }
  .form-grid { grid-template-columns: 1fr; }
  .field.full { grid-column: auto; }
}
</style>
<style scoped>
.field-title{display:flex;align-items:center;justify-content:space-between;gap:8px}.field-add{border:0;background:transparent;color:#667085;font-size:12px;cursor:pointer;padding:0}.field-add:hover{color:#111827}

.option-config-field .field-title { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.field-actions { display: inline-flex; align-items: center; gap: 8px; }
.field-manage { border: 0; background: transparent; color: #667085; font-size: 12px; cursor: pointer; padding: 0; }
.field-manage:hover { color: #111827; }
.option-manager { margin-top: 8px; border: 1px solid #e5e7eb; border-radius: 9px; background: #f8fafc; padding: 6px; }
.option-manager-head { padding: 4px 8px 6px; color: #667085; font-size: 12px; }
.option-manager-row { display: flex; align-items: center; justify-content: space-between; gap: 8px; min-height: 30px; padding: 4px 8px; border-radius: 7px; color: #344054; font-size: 13px; }
.option-manager-row:hover { background: #fff; }
.option-delete { border: 0; border-radius: 6px; background: transparent; color: #98a2b3; cursor: pointer; font-size: 12px; padding: 4px 7px; }
.option-delete:hover { background: #fff1f2; color: #d92d20; }
.option-manager-empty { padding: 6px 8px; color: #98a2b3; font-size: 12px; }
</style>
