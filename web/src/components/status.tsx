import type { MonitorStatus, MonitorType } from '../api/types'

const dotColors: Record<MonitorStatus, string> = {
  UP: 'bg-emerald-500',
  DOWN: 'bg-red-500',
  PENDING: 'bg-slate-400',
  PAUSED: 'bg-amber-400',
}

const labels: Record<MonitorStatus, string> = {
  UP: 'Up',
  DOWN: 'Down',
  PENDING: 'Pending',
  PAUSED: 'Paused',
}

export function statusLabel(status: MonitorStatus): string {
  return labels[status] ?? status
}

export function StatusDot({ status, size = 'h-2.5 w-2.5' }: { status: MonitorStatus; size?: string }) {
  const pulse = status === 'DOWN'
  return (
    <span className={`relative inline-flex shrink-0 ${size}`} role="img" aria-label={statusLabel(status)}>
      {pulse && (
        <span className={`absolute inline-flex h-full w-full animate-ping rounded-full opacity-40 ${dotColors[status]}`} />
      )}
      <span className={`relative inline-flex rounded-full ${size} ${dotColors[status]}`} />
    </span>
  )
}

export function StatusPill({ status }: { status: MonitorStatus }) {
  const styles: Record<MonitorStatus, string> = {
    UP: 'bg-emerald-50 text-emerald-800 ring-emerald-600/20',
    DOWN: 'bg-red-50 text-red-800 ring-red-600/20',
    PENDING: 'bg-slate-100 text-slate-700 ring-slate-500/20',
    PAUSED: 'bg-amber-50 text-amber-900 ring-amber-600/30',
  }
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ring-1 ring-inset ${styles[status]}`}>
      <StatusDot status={status} size="h-2 w-2" />
      {statusLabel(status)}
    </span>
  )
}

export const typeLabels: Record<MonitorType, string> = {
  HTTP: 'HTTP',
  KEYWORD: 'Keyword',
  TCP: 'TCP port',
  HEARTBEAT: 'Heartbeat',
}

export function monitorTarget(m: { type: MonitorType; url?: string; host?: string; port?: number; intervalSeconds: number }): string {
  switch (m.type) {
    case 'HTTP':
    case 'KEYWORD':
      return m.url ?? ''
    case 'TCP':
      return `${m.host ?? ''}:${m.port ?? ''}`
    case 'HEARTBEAT':
      return 'Push (incoming pings)'
  }
}

/** Color for a day's uptime: green when clean, through amber, to red; gray without data. */
export function uptimeColor(uptime: number | undefined): string {
  if (uptime == null) return 'bg-slate-200'
  if (uptime >= 99.9) return 'bg-emerald-500'
  if (uptime >= 99) return 'bg-lime-500'
  if (uptime >= 95) return 'bg-amber-400'
  if (uptime >= 80) return 'bg-orange-500'
  return 'bg-red-500'
}
