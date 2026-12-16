import { businessDateString } from './businessDate'

function pad2(value: number) {
  return String(value).padStart(2, '0')
}

export function parseYmd(ymd: string): Date {
  const [y, m, d] = ymd.split('-').map(Number)
  return new Date(y || 1970, (m || 1) - 1, d || 1)
}

export function formatYmd(date: Date): string {
  return `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}`
}

export function addDaysToYmd(base: string, days: number): string {
  const d = parseYmd(base)
  d.setDate(d.getDate() + days)
  return formatYmd(d)
}

export function nextMondayYmd(base: string): string {
  const d = parseYmd(base)
  const day = d.getDay()
  d.setDate(d.getDate() + (day === 0 ? 1 : 8 - day))
  return formatYmd(d)
}

export function weekdayLabel(ymd: string): string {
  const names = ['日', '一', '二', '三', '四', '五', '六']
  return '周' + names[parseYmd(ymd).getDay()]
}

export function formatShortRelativeYmd(value?: string | null): string {
  if (!value) return ''
  const today = businessDateString()
  if (value === today) return '今天'
  if (value === addDaysToYmd(today, 1)) return '明天'
  if (value === addDaysToYmd(today, 2)) return '后天'
  const d = parseYmd(value)
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

export function formatMonthDay(value?: string | null): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return date.toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}

export function formatDateTimeShort(value?: string | null, fallback = ''): string {
  if (!value) return fallback
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return fallback
  return date.toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
}

export function toLocalDateTimeString(value?: string | null): string {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return (
    `${date.getFullYear()}-${pad2(date.getMonth() + 1)}-${pad2(date.getDate())}` +
    `T${pad2(date.getHours())}:${pad2(date.getMinutes())}:${pad2(date.getSeconds())}`
  )
}

export function toLocalDate(value?: string | null): string {
  const local = toLocalDateTimeString(value)
  return local ? local.slice(0, 10) : ''
}

export function toLocalTime(value?: string | null): string {
  const local = toLocalDateTimeString(value)
  return local ? local.slice(11, 19) : ''
}

export function formatNoteListDate(value: string): string {
  const day = new Date(value)
  const today = new Date()
  const options: Intl.DateTimeFormatOptions =
    day.toDateString() === today.toDateString()
      ? { hour: '2-digit', minute: '2-digit', hour12: false }
      : {
          month: '2-digit',
          day: '2-digit',
          ...(day.getFullYear() !== today.getFullYear() ? { year: 'numeric' as const } : {}),
        }
  return new Intl.DateTimeFormat('zh-CN', options).format(day)
}

export function formatNoteFullDate(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
  }).format(new Date(value))
}

export function formatTimeHm(value: string): string {
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date(value))
}

export function formatNoteDateTime(value: string, full = false): string {
  const updated = new Date(value)
  const options: Intl.DateTimeFormatOptions = {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }
  if (full || updated.getFullYear() !== new Date().getFullYear()) options.year = 'numeric'
  if (full) options.second = '2-digit'
  return new Intl.DateTimeFormat('zh-CN', options).format(updated)
}

export function formatNoteRelativeDate(value: string): string {
  const now = new Date()
  const day = new Date(value)
  if (day.toDateString() === now.toDateString()) return `今天 ${formatTimeHm(value)}`
  now.setDate(now.getDate() - 1)
  if (day.toDateString() === now.toDateString()) return `昨天 ${formatTimeHm(value)}`
  return formatNoteDateTime(value)
}
