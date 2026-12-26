/** "12s ago", "5m ago", "3h ago", "2d ago"; "in 3d" for future times. */
export function relativeTime(iso: string | undefined, now: number = Date.now()): string {
  if (!iso) return 'never'
  const diff = Math.round((now - new Date(iso).getTime()) / 1000)
  const future = diff < 0
  const s = Math.abs(diff)
  let text: string
  if (s < 5) return future ? 'in a moment' : 'just now'
  if (s < 60) text = `${s}s`
  else if (s < 3600) text = `${Math.floor(s / 60)}m`
  else if (s < 86_400) text = `${Math.floor(s / 3600)}h`
  else if (s < 86_400 * 30) text = `${Math.floor(s / 86_400)}d`
  else if (s < 86_400 * 365) text = `${Math.floor(s / (86_400 * 30))}mo`
  else text = `${Math.floor(s / (86_400 * 365))}y`
  return future ? `in ${text}` : `${text} ago`
}

/** Seconds as a compact duration: "45s", "12m 5s", "3h 20m", "2d 4h". */
export function formatDuration(totalSeconds: number | undefined): string {
  if (totalSeconds == null || Number.isNaN(totalSeconds)) return '-'
  const s = Math.max(0, Math.round(totalSeconds))
  const d = Math.floor(s / 86_400)
  const h = Math.floor((s % 86_400) / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = s % 60
  if (d > 0) return h > 0 ? `${d}d ${h}h` : `${d}d`
  if (h > 0) return m > 0 ? `${h}h ${m}m` : `${h}h`
  if (m > 0) return sec > 0 ? `${m}m ${sec}s` : `${m}m`
  return `${sec}s`
}

export function formatPercent(value: number | undefined, digits = 2): string {
  if (value == null) return '-'
  if (value >= 100) return '100%'
  return `${value.toFixed(digits)}%`
}

export function formatMs(value: number | undefined): string {
  if (value == null) return '-'
  return value >= 1000 ? `${(value / 1000).toFixed(2)} s` : `${value} ms`
}

export function formatInterval(seconds: number): string {
  if (seconds % 3600 === 0) return `${seconds / 3600}h`
  if (seconds % 60 === 0) return `${seconds / 60}m`
  return `${seconds}s`
}

export function formatDateTime(iso: string | undefined): string {
  if (!iso) return '-'
  return new Date(iso).toLocaleString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  })
}

/** A LocalDate ("2026-12-26", a UTC day) for display. */
export function formatDay(day: string): string {
  return new Date(`${day}T00:00:00Z`).toLocaleDateString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    timeZone: 'UTC',
  })
}

export function daysUntil(iso: string, now: number = Date.now()): number {
  return Math.floor((new Date(iso).getTime() - now) / 86_400_000)
}
