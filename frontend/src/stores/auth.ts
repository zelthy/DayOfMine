import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { api, setAccessToken } from '../api/client'
import type { User } from '../types'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<User | null>(null)
  const ready = ref(false)
  const authenticated = computed(() => !!user.value)

  function applySession(data: { accessToken: string; user: User }) {
    setAccessToken(data.accessToken)
    user.value = data.user
  }

  async function login(identity: string, password: string) {
    const { data } = await api.post('/auth/login', { identity, password })
    applySession(data)
    ready.value = true
  }

  async function restore() {
    try {
      const { data } = await api.post('/auth/refresh', undefined, { _silent: true } as any)
      applySession(data)
    } catch {
      user.value = null
    } finally {
      ready.value = true
    }
  }

  async function logout() {
    try {
      await api.post('/auth/logout')
    } finally {
      setAccessToken(null)
      user.value = null
    }
  }

  return { user, ready, authenticated, login, restore, logout }
})
