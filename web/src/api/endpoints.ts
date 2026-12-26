import { api } from './client'
import type {
  Channel,
  ChannelRequest,
  CheckRow,
  DayBar,
  Incident,
  Monitor,
  MonitorRequest,
  PublicStatusPage,
  ResponsePoint,
  StatusPage,
  StatusPageRequest,
  Uptime,
} from './types'

export const monitorsApi = {
  list: () => api<Monitor[]>('/api/monitors'),
  get: (id: number) => api<Monitor>(`/api/monitors/${id}`),
  create: (body: MonitorRequest) => api<Monitor>('/api/monitors', { method: 'POST', body }),
  update: (id: number, body: MonitorRequest) => api<Monitor>(`/api/monitors/${id}`, { method: 'PUT', body }),
  pause: (id: number) => api<Monitor>(`/api/monitors/${id}/pause`, { method: 'POST' }),
  resume: (id: number) => api<Monitor>(`/api/monitors/${id}/resume`, { method: 'POST' }),
  remove: (id: number) => api<void>(`/api/monitors/${id}`, { method: 'DELETE' }),
  uptime: (id: number) => api<Uptime>(`/api/monitors/${id}/uptime`),
  responseTimes: (id: number, hours: number) =>
    api<ResponsePoint[]>(`/api/monitors/${id}/response-times?hours=${hours}`),
  checks: (id: number, limit = 25) => api<CheckRow[]>(`/api/monitors/${id}/checks?limit=${limit}`),
  daily: (id: number, days = 90) => api<DayBar[]>(`/api/monitors/${id}/daily?days=${days}`),
  incidents: (id: number) => api<Incident[]>(`/api/monitors/${id}/incidents`),
}

export const incidentsApi = {
  recent: (days = 30) => api<Incident[]>(`/api/incidents?days=${days}`),
}

export const channelsApi = {
  list: () => api<Channel[]>('/api/channels'),
  create: (body: ChannelRequest) => api<Channel>('/api/channels', { method: 'POST', body }),
  update: (id: number, body: ChannelRequest) => api<Channel>(`/api/channels/${id}`, { method: 'PUT', body }),
  remove: (id: number) => api<void>(`/api/channels/${id}`, { method: 'DELETE' }),
  test: (id: number) => api<void>(`/api/channels/${id}/test`, { method: 'POST' }),
}

export const statusPagesApi = {
  list: () => api<StatusPage[]>('/api/status-pages'),
  create: (body: StatusPageRequest) => api<StatusPage>('/api/status-pages', { method: 'POST', body }),
  update: (id: number, body: StatusPageRequest) =>
    api<StatusPage>(`/api/status-pages/${id}`, { method: 'PUT', body }),
  remove: (id: number) => api<void>(`/api/status-pages/${id}`, { method: 'DELETE' }),
  publicView: (slug: string) =>
    api<PublicStatusPage>(`/api/public/status-pages/${encodeURIComponent(slug)}`, { auth: false }),
}
