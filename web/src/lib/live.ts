import { useEffect, useRef, useState } from 'react'
import { freshAccessToken } from '../api/client'
import type { Monitor } from '../api/types'

export type LiveState = 'connecting' | 'live' | 'offline'

/**
 * Subscribes to the server-sent event stream. EventSource cannot send headers, so the
 * access token travels as a query parameter; after an error we reconnect with a fresh token.
 */
export function useLiveMonitors(onMonitor: (monitor: Monitor) => void): LiveState {
  const [state, setState] = useState<LiveState>('connecting')
  const handler = useRef(onMonitor)
  handler.current = onMonitor

  useEffect(() => {
    let source: EventSource | null = null
    let timer: number | undefined
    let stopped = false
    let failures = 0

    const retry = () => {
      if (stopped) return
      failures++
      setState(failures > 1 ? 'offline' : 'connecting')
      const delay = Math.min(30_000, 1000 * 2 ** Math.min(failures, 5))
      timer = window.setTimeout(() => void connect(), delay)
    }

    const connect = async (): Promise<void> => {
      // Repeated failures may mean the token was rejected even though it has not expired.
      const token = await freshAccessToken(60_000, failures >= 2)
      if (stopped) return
      if (!token) {
        // Backend unreachable; if the session was really revoked, the page unmounts on logout.
        retry()
        return
      }
      source = new EventSource(`/api/live?access_token=${encodeURIComponent(token)}`)
      source.addEventListener('ready', () => {
        failures = 0
        setState('live')
      })
      source.addEventListener('monitor', (event) => {
        try {
          handler.current(JSON.parse((event as MessageEvent<string>).data) as Monitor)
        } catch {
          // ignore malformed events
        }
      })
      source.onerror = () => {
        source?.close()
        source = null
        retry()
      }
    }

    void connect()
    return () => {
      stopped = true
      window.clearTimeout(timer)
      source?.close()
    }
  }, [])

  return state
}

/** Merges a live update into a monitor list; live events carry no 24h uptime, so keep the old one. */
export function mergeMonitor(list: Monitor[], incoming: Monitor): Monitor[] {
  const index = list.findIndex((m) => m.id === incoming.id)
  if (index < 0) return [...list, incoming]
  const next = list.slice()
  next[index] = mergeOne(list[index], incoming)
  return next
}

export function mergeOne(current: Monitor, incoming: Monitor): Monitor {
  return { ...incoming, uptime24h: incoming.uptime24h ?? current.uptime24h }
}
