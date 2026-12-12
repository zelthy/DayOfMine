<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import type Sortable from 'sortablejs'
import { createUnifiedSortable } from '../utils/unifiedSortable'
import { ElMessage } from 'element-plus'
import { getErrorMessage, isConfirmCancelled } from '../utils/apiError'
import { confirmDelete } from '../utils/confirmDialog'
import { ArrowDown, Delete } from '@element-plus/icons-vue'
import PencilIcon from '../components/PencilIcon.vue'
import { api } from '../api/client'
import type { IngredientOption, NutrientSummary, Supplement, SupplementStatus } from '../types'

type IngredientDraft = { clientId: string; ingredientKey: string; ingredientName: string; amountPerUnit: string; unit: string; iuConversionFactor: string; iuConversionUnit: string }
type SupplementDraft = { name: string; description: string; dailyAmount: string; unit: string; remark: string; status: SupplementStatus; ingredients: IngredientDraft[] }
const supplements = ref<Supplement[]>([])
const nutrients = ref<NutrientSummary[]>([])
const ingredientOptions = ref<IngredientOption[]>([])
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const editingId = ref<number | null>(null)
let supplementSortable: Sortable | null = null
let ingredientSortables: Sortable[] = []
let nutrientSortable: Sortable | null = null
const MOBILE_DRAG_MEDIA = '(pointer: coarse), (max-width: 767px)'
let mobileDragMediaQuery: MediaQueryList | null = null

function isMobileDragDisabled() {
  return mobileDragMediaQuery?.matches ?? window.matchMedia(MOBILE_DRAG_MEDIA).matches
}
const uiStatePending = reactive(new Set<number>())
let ingredientDraftSequence = 0
const form = reactive<SupplementDraft>(createDraft())
const activeCount = computed(() => supplements.value.filter((item) => item.status === 'ACTIVE').length)
const nutrientCount = computed(() => nutrients.value.length)

function createDraft(): SupplementDraft { return { name: '', description: '', dailyAmount: '1', unit: '粒', remark: '', status: 'ACTIVE', ingredients: [] } }
function resetDraft() { Object.assign(form, createDraft()) }
function formatDecimal(value: number | string | null | undefined): string { const number = typeof value === 'number' ? value : Number(value); if (!Number.isFinite(number)) return '0'; return number.toLocaleString('zh-CN', { useGrouping: false, maximumFractionDigits: 12 }) }
function normalizeKey(value: string): string { return value.trim().toLowerCase().replace(/\s+/g, '') }
function statusLabel(status: SupplementStatus): string { if (status === 'PAUSED') return '已暂停'; return '使用中' }
function isMassUnit(unit: string): boolean { return ['g', 'mg', 'μg'].includes(unit) }
function createIngredientId(): string { ingredientDraftSequence += 1; return 'ingredient-' + Date.now() + '-' + ingredientDraftSequence }
function addIngredient() { form.ingredients.push({ clientId: createIngredientId(), ingredientKey: '', ingredientName: '', amountPerUnit: '', unit: 'mg', iuConversionFactor: '', iuConversionUnit: 'mg' }); void nextTick(setupIngredientSortable) }
function removeIngredient(index: number) { form.ingredients.splice(index, 1); void nextTick(setupIngredientSortable) }
function onIngredientUnitChange(ingredient: IngredientDraft) { if (ingredient.unit !== 'IU') { ingredient.iuConversionFactor = ''; ingredient.iuConversionUnit = 'mg' } }
function queryIngredientOptions(queryString: string, callback: (suggestions: IngredientOption[]) => void) {
  const query = queryString.trim().toLowerCase()
  callback(ingredientOptions.value.filter((option) => !query || option.ingredientName.toLowerCase().includes(query)))
}
function onIngredientOptionSelect(ingredient: IngredientDraft, option: IngredientOption) {
  ingredient.ingredientName = option.ingredientName
  ingredient.ingredientKey = option.ingredientKey
  ingredient.unit = option.unit || 'mg'
  ingredient.iuConversionFactor = option.iuConversionFactor == null ? '' : String(option.iuConversionFactor)
  ingredient.iuConversionUnit = option.iuConversionUnit || 'mg'
  ingredient.amountPerUnit = ''
}
function onIngredientNameBlur(ingredient: IngredientDraft) {
  ingredient.ingredientKey = normalizeKey(ingredient.ingredientName)
}
async function loadIngredientOptions() {
  try {
    const response = await api.get<IngredientOption[]>('/supplements/ingredients/options')
    ingredientOptions.value = response.data
  } catch { ingredientOptions.value = [] }
}
function openCreate() { editingId.value = null; resetDraft(); void loadIngredientOptions(); dialogVisible.value = true; void nextTick(setupIngredientSortable) }
function openEdit(item: Supplement) { editingId.value = item.id; Object.assign(form, { name: item.name, description: item.description || '', dailyAmount: String(item.dailyAmount), unit: item.unit, remark: item.remark || '', status: item.status, ingredients: item.ingredients.map((ingredient) => ({ clientId: createIngredientId(), ingredientKey: ingredient.key, ingredientName: ingredient.name, amountPerUnit: String(ingredient.amountPerUnit), unit: ingredient.unit, iuConversionFactor: ingredient.iuConversionFactor == null ? '' : String(ingredient.iuConversionFactor), iuConversionUnit: ingredient.iuConversionUnit || 'mg' })) }); void loadIngredientOptions(); dialogVisible.value = true; void nextTick(setupIngredientSortable) }

