import { useEffect } from 'react'
import { useParams } from 'react-router'
import { statusPagesApi } from '../api/endpoints'
import type { MonitorStatus, OverallStatus, PublicIncident } from '../api/types'
import { DayBars } from '../components/DayBars'
import { LogoMark } from '../components/Logo'
import { StatusDot } from '../components/status'
import { Loading } from '../components/ui'
import { formatDateTime, formatDuration, formatPercent, relativeTime } from '../lib/format'
import { useAsync, useDocumentTitle, useNow } from '../lib/hooks'

const BANNERS: Record<OverallStatus, { text: string; className: string }> = {
  OPERATIONAL: { text: 'All systems operational', className: 'bg-emerald-600 text-white' },
  PARTIAL_OUTAGE: { text: 'Partial outage', className: 'bg-amber-500 text-slate-950' },
  MAJOR_OUTAGE: { text: 'Major outage', className: 'bg-red-600 text-white' },
  UNKNOWN: { text: 'Status unknown', className: 'bg-slate-500 text-white' },
}

const MONITOR_TEXT: Record<MonitorStatus, { text: string; className: string }> = {
  UP: { text: 'Operational', className: 'text-emerald-700' },
  DOWN: { text: 'Outage', className: 'text-red-700' },
  PENDING: { text: 'Unknown', className: 'text-slate-500' },
  PAUSED: { text: 'Paused', className: 'text-amber-700' },
}

function IncidentItem({ incident, now }: { incident: PublicIncident; now: number }) {
  const end = incident.resolvedAt ? new Date(incident.resolvedAt).getTime() : now
  const duration = (end - new Date(incident.startedAt).getTime()) / 1000
  return (
    <li className="px-5 py-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="font-medium text-slate-900">{incident.monitorName ?? 'Service'} {incident.resolvedAt ? 'was unavailable' : 'is unavailable'}</p>
        {incident.resolvedAt ? (
          <span className="rounded-md bg-emerald-50 px-2 py-0.5 text-xs font-medium text-emerald-800 ring-1 ring-inset ring-emerald-600/20">Resolved</span>
        ) : (
          <span className="rounded-md bg-red-50 px-2 py-0.5 text-xs font-medium text-red-800 ring-1 ring-inset ring-red-600/20">Ongoing</span>
        )}
      </div>
      <p className="mt-1 text-sm text-slate-600">
        {formatDateTime(incident.startedAt)}
        {incident.resolvedAt ? ` to ${formatDateTime(incident.resolvedAt)}` : ''} &middot; {formatDuration(duration)}
      </p>
      {incident.cause && <p className="mt-1 text-sm text-slate-500">{incident.cause}</p>}
    </li>
  )
}

export function PublicStatus() {
  const slug = useParams().slug ?? ''
  const now = useNow(15_000)
  const { data, error, loading, reload } = useAsync(() => statusPagesApi.publicView(slug), [slug])
  useDocumentTitle(data?.title ?? 'Status')

  useEffect(() => {
    const id = window.setInterval(() => void reload(), 60_000)
    return () => window.clearInterval(id)
  }, [reload])

  if (loading && !data) return <div className="min-h-full bg-slate-50"><Loading label="Loading status" /></div>

  if (!data) {
    return (
      <div className="flex min-h-full items-center justify-center bg-slate-50 px-4">
        <div className="text-center">
          <p className="text-lg font-semibold text-slate-900">{error && /not found/i.test(error) ? 'Status page not found' : 'Status unavailable'}</p>
          <p className="mt-1 text-sm text-slate-500">{error && /not found/i.test(error) ? 'Check the address and try again.' : error}</p>
        </div>
      </div>
    )
  }

  const banner = BANNERS[data.overallStatus] ?? BANNERS.UNKNOWN

  return (
    <div className="min-h-full bg-slate-50">
      <div className="mx-auto max-w-3xl px-4 py-10 sm:py-14">
        <header>
          <h1 className="text-3xl font-semibold tracking-tight text-slate-900">{data.title}</h1>
          {data.description && <p className="mt-2 text-slate-600">{data.description}</p>}
        </header>

        <div className={`mt-8 flex items-center justify-between gap-4 rounded-lg px-5 py-4 shadow-sm ${banner.className}`} role="status">
          <p className="text-lg font-semibold">{banner.text}</p>
          <p className="text-sm opacity-90">Updated {relativeTime(data.generatedAt, Math.max(now, new Date(data.generatedAt).getTime()))}</p>
        </div>
        {error && <p className="mt-2 text-xs text-amber-700">Could not refresh: {error}. Showing the last known status.</p>}

        <section className="mt-8 rounded-lg border border-slate-200 bg-white shadow-sm" aria-label="Services">
          {data.monitors.length === 0 ? (
            <p className="px-5 py-10 text-center text-sm text-slate-500">No services are listed on this page yet.</p>
          ) : (
            <ul className="divide-y divide-slate-100">
              {data.monitors.map((m, i) => {
                const text = MONITOR_TEXT[m.status] ?? MONITOR_TEXT.PENDING
                return (
                  <li key={`${m.name}-${i}`} className="px-5 py-5">
                    <div className="mb-3 flex items-center justify-between gap-3">
                      <div className="flex min-w-0 items-center gap-2.5">
                        <StatusDot status={m.status} />
                        <span className="truncate font-medium text-slate-900">{m.name}</span>
                      </div>
                      <div className="flex shrink-0 items-center gap-3 text-sm">
                        <span className="tabular-nums text-slate-500">{formatPercent(m.uptime90d, 2)} uptime</span>
                        <span className={`font-medium ${text.className}`}>{text.text}</span>
                      </div>
                    </div>
                    <DayBars days={m.days} />
                  </li>
                )
              })}
            </ul>
          )}
        </section>

        <section className="mt-10" aria-labelledby="incidents-heading">
          <h2 id="incidents-heading" className="text-lg font-semibold text-slate-900">
            Recent incidents
          </h2>
          <div className="mt-3 rounded-lg border border-slate-200 bg-white shadow-sm">
            {data.incidents.length === 0 ? (
              <p className="px-5 py-8 text-center text-sm text-slate-500">No incidents in the last 14 days.</p>
            ) : (
              <ul className="divide-y divide-slate-100">
                {data.incidents.map((incident, i) => (
                  <IncidentItem key={`${incident.startedAt}-${i}`} incident={incident} now={now} />
                ))}
              </ul>
            )}
          </div>
        </section>

        <footer className="mt-12 flex items-center justify-center gap-2 text-sm text-slate-500">
          <LogoMark className="h-5 w-5" />
          <span>Powered by Vigil</span>
        </footer>
      </div>
    </div>
  )
}
