import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { errorMessage } from '../api/client'
import { monitorsApi } from '../api/endpoints'
import type { Monitor } from '../api/types'
import { CopyButton } from '../components/CopyButton'
import { DayBars } from '../components/DayBars'
import { LiveIndicator } from '../components/LiveIndicator'
import { monitorTarget, StatusPill, typeLabels } from '../components/status'
import { useToast } from '../components/Toast'
import { Alert, Badge, Button, ButtonLink, Card, CardHeader, EmptyState, Loading, Table, Td, Th } from '../components/ui'
import {
  daysUntil,
  formatDateTime,
  formatDuration,
  formatInterval,
  formatMs,
  formatPercent,
  relativeTime,
} from '../lib/format'
import { useAsync, useDocumentTitle, useNow } from '../lib/hooks'
import { mergeOne, useLiveMonitors } from '../lib/live'

// Recharts is the heaviest dependency; load it only where a chart is shown.
const ResponseChart = lazy(() => import('../components/ResponseChart').then((m) => ({ default: m.ResponseChart })))

const RANGES = [
  { label: '1h', hours: 1 },
  { label: '24h', hours: 24 },
  { label: '7d', hours: 24 * 7 },
  { label: '30d', hours: 24 * 30 },
]

function StatCard({ label, value, sub }: { label: string; value: string; sub?: string }) {
  return (
    <Card className="px-4 py-3">
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-xl font-semibold tabular-nums text-slate-900">{value}</p>
      {sub && <p className="text-xs text-slate-500">{sub}</p>}
    </Card>
  )
}

function SslBadge({ expiresAt, now }: { expiresAt: string; now: number }) {
  const days = daysUntil(expiresAt, now)
  const title = `Certificate expires ${formatDateTime(expiresAt)}`
  if (days < 0)
    return (
      <span title={title}>
        <Badge tone="red">SSL certificate expired</Badge>
      </span>
    )
  if (days < 14)
    return (
      <span title={title}>
        <Badge tone="amber">SSL expires in {days} {days === 1 ? 'day' : 'days'}</Badge>
      </span>
    )
  return (
    <span title={title}>
      <Badge tone="green">SSL valid for {days} days</Badge>
    </span>
  )
}

function HeartbeatPanel({ url, intervalSeconds }: { url: string; intervalSeconds: number }) {
  const curl = `curl -fsS -m 10 --retry 3 ${url}`
  const cronMinutes = Math.max(1, Math.round(intervalSeconds / 60))
  const cron = `${cronMinutes === 1 ? '*' : `*/${cronMinutes}`} * * * * /path/to/job.sh && ${curl} > /dev/null`
  return (
    <Card>
      <CardHeader title="Heartbeat URL" />
      <div className="space-y-4 p-4">
        <p className="text-sm text-slate-600">
          Ping this URL at least every {formatInterval(intervalSeconds)}. GET, POST and HEAD all work. If a ping is late, the monitor goes down and you are notified.
        </p>
        <div className="flex items-center gap-2">
          <code className="block min-w-0 flex-1 truncate rounded-md bg-slate-100 px-3 py-2 font-mono text-xs text-slate-800">{url}</code>
          <CopyButton text={url} />
        </div>
        <div>
          <p className="mb-1 text-xs font-medium text-slate-500">Example: at the end of a script</p>
          <div className="flex items-start gap-2">
            <pre className="min-w-0 flex-1 overflow-x-auto rounded-md bg-slate-900 px-3 py-2 font-mono text-xs text-emerald-200">{curl}</pre>
            <CopyButton text={curl} />
          </div>
        </div>
        <div>
          <p className="mb-1 text-xs font-medium text-slate-500">Example: crontab</p>
          <div className="flex items-start gap-2">
            <pre className="min-w-0 flex-1 overflow-x-auto rounded-md bg-slate-900 px-3 py-2 font-mono text-xs text-emerald-200">{cron}</pre>
            <CopyButton text={cron} />
          </div>
        </div>
      </div>
    </Card>
  )
}