function validateDraft(): boolean {
  if (!form.name.trim()) { ElMessage.error('请输入补剂名称'); return false }
  const dailyAmount = Number(form.dailyAmount)
  if (!Number.isFinite(dailyAmount) || dailyAmount <= 0) { ElMessage.error('每日用量必须大于 0'); return false }
  if (!form.unit.trim()) { ElMessage.error('请输入用量单位'); return false }
  const keys = new Set<string>()
  for (const ingredient of form.ingredients) {
    const name = ingredient.ingredientName.trim(); const amount = Number(ingredient.amountPerUnit)
    if (!name) { ElMessage.error('请填写有效成分名称'); return false }
    if (!Number.isFinite(amount) || amount <= 0) { ElMessage.error('有效成分“' + name + '”的含量必须大于 0'); return false }
    if (!isMassUnit(ingredient.unit) && ingredient.unit !== 'IU') { ElMessage.error('有效成分“' + name + '”的单位不受支持'); return false }
    const key = normalizeKey(ingredient.ingredientKey || name)
    if (keys.has(key)) { ElMessage.error('有效成分“' + name + '”重复，请合并后再保存'); return false }
    keys.add(key)
    if (ingredient.unit === 'IU' && ingredient.iuConversionFactor.trim()) {
      const factor = Number(ingredient.iuConversionFactor)
      if (!Number.isFinite(factor) || factor <= 0) { ElMessage.error('有效成分“' + name + '”的 IU 换算比例必须大于 0'); return false }
      if (!isMassUnit(ingredient.iuConversionUnit)) { ElMessage.error('请为“' + name + '”选择 IU 换算单位'); return false }
    }
  }
  return true
}

async function saveSupplement() {
  if (!validateDraft()) return
  saving.value = true
  const payload = { name: form.name.trim(), description: form.description.trim() || null, dailyAmount: form.dailyAmount, unit: form.unit.trim(), remark: form.remark.trim() || null, status: form.status, ingredients: form.ingredients.map((ingredient, index) => ({ ingredientKey: normalizeKey(ingredient.ingredientKey || ingredient.ingredientName), ingredientName: ingredient.ingredientName.trim(), amountPerUnit: ingredient.amountPerUnit, unit: ingredient.unit, iuConversionFactor: ingredient.unit === 'IU' && ingredient.iuConversionFactor.trim() ? ingredient.iuConversionFactor : null, iuConversionUnit: ingredient.unit === 'IU' && ingredient.iuConversionFactor.trim() ? ingredient.iuConversionUnit : null, sortOrder: index })) }
  try {
    if (editingId.value == null) { await api.post('/supplements', payload, { _silent: true } as any); ElMessage.success('补剂已添加') }
    else { await api.put('/supplements/' + editingId.value, payload, { _silent: true } as any); ElMessage.success('补剂已更新') }
    dialogVisible.value = false; await loadData()
  } catch (error: any) { ElMessage.error(getErrorMessage(error, '保存失败，请检查输入后重试')) }
  finally { saving.value = false }
}

