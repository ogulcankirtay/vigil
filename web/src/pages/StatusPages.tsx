import { useState, type FormEvent, type ReactNode } from 'react'
import { ApiError, errorMessage } from '../api/client'
import { monitorsApi, statusPagesApi } from '../api/endpoints'
import type { Monitor, StatusPage } from '../api/types'
import { Modal } from '../components/Modal'
import { StatusDot } from '../components/status'
import { useToast } from '../components/Toast'
import { Alert, Button, Card, EmptyState, Field, Input, Loading, PageHeader } from '../components/ui'
import { useAsync, useDocumentTitle } from '../lib/hooks'

function slugify(text: string): string {
  return text
    .toLowerCase()
    .normalize('NFKD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 60)
}

function publicUrl(slug: string): string {
  return `${window.location.origin}/status/${slug}`
}

function SmallButton({ onClick, label, children, disabled }: { onClick: () => void; label: string; children: ReactNode; disabled?: boolean }) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      aria-label={label}
      title={label}
      className="rounded p-1 text-slate-500 hover:bg-slate-100 hover:text-slate-900 disabled:opacity-30 disabled:hover:bg-transparent"
    >
      {children}
    </button>
  )
}

function Chevron({ up }: { up?: boolean }) {
  return (
    <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={up ? 'm6 15 6-6 6 6' : 'm6 9 6 6 6-6'} />
    </svg>
  )
}

