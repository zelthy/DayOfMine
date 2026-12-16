import { ElMessage } from 'element-plus'

export function getErrorMessage(error: unknown, fallback: string): string {
  const err = error as {
    response?: { data?: { message?: unknown; detail?: unknown } }
  } | null | undefined
  const msg = err?.response?.data?.message ?? err?.response?.data?.detail
  return typeof msg === 'string' && msg.trim() ? msg : fallback
}

export function notifyApiError(error: unknown, fallback: string): void {
  if ((error as { _toastShown?: boolean } | null | undefined)?._toastShown) return
  ElMessage.error(getErrorMessage(error, fallback))
}

export function isConfirmCancelled(error: unknown): boolean {
  if (error === 'cancel' || error === 'close') return true
  const action = (error as { action?: unknown } | null | undefined)?.action
  return action === 'cancel' || action === 'close'
}
