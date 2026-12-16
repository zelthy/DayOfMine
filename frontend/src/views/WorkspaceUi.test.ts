import { createPinia } from 'pinia'
import { flushPromises, shallowMount } from '@vue/test-utils'
import ElementPlus from 'element-plus'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import StudyView from './StudyView.vue'
import ActionButton from '../components/ActionButton.vue'

vi.mock('vue-router', () => ({ useRoute: () => ({ params: {} }) }))

describe('restored workspace UI', () => {
  beforeEach(() => { vi.restoreAllMocks(); localStorage.clear() })

  it('renders the roadmap and edits task reference links without obsolete fields', async () => {
    vi.spyOn(api, 'get').mockImplementation(async path => ({
      data: path === '/study-roadmaps'
        ? [{ id: 10, name: 'Agent开发', sortOrder: 0 }]
        : path === '/study-directions'
          ? [{ id: 1, roadmapId: 10, stageCode: 'STAGE 1', name: 'Java 后端', color: '#2563eb', status: 'ACTIVE', sortOrder: 0, archived: false }]
          : [{ id: 7, directionId: 1, title: 'Spring Boot', status: 'COMPLETED', progress: 100, priority: 'MEDIUM',
               resources: '[{"title":"官方文档","url":"https://spring.io","scope":"仅看 P1–20"}]', notes: '复习事务' }],
    }))
    const put = vi.spyOn(api, 'put').mockResolvedValue({ data: {} })
    const wrapper = shallowMount(StudyView, {
      global: { plugins: [createPinia(), ElementPlus], renderStubDefaultSlot: true },
    })
    await flushPromises()
    expect(wrapper.find('.sr-header-card').text()).toContain('Agent开发')
    expect(wrapper.find('.sr-stage-group').text()).toContain('Java 后端')
    expect(wrapper.find('.sr-task-row').text()).toContain('Spring Boot')
    expect(wrapper.find('.sr-res-link').attributes('href')).toBe('https://spring.io/')
    expect(wrapper.find('.sr-res-link').text()).toBe('官方文档')
    expect(wrapper.find('.sr-task-row').text()).not.toContain('仅看 P1–20')
    expect(wrapper.find('.sr-header-progress').text()).toContain('100%')

    wrapper.get('.sr-row-more').getComponent({ name: 'ElDropdown' }).vm.$emit('command', 'edit')
    await flushPromises()
    const row = wrapper.get('.sr-res-row')
    expect(row.findAll('el-input-stub').map(input => input.attributes('placeholder')))
      .toEqual(['名称', 'https://...'])
    row.element.closest('form')!.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    await flushPromises()
    expect(put).toHaveBeenCalledWith('/study-plans/7', expect.objectContaining({
      resources: JSON.stringify([{ label: '官方文档', url: 'https://spring.io/' }]),
    }))
    wrapper.unmount()
  })

  it('keeps compact job actions accessible without restoring full text buttons', async () => {
    const wrapper = shallowMount(ActionButton, { props: { kind: 'edit', compact: true },
      global: { plugins: [ElementPlus] } })
    expect(wrapper.classes()).toContain('action-button--icon')
    expect(wrapper.attributes('aria-label')).toBe('编辑')
    expect(wrapper.find('span').exists()).toBe(false)
    await wrapper.trigger('click')
    expect(wrapper.emitted('click')).toHaveLength(1)
    wrapper.unmount()
  })
})
