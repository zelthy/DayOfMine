export function getErrorMessage(error: unknown, fallback: string): string {
  const err = error as {
    response?: { data?: { message?: unknown; detail?: unknown } }
  } | null | undefined
  const msg = err?.response?.data?.message ?? err?.response?.data?.detail
  return typeof msg === 'string' && msg.trim() ? msg : fallback
}

export function isConfirmCancelled(error: unknown): boolean {
  return error === 'cancel' || error === 'close'
}