export function MonitorDetail() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const toast = useToast()
  const now = useNow(1000)
  const [hours, setHours] = useState(24)
  const [busy, setBusy] = useState<'pause' | 'delete' | null>(null)

  const monitor = useAsync(() => monitorsApi.get(id), [id])
  const uptime = useAsync(() => monitorsApi.uptime(id), [id])
  const daily = useAsync(() => monitorsApi.daily(id, 90), [id])
  const incidents = useAsync(() => monitorsApi.incidents(id), [id])
  const checks = useAsync(() => monitorsApi.checks(id, 20), [id])
  const responses = useAsync(() => monitorsApi.responseTimes(id, hours), [id, hours])

  useDocumentTitle(monitor.data?.name ?? 'Monitor')

  // Refresh derived data at most every few seconds when live events arrive.
  const lastStatus = useRef<string | undefined>(undefined)
  const pending = useRef<number | undefined>(undefined)
  useEffect(() => () => window.clearTimeout(pending.current), [])
  useEffect(() => {
    lastStatus.current = monitor.data?.status
  }, [monitor.data?.status])

  const live = useLiveMonitors(
    useCallback(
      (m: Monitor) => {
        if (m.id !== id) return
        const statusChanged = lastStatus.current !== m.status
        monitor.setData((cur) => (cur ? mergeOne(cur, m) : m))
        if (statusChanged) void incidents.reload()
        if (pending.current === undefined) {
          pending.current = window.setTimeout(() => {
            pending.current = undefined
            void checks.reload()
            void uptime.reload()
            void responses.reload()
          }, 2000)
        }
      },
      // eslint-disable-next-line react-hooks/exhaustive-deps
      [id],
    ),
  )

  if (monitor.loading && !monitor.data) return <Loading label="Loading monitor" />
  if (monitor.error && !monitor.data)
    return (
      <div className="space-y-4">
        <Alert>{monitor.error}</Alert>
        <ButtonLink to="/">Back to monitors</ButtonLink>
      </div>
    )
  const m = monitor.data
  if (!m) return null

  const togglePause = async () => {
    setBusy('pause')
    try {
      const updated = m.paused ? await monitorsApi.resume(m.id) : await monitorsApi.pause(m.id)
      monitor.setData((cur) => (cur ? mergeOne(cur, updated) : updated))
      toast(updated.paused ? 'Monitor paused' : 'Monitor resumed')
    } catch (e) {
      toast(errorMessage(e), 'error')
    } finally {
      setBusy(null)
    }
  }

  const remove = async () => {
    if (!window.confirm(`Delete "${m.name}"? Its check history and incidents are deleted too. This cannot be undone.`)) return
    setBusy('delete')
    try {
      await monitorsApi.remove(m.id)
      toast('Monitor deleted')
      navigate('/', { replace: true })
    } catch (e) {
      toast(errorMessage(e), 'error')
      setBusy(null)
    }
  }

  const u = uptime.data

  return (
    <div className="space-y-6">
      <div>
        <Link to="/" className="text-sm text-slate-500 hover:text-slate-900">
          Monitors
        </Link>
        <div className="mt-2 flex flex-wrap items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-3">
              <h1 className="truncate text-2xl font-semibold tracking-tight text-slate-900">{m.name}</h1>
              <StatusPill status={m.status} />
            </div>
            <p className="mt-1 truncate text-sm text-slate-500">
              {typeLabels[m.type]} &middot; {monitorTarget(m)} &middot; every {formatInterval(m.intervalSeconds)}
            </p>
            <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-slate-500">
              <LiveIndicator state={live} />
              {m.statusChangedAt && <span>{m.status === 'DOWN' ? 'Down' : 'Status'} since {relativeTime(m.statusChangedAt, now)}</span>}
              <span>Last check {relativeTime(m.lastCheckedAt, now)}</span>
              {m.sslExpiresAt && <SslBadge expiresAt={m.sslExpiresAt} now={now} />}
            </div>
          </div>
          <div className="flex flex-wrap gap-2">
            <Button onClick={togglePause} loading={busy === 'pause'}>
              {m.paused ? 'Resume' : 'Pause'}
            </Button>
            <ButtonLink to={`/monitors/${m.id}/edit`}>Edit</ButtonLink>
            <Button variant="danger" onClick={remove} loading={busy === 'delete'}>
              Delete
            </Button>
          </div>
        </div>
        {m.status === 'DOWN' && m.lastMessage && (
          <div className="mt-4">
            <Alert>
              <span className="font-semibold">Last error:</span> {m.lastMessage}
            </Alert>
          </div>
        )}
      </div>

      <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-5">
        <StatCard label="Uptime 24h" value={formatPercent(u?.last24h)} />
        <StatCard label="Uptime 7d" value={formatPercent(u?.last7d)} />
        <StatCard label="Uptime 30d" value={formatPercent(u?.last30d)} />
        <StatCard label="Uptime 90d" value={formatPercent(u?.last90d)} />
        <StatCard label="Avg response" value={formatMs(u?.avgResponseMs24h)} sub="last 24 hours" />
      </div>

      {m.type === 'HEARTBEAT' && m.heartbeatUrl && <HeartbeatPanel url={m.heartbeatUrl} intervalSeconds={m.intervalSeconds} />}

      {m.type !== 'HEARTBEAT' && (
        <Card>
          <CardHeader
            title="Response time"
            actions={
              <div className="inline-flex rounded-md bg-slate-100 p-0.5" role="group" aria-label="Time range">
                {RANGES.map((r) => (
                  <button
                    key={r.hours}
                    type="button"
                    onClick={() => setHours(r.hours)}
                    aria-pressed={hours === r.hours}
                    className={`rounded px-2.5 py-1 text-xs font-medium ${
                      hours === r.hours ? 'bg-white text-slate-900 shadow-sm' : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    {r.label}
                  </button>
                ))}
              </div>
            }
          />
          <div className="p-4">
            {responses.error ? (
              <Alert>{responses.error}</Alert>
            ) : responses.loading && !responses.data ? (
              <Loading />
            ) : (
              <Suspense fallback={<div className="h-64" />}>
                <ResponseChart points={responses.data ?? []} hours={hours} />
              </Suspense>
            )}
          </div>
        </Card>
      )}

      <Card>
        <CardHeader title="Last 90 days" actions={<span className="text-xs text-slate-500">{formatPercent(u?.last90d)} uptime</span>} />
        <div className="p-4">{daily.data ? <DayBars days={daily.data} /> : daily.error ? <Alert>{daily.error}</Alert> : <Loading />}</div>
      </Card>

      <div className="grid gap-6 xl:grid-cols-2">
        <Card>
          <CardHeader title="Incidents" />
          {incidents.data && incidents.data.length === 0 ? (
            <EmptyState title="No incidents">This monitor has not gone down yet.</EmptyState>
          ) : (
            <Table>
              <thead className="bg-slate-50">
                <tr>
                  <Th>Started</Th>
                  <Th>Duration</Th>
                  <Th>Cause</Th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {incidents.data?.map((i) => (
                  <tr key={i.id}>
                    <Td className="whitespace-nowrap">{formatDateTime(i.startedAt)}</Td>
                    <Td className="whitespace-nowrap">
                      {i.resolvedAt ? formatDuration(i.durationSeconds) : <Badge tone="red">Ongoing &middot; {formatDuration(i.durationSeconds)}</Badge>}
                    </Td>
                    <Td className="max-w-xs truncate text-slate-600">
                      <span title={i.cause}>{i.cause ?? '-'}</span>
                    </Td>
                  </tr>
                ))}
              </tbody>
            </Table>
          )}
        </Card>

        <Card>
          <CardHeader title="Recent checks" />
          {checks.data && checks.data.length === 0 ? (
            <EmptyState title="No checks yet">
              {m.type === 'HEARTBEAT' ? 'Results appear once the first interval has passed.' : 'The first check runs shortly.'}
            </EmptyState>
          ) : (
            <Table>
              <thead className="bg-slate-50">
                <tr>
                  <Th>Time</Th>
                  <Th>Result</Th>
                  <Th className="text-right">Response</Th>
                  <Th>Details</Th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {checks.data?.map((c) => (
                  <tr key={c.checkedAt}>
                    <Td className="whitespace-nowrap text-slate-500">
                      <span title={formatDateTime(c.checkedAt)}>{relativeTime(c.checkedAt, now)}</span>
                    </Td>
                    <Td>{c.success ? <Badge tone="green">OK</Badge> : <Badge tone="red">Failed</Badge>}</Td>
                    <Td className="text-right tabular-nums">{formatMs(c.responseTimeMs)}</Td>
                    <Td className="max-w-[14rem] truncate text-slate-600">
                      <span title={c.message}>
                        {c.statusCode != null && <span className="font-mono">{c.statusCode} </span>}
                        {c.message ?? ''}
                      </span>
                    </Td>
                  </tr>
                ))}
              </tbody>
            </Table>
          )}
        </Card>
      </div>
    </div>
  )
}