function StatusPageForm({
  page,
  monitors,
  onClose,
  onSaved,
}: {
  page?: StatusPage
  monitors: Monitor[]
  onClose: () => void
  onSaved: (p: StatusPage) => void
}) {
  const [title, setTitle] = useState(page?.title ?? '')
  const [slug, setSlug] = useState(page?.slug ?? '')
  const [slugTouched, setSlugTouched] = useState(!!page)
  const [description, setDescription] = useState(page?.description ?? '')
  const [selected, setSelected] = useState<number[]>(page?.monitorIds ?? [])
  const [error, setError] = useState<string | null>(null)
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)

  const byId = new Map(monitors.map((m) => [m.id, m]))
  const available = monitors.filter((m) => !selected.includes(m.id))

  const move = (index: number, delta: number) =>
    setSelected((list) => {
      const next = list.slice()
      const [item] = next.splice(index, 1)
      next.splice(index + delta, 0, item)
      return next
    })

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setSaving(true)
    setError(null)
    setFieldErrors({})
    try {
      const body = { slug: slug.trim(), title: title.trim(), description: description.trim() || undefined, monitorIds: selected }
      onSaved(page ? await statusPagesApi.update(page.id, body) : await statusPagesApi.create(body))
    } catch (err) {
      setError(errorMessage(err))
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors)
    } finally {
      setSaving(false)
    }
  }

  return (
    <Modal title={page ? `Edit ${page.title}` : 'New status page'} onClose={onClose}>
      <form onSubmit={submit} noValidate>
        <div className="max-h-[70vh] space-y-4 overflow-y-auto px-5 py-4">
          {error && <Alert>{error}</Alert>}
          <Field label="Title" htmlFor="sp-title" error={fieldErrors.title}>
            <Input
              id="sp-title"
              value={title}
              maxLength={100}
              placeholder="Acme status"
              invalid={!!fieldErrors.title}
              onChange={(e) => {
                setTitle(e.target.value)
                if (!slugTouched) setSlug(slugify(e.target.value))
              }}
            />
          </Field>
          <Field label="Slug" htmlFor="sp-slug" error={fieldErrors.slug} hint={`Public at ${publicUrl(slug || 'your-slug')}`}>
            <Input
              id="sp-slug"
              value={slug}
              maxLength={60}
              placeholder="acme"
              invalid={!!fieldErrors.slug}
              onChange={(e) => {
                setSlugTouched(true)
                setSlug(e.target.value.toLowerCase())
              }}
            />
          </Field>
          <Field label="Description" htmlFor="sp-desc" error={fieldErrors.description} hint="Optional, shown under the title">
            <textarea
              id="sp-desc"
              rows={2}
              maxLength={500}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              className="block w-full rounded-md border-0 px-3 py-2 text-sm text-slate-900 ring-1 ring-inset ring-slate-300 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-inset focus:ring-emerald-600"
            />
          </Field>

          <div>
            <p className="mb-1 text-sm font-medium text-slate-700">Monitors shown, in order</p>
            {selected.length === 0 ? (
              <p className="rounded-md border border-dashed border-slate-300 px-3 py-4 text-center text-sm text-slate-500">
                No monitors selected yet. Add some below.
              </p>
            ) : (
              <ol className="divide-y divide-slate-100 rounded-md border border-slate-200">
                {selected.map((id, index) => {
                  const m = byId.get(id)
                  return (
                    <li key={id} className="flex items-center gap-2 px-3 py-2 text-sm">
                      <span className="w-5 text-xs tabular-nums text-slate-400">{index + 1}.</span>
                      {m && <StatusDot status={m.status} size="h-2 w-2" />}
                      <span className="min-w-0 flex-1 truncate font-medium text-slate-900">{m?.name ?? `Monitor ${id}`}</span>
                      <SmallButton label="Move up" onClick={() => move(index, -1)} disabled={index === 0}>
                        <Chevron up />
                      </SmallButton>
                      <SmallButton label="Move down" onClick={() => move(index, 1)} disabled={index === selected.length - 1}>
                        <Chevron />
                      </SmallButton>
                      <button
                        type="button"
                        onClick={() => setSelected((l) => l.filter((x) => x !== id))}
                        className="rounded px-1.5 py-0.5 text-xs font-medium text-red-700 hover:bg-red-50"
                      >
                        Remove
                      </button>
                    </li>
                  )
                })}
              </ol>
            )}
            {fieldErrors.monitorIds && <p className="mt-1 text-xs text-red-700">{fieldErrors.monitorIds}</p>}
          </div>

          {available.length > 0 && (
            <div>
              <p className="mb-1 text-sm font-medium text-slate-700">Available monitors</p>
              <ul className="flex flex-wrap gap-2">
                {available.map((m) => (
                  <li key={m.id}>
                    <button
                      type="button"
                      onClick={() => setSelected((l) => [...l, m.id])}
                      className="inline-flex items-center gap-1.5 rounded-full bg-white px-3 py-1 text-xs font-medium text-slate-700 ring-1 ring-inset ring-slate-300 hover:bg-emerald-50 hover:ring-emerald-500"
                    >
                      <span aria-hidden="true">+</span> {m.name}
                    </button>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
        <div className="flex justify-end gap-2 border-t border-slate-200 bg-slate-50 px-5 py-3">
          <Button onClick={onClose}>Cancel</Button>
          <Button type="submit" variant="primary" loading={saving}>
            {page ? 'Save' : 'Create page'}
          </Button>
        </div>
      </form>
    </Modal>
  )
}

export function StatusPages() {
  useDocumentTitle('Status pages')
  const toast = useToast()
  const pages = useAsync(statusPagesApi.list, [])
  const monitors = useAsync(monitorsApi.list, [])
  const [editing, setEditing] = useState<StatusPage | 'new' | null>(null)

  const onSaved = (p: StatusPage) => {
    pages.setData((list = []) => {
      const next = list.some((x) => x.id === p.id) ? list.map((x) => (x.id === p.id ? p : x)) : [...list, p]
      return next.sort((a, b) => a.title.localeCompare(b.title))
    })
    toast(editing === 'new' ? 'Status page created' : 'Status page saved')
    setEditing(null)
  }

  const remove = async (p: StatusPage) => {
    if (!window.confirm(`Delete the status page "${p.title}"? Its public URL stops working.`)) return
    try {
      await statusPagesApi.remove(p.id)
      pages.setData((list) => list?.filter((x) => x.id !== p.id))
      toast('Status page deleted')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const names = new Map((monitors.data ?? []).map((m) => [m.id, m.name]))
  const error = pages.error ?? monitors.error

  return (
    <>
      <PageHeader
        title="Status pages"
        subtitle="Public pages that show your customers what is up."
        actions={
          <Button variant="primary" onClick={() => setEditing('new')} disabled={!monitors.data}>
            New status page
          </Button>
        }
      />
      {error && <div className="mb-4"><Alert>{error}</Alert></div>}
      {pages.loading && !pages.data ? (
        <Card>
          <Loading label="Loading status pages" />
        </Card>
      ) : error && !pages.data ? null : !pages.data?.length ? (
        <Card>
          <EmptyState title="No status pages yet" action={<Button variant="primary" onClick={() => setEditing('new')} disabled={!monitors.data}>Create a status page</Button>}>
            Share a public page with the live health and 90-day history of the monitors you choose.
          </EmptyState>
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {pages.data.map((p) => (
            <Card key={p.id} className="flex flex-col p-5">
              <div className="flex-1">
                <h2 className="text-base font-semibold text-slate-900">{p.title}</h2>
                {p.description && <p className="mt-1 line-clamp-2 text-sm text-slate-600">{p.description}</p>}
                <a href={`/status/${p.slug}`} target="_blank" rel="noreferrer" className="mt-2 inline-block break-all font-mono text-xs text-emerald-700 hover:underline">
                  /status/{p.slug}
                </a>
                <p className="mt-3 text-xs text-slate-500">
                  {p.monitorIds.length === 0
                    ? 'No monitors'
                    : p.monitorIds
                        .map((id) => names.get(id))
                        .filter(Boolean)
                        .join(', ')}
                </p>
              </div>
              <div className="mt-4 flex flex-wrap gap-2">
                <a
                  href={`/status/${p.slug}`}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex items-center rounded-md bg-emerald-600 px-3 py-2 text-sm font-medium text-white hover:bg-emerald-700"
                >
                  View public page
                </a>
                <Button onClick={() => setEditing(p)} disabled={!monitors.data}>
                  Edit
                </Button>
                <Button variant="danger" onClick={() => remove(p)}>
                  Delete
                </Button>
              </div>
            </Card>
          ))}
        </div>
      )}
      {editing && monitors.data && (
        <StatusPageForm
          page={editing === 'new' ? undefined : editing}
          monitors={monitors.data}
          onClose={() => setEditing(null)}
          onSaved={onSaved}
        />
      )}
    </>
  )
}
