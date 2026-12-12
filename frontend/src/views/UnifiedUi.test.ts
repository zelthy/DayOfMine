import { flushPromises, shallowMount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import Sortable from 'sortablejs'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import JobsView from './JobsView.vue'
import BoardView from './BoardView.vue'
import DashboardView from './DashboardView.vue'

vi.mock('sortablejs', () => ({ default: { create: vi.fn(() => ({ destroy: vi.fn() })) } }))
const jobs = [
  { id: 1, companyName: 'Alpha', positionName: 'Backend', statusCode: 'WAITING', boardStage: 'waiting', recruitmentType: 'DAILY_INTERNSHIP' },
  { id: 2, companyName: 'Beta', positionName: 'Frontend', statusCode: 'APPLIED', boardStage: 'submitted', recruitmentType: 'SOCIAL' },
]
const globals = { plugins: [ElementPlus] }
describe('unified workspace interactions', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(api, 'get').mockImplementation(async path => ({ data:
      path === '/job-applications' ? { content: jobs, totalElements: jobs.length } :
      path === '/application-statuses' ? [] :
      path === '/dashboard' ? { jobFunnel: {}, applications: 2 } :
      path === '/dashboard/layout' ? { learningOrder: [], todoSectionOrder: ['TODAY', 'UPCOMING', 'PENDING'], topLevelCardOrder: ['stats-learning', 'stats-applications', 'stats-interview', 'learning', 'todo'] } :
      path === '/study-directions' ? [{ id: 1, name: 'Java', sortOrder: 0 }] :
      path === '/study-plans' ? [{ id: 1, directionId: 1, title: 'JavaWeb', status: 'IN_PROGRESS', progress: 50 }] :
      path === '/todos' ? [{ id: 2, title: '已经完成的事项', section: 'PENDING', completed: true }, { id: 1, title: '待处理事项', section: 'PENDING', completed: false }, { id: 3, title: '另一项待办', section: 'PENDING', completed: false }] : []
    }))
  })
  it('switches between list and board and shares the search without writing job data', async () => {
    const write = vi.spyOn(api, 'put')
    const wrapper = shallowMount(JobsView, { global: globals })
    await flushPromises()
    expect(wrapper.find('.table-card').exists()).toBe(true)
    expect(wrapper.findComponent(BoardView).exists()).toBe(false)
    const search = wrapper.findComponent({ name: 'ElInput' })
    search.vm.$emit('update:modelValue', 'Beta')
    await wrapper.findAll('.view-switch button')[1]!.trigger('click')
    expect(wrapper.find('.table-card').exists()).toBe(false)
    expect(wrapper.getComponent(BoardView).props('search')).toBe('Beta')
    await wrapper.findAll('.view-switch button')[0]!.trigger('click')
    expect(wrapper.find('.table-card').exists()).toBe(true)
    expect(wrapper.findComponent(BoardView).exists()).toBe(false)
    expect(write).not.toHaveBeenCalled()
    wrapper.unmount()
  })
  it('filters board cards and disables reordering while a partial list is shown', async () => {
    const write = vi.spyOn(api, 'put')
    const wrapper = shallowMount(BoardView, { props: { search: '' }, global: globals })
    await flushPromises()
    expect(wrapper.findAll('.job-card')).toHaveLength(2)
    await wrapper.setProps({ search: '  BACKEND  ' })
    await flushPromises()
    expect(wrapper.findAll('.job-card')).toHaveLength(1)
    expect(wrapper.get('.job-card').text()).toContain('Alpha')
    expect(vi.mocked(Sortable.create).mock.calls.at(-1)?.[1]?.disabled).toBe(true)
    await wrapper.setProps({ search: '' })
    await flushPromises()
    expect(wrapper.findAll('.job-card')).toHaveLength(2)
    expect(vi.mocked(Sortable.create).mock.calls.at(-1)?.[1]?.disabled).toBe(false)
    expect(write).not.toHaveBeenCalled()
    wrapper.unmount()
  })
  it('keeps completed tasks available behind an explicit reveal without changing completion', async () => {
    const write = vi.spyOn(api, 'patch')
    const wrapper = shallowMount(DashboardView, { global: globals })
    await flushPromises()
    expect(wrapper.text()).toContain('待处理事项')
    expect(api.get).toHaveBeenCalledWith('/dashboard', { params: { includeDetails: false } })
    expect(wrapper.text()).toContain('JavaWeb')
    expect(wrapper.text()).not.toContain('添加一个学习计划，开始行动')
    expect(wrapper.find('.completed-todos .todo-list').exists()).toBe(false)
    await wrapper.get('.completed-todos .completed-toggle').trigger('click')
    expect(wrapper.get('.completed-todos .todo-list').text()).toContain('已经完成的事项')
    expect(write).not.toHaveBeenCalled()
    wrapper.unmount()
  })
  it('reorders visible tasks using the full section index when completed tasks are folded', async () => {
    const move = vi.spyOn(api, 'patch').mockResolvedValue({ data: {} })
    const wrapper = shallowMount(DashboardView, { global: globals })
    await flushPromises()
    const list = wrapper.get('.todo-section[data-section-key="PENDING"] .todo-list')
    const rows = list.findAll('.todo-row')
    const call = [...vi.mocked(Sortable.create).mock.calls].reverse().find(([el]) => el === list.element)
    expect(call).toBeTruthy()
    list.element.appendChild(rows[0]!.element)
    await call![1]?.onEnd?.({ item: rows[0]!.element, oldIndex: 0, newIndex: 1 } as any)
    await flushPromises()
    expect(move).toHaveBeenCalledWith('/todos/1/move', { sortOrder: 2 })
    wrapper.unmount()
  })
})
