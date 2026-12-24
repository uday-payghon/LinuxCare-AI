export interface Host {
  hostname: string
  system: string
  release: string
  architecture: string
  cores: number
}

export interface Usage { totalBytes: number; usedBytes: number }
export interface Snapshot {
  sampledAt: string
  host: Host
  cpuPercent: number | null
  ram: Usage
  disk: Usage
  swap: Usage
  load: number[]
}

export interface Finding {
  id: string
  severity: 'warning' | 'critical'
  title: string
  detail: string
  guide: string
}

export interface Overview {
  agentStatus: 'starting' | 'online' | 'offline'
  snapshot: Snapshot | null
  findings: Finding[]
}

export interface Point { time: string; cpu: number | null; ram: number; disk: number; swap: number }
export interface Process { pid: number; cpuPercent: number; memoryPercent: number; name: string }
export interface Processes { total: number; items: Process[] }
export interface Packages { manager: string; total: number; items: { name: string; version: string }[] }
export interface Activity { time: string; kind: string; message: string }
export interface Settings { sampleMillis: number; providerConfigured: boolean }
export interface Answer { mode: 'provider' | 'offline' | 'fallback'; text: string; sources: string[] }
interface Csrf { headerName: string; token: string }

export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message)
  }
}

export function createApi(authorization: string, fetcher: typeof fetch = fetch) {
  async function request<T>(path: string, signal?: AbortSignal, init?: RequestInit): Promise<T> {
    const response = await fetcher('/api' + path, {
      ...init,
      signal,
      cache: 'no-store',
      credentials: 'same-origin',
      headers: { Authorization: authorization, Accept: 'application/json', ...init?.headers },
    })
    if (!response.ok) {
      const problem = await response.json().catch(() => ({}))
      throw new ApiError(response.status, response.status === 401 ? 'Check your username and password.'
        : problem.detail || `Request failed (${response.status}).`)
    }
    return response.json()
  }

  return {
    overview: (signal?: AbortSignal) => request<Overview>('/overview', signal),
    history: (minutes: number, signal?: AbortSignal) => request<Point[]>(`/history?minutes=${minutes}`, signal),
    processes: (signal?: AbortSignal) => request<Processes>('/processes', signal),
    packages: (signal?: AbortSignal) => request<Packages>('/packages', signal),
    activity: (signal?: AbortSignal) => request<Activity[]>('/activity', signal),
    settings: (signal?: AbortSignal) => request<Settings>('/settings', signal),
    async ask(question: string, useProvider: boolean, signal?: AbortSignal) {
      const csrf = await request<Csrf>('/csrf', signal)
      return request<Answer>('/assistant', signal, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
        body: JSON.stringify({ question, useProvider }),
      })
    },
  }
}
