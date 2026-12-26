import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import type { ResponsePoint } from '../api/types'

function tickFormatter(hours: number) {
  return (value: number) => {
    const d = new Date(value)
    if (hours <= 24) return d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' })
    return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric' })
  }
}

interface TooltipEntry {
  payload: { t: number; avg?: number; max?: number; ok: boolean }
}

function ChartTooltip({ active, payload }: { active?: boolean; payload?: TooltipEntry[] }) {
  if (!active || !payload?.length) return null
  const p = payload[0].payload
  return (
    <div className="rounded-md bg-slate-900 px-3 py-2 text-xs text-white shadow-lg">
      <div className="font-medium">{new Date(p.t).toLocaleString(undefined, { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })}</div>
      <div className="mt-1 text-slate-300">
        Average <span className="font-semibold text-white">{p.avg ?? '-'} ms</span>
      </div>
      <div className="text-slate-300">
        Max <span className="font-semibold text-white">{p.max ?? '-'} ms</span>
      </div>
      {!p.ok && <div className="mt-1 font-medium text-red-300">Failed checks in this interval</div>}
    </div>
  )
}

export function ResponseChart({ points, hours }: { points: ResponsePoint[]; hours: number }) {
  const data = points.map((p) => ({ t: new Date(p.time).getTime(), avg: p.avgMs, max: p.maxMs, ok: p.allSuccessful }))
  if (data.length === 0) {
    return <div className="flex h-64 items-center justify-center text-sm text-slate-500">No checks in this time range yet.</div>
  }
  const now = Date.now()
  return (
    <div className="h-64 w-full" role="img" aria-label={`Response time over the last ${hours} hours`}>
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={data} margin={{ top: 8, right: 12, bottom: 0, left: 0 }}>
          <CartesianGrid stroke="#e2e8f0" strokeDasharray="3 3" vertical={false} />
          <XAxis
            dataKey="t"
            type="number"
            scale="time"
            domain={[now - hours * 3600_000, now]}
            tickFormatter={tickFormatter(hours)}
            tick={{ fontSize: 12, fill: '#64748b' }}
            tickLine={false}
            axisLine={{ stroke: '#cbd5e1' }}
            minTickGap={40}
          />
          <YAxis
            tick={{ fontSize: 12, fill: '#64748b' }}
            tickLine={false}
            axisLine={false}
            width={56}
            tickFormatter={(v: number) => `${v} ms`}
          />
          <Tooltip content={<ChartTooltip />} />
          <Line type="monotone" dataKey="max" stroke="#a7f3d0" strokeWidth={1} dot={false} isAnimationActive={false} connectNulls={false} name="Max" />
          <Line type="monotone" dataKey="avg" stroke="#059669" strokeWidth={2} dot={false} isAnimationActive={false} connectNulls={false} name="Average" />
        </LineChart>
      </ResponsiveContainer>
    </div>
  )
}
