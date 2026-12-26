import { useState, type FormEvent } from 'react'
import { ApiError, errorMessage } from '../api/client'
import { channelsApi } from '../api/endpoints'
import type { Channel, ChannelType } from '../api/types'
import { Modal } from '../components/Modal'
import { useToast } from '../components/Toast'
import { Alert, Badge, Button, Card, EmptyState, Field, Input, Loading, PageHeader, Select, Table, Td, Th } from '../components/ui'
import { useAsync, useDocumentTitle } from '../lib/hooks'

const TYPES: Record<ChannelType, { label: string; target: string; placeholder: string; hint: string }> = {
  EMAIL: { label: 'Email', target: 'Email address', placeholder: 'oncall@example.com', hint: 'Alerts are sent to this address' },
  WEBHOOK: { label: 'Webhook', target: 'Webhook URL', placeholder: 'https://example.com/hooks/vigil', hint: 'Receives a JSON POST for every alert' },
  SLACK: { label: 'Slack', target: 'Incoming webhook URL', placeholder: 'https://hooks.slack.com/services/...', hint: 'Create one under Slack apps, Incoming Webhooks' },
  DISCORD: { label: 'Discord', target: 'Webhook URL', placeholder: 'https://discord.com/api/webhooks/...', hint: 'Channel settings, Integrations, Webhooks' },
  TELEGRAM: { label: 'Telegram', target: 'Chat ID', placeholder: '-1001234567890 or @channelname', hint: 'Numeric chat id, or @name of a public channel' },
}

interface FormState {
  type: ChannelType
  name: string
  target: string
  secret: string
  enabled: boolean
}

