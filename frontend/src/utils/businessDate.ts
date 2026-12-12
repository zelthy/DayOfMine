const businessDateFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

export function businessDateString(date = new Date()) {
  const { year, month, day } = Object.fromEntries(
    businessDateFormatter.formatToParts(date).map(({ type, value }) => [type, value]),
  )
  return String(year) + '-' + month + '-' + day
}