async function deleteSupplement(item: Supplement) {
  try {
    await confirmDelete('删除补剂', `确定删除「${item.name}」吗？删除后将同时移除它的有效成分配置。`)
    await api.delete('/supplements/' + item.id); ElMessage.success('补剂已删除'); await loadData()
  } catch (error: any) { if (!isConfirmCancelled(error)) ElMessage.error(getErrorMessage(error, '删除失败，请稍后重试')) }
}
async function toggleIngredients(item: Supplement) {
  if (uiStatePending.has(item.id)) return
  const previous = Boolean(item.ingredientsExpanded)
  const next = !previous
  item.ingredientsExpanded = next
  uiStatePending.add(item.id)
  try {
    const response = await api.patch<{ supplementId: number; ingredientsExpanded: boolean }>(
      '/supplements/' + item.id + '/ui-state',
      { ingredientsExpanded: next },
    )
    item.ingredientsExpanded = Boolean(response.data.ingredientsExpanded)
  } catch {
    item.ingredientsExpanded = previous
    ElMessage.error('展开状态保存失败，请重试')
  } finally {
    uiStatePending.delete(item.id)
  }
}

function enterIngredientPanel(el: Element) {
  const panel = el as HTMLElement
  panel.style.height = '0'
  panel.style.opacity = '0'
  panel.style.overflow = 'hidden'
  requestAnimationFrame(() => {
    panel.style.height = panel.scrollHeight + 'px'
    panel.style.opacity = '1'
  })
}

function afterIngredientPanel(el: Element) {
  const panel = el as HTMLElement
  panel.style.height = 'auto'
  panel.style.opacity = ''
  panel.style.overflow = ''
}

function leaveIngredientPanel(el: Element) {
  const panel = el as HTMLElement
  panel.style.height = panel.scrollHeight + 'px'
  panel.style.opacity = '1'
  panel.style.overflow = 'hidden'
  requestAnimationFrame(() => {
    panel.style.height = '0'
    panel.style.opacity = '0'
  })
}

function destroyIngredientSortables() {
  ingredientSortables.forEach(instance => instance.destroy())
  ingredientSortables = []
}

function setupIngredientSortable() {
  destroyIngredientSortables()
  if (isMobileDragDisabled()) return
  const list = document.querySelector<HTMLElement>('.ingredient-list')
  if (!list) return
  ingredientSortables.push(createUnifiedSortable(list, {
      draggable: '.ingredient-editor',
      onEnd: finishIngredientDrag,
    }))
}

function finishIngredientDrag(event: Sortable.SortableEvent) {
  const oldIndex = event.oldIndex
  const newIndex = event.newIndex
  if (oldIndex == null || newIndex == null || oldIndex === newIndex) return
  const [moved] = form.ingredients.splice(oldIndex, 1)
  if (moved) form.ingredients.splice(newIndex, 0, moved)
}

function setupSupplementSortable() {
  supplementSortable?.destroy()
  supplementSortable = null
  if (isMobileDragDisabled()) return
  const list = document.querySelector<HTMLElement>('.supplement-list')
  if (!list) return
  supplementSortable = createUnifiedSortable(list, {
    draggable: '.supplement-item',
    filter: '.supplement-item-actions',
    onEnd: finishSupplementDrag,
  })
}

async function finishSupplementDrag(event: Sortable.SortableEvent) {
  const id = Number((event.item as HTMLElement).dataset.supplementId)
  const newIndex = event.newIndex
  if (!id || newIndex == null || event.oldIndex === newIndex) return
  try {
    await api.patch('/supplements/' + id + '/move', { sortOrder: newIndex })
    await loadData()
  } catch {
    await loadData()
    ElMessage.error('\u8c03\u6574\u987a\u5e8f\u5931\u8d25\uff0c\u8bf7\u7a0d\u540e\u91cd\u8bd5')
  }
}

function destroyNutrientSortable() {
  nutrientSortable?.destroy()
  nutrientSortable = null
}

function setupNutrientSortable() {
  destroyNutrientSortable()
  if (isMobileDragDisabled()) return
  const list = document.querySelector<HTMLElement>('.nutrient-list')
  if (!list) return
  nutrientSortable = createUnifiedSortable(list, {
    draggable: '.nutrient-row',
    onEnd: finishNutrientDrag,
  })
}

async function finishNutrientDrag(event: any) {
  const oldIndex = event.oldIndex ?? -1
  const newIndex = event.newIndex ?? -1
  const nutrientKey = (event.item as HTMLElement | undefined)?.dataset.nutrientKey
  if (!nutrientKey || oldIndex < 0 || newIndex < 0 || oldIndex === newIndex) return
  const previous = nutrients.value.slice()
  const moved = nutrients.value.splice(oldIndex, 1)[0]
  if (!moved) return
  nutrients.value.splice(newIndex, 0, moved)
  nutrients.value.forEach((item, index) => { item.sortOrder = index })
  try {
    await api.patch('/supplements/nutrients/move', { nutrientKey, sortOrder: newIndex })
    ElMessage.success('营养元素顺序已保存')
  } catch (error: any) {
    nutrients.value = previous
    await loadData()
    ElMessage.error(getErrorMessage(error, '移动失败，已恢复原顺序'))
  }
}

