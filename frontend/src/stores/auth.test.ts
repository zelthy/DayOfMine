import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../api/client'
import { useAuthStore } from './auth'

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.restoreAllMocks()
  })

  it('stores authenticated user after password-only login', async () => {
    const postSpy = vi.spyOn(api, 'post').mockResolvedValueOnce({
      data: {
        accessToken: 'test-access-token',
        user: { id: 2, username: 'Yang', email: 'yang@example.com', displayName: 'Yang', role: 'USER' },
      },
    })
    const auth = useAuthStore()
    await auth.login('password')
    expect(postSpy).toHaveBeenCalledWith('/auth/login', { password: 'password' }, { _silent: true })
    expect(auth.authenticated).toBe(true)
    expect(auth.user?.displayName).toBe('Yang')
  })

  it('clears state even when remote logout fails', async () => {
    vi.spyOn(api, 'post').mockRejectedValueOnce(new Error('offline'))
    const auth = useAuthStore()
    auth.user = { id: 2, username: 'Yang', email: 'yang@example.com', displayName: 'Yang', role: 'USER' }
    await expect(auth.logout()).rejects.toThrow('offline')
    expect(auth.user).toBeNull()
    expect(auth.authenticated).toBe(false)
  })
})
