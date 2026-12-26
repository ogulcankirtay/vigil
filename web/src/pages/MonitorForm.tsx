import { useEffect, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, errorMessage } from '../api/client'
import { channelsApi, monitorsApi } from '../api/endpoints'
import type { Channel, MonitorRequest, MonitorType } from '../api/types'
import { typeLabels } from '../components/status'
import { useToast } from '../components/Toast'
import { Alert, Button, Card, Field, Input, Loading, PageHeader, Select } from '../components/ui'
import { formatInterval } from '../lib/format'
import { useDocumentTitle } from '../lib/hooks'

const INTERVALS = [30, 60, 300, 600, 1800, 3600]
const TYPES: { type: MonitorType; description: string }[] = [
  { type: 'HTTP', description: 'Request a URL and check the status code' },
  { type: 'KEYWORD', description: 'Like HTTP, and the body must contain a keyword' },
  { type: 'TCP', description: 'Open a TCP connection to a host and port' },
  { type: 'HEARTBEAT', description: 'Your job pings Vigil; alert when pings stop' },
]

interface FormState {
  name: string
  type: MonitorType
  url: string
  httpMethod: string
  expectedStatus: string
  keyword: string
  host: string
  port: string
  intervalSeconds: number
  timeoutMs: string
  failureThreshold: string
  channelIds: number[]
}

const initial: FormState = {
  name: '',
  type: 'HTTP',
  url: 'https://',
  httpMethod: 'GET',
  expectedStatus: '200-299',
  keyword: '',
  host: '',
  port: '',
  intervalSeconds: 60,
  timeoutMs: '10000',
  failureThreshold: '2',
  channelIds: [],
}

function toRequest(f: FormState): MonitorRequest {
  const req: MonitorRequest = {
    name: f.name.trim(),
    type: f.type,
    intervalSeconds: f.intervalSeconds,
    failureThreshold: f.failureThreshold === '' ? undefined : Number(f.failureThreshold),
    channelIds: f.channelIds,
  }
  if (f.type === 'HTTP' || f.type === 'KEYWORD') {
    req.url = f.url.trim()
    req.httpMethod = f.httpMethod
    req.expectedStatus = f.expectedStatus.trim() || undefined
    if (f.type === 'KEYWORD') req.keyword = f.keyword
  }
  if (f.type === 'TCP') {
    req.host = f.host.trim()
    req.port = f.port === '' ? undefined : Number(f.port)
  }
  if (f.type !== 'HEARTBEAT') {
    req.timeoutMs = f.timeoutMs === '' ? undefined : Number(f.timeoutMs)
  }
  return req
}