function ChannelForm({ channel, onClose, onSaved }: { channel?: Channel; onClose: () => void; onSaved: (c: Channel) => void }) {
  const [form, setForm] = useState<FormState>(
    channel
      ? { type: channel.type, name: channel.name, target: channel.target, secret: '', enabled: channel.enabled }
      : { type: 'EMAIL', name: '', target: '', secret: '', enabled: true },
  )
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)
  const meta = TYPES[form.type]
  const set = <K extends keyof FormState>(k: K, v: FormState[K]) => setForm((f) => ({ ...f, [k]: v }))

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setSaving(true)
    setError(null)
    setFieldErrors({})
    try {
      const body = {
        type: form.type,
        name: form.name.trim(),
        target: form.target.trim(),
        secret: form.type === 'TELEGRAM' && form.secret.trim() ? form.secret.trim() : undefined,
        enabled: form.enabled,
      }
      onSaved(channel ? await channelsApi.update(channel.id, body) : await channelsApi.create(body))
    } catch (err) {
      setError(errorMessage(err))
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors)
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal title={channel ? `Edit ${channel.name}` : 'New notification channel'} onClose={onClose}>
      <form onSubmit={submit} noValidate>
        <div className="space-y-4 px-5 py-4">
          {error && <Alert>{error}</Alert>}
          <Field label="Type" htmlFor="ch-type" error={fieldErrors.type} hint={channel ? 'The type cannot be changed' : undefined}>
            <Select id="ch-type" value={form.type} disabled={!!channel} onChange={(e) => set('type', e.target.value as ChannelType)}>
              {(Object.keys(TYPES) as ChannelType[]).map((t) => (
                <option key={t} value={t}>
                  {TYPES[t].label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Name" htmlFor="ch-name" error={fieldErrors.name}>
            <Input id="ch-name" value={form.name} onChange={(e) => set('name', e.target.value)} placeholder={`${meta.label} alerts`} maxLength={100} invalid={!!fieldErrors.name} />
          </Field>
          <Field label={meta.target} htmlFor="ch-target" error={fieldErrors.target} hint={meta.hint}>
            <Input
              id="ch-target"
              type={form.type === 'EMAIL' ? 'email' : form.type === 'TELEGRAM' ? 'text' : 'url'}
              value={form.target}
              onChange={(e) => set('target', e.target.value)}
              placeholder={meta.placeholder}
              invalid={!!fieldErrors.target}
            />
          </Field>
          {form.type === 'TELEGRAM' && (
            <Field
              label="Bot token"
              htmlFor="ch-secret"
              error={fieldErrors.secret}
              hint={channel?.hasSecret ? 'A token is stored. Leave empty to keep it.' : 'From @BotFather. Stored server-side and never shown again.'}
            >
              <Input
                id="ch-secret"
                type="password"
                autoComplete="off"
                value={form.secret}
                onChange={(e) => set('secret', e.target.value)}
                placeholder={channel?.hasSecret ? 'Unchanged' : '123456:ABC-DEF...'}
                maxLength={255}
                invalid={!!fieldErrors.secret}
              />
            </Field>
          )}
          <label className="flex items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" checked={form.enabled} onChange={(e) => set('enabled', e.target.checked)} className="h-4 w-4 accent-emerald-600" />
            Enabled
          </label>
        </div>
        <div className="flex justify-end gap-2 border-t border-slate-200 bg-slate-50 px-5 py-3">
          <Button onClick={onClose}>Cancel</Button>
          <Button type="submit" variant="primary" loading={saving}>
            {channel ? 'Save' : 'Create channel'}
          </Button>
        </div>
      </form>
    </Modal>
  )
}

export function Channels() {
  useDocumentTitle('Notifications')
  const toast = useToast()
  const { data, error, loading, setData } = useAsync(channelsApi.list, [])
  const [editing, setEditing] = useState<Channel | 'new' | null>(null)
  const [busy, setBusy] = useState<number | null>(null)

  const onSaved = (c: Channel) => {
    setData((list = []) => {
      const exists = list.some((x) => x.id === c.id)
      const next = exists ? list.map((x) => (x.id === c.id ? c : x)) : [...list, c]
      return next.sort((a, b) => a.name.localeCompare(b.name))
    })
    toast(editing === 'new' ? 'Channel created' : 'Channel saved')
    setEditing(null)
  }

  const sendTest = async (c: Channel) => {
    setBusy(c.id)
    try {
      await channelsApi.test(c.id)
      toast(`Test notification queued for ${c.name}`)
    } catch (e) {
      toast(errorMessage(e), 'error')
    } finally {
      setBusy(null)
    }
  }

  const remove = async (c: Channel) => {
    if (!window.confirm(`Delete the channel "${c.name}"? Monitors will stop notifying it.`)) return
    try {
      await channelsApi.remove(c.id)
      setData((list) => list?.filter((x) => x.id !== c.id))
      toast('Channel deleted')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  return (
    <>
      <PageHeader
        title="Notification channels"
        subtitle="Where alerts go when a monitor goes down or recovers."
        actions={
          <Button variant="primary" onClick={() => setEditing('new')}>
            New channel
          </Button>
        }
      />
      {error && <div className="mb-4"><Alert>{error}</Alert></div>}
      <Card>
        {loading && !data ? (
          <Loading label="Loading channels" />
        ) : error && !data ? null : !data?.length ? (
          <EmptyState title="No channels yet" action={<Button variant="primary" onClick={() => setEditing('new')}>Add a channel</Button>}>
            Send alerts by email, to Slack, Discord, Telegram or any webhook.
          </EmptyState>
        ) : (
          <Table>
            <thead className="bg-slate-50">
              <tr>
                <Th>Name</Th>
                <Th>Type</Th>
                <Th className="hidden md:table-cell">Target</Th>
                <Th>Status</Th>
                <Th className="text-right">
                  <span className="sr-only">Actions</span>
                </Th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {data.map((c) => (
                <tr key={c.id}>
                  <Td className="font-medium text-slate-900">{c.name}</Td>
                  <Td>{TYPES[c.type]?.label ?? c.type}</Td>
                  <Td className="hidden max-w-xs truncate font-mono text-xs md:table-cell">
                    <span title={c.target}>{c.target}</span>
                  </Td>
                  <Td>{c.enabled ? <Badge tone="green">Enabled</Badge> : <Badge>Disabled</Badge>}</Td>
                  <Td className="text-right">
                    <div className="flex justify-end gap-1.5">
                      <Button variant="ghost" onClick={() => sendTest(c)} loading={busy === c.id}>
                        Send test
                      </Button>
                      <Button variant="ghost" onClick={() => setEditing(c)}>
                        Edit
                      </Button>
                      <Button variant="danger" onClick={() => remove(c)}>
                        Delete
                      </Button>
                    </div>
                  </Td>
                </tr>
              ))}
            </tbody>
          </Table>
        )}
      </Card>
      {editing && <ChannelForm channel={editing === 'new' ? undefined : editing} onClose={() => setEditing(null)} onSaved={onSaved} />}
    </>
  )
}
