export type MonitorType = 'HTTP' | 'KEYWORD' | 'TCP' | 'HEARTBEAT'
export type MonitorStatus = 'PENDING' | 'UP' | 'DOWN' | 'PAUSED'
export type ChannelType = 'EMAIL' | 'WEBHOOK' | 'SLACK' | 'DISCORD' | 'TELEGRAM'
export type OverallStatus = 'OPERATIONAL' | 'PARTIAL_OUTAGE' | 'MAJOR_OUTAGE' | 'UNKNOWN'

/** The backend omits null fields, so every nullable field is optional here. */
export interface User {
  id: number
  email: string
  displayName: string
}

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  expiresIn: number
  user: User
}

export interface Monitor {
  id: number
  name: string
  type: MonitorType
  url?: string
  httpMethod?: string
  expectedStatus?: string
  keyword?: string
  host?: string
  port?: number
  heartbeatUrl?: string
  intervalSeconds: number
  timeoutMs: number
  failureThreshold: number
  paused: boolean
  status: MonitorStatus
  lastCheckedAt?: string
  lastResponseMs?: number
  lastMessage?: string
  sslExpiresAt?: string
  statusChangedAt?: string
  uptime24h?: number
  channelIds: number[]
  createdAt: string
}

export interface MonitorRequest {
  name: string
  type: MonitorType
  url?: string
  httpMethod?: string
  expectedStatus?: string
  keyword?: string
  host?: string
  port?: number
  intervalSeconds: number
  timeoutMs?: number
  failureThreshold?: number
  channelIds: number[]
}

export interface Uptime {
  last24h?: number
  last7d?: number
  last30d?: number
  last90d?: number
  avgResponseMs24h?: number
}

export interface DayBar {
  day: string
  uptime?: number
  checks?: number
}

export interface ResponsePoint {
  time: string
  avgMs?: number
  maxMs?: number
  allSuccessful: boolean
}

export interface CheckRow {
  checkedAt: string
  success: boolean
  responseTimeMs?: number
  statusCode?: number
  message?: string
}

export interface Incident {
  id: number
  monitorId: number
  monitorName?: string
  startedAt: string
  resolvedAt?: string
  durationSeconds?: number
  cause?: string
}

export interface Channel {
  id: number
  type: ChannelType
  name: string
  target: string
  hasSecret: boolean
  enabled: boolean
}

export interface ChannelRequest {
  type: ChannelType
  name: string
  target: string
  secret?: string
  enabled?: boolean
}

export interface StatusPage {
  id: number
  slug: string
  title: string
  description?: string
  monitorIds: number[]
}

export interface StatusPageRequest {
  slug: string
  title: string
  description?: string
  monitorIds: number[]
}

export interface PublicDay {
  day: string
  uptime?: number
}

export interface PublicMonitor {
  name: string
  status: MonitorStatus
  uptime90d?: number
  days: PublicDay[]
}

export interface PublicIncident {
  monitorName?: string
  startedAt: string
  resolvedAt?: string
  cause?: string
}

export interface PublicStatusPage {
  title: string
  description?: string
  overallStatus: OverallStatus
  monitors: PublicMonitor[]
  incidents: PublicIncident[]
  generatedAt: string
}
