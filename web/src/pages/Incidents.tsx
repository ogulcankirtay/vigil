import { useState } from 'react'
import { Link } from 'react-router'
import { incidentsApi } from '../api/endpoints'
import { Alert, Badge, Card, EmptyState, Loading, PageHeader, Select, Table, Td, Th } from '../components/ui'
import { formatDateTime, formatDuration, relativeTime } from '../lib/format'
import { useAsync, useDocumentTitle, useNow } from '../lib/hooks'

export function Incidents() {
  useDocumentTitle('Incidents')
  const [days, setDays] = useState(30)
  const now = useNow(1000)
  const { data, error, loading } = useAsync(() => incidentsApi.recent(days), [days])

  const ongoing = data?.filter((i) => !i.resolvedAt).length ?? 0
  const total = data?.reduce((sum, i) => sum + (i.durationSeconds ?? 0), 0) ?? 0

  return (
    <>
      <PageHeader
        title="Incidents"
        subtitle={data ? `${data.length} incidents, ${formatDuration(total)} total downtime${ongoing ? `, ${ongoing} ongoing` : ''}` : undefined}
        actions={
          <label className="flex items-center gap-2 text-sm text-slate-600">
            <span>Period</span>
            <Select value={days} onChange={(e) => setDays(Number(e.target.value))} className="w-36">
              <option value={7}>Last 7 days</option>
              <option value={30}>Last 30 days</option>
              <option value={90}>Last 90 days</option>
            </Select>
          </label>
        }
      />
      {error && <div className="mb-4"><Alert>{error}</Alert></div>}
      <Card>
        {loading && !data ? (
          <Loading label="Loading incidents" />
        ) : error && !data ? null : !data?.length ? (
          <EmptyState title="No incidents">Nothing went down in this period.</EmptyState>
        ) : (
          <Table>
            <thead className="bg-slate-50">
              <tr>
                <Th>Monitor</Th>
                <Th>Status</Th>
                <Th>Started</Th>
                <Th className="hidden md:table-cell">Resolved</Th>
                <Th>Duration</Th>
                <Th className="hidden lg:table-cell">Cause</Th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {data.map((i) => (
                <tr key={i.id} className="hover:bg-slate-50">
                  <Td>
                    <Link to={`/monitors/${i.monitorId}`} className="font-medium text-slate-900 hover:underline">
                      {i.monitorName ?? `Monitor ${i.monitorId}`}
                    </Link>
                  </Td>
                  <Td>{i.resolvedAt ? <Badge tone="green">Resolved</Badge> : <Badge tone="red">Ongoing</Badge>}</Td>
                  <Td className="whitespace-nowrap">
                    <span title={formatDateTime(i.startedAt)}>{relativeTime(i.startedAt, now)}</span>
                  </Td>
                  <Td className="hidden whitespace-nowrap md:table-cell">{formatDateTime(i.resolvedAt)}</Td>
                  <Td className="whitespace-nowrap tabular-nums">{formatDuration(i.durationSeconds)}</Td>
                  <Td className="hidden max-w-xs truncate text-slate-600 lg:table-cell">
                    <span title={i.cause}>{i.cause ?? '-'}</span>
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