async function loadData() { loading.value = true; try { const [supplementResponse, nutrientResponse] = await Promise.all([api.get<Supplement[]>('/supplements'), api.get<{ nutrients: NutrientSummary[] }>('/supplements/nutrients')]); supplements.value = supplementResponse.data.map((item) => ({ ...item, ingredientsExpanded: Boolean(item.ingredientsExpanded) })); nutrients.value = nutrientResponse.data.nutrients || []; await nextTick(); setupSupplementSortable(); setupNutrientSortable() } catch { ElMessage.error('补剂数据加载失败，请稍后重试') } finally { loading.value = false } }
function syncSortableAvailability() {
  void nextTick(() => {
    setupSupplementSortable()
    setupIngredientSortable()
    setupNutrientSortable()
  })
}

onMounted(() => {
  mobileDragMediaQuery = window.matchMedia(MOBILE_DRAG_MEDIA)
  mobileDragMediaQuery.addEventListener('change', syncSortableAvailability)
  void loadData()
  void loadIngredientOptions()
})
onUnmounted(() => {
  mobileDragMediaQuery?.removeEventListener('change', syncSortableAvailability)
  mobileDragMediaQuery = null
  supplementSortable?.destroy()
  supplementSortable = null
  destroyIngredientSortables()
  destroyNutrientSortable()
})
</script>

