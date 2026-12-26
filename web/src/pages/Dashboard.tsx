import { useCallback } from 'react'
import { Link } from 'react-router'
import { monitorsApi } from '../api/endpoints'
import type { Monitor } from '../api/types'
import { LiveIndicator } from '../components/LiveIndicator'
import { monitorTarget, StatusDot, statusLabel, typeLabels } from '../components/status'
import { Alert, ButtonLink, Card, EmptyState, Loading, PageHeader, Table, Td, Th } from '../components/ui'
import { formatMs, formatPercent, relativeTime } from '../lib/format'
import { useAsync, useDocumentTitle, useNow } from '../lib/hooks'
import { mergeMonitor, useLiveMonitors } from '../lib/live'

function Counter({ label, value, tone }: { label: string; value: number; tone: string }) {
  return (
    <Card className="px-5 py-4">
      <p className="text-sm font-medium text-slate-500">{label}</p>
      <p className={`mt-1 text-3xl font-semibold tabular-nums ${tone}`}>{value}</p>
    </Card>
  )
}

function uptimeTone(value: number | undefined): string {
  if (value == null) return 'text-slate-400'
  if (value >= 99) return 'text-emerald-700'
  if (value >= 95) return 'text-amber-700'
  return 'text-red-700'
}

export function Dashboard() {
  useDocumentTitle('Monitors')
  const now = useNow(1000)
  const { data: monitors, error, loading, setData } = useAsync(monitorsApi.list, [])

  const live = useLiveMonitors(
    useCallback((m: Monitor) => setData((list) => (list ? mergeMonitor(list, m) : list)), [setData]),
  )

  const counts = { up: 0, down: 0, paused: 0, pending: 0 }
  monitors?.forEach((m) => {
    if (m.status === 'UP') counts.up++
    else if (m.status === 'DOWN') counts.down++
    else if (m.status === 'PAUSED') counts.paused++
    else counts.pending++
  })

  // Down monitors first, then by name.
  const sorted = monitors?.slice().sort((a, b) => {
    const rank = (m: Monitor) => (m.status === 'DOWN' ? 0 : m.status === 'PAUSED' ? 2 : 1)
    return rank(a) - rank(b) || a.name.localeCompare(b.name)
  })

  return (
    <>
      <PageHeader
        title="Monitors"
        subtitle={<LiveIndicator state={live} />}
        actions={
          <ButtonLink to="/monitors/new" variant="primary">
            New monitor
          </ButtonLink>
        }
      />

      {error && <div className="mb-4"><Alert>{error}</Alert></div>}

      <div className="mb-6 grid grid-cols-2 gap-4 sm:grid-cols-4">
        <Counter label="Up" value={counts.up} tone="text-emerald-700" />
        <Counter label="Down" value={counts.down} tone={counts.down ? 'text-red-700' : 'text-slate-900'} />
        <Counter label="Paused" value={counts.paused} tone="text-amber-700" />
        <Counter label="Pending" value={counts.pending} tone="text-slate-600" />
      </div>

      <Card>
        {loading && !monitors ? (
          <Loading label="Loading monitors" />
        ) : error && !monitors ? null : !sorted?.length ? (
          <EmptyState
            title="No monitors yet"
            action={<ButtonLink to="/monitors/new" variant="primary">Create your first monitor</ButtonLink>}
          >
            Watch a website, an API endpoint, a TCP port or a cron job and get notified when it goes down.
          </EmptyState>
        ) : (
          <Table>
            <thead className="bg-slate-50">
              <tr>
                <Th>Monitor</Th>
                <Th className="hidden md:table-cell">Type</Th>
                <Th className="text-right">Response</Th>
                <Th className="text-right">Uptime 24h</Th>
                <Th className="hidden text-right sm:table-cell">Last check</Th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {sorted.map((m) => (
                <tr key={m.id} className="hover:bg-slate-50">
                  <Td>
                    <Link to={`/monitors/${m.id}`} className="flex min-w-0 items-center gap-3 outline-none">
                      <StatusDot status={m.status} />
                      <span className="min-w-0">
                        <span className="block truncate font-medium text-slate-900 hover:underline">{m.name}</span>
                        <span className="block max-w-xs truncate text-xs text-slate-500 lg:max-w-md">
                          <span className="sr-only">{statusLabel(m.status)}. </span>
                          {monitorTarget(m)}
                        </span>
                      </span>
                    </Link>
                  </Td>
                  <Td className="hidden md:table-cell">{typeLabels[m.type]}</Td>
                  <Td className="text-right tabular-nums">{formatMs(m.lastResponseMs)}</Td>
                  <Td className={`text-right font-medium tabular-nums ${uptimeTone(m.uptime24h)}`}>
                    {formatPercent(m.uptime24h)}
                  </Td>
                  <Td className="hidden text-right text-slate-500 tabular-nums sm:table-cell">
                    {m.paused ? 'Paused' : relativeTime(m.lastCheckedAt, now)}
                  </Td>
                </tr>
              ))}
            </tbody>
          </Table>
        )}
      </Card>
    </>
  )
}
