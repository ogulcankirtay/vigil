import type { LiveState } from '../lib/live'

export function LiveIndicator({ state }: { state: LiveState }) {
  const styles = {
    live: { dot: 'bg-emerald-500', text: 'Live updates on' },
    connecting: { dot: 'bg-slate-400', text: 'Connecting to live updates' },
    offline: { dot: 'bg-amber-500', text: 'Live updates reconnecting' },
  }[state]
  return (
    <span className="inline-flex items-center gap-1.5 text-xs text-slate-500" role="status">
      <span className={`h-1.5 w-1.5 rounded-full ${styles.dot}`} />
      {styles.text}
    </span>
  )
}