<template>
  <div class="page supplements-page workspace-page" v-loading="loading">
    <div class="page-head"><div><h1>补剂计划</h1></div><div class="page-head-actions"><el-button type="primary" @click="openCreate">添加补剂</el-button></div></div>
    <div class="stats-grid"><div class="stat-card"><span>当前补剂</span><strong>{{ supplements.length }}</strong></div><div class="stat-card"><span>启用计划</span><strong>{{ activeCount }}</strong></div><div class="stat-card"><span>营养元素</span><strong>{{ nutrientCount }}</strong></div></div>
    <div class="content-grid">
      <section class="panel supplement-panel"><div class="panel-heading"><div><h2>补剂清单</h2></div><span class="sort-hint">可拖动排序</span></div>
        <div v-if="!loading && !supplements.length" class="empty-state app-empty"><strong>还没有补剂计划</strong><span>添加第一条长期补剂记录吧</span><el-button type="primary" @click="openCreate">添加补剂</el-button></div>
        <div v-else class="supplement-list"><article
          v-for="(item, index) in supplements"
          :key="item.id"
          class="supplement-item"
          :data-supplement-id="item.id"
          :data-supplement-index="index"
        >
          <div class="supplement-main-row">
            <div class="supplement-info">
              <div class="supplement-copy">
                <div class="supplement-title-row">
                  <h3>{{ item.name }}</h3>
                  <span class="status-pill" :class="item.status.toLowerCase()">{{ statusLabel(item.status) }}</span>
                </div>
                <p v-if="item.description" class="supplement-description">{{ item.description }}</p>
              </div>
              <div class="supplement-item-actions">
                <el-button text circle :icon="PencilIcon" aria-label="编辑补剂" @click="openEdit(item)" />
                <el-button text circle class="danger-button" :icon="Delete" aria-label="删除补剂" @click="deleteSupplement(item)" />
              </div>
            </div>
            <div class="supplement-dose-row">
              <span class="dose-label">每日服用量</span>
              <strong>{{ formatDecimal(item.dailyAmount) }} {{ item.unit }} / 天</strong>
              <span v-if="item.remark" class="dose-remark">{{ item.remark }}</span>
            </div>
            <button
              type="button"
              class="ingredients-toggle"
              :aria-expanded="item.ingredientsExpanded"
              :aria-busy="uiStatePending.has(item.id)"
              @click="toggleIngredients(item)"
            >
              <span class="ingredients-toggle-label">{{ item.ingredients.length }} 种成分</span>
              <span class="ingredients-toggle-action" :class="{ open: item.ingredientsExpanded }">
          <span>{{ item.ingredientsExpanded ? '收起明细' : '展开明细' }}</span>
          <el-icon class="ingredients-toggle-chevron" :class="{ open: item.ingredientsExpanded }"><ArrowDown /></el-icon>
        </span>
            </button>
          </div>
          
          <Transition
            name="ingredient-expand"
            @enter="enterIngredientPanel"
            @after-enter="afterIngredientPanel"
            @leave="leaveIngredientPanel"
            @after-leave="afterIngredientPanel"
          >
            <div v-if="item.ingredientsExpanded" class="ingredient-expand-panel">
              <div v-if="item.ingredients.length" class="ingredient-table">
                <div class="ingredient-table-head"><span>有效成分</span><span>每单位含量</span><span>每日摄入</span></div>
                <div v-for="ingredient in item.ingredients" :key="ingredient.id || ingredient.key" class="ingredient-table-row">
                  <strong>{{ ingredient.name }}</strong>
                  <span>{{ formatDecimal(ingredient.amountPerUnit) }} {{ ingredient.unit }}</span>
                  <span>{{ formatDecimal(ingredient.dailyIngredientAmount) }} {{ ingredient.dailyIngredientUnit }}</span>
                </div>
              </div>
              <span v-else class="muted-text">暂无有效成分</span>
            </div>
          </Transition>
        </article></div>
      </section>
      <section class="panel nutrient-panel"><div class="panel-heading"><div><h2>每日营养元素摄入</h2><p>按相同有效成分自动合并统计</p></div><span class="sort-hint">拖动元素行调整顺序</span></div><div v-if="!nutrients.length" class="empty-nutrients"><strong>暂无有效成分</strong><span>启用补剂后，这里会显示每日营养元素摄入量。</span></div><div v-else class="nutrient-list"><div v-for="(nutrient, index) in nutrients" :key="nutrient.orderKey || nutrient.key" :data-nutrient-key="nutrient.orderKey || nutrient.key" :data-nutrient-index="index" :class="{ 'nutrient-row': true}"><div class="nutrient-copy"><strong>{{ nutrient.name }}</strong><span>{{ nutrient.sources.join('、') }}</span></div><b>{{ formatDecimal(nutrient.amount) }} {{ nutrient.unit }}</b></div></div></section>
    </div>
    <el-dialog v-model="dialogVisible" :title="editingId == null ? '添加补剂' : '编辑补剂'" width="760px" top="5vh" destroy-on-close class="supplement-dialog"><div class="dialog-subtitle">只记录长期补剂计划及其每日有效成分，不包含服用时间或打卡信息。</div><div class="dialog-form"><div class="field"><label><i>*</i> 补剂名称</label><el-input v-model="form.name" placeholder="例如：维生素D3" /></div><div class="field full-field"><label>补剂说明</label><el-input v-model="form.description" placeholder="可选，例如：用于日常营养补充" /></div><div class="field"><label><i>*</i> 每日用量</label><el-input v-model="form.dailyAmount" type="number" min="0" step="any" placeholder="例如：1" /></div><div class="field"><label><i>*</i> 用量单位</label><el-input v-model="form.unit" placeholder="例如：粒、片、包" /></div><div class="field"><label>状态</label><el-select v-model="form.status" placeholder="请选择状态"><el-option label="使用中" value="ACTIVE" /><el-option label="暂停使用" value="PAUSED" /></el-select></div><div class="ingredient-section full-field"><div class="section-heading"><div><label>有效成分</label><p>填写每单位补剂中的含量，系统会按每日用量自动统计。</p></div><el-button text type="primary" @click="addIngredient">添加有效成分</el-button></div><div v-if="!form.ingredients.length" class="ingredient-empty">暂未添加有效成分</div><div class="ingredient-list"><div v-for="(ingredient, index) in form.ingredients" :key="ingredient.clientId" class="ingredient-editor" :data-ingredient-index="index"><div class="ingredient-row"><el-autocomplete v-model="ingredient.ingredientName" class="ingredient-name" value-key="ingredientName" :fetch-suggestions="queryIngredientOptions" placeholder="成分名称，如：维生素D3" @select="onIngredientOptionSelect(ingredient, $event)" @blur="onIngredientNameBlur(ingredient)" /><el-input v-model="ingredient.amountPerUnit" class="ingredient-amount" type="number" min="0" step="any" placeholder="含量" /><el-select v-model="ingredient.unit" class="ingredient-unit" @change="onIngredientUnitChange(ingredient)"><el-option label="μg" value="μg" /><el-option label="mg" value="mg" /><el-option label="g" value="g" /><el-option label="IU" value="IU" /></el-select><el-button text circle class="danger-button" :icon="Delete" aria-label="删除有效成分" @click="removeIngredient(index)" /></div><div v-if="ingredient.unit === 'IU'" class="iu-conversion-panel"><div><strong>IU 换算关系</strong><span>可选；用于与质量单位统一统计</span></div><div class="conversion-input"><span>1 IU =</span><el-input v-model="ingredient.iuConversionFactor" type="number" min="0" step="any" placeholder="换算数值" /><el-select v-model="ingredient.iuConversionUnit"><el-option label="μg" value="μg" /><el-option label="mg" value="mg" /><el-option label="g" value="g" /></el-select></div><small>不同有效成分的 IU 定义可能不同，请按产品标签填写。</small></div></div></div><p class="ingredient-tip">提示：相同有效成分会按 ingredientKey 合并；mg、g、μg 会自动换算，IU 仅在填写换算关系后参与质量统计。</p></div><div class="field full-field"><label>备注</label><el-input v-model="form.remark" type="textarea" :autosize="{ minRows: 4, maxRows: 8 }" placeholder="可选" /></div></div><template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveSupplement">保存补剂</el-button></template></el-dialog>
  </div>
