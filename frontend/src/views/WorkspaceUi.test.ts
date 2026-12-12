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

  it('renders roadmap header, stage cards, task rows, resources and progress', async () => {
    vi.spyOn(api, 'get').mockImplementation(async path => ({
      data: path === '/study-roadmaps'
        ? [{ id: 10, name: 'Agent开发', sortOrder: 0 }]
        : path === '/study-directions'
          ? [{ id: 1, roadmapId: 10, stageCode: 'STAGE 1', name: 'Java 后端', color: '#2563eb', status: 'ACTIVE', sortOrder: 0, archived: false }]
          : [{ id: 7, directionId: 1, title: 'Spring Boot', status: 'COMPLETED', progress: 100, priority: 'MEDIUM',
               resources: '[{"title":"官方文档","url":"https://spring.io"}]', notes: '复习事务' }],
    }))
    const wrapper = shallowMount(StudyView, { global: { plugins: [createPinia(), ElementPlus] } })
    await flushPromises()
    expect(wrapper.find('.sr-header-card').text()).toContain('Agent开发')
    expect(wrapper.find('.sr-stage-group').text()).toContain('Java 后端')
    expect(wrapper.find('.sr-task-row').text()).toContain('Spring Boot')
    expect(wrapper.find('.sr-res-link').attributes('href')).toBe('https://spring.io/')
    expect(wrapper.find('.sr-header-progress').text()).toContain('100%')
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
