<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { getErrorMessage } from '../utils/apiError'

type FeedbackType = '' | 'error' | 'warn' | 'success'

const password = ref('')
const showPassword = ref(false)
const capsLockOn = ref(false)
const loading = ref(false)
const unlocked = ref(false)
const shaking = ref(false)
const feedbackType = ref<FeedbackType>('')
const feedbackMessage = ref('')
const lockSeconds = ref(0)
const passwordInput = ref<HTMLInputElement | null>(null)

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

let lockTimer: ReturnType<typeof setInterval> | null = null
let shakeTimer: ReturnType<typeof setTimeout> | null = null

const formattedDate = computed(() =>
  new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    weekday: 'long',
  }).format(new Date()),
)

const isLocked = computed(() => lockSeconds.value > 0)
const isDisabled = computed(() => loading.value || isLocked.value || unlocked.value)

function clearLockTimer() {
  if (lockTimer) {
    clearInterval(lockTimer)
    lockTimer = null
  }
  lockSeconds.value = 0
}

function triggerShake() {
  shaking.value = false
  if (shakeTimer) clearTimeout(shakeTimer)
  void nextTick(() => {
    shaking.value = true
    shakeTimer = setTimeout(() => {
      shaking.value = false
    }, 360)
  })
}

function setFeedback(type: FeedbackType, message: string) {
  feedbackType.value = type
  feedbackMessage.value = message
  if (type === 'error') triggerShake()
}

function startRateLimit(seconds: number) {
  clearLockTimer()
  lockSeconds.value = Math.max(1, Math.min(seconds, 600))
  setFeedback('warn', `尝试次数过多，请 ${lockSeconds.value} 秒后再试`)
  lockTimer = setInterval(() => {
    lockSeconds.value -= 1
    if (lockSeconds.value <= 0) {
      clearLockTimer()
      setFeedback('', '')
      void nextTick(() => passwordInput.value?.focus())
      return
    }
    feedbackMessage.value = `尝试次数过多，请 ${lockSeconds.value} 秒后再试`
  }, 1000)
}

function togglePassword() {
  if (isDisabled.value) return
  showPassword.value = !showPassword.value
  void nextTick(() => passwordInput.value?.focus())
}

function onKeyState(event: KeyboardEvent) {
  if (typeof event.getModifierState === 'function') {
    capsLockOn.value = event.getModifierState('CapsLock')
  }
}

function onInput() {
  if (feedbackType.value === 'error' || feedbackType.value === 'warn') {
    setFeedback('', '')
  }
}

async function submit() {
  if (isDisabled.value) return
  if (!password.value) {
    setFeedback('error', '请输入访问密码')
    passwordInput.value?.focus()
    return
  }

  setFeedback('', '')
  loading.value = true
  try {
    await auth.login(password.value)
    unlocked.value = true
    setFeedback('success', '验证通过')
    const redirect = String(route.query.redirect || '/dashboard')
    if (redirect.startsWith('/homepage/') && !redirect.startsWith('//')) {
      window.location.assign(redirect)
    } else {
      await router.push(redirect.startsWith('/') && !redirect.startsWith('//') ? redirect : '/dashboard')
    }
  } catch (error: unknown) {
    const err = error as { response?: { status?: number; headers?: Record<string, string | undefined> } } | null
    const status = err?.response?.status
    if (status === 429) {
      const retryHeader = Number(err?.response?.headers?.['retry-after'])
      startRateLimit(Number.isFinite(retryHeader) && retryHeader > 0 ? Math.ceil(retryHeader) : 60)
    } else if (status === 503) {
      setFeedback('warn', getErrorMessage(error, '认证服务暂不可用，请稍后重试'))
      void nextTick(() => passwordInput.value?.focus())
    } else if (status === 401) {
      setFeedback('error', getErrorMessage(error, '密码不正确，请重试'))
      void nextTick(() => {
        passwordInput.value?.focus()
        passwordInput.value?.select()
      })
    } else {
      setFeedback('error', getErrorMessage(error, '登录失败，请稍后重试'))
      void nextTick(() => passwordInput.value?.focus())
    }
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  passwordInput.value?.focus()
})

onBeforeUnmount(() => {
  clearLockTimer()
  if (shakeTimer) clearTimeout(shakeTimer)
})
</script>

