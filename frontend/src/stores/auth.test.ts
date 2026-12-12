import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { useAuthStore } from './auth'

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.restoreAllMocks()
  })

  it('stores authenticated user after login', async () => {
    vi.spyOn(api, 'post').mockResolvedValueOnce({
      data: {
        accessToken: 'test-access-token',
        user: { id: 1, username: 'tester', email: 'tester@example.com', displayName: '测试用户', role: 'ADMIN' },
      },
    })
    const auth = useAuthStore()
    await auth.login('tester', 'password')
    expect(auth.authenticated).toBe(true)
    expect(auth.user?.displayName).toBe('测试用户')
  })

  it('clears state even when remote logout fails', async () => {
    vi.spyOn(api, 'post').mockRejectedValueOnce(new Error('offline'))
    const auth = useAuthStore()
    auth.user = { id: 1, username: 'tester', email: 'tester@example.com', displayName: '测试用户', role: 'ADMIN' }
    await expect(auth.logout()).rejects.toThrow('offline')
    expect(auth.user).toBeNull()
    expect(auth.authenticated).toBe(false)
  })
})
