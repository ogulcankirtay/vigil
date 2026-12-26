import { formatDay, formatPercent } from '../lib/format'
import { uptimeColor } from './status'

interface Day {
  day: string
  uptime?: number
}

/** A strip of one bar per day (oldest first) with a hover tooltip. */
export function DayBars({ days, height = 'h-8' }: { days: Day[]; height?: string }) {
  return (
    <div className="w-full">
      <div className={`flex items-stretch gap-px sm:gap-[2px] ${height}`} role="list" aria-label="Daily uptime">
        {days.map((d) => {
          const label = `${formatDay(d.day)}: ${d.uptime == null ? 'No data' : `${formatPercent(d.uptime)} uptime`}`
          return (
            <div key={d.day} role="listitem" aria-label={label} tabIndex={0} className="group relative flex-1 outline-none">
              <div className={`h-full w-full rounded-[2px] ${uptimeColor(d.uptime)} transition-opacity group-hover:opacity-75 group-focus:opacity-75`} />
              <div className="pointer-events-none absolute bottom-full left-1/2 z-20 mb-2 hidden -translate-x-1/2 whitespace-nowrap rounded-md bg-slate-900 px-2 py-1 text-xs text-white shadow-lg group-hover:block group-focus:block">
                <div className="font-medium">{formatDay(d.day)}</div>
                <div className="text-slate-300">{d.uptime == null ? 'No data' : `${formatPercent(d.uptime)} uptime`}</div>
              </div>
            </div>
          )
        })}
      </div>
      <div className="mt-1.5 flex justify-between text-xs text-slate-500">
        <span>{days.length} days ago</span>
        <span>Today</span>
      </div>
    </div>
  )
}