<template>
  <main class="paper-login">
    <div class="paper-ambient" aria-hidden="true" />

    <section class="paper-auth-wrap" aria-labelledby="brand-title">
      <header class="paper-brand">
        <div class="paper-logo" aria-hidden="true">
          <img src="/assets/DayOfMine-icon.svg" alt="DayOfMine 项目图标" />
        </div>
        <p class="paper-eyebrow">个人成长空间</p>
        <h1 id="brand-title" class="paper-title">DayOfMine</h1>
        <p class="paper-sub">记录学习、求职与生活的每一天</p>
      </header>

      <form class="paper-form" novalidate @submit.prevent="submit">
        <input
          type="text"
          name="username"
          value="DayOfMine"
          autocomplete="username"
          tabindex="-1"
          aria-hidden="true"
          readonly
          class="paper-sr-only"
        />

        <div
          class="paper-unlock-bar"
          :class="{
            'is-error': feedbackType === 'error',
            'is-warn': feedbackType === 'warn',
            'is-disabled': isDisabled,
            'is-shake': shaking,
          }"
        >
          <input
            ref="passwordInput"
            v-model="password"
            name="password"
            :type="showPassword ? 'text' : 'password'"
            placeholder="输入访问密码，按 Enter 进入"
            aria-label="访问密码"
            autocomplete="current-password"
            :disabled="isDisabled"
            required
            @input="onInput"
            @keydown="onKeyState"
            @keyup="onKeyState"
          />

          <button
            type="button"
            class="paper-eye-btn"
            :aria-label="showPassword ? '隐藏密码' : '显示密码'"
            :aria-pressed="showPassword"
            title="显示 / 隐藏密码"
            :disabled="isDisabled"
            @click="togglePassword"
          >
            <svg
              v-if="!showPassword"
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.75"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7-10-7-10-7Z" />
              <circle cx="12" cy="12" r="3" />
            </svg>
            <svg
              v-else
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="1.75"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M9.9 4.2A10.9 10.9 0 0 1 12 4c6.4 0 10 8 10 8a17.6 17.6 0 0 1-3.2 4.3M6.6 6.6A17.7 17.7 0 0 0 2 12s3.6 8 10 8a10.7 10.7 0 0 0 5.4-1.5" />
              <path d="m2 2 20 20" />
            </svg>
          </button>

          <button
            type="submit"
            class="paper-submit"
            :class="{
              'is-countdown': isLocked,
              'is-success': unlocked,
            }"
            aria-label="进入工作台"
            title="进入工作台"
            :disabled="isDisabled"
          >
            <span v-if="loading" class="paper-spinner" aria-hidden="true" />
            <span v-else-if="isLocked">{{ lockSeconds }}s</span>
            <svg
              v-else-if="unlocked"
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2.4"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="m5 12 4.5 4.5L19 7" />
            </svg>
            <svg
              v-else
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              stroke-width="2"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </button>
        </div>

        <div class="paper-status-row">
          <div class="paper-feedback" :class="feedbackType" role="alert" aria-live="polite">
            <span v-if="feedbackMessage">{{ feedbackMessage }}</span>
          </div>
          <span class="paper-caps" :class="{ visible: capsLockOn }" role="status">Caps Lock</span>
        </div>
      </form>
    </section>

    <footer class="paper-foot">{{ formattedDate }}</footer>
  </main>
</template>

<style scoped>
.paper-login {
  position: relative;
  min-height: 100vh;
  min-height: 100dvh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 28px 86px;
  background: #f9f8f5;
  color: #1b1d20;
  overflow: hidden;
  -webkit-font-smoothing: antialiased;
}

.paper-ambient {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background:
    radial-gradient(680px 420px at 50% 18%, rgba(27, 45, 80, 0.055), transparent 72%),
    radial-gradient(520px 320px at 50% 85%, rgba(208, 189, 162, 0.12), transparent 75%);
}

.paper-auth-wrap {
  position: relative;
  z-index: 2;
  width: min(100%, 468px);
  display: flex;
  flex-direction: column;
  transform: translateY(-2.5vh);
}

.paper-brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  margin-bottom: 42px;
}

.paper-logo {
  width: 72px;
  height: 72px;
  border-radius: 20px;
  overflow: hidden;
  margin-bottom: 24px;
  border: 1px solid rgba(27, 45, 80, 0.09);
  background: #ffffff;
  box-shadow:
    0 2px 6px rgba(27, 45, 80, 0.05),
    0 14px 28px -12px rgba(27, 45, 80, 0.16);
}

.paper-logo img {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: cover;
}

.paper-eyebrow {
  margin: 0 0 10px;
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 0.14em;
  color: #8a867e;
}

.paper-title {
  margin: 0;
  font-family: "Newsreader", "Source Han Serif SC", "Songti SC", "STSong", Georgia, serif;
  font-size: 40px;
  font-weight: 600;
  letter-spacing: -0.02em;
  line-height: 1.15;
  color: #182235;
}

.paper-sub {
  margin: 12px 0 0;
  font-size: 15px;
  line-height: 1.65;
  color: #77746d;
}

.paper-form {
  width: 100%;
}

.paper-sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

.paper-unlock-bar {
  position: relative;
  display: flex;
  align-items: center;
  height: 60px;
  padding: 0 8px 0 22px;
  gap: 6px;
  border-radius: 999px;
  background: #ffffff;
  border: 1px solid #e6e3dc;
  box-shadow:
    0 2px 6px rgba(28, 25, 23, 0.03),
    0 14px 32px -14px rgba(28, 25, 23, 0.1);
  transition:
    border-color 0.2s ease,
    box-shadow 0.2s ease,
    background 0.2s ease;
}