</template>

<style scoped>
.supplements-page{min-height:100%;padding:32px 36px 48px;color:#111318}.panel-heading,.section-heading,.supplement-title-row,.ingredient-row,.conversion-input{display:flex;align-items:center}.breadcrumb{color:#8a939e;font-size:14px;margin-bottom:12px}.breadcrumb span{margin:0 8px;color:#c0c6cd}h1{margin:0;font-size:32px;letter-spacing:-.04em}.panel-heading p,.section-heading p{margin:8px 0 0;color:#8a939e;font-size:14px}.stats-grid{display:grid;grid-template-columns:repeat(3,1fr);gap:16px;margin-bottom:20px}.stat-card,.panel{background:#fff;border:1px solid rgba(15,23,42,.08);border-radius:14px}.stat-card{padding:20px 22px}.stat-card span,.stat-card small{display:block;color:#8a939e}.stat-card strong{display:block;margin:8px 0 4px;font-size:30px;letter-spacing:-.04em}.content-grid{display:grid;grid-template-columns:minmax(0,1.65fr) minmax(280px,.78fr);gap:20px;align-items:start}.panel{padding:24px}.panel-heading{justify-content:space-between;gap:16px;margin-bottom:18px}.panel-heading h2{margin:0;font-size:20px}.sort-hint{color:#9aa2ab;font-size:13px}.supplement-list{display:grid;gap:10px}.supplement-item{position:relative;display:grid;grid-template-columns:minmax(180px,1fr) minmax(170px,1.2fr) auto auto;gap:18px;align-items:center;padding:18px 12px;border-top:1px solid #eef0f2;cursor:grab}.supplement-item:active{cursor:grabbing}.supplement-item:first-child{border-top:0}.supplement-item:hover{background:#fafbfc;border-radius:12px}.supplement-item-main{display:flex;align-items:center;gap:12px;min-width:0}.supplement-copy{min-width:0}.supplement-title-row{gap:8px}.supplement-title-row h3{margin:0;font-size:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.status-pill{padding:3px 7px;border-radius:99px;color:#52745c;background:#edf6ef;font-size:11px;white-space:nowrap}.status-pill.paused{color:#8a6d3b;background:#fff7e6}.supplement-description{margin:5px 0 0;color:#8a939e;font-size:12px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.section-label{display:block;color:#9aa2ab;font-size:12px;margin-bottom:7px}.ingredient-chips{display:flex;flex-wrap:wrap;gap:6px}.ingredient-chip{padding:5px 8px;color:#46525e;background:#f3f5f6;border-radius:7px;font-size:12px}.muted-text{color:#b1b7bd;font-size:12px}.supplement-item-actions{display:flex;opacity:0;transition:opacity .15s ease}.supplement-item:hover .supplement-item-actions,.supplement-item:focus-within .supplement-item-actions{opacity:1}.danger-button{color:#9099a2}.danger-button:hover{color:#d85b5b;background:#fff1f1}.nutrient-list{display:grid;gap:2px}.nutrient-row{position:relative;display:flex;align-items:center;cursor:grab;gap:12px;padding:15px 0;border-top:1px solid #eef0f2}.nutrient-row:first-child{border-top:0}.nutrient-row:active{cursor:grabbing}.nutrient-copy{min-width:0;flex:1}.nutrient-row strong,.nutrient-row span{display:block}.nutrient-row span{margin-top:5px;color:#9aa2ab;font-size:12px}.nutrient-row b{white-space:nowrap;font-size:15px}.nutrient-row-drag{opacity:.98;cursor:grabbing;transform:scale(1.01);box-shadow:0 8px 20px #18181b1c}.empty-nutrients{min-height:120px;text-align:center}.dialog-subtitle{margin-bottom:22px;color:#8a939e;font-size:13px}.dialog-form{display:grid;grid-template-columns:1fr 1fr;gap:18px}.field{min-width:0}.full-field{grid-column:1/-1}.field label,.ingredient-section>.section-heading label{display:block;margin-bottom:8px;color:#5e6974;font-size:14px}.field label i{color:#ef6b6b;font-style:normal}.ingredient-section{padding-top:4px}.section-heading{justify-content:space-between;align-items:flex-start;margin-bottom:12px}.section-heading p{margin-top:0}.section-heading .el-button{padding-top:0}.ingredient-editor{padding:12px;margin-top:10px;border:1px solid #e6eaed;border-radius:12px}.ingredient-row{gap:9px;cursor:grab;transition:background .15s ease}.ingredient-row:active{cursor:grabbing}.ingredient-name{flex:1.4}:deep(.ingredient-row > .el-autocomplete.ingredient-name){flex:1.4 1 0;min-width:0;width:0}.ingredient-amount{flex:.8}.ingredient-unit{width:108px}.iu-conversion-panel{margin-top:10px;padding:12px;border-radius:10px;background:#f7f8f9}.iu-conversion-panel>div:first-child strong,.iu-conversion-panel>div:first-child span{display:block}.iu-conversion-panel strong{color:#4d5964;font-size:13px}.iu-conversion-panel span,.iu-conversion-panel small{color:#919aa3;font-size:12px}.conversion-input{gap:8px;margin-top:10px}.conversion-input>span{color:#5e6974;white-space:nowrap}.conversion-input .el-input{width:150px}.conversion-input .el-select{width:92px}.iu-conversion-panel small{display:block;margin-top:8px}.ingredient-tip{margin:12px 0 0;color:#9aa2ab;font-size:12px;line-height:1.6}:deep(.supplement-dialog .el-dialog){max-width:calc(100vw - 32px);border-radius:18px}.supplement-dialog:deep(.el-dialog__body){max-height:76vh;overflow-y:auto}.supplement-dialog:deep(.el-dialog__footer){padding-top:8px}@media(max-width:1000px){.supplement-item{grid-template-columns:1fr 1fr auto}.supplement-item-actions{grid-column:3;grid-row:1/span 2}}@media(max-width:720px){.supplements-page{padding:24px 16px 36px}.stats-grid,.content-grid,.dialog-form{grid-template-columns:1fr}.full-field{grid-column:auto}.panel{padding:18px}.supplement-item{grid-template-columns:1fr auto;gap:12px}.supplement-item-ingredients{grid-column:1/-1}.supplement-item-actions{grid-column:2;grid-row:auto;opacity:1}.ingredient-row{flex-wrap:wrap}.ingredient-name,.ingredient-amount{flex:1 1 42%}.ingredient-unit{flex:1 1 42%;width:auto}.ingredient-row .danger-button{margin-left:auto}}

.supplement-item{cursor:grab;transition:border-color .18s,background-color .18s,opacity .18s,transform .2s,box-shadow .2s}
.supplement-item:hover{border-color:var(--border-strong);background:#fdfdfd}
.supplement-item.supplement-item-drag{opacity:.98;cursor:grabbing;transform:scale(1.015);box-shadow:0 8px 20px #18181b1c}
.ingredient-editor{cursor:grab;transition:opacity .18s,transform .2s,box-shadow .2s,background-color .18s}
.ingredient-editor:active{cursor:grabbing}
.ingredient-editor.ingredient-editor-drag{opacity:.98;cursor:grabbing;transform:scale(1.01);box-shadow:0 6px 16px #18181b1c}

/* Compact vertical supplement details. */
.supplement-item {
  display: block;
  width: 100%;
  min-width: 0;
  cursor: grab;
  transition: border-color .18s, background-color .18s, opacity .18s, transform .2s, box-shadow .2s;
}
.supplement-item:hover { border-color: var(--border-strong); background: #fdfdfd; }
.supplement-item.supplement-item-drag { opacity: .98; cursor: grabbing; transform: scale(1.015); box-shadow: 0 8px 20px #18181b1c; }

.supplement-main-row {
  display: grid;
  grid-template-columns: minmax(220px, 1.35fr) minmax(150px, .9fr) minmax(170px, 1fr);
  align-items: center;
  column-gap: 20px;
  width: 100%;
  min-width: 0;
}
.supplement-info { align-items: center; display: flex; gap: 12px; min-width: 0; }
.supplement-copy { flex: 1 1 auto; min-width: 220px; }
.supplement-title-row { align-items: center; display: flex; gap: 8px; min-width: 0; }
.supplement-title-row h3 { flex: 0 1 auto; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.supplement-item-actions { align-items: center; display: flex; flex-shrink: 0; gap: 2px; margin-left: auto; }

.supplement-dose-row {
  align-items: center;
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  min-height: 44px;
  min-width: 0;
  margin: 0;
  padding: 0;
}
.dose-label { color: #7b858f; font-size: 12px; white-space: nowrap; }
.supplement-dose-row strong { color: #27313a; font-size: 14px; font-weight: 650; white-space: nowrap; }
.dose-remark { color: #929aa2; font-size: 12px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.ingredients-toggle {
  align-items: center;
  background: transparent;
  border: 0;
  border-radius: 9px;
  color: #14171f;
  cursor: pointer;
  display: flex;
  font: inherit;
  justify-content: space-between;
  margin: 2px -8px 0;
  min-width: 0;
  padding: 7px 8px;
  text-align: left;
  transition: background 0.16s ease;
  width: calc(100% + 16px);
}
.ingredients-toggle:hover { background: #f5f7fa; }
.ingredients-toggle-label { color: #374151; font-size: 13px; font-weight: 600; white-space: nowrap; }
.ingredients-toggle-label b { color: #8a93a3; font-size: 12px; font-weight: 500; margin-left: 6px; }
.ingredients-toggle-action {
  align-items: center;
  background: #f3f5f8;
  border: 1px solid #e6e9ef;
  border-radius: 999px;
  color: #525a68;
  display: inline-flex;
  font-size: 12px;
  font-weight: 500;
  gap: 4px;
  padding: 3px 9px 3px 10px;
  transition: background 0.16s ease, border-color 0.16s ease, color 0.16s ease;
  white-space: nowrap;
}
.ingredients-toggle:hover .ingredients-toggle-action,
.ingredients-toggle-action.open {
  background: #ffffff;
  border-color: #d3d9e3;
  color: #14171f;
}
.ingredients-toggle-chevron {
  font-size: 12px;
  transition: transform 0.2s cubic-bezier(0.2, 0.8, 0.2, 1);
}
.ingredients-toggle-chevron.open { transform: rotate(180deg); }

.ingredient-preview { color: #7d8790; font-size: 12px; line-height: 1.5; min-height: 18px; overflow: hidden; padding-top: 6px; text-overflow: ellipsis; white-space: nowrap; }
.ingredient-expand-panel { margin-top: 16px; min-width: 0; width: 100%; }
.ingredient-expand-enter-active, .ingredient-expand-leave-active { overflow: hidden; transition: height .2s ease, opacity .2s ease; }
.ingredient-table { font-size: 12px; min-width: 0; width: 100%; }
.ingredient-table-head, .ingredient-table-row { display: grid; gap: 12px; grid-template-columns: minmax(200px, 1.4fr) minmax(160px, 1fr) minmax(160px, 1fr); min-width: 0; padding: 8px 0; }
.ingredient-table-head { color: #9aa2aa; font-size: 11px; }
.ingredient-table-row { border-top: 1px solid #eef0f2; color: #27313a; }
.ingredient-table-row strong { font-weight: 650; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.ingredient-table-row span { color: #3d4851; white-space: nowrap; }

@media (max-width: 1000px) {
  .supplement-main-row { grid-template-columns: minmax(180px, 1.2fr) minmax(135px, .9fr) minmax(150px, 1fr); column-gap: 14px; }
  .supplement-copy { min-width: 180px; }
  .ingredient-table-head, .ingredient-table-row { grid-template-columns: minmax(160px, 1.2fr) minmax(120px, 1fr) minmax(120px, 1fr); }
}
@media (max-width: 720px) {
  .supplement-main-row { grid-template-columns: 1fr; row-gap: 8px; }
  .supplement-info { align-items: flex-start; }
  .supplement-copy { min-width: 0; }
  .supplement-dose-row { min-height: 40px; }
  .ingredients-toggle { border-top: 1px solid #eef0f2; padding-top: 10px; }
  .ingredient-table-head, .ingredient-table-row { gap: 6px; grid-template-columns: minmax(0, 1.2fr) minmax(72px, 1fr) minmax(72px, 1fr); }
}



/* Mobile pages keep native vertical scrolling and do not initialize drag sorting. */
@media (pointer: coarse), (max-width: 767px) {
  .sort-hint {
    display: none;
  }

  .supplement-item,
  .ingredient-editor,
  .nutrient-row {
    cursor: default;
    touch-action: pan-y;
  }
}
</style>