export function MonitorForm() {
  const { id } = useParams()
  const editing = id != null
  const monitorId = Number(id)
  useDocumentTitle(editing ? 'Edit monitor' : 'New monitor')
  const navigate = useNavigate()
  const toast = useToast()

  const [form, setForm] = useState<FormState>(initial)
  const [channels, setChannels] = useState<Channel[]>([])
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    let cancelled = false
    ;(async () => {
      try {
        const [chs, monitor] = await Promise.all([
          channelsApi.list(),
          editing ? monitorsApi.get(monitorId) : Promise.resolve(undefined),
        ])
        if (cancelled) return
        setChannels(chs)
        if (monitor) {
          setForm({
            name: monitor.name,
            type: monitor.type,
            url: monitor.url ?? 'https://',
            httpMethod: monitor.httpMethod ?? 'GET',
            expectedStatus: monitor.expectedStatus ?? '200-299',
            keyword: monitor.keyword ?? '',
            host: monitor.host ?? '',
            port: monitor.port != null ? String(monitor.port) : '',
            intervalSeconds: monitor.intervalSeconds,
            timeoutMs: String(monitor.timeoutMs),
            failureThreshold: String(monitor.failureThreshold),
            channelIds: monitor.channelIds ?? [],
          })
        } else {
          // New monitors notify every enabled channel by default.
          setForm((f) => ({ ...f, channelIds: chs.filter((c) => c.enabled).map((c) => c.id) }))
        }
      } catch (e) {
        if (!cancelled) setLoadError(errorMessage(e))
      } finally {
        if (!cancelled) setLoading(false)
      }
    })()
    return () => {
      cancelled = true
    }
  }, [editing, monitorId])

  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => setForm((f) => ({ ...f, [key]: value }))

  const toggleChannel = (cid: number) =>
    set('channelIds', form.channelIds.includes(cid) ? form.channelIds.filter((x) => x !== cid) : [...form.channelIds, cid])

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setSaving(true)
    setError(null)
    setFieldErrors({})
    try {
      const req = toRequest(form)
      const saved = editing ? await monitorsApi.update(monitorId, req) : await monitorsApi.create(req)
      toast(editing ? 'Monitor saved' : 'Monitor created')
      navigate(`/monitors/${saved.id}`)
    } catch (err) {
      setError(errorMessage(err))
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors)
    } finally {
      setSaving(false)
    }
  }

  if (loading) return <Loading />
  if (loadError) return <Alert>{loadError}</Alert>

  const isHttp = form.type === 'HTTP' || form.type === 'KEYWORD'
  const intervals = INTERVALS.includes(form.intervalSeconds) ? INTERVALS : [...INTERVALS, form.intervalSeconds].sort((a, b) => a - b)
  const fe = fieldErrors

  return (
    <>
      <PageHeader
        title={editing ? `Edit ${form.name || 'monitor'}` : 'New monitor'}
        subtitle={editing ? 'The monitor type cannot be changed after creation.' : 'Choose what to watch and how often.'}
      />

      <form onSubmit={submit} noValidate className="space-y-6">
        {error && <Alert>{error}</Alert>}

        <Card className="p-5">
          <fieldset>
            <legend className="text-sm font-semibold text-slate-900">Monitor type</legend>
            <div className="mt-3 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {TYPES.map(({ type, description }) => {
                const active = form.type === type
                return (
                  <label
                    key={type}
                    className={`relative flex cursor-pointer flex-col rounded-lg border p-3 text-sm transition-colors ${
                      active ? 'border-emerald-600 bg-emerald-50/60 ring-1 ring-emerald-600' : 'border-slate-200 hover:border-slate-300'
                    } ${editing && !active ? 'cursor-not-allowed opacity-50' : ''}`}
                  >
                    <input
                      type="radio"
                      name="type"
                      value={type}
                      checked={active}
                      disabled={editing}
                      onChange={() =>
                        setForm((f) => ({ ...f, type, httpMethod: type === 'KEYWORD' && f.httpMethod === 'HEAD' ? 'GET' : f.httpMethod }))
                      }
                      className="sr-only"
                    />
                    <span className="font-semibold text-slate-900">{typeLabels[type]}</span>
                    <span className="mt-1 text-xs text-slate-600">{description}</span>
                  </label>
                )
              })}
            </div>
          </fieldset>
        </Card>

        <Card className="space-y-4 p-5">
          <h2 className="text-sm font-semibold text-slate-900">Details</h2>
          <Field label="Name" htmlFor="name" error={fe.name}>
            <Input id="name" value={form.name} onChange={(e) => set('name', e.target.value)} placeholder="Marketing site" invalid={!!fe.name} maxLength={100} />
          </Field>

          {isHttp && (
            <>
              <div className="grid gap-4 sm:grid-cols-[1fr_8rem]">
                <Field label="URL" htmlFor="url" error={fe.url}>
                  <Input id="url" type="url" value={form.url} onChange={(e) => set('url', e.target.value)} placeholder="https://example.com/health" invalid={!!fe.url} />
                </Field>
                <Field label="Method" htmlFor="httpMethod" error={fe.httpMethod}>
                  <Select id="httpMethod" value={form.httpMethod} onChange={(e) => set('httpMethod', e.target.value)}>
                    <option>GET</option>
                    {form.type === 'HTTP' && <option>HEAD</option>}
                    <option>POST</option>
                  </Select>
                </Field>
              </div>
              <div className="grid gap-4 sm:grid-cols-2">
                <Field label="Expected status" htmlFor="expectedStatus" error={fe.expectedStatus} hint="A code, a range or a list, e.g. 200-299 or 200,301">
                  <Input id="expectedStatus" value={form.expectedStatus} onChange={(e) => set('expectedStatus', e.target.value)} invalid={!!fe.expectedStatus} />
                </Field>
                {form.type === 'KEYWORD' && (
                  <Field label="Keyword" htmlFor="keyword" error={fe.keyword} hint="The response body must contain this text">
                    <Input id="keyword" value={form.keyword} onChange={(e) => set('keyword', e.target.value)} invalid={!!fe.keyword} maxLength={500} />
                  </Field>
                )}
              </div>
            </>
          )}

          {form.type === 'TCP' && (
            <div className="grid gap-4 sm:grid-cols-[1fr_8rem]">
              <Field label="Host" htmlFor="host" error={fe.host}>
                <Input id="host" value={form.host} onChange={(e) => set('host', e.target.value)} placeholder="db.example.com" invalid={!!fe.host} />
              </Field>
              <Field label="Port" htmlFor="port" error={fe.port}>
                <Input id="port" type="number" min={1} max={65535} value={form.port} onChange={(e) => set('port', e.target.value)} placeholder="5432" invalid={!!fe.port} />
              </Field>
            </div>
          )}

          {form.type === 'HEARTBEAT' && (
            <Alert tone="info">
              After saving you get a unique ping URL. Call it from your cron job or worker at least once per interval; if a ping is missed, the monitor goes down.
            </Alert>
          )}
        </Card>

        <Card className="space-y-4 p-5">
          <h2 className="text-sm font-semibold text-slate-900">Schedule and alerting</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            <Field
              label={form.type === 'HEARTBEAT' ? 'Expected ping every' : 'Check every'}
              htmlFor="intervalSeconds"
              error={fe.intervalSeconds}
            >
              <Select id="intervalSeconds" value={form.intervalSeconds} onChange={(e) => set('intervalSeconds', Number(e.target.value))}>
                {intervals.map((s) => (
                  <option key={s} value={s}>
                    {formatInterval(s)}
                  </option>
                ))}
              </Select>
            </Field>
            {form.type !== 'HEARTBEAT' && (
              <Field label="Timeout (ms)" htmlFor="timeoutMs" error={fe.timeoutMs} hint="1000 to 30000, shorter than the interval">
                <Input id="timeoutMs" type="number" min={1000} max={30000} step={500} value={form.timeoutMs} onChange={(e) => set('timeoutMs', e.target.value)} invalid={!!fe.timeoutMs} />
              </Field>
            )}
            <Field label="Failure threshold" htmlFor="failureThreshold" error={fe.failureThreshold} hint="Consecutive failures before it is down">
              <Input id="failureThreshold" type="number" min={1} max={10} value={form.failureThreshold} onChange={(e) => set('failureThreshold', e.target.value)} invalid={!!fe.failureThreshold} />
            </Field>
          </div>

          <fieldset>
            <legend className="mb-2 text-sm font-medium text-slate-700">Notify</legend>
            {channels.length === 0 ? (
              <p className="text-sm text-slate-500">
                No notification channels yet.{' '}
                <Link to="/channels" className="font-medium text-emerald-700 hover:underline">
                  Add one
                </Link>{' '}
                to get alerts.
              </p>
            ) : (
              <div className="grid gap-2 sm:grid-cols-2">
                {channels.map((c) => (
                  <label key={c.id} className="flex items-center gap-2.5 rounded-md border border-slate-200 px-3 py-2 text-sm hover:bg-slate-50">
                    <input
                      type="checkbox"
                      checked={form.channelIds.includes(c.id)}
                      onChange={() => toggleChannel(c.id)}
                      className="h-4 w-4 rounded border-slate-300 accent-emerald-600"
                    />
                    <span className="font-medium text-slate-900">{c.name}</span>
                    <span className="text-xs text-slate-500">{c.type.toLowerCase()}</span>
                    {!c.enabled && <span className="text-xs text-amber-700">(disabled)</span>}
                  </label>
                ))}
              </div>
            )}
            {fe.channelIds && <p className="mt-1 text-xs text-red-700">{fe.channelIds}</p>}
          </fieldset>
        </Card>

        <div className="flex justify-end gap-2">
          <Button onClick={() => navigate(-1)}>Cancel</Button>
          <Button type="submit" variant="primary" loading={saving}>
            {editing ? 'Save changes' : 'Create monitor'}
          </Button>
        </div>
      </form>
    </>
  )
}