.paper-unlock-bar:hover:not(.is-disabled) {
  border-color: #d5d0c7;
}

.paper-unlock-bar:focus-within:not(.is-disabled) {
  border-color: #1b2d50;
  box-shadow:
    0 0 0 4px rgba(27, 45, 80, 0.08),
    0 16px 36px -14px rgba(27, 45, 80, 0.16);
}

.paper-unlock-bar.is-error {
  border-color: #dc2626;
  box-shadow: 0 0 0 4px rgba(220, 38, 38, 0.09);
}

.paper-unlock-bar.is-warn {
  border-color: #d97706;
  box-shadow: 0 0 0 4px rgba(217, 119, 6, 0.1);
}

.paper-unlock-bar.is-disabled {
  background: #f3f1ec;
  box-shadow: none;
}

.paper-unlock-bar.is-shake {
  animation: paper-shake 0.34s ease;
}

.paper-unlock-bar input {
  flex: 1;
  min-width: 0;
  height: 100%;
  border: 0;
  outline: 0;
  background: transparent;
  font-size: 16px;
  letter-spacing: 0.04em;
  color: #1b1d20;
  padding: 0;
}

.paper-unlock-bar input::placeholder {
  color: #a49f96;
  letter-spacing: 0;
}

.paper-unlock-bar input:disabled {
  cursor: not-allowed;
  color: #8a867e;
}

.paper-eye-btn {
  width: 38px;
  height: 38px;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: #9a958b;
  display: grid;
  place-items: center;
  cursor: pointer;
  flex: none;
  transition:
    background 0.15s ease,
    color 0.15s ease;
}

.paper-eye-btn:hover:not(:disabled) {
  color: #1b2d50;
  background: #f5f3ee;
}

.paper-eye-btn:disabled {
  opacity: 0.35;
  cursor: not-allowed;
}

.paper-submit {
  width: 44px;
  min-width: 44px;
  height: 44px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: #1b2d50;
  color: #ffffff;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  box-shadow: 0 4px 12px rgba(27, 45, 80, 0.22);
  transition:
    background 0.18s ease,
    transform 0.14s ease,
    opacity 0.18s ease;
}

.paper-submit:hover:not(:disabled) {
  background: #253c69;
  transform: translateX(1px);
}

.paper-submit:active:not(:disabled) {
  transform: scale(0.95);
}

.paper-submit:disabled {
  opacity: 0.5;
  cursor: not-allowed;
  box-shadow: none;
}

.paper-submit.is-countdown {
  width: auto;
  padding: 0 14px;
  border-radius: 999px;
  font-size: 12px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}

.paper-submit.is-success {
  background: #1d6f42;
}

.paper-spinner {
  width: 17px;
  height: 17px;
  border: 2px solid currentColor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: paper-spin 0.65s linear infinite;
}

.paper-status-row {
  min-height: 34px;
  margin-top: 12px;
  padding: 0 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 13px;
}

.paper-feedback {
  display: inline-flex;
  align-items: center;
  min-height: 20px;
  line-height: 1.45;
  color: #8a867e;
}

.paper-feedback.error {
  color: #c82828;
}

.paper-feedback.warn {
  color: #b45309;
}

.paper-feedback.success {
  color: #1d6f42;
}

.paper-caps {
  display: inline-flex;
  align-items: center;
  font-size: 11px;
  font-weight: 500;
  color: #9a5b13;
  background: #fef3c7;
  padding: 2px 8px;
  border-radius: 999px;
  opacity: 0;
  transform: translateY(-2px);
  pointer-events: none;
  transition:
    opacity 0.15s ease,
    transform 0.15s ease;
  white-space: nowrap;
}

.paper-caps.visible {
  opacity: 1;
  transform: translateY(0);
}

.paper-foot {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 28px;
  z-index: 2;
  font-size: 12.5px;
  color: #a29d94;
  text-align: center;
  letter-spacing: 0.05em;
}

@keyframes paper-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes paper-shake {
  0%,
  100% {
    transform: translateX(0);
  }
  20% {
    transform: translateX(-6px);
  }
  40% {
    transform: translateX(6px);
  }
  60% {
    transform: translateX(-3px);
  }
  80% {
    transform: translateX(3px);
  }
}

@media (max-width: 640px) {
  .paper-login {
    padding: 32px 22px 68px;
  }
  .paper-logo {
    width: 60px;
    height: 60px;
    border-radius: 16px;
  }
  .paper-title {
    font-size: 32px;
  }
  .paper-sub {
    font-size: 14px;
  }
  .paper-unlock-bar {
    height: 54px;
    padding: 0 7px 0 18px;
  }
  .paper-submit {
    width: 40px;
    min-width: 40px;
    height: 40px;
  }
}
</style>
