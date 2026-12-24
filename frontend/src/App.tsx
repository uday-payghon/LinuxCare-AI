import { useCallback, useEffect, useMemo, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { createApi } from './api'
import type { Answer, Overview, Snapshot } from './api'
import { Chart } from './Chart'
import type { MetricKey } from './Chart'
import { formatSize, formatTime, percent } from './metrics'

type Api = ReturnType<typeof createApi>
type Units = 'binary' | 'decimal'

const navigation = [
  ['Overview', '◫'], ['Resources', '⌁'], ['Processes', '▤'], ['Packages', '◇'],
  ['Diagnostics', '◎'], ['Assistant', '✦'], ['Activity', '◷'], ['Settings', '⚙'],
] as const
type Page = typeof navigation[number][0]

const metrics = [
  { key: 'cpu', label: 'CPU usage', color: '#aef28d' },
  { key: 'ram', label: 'Memory', color: '#92c4ff' },
  { key: 'disk', label: 'Root disk', color: '#e6bd79' },
  { key: 'swap', label: 'Swap', color: '#c4aafa' },
] as const

function useLoad<T>(load: (signal: AbortSignal) => Promise<T>, interval = 0) {
  const [data, setData] = useState<T>()
  const [error, setError] = useState('')
  useEffect(() => {
    const controller = new AbortController()
    let timeout: ReturnType<typeof setTimeout>
    async function refresh() {
      try {
        const result = await load(controller.signal)
        if (!controller.signal.aborted) {
          setData(result)
          setError('')
        }
      } catch (error) {
        if (!controller.signal.aborted) setError(String((error as Error).message))
      } finally {
        if (interval && !controller.signal.aborted) timeout = setTimeout(refresh, interval)
      }
    }
    void refresh()
    return () => { controller.abort(); clearTimeout(timeout) }
  }, [load, interval])
  return { data, error }
}

function Brand() {
  return <div className="brand"><span aria-hidden="true">›_</span><div>LinuxCare AI<small>CYBERUDAY</small></div></div>
}

function Panel({ title, action, children }: { title: string; action?: ReactNode; children: ReactNode }) {
  return <section className="panel"><div className="panel-title"><h2>{title}</h2>{action}</div>{children}</section>
}

function Empty({ children }: { children: ReactNode }) {
  return <p className="empty">{children}</p>
}

function errorView(error: string) {
  return error && <p className="error" role="alert">{error}</p>
}

function readPreference<T extends string>(key: string, fallback: T, choices: readonly T[]) {
  let value = fallback
  try {
    const saved = window.localStorage.getItem(`linuxcare.${key}`) as T
    if (choices.includes(saved)) value = saved
  } catch { /* Local preferences can be disabled by the browser. */ }
  return value
}

export function App() {
  const [auth, setAuth] = useState('')
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)

  async function signIn(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setPending(true)
    setError('')
    try {
      const credentials = 'Basic ' + btoa(`${fields.get('username')}:${fields.get('password')}`)
      await createApi(credentials).overview()
      setAuth(credentials)
    } catch (error) {
      setError((error as Error).message)
    } finally {
      setPending(false)
    }
  }

  if (auth) return <Dashboard authorization={auth} signOut={() => setAuth('')} />
  return <main className="login">
    <form className="panel login-form" onSubmit={signIn}>
      <Brand />
      <h1>Operator sign-in</h1>
      <label>Username<input name="username" autoComplete="username" defaultValue="operator" required /></label>
      <label>Password<input name="password" type="password" autoComplete="current-password" required /></label>
      {errorView(error)}
      <button type="submit" className="primary" disabled={pending}>{pending ? 'Signing in…' : 'Sign in'}</button>
    </form>
  </main>
}

function Dashboard({ authorization, signOut }: { authorization: string; signOut: () => void }) {
  const api = useMemo(() => createApi(authorization), [authorization])
  const [page, setPage] = useState<Page>('Overview')
  const [units, setUnits] = useState<Units>(() => readPreference('units', 'binary', ['binary', 'decimal']))
  const [windowSize, setWindowSize] = useState('15')
  const [refresh, setRefresh] = useState(() => readPreference('refresh', '5', ['5', '15', '30']))
  const fetchOverview = useCallback((signal: AbortSignal) => api.overview(signal), [api])
  const { data, error } = useLoad(fetchOverview, Number(refresh) * 1000)
  const snapshot = data?.snapshot
  const status = error ? 'api unavailable' : data?.agentStatus ?? 'starting'

  function setting(key: string, value: string) {
    try { window.localStorage.setItem(`linuxcare.${key}`, value) } catch { /* Applies for this session. */ }
  }

  return <div className="shell">
    <aside className="sidebar">
      <Brand />
      <nav aria-label="Dashboard sections">
        {navigation.map(([label, symbol]) => <button key={label} type="button"
          aria-current={page === label ? 'page' : undefined} onClick={() => setPage(label)}>
          <span aria-hidden="true">{symbol}</span>{label}
        </button>)}
      </nav>
      <div className="sidebar-footer"><span>LinuxCare AI v1.0</span><button onClick={signOut}>Sign out</button></div>
    </aside>
    <main className="workspace" id="workspace">
      <header className="page-header">
        <div><p className="eyebrow">SYSTEM MONITOR</p><h1>{page}</h1></div>
        <div className={`status ${status === 'online' ? 'online' : ''}`} role="status"><i aria-hidden="true" />{status}</div>
      </header>
      {errorView(error)}
      {(page === 'Overview' || page === 'Resources') && <>
        {page === 'Overview' && <section className="host">
          <div><p className="eyebrow">MONITORED HOST</p><h2>{snapshot?.host.hostname ?? 'Awaiting agent data'}</h2>
            {snapshot && <p>{snapshot.host.release} · {snapshot.host.architecture} · {snapshot.host.cores} logical cores</p>}
          </div>
          <div className="host-timing"><span>{status === 'online' ? 'Latest sample' : 'Last known sample'}</span>
            <strong>{snapshot ? formatTime(snapshot.sampledAt) : '—'}</strong></div>
        </section>}
        <Resources api={api} snapshot={snapshot} units={units} minutes={windowSize}
          setMinutes={setWindowSize} refresh={Number(refresh)} />
        {page === 'Overview' && <Findings data={data} />}
      </>}
      {page === 'Processes' && <ProcessTable api={api} interval={Number(refresh) * 1000} />}
      {page === 'Packages' && <PackageTable api={api} />}
      {page === 'Diagnostics' && <Findings data={data} />}
      {page === 'Assistant' && <Assistant api={api} />}
      {page === 'Activity' && <ActivityTable api={api} interval={Number(refresh) * 1000} />}
      {page === 'Settings' && <Preferences api={api} units={units} refresh={refresh}
        updateUnits={value => { setUnits(value); setting('units', value) }}
        updateRefresh={value => { setRefresh(value); setting('refresh', value) }} />}
    </main>
  </div>
}

function Resources({ api, snapshot, units, minutes, setMinutes, refresh }: {
  api: Api; snapshot?: Snapshot | null; units: Units; minutes: string;
  setMinutes: (minutes: string) => void; refresh: number
}) {
  const fetchHistory = useCallback((signal: AbortSignal) => api.history(Number(minutes), signal), [api, minutes])
  const { data, error } = useLoad(fetchHistory, refresh * 1000)
  function reading(metric: MetricKey) {
    if (!snapshot) return '—'
    const value = metric === 'cpu' ? snapshot.cpuPercent : percent(snapshot[metric])
    return value === null ? 'Sampling' : `${value.toFixed(1)}%`
  }
  function detail(metric: MetricKey) {
    if (!snapshot) return 'Waiting for a sample'
    if (metric === 'cpu') return `1 min load ${snapshot.load[0]?.toFixed(2) ?? '—'}`
    const usage = snapshot[metric]
    if (metric === 'swap' && usage.totalBytes === 0) return 'No swap space reported'
    return `${formatSize(usage.usedBytes, units)} of ${formatSize(usage.totalBytes, units)}`
  }
  return <section className="resources" aria-labelledby="resources-title">
    <div className="section-title"><h2 id="resources-title">Resource utilization</h2>
      <label>Time range <select value={minutes} onChange={event => setMinutes(event.target.value)}>
        <option value="15">Last 15 minutes</option><option value="60">Last hour</option>
        <option value="360">Last 6 hours</option><option value="1440">Last 24 hours</option>
      </select></label>
    </div>
    {errorView(error)}
    <div className="metric-grid">{metrics.map(metric => <article className="panel metric" key={metric.key}>
      <div className="metric-heading"><span style={{ background: metric.color }} /><h3>{metric.label}</h3></div>
      <strong>{reading(metric.key)}</strong><p>{detail(metric.key)}</p>
      <Chart points={data ?? []} metric={metric.key} color={metric.color} minutes={Number(minutes)} />
    </article>)}</div>
  </section>
}

function Findings({ data }: { data?: Overview }) {
  return <Panel title="Diagnostic findings" action={<span className="muted">{data?.findings.length ?? '—'} active</span>}>
    {data?.agentStatus !== 'online' && <Empty>Diagnostics require a current sample. Any results shown reflect the last sample.</Empty>}
    {data?.agentStatus === 'online' && !data.findings.length && <Empty>No resource thresholds exceeded.</Empty>}
    <ul className="rows">{data?.findings.map(finding => <li key={finding.id}>
      <span className={`pill ${finding.severity}`}>{finding.severity}</span>
      <div><strong>{finding.title}</strong><p>{finding.detail}</p></div>
      <small>{finding.guide.replace('.md', '')}</small>
    </li>)}</ul>
  </Panel>
}

function ProcessTable({ api, interval }: { api: Api; interval: number }) {
  const fetchProcesses = useCallback((signal: AbortSignal) => api.processes(signal), [api])
  const { data, error } = useLoad(fetchProcesses, interval)
  const [query, setQuery] = useState('')
  const [sort, setSort] = useState<'cpuPercent' | 'memoryPercent'>('cpuPercent')
  const needle = query.trim().toLowerCase()
  const rows = (data?.items ?? []).filter(row => row.name.toLowerCase().includes(needle) ||
    String(row.pid).includes(needle)).sort((a, b) => b[sort] - a[sort] || a.pid - b.pid)

  return <Panel title="Process overview" action={<span className="muted">{data?.total ?? '—'} detected</span>}>
    {errorView(error)}
    <div className="table-toolbar">
      <input aria-label="Filter processes" placeholder="Filter by name or PID" value={query} onChange={event => setQuery(event.target.value)} />
      <label>Sort by <select value={sort} onChange={event => setSort(event.target.value as typeof sort)}>
        <option value="cpuPercent">CPU</option><option value="memoryPercent">Memory</option>
      </select></label>
    </div>
    {data && <p className="table-note">Top {data.items.length} by CPU at collection time</p>}
    <div className="table-scroll"><table><thead><tr><th>Process</th><th>PID</th><th>CPU</th><th>Memory</th></tr></thead>
      <tbody>{rows.map(row => <tr key={row.pid}><td>{row.name}</td><td>{row.pid}</td>
        <td>{row.cpuPercent.toFixed(1)}%</td><td>{row.memoryPercent.toFixed(1)}%</td></tr>)}</tbody></table></div>
    {!rows.length && !error && <Empty>{data ? 'No matching processes.' : 'Loading processes…'}</Empty>}
  </Panel>
}

function PackageTable({ api }: { api: Api }) {
  const fetchPackages = useCallback((signal: AbortSignal) => api.packages(signal), [api])
  const { data, error } = useLoad(fetchPackages, 60_000)
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const size = 50
  const needle = query.trim().toLowerCase()
  const matches = (data?.items ?? []).filter(row => `${row.name} ${row.version}`.toLowerCase().includes(needle))
  const pageCount = Math.max(1, Math.ceil(matches.length / size))
  const currentPage = Math.min(page, pageCount - 1)

  return <Panel title="Package inventory" action={<span className="muted">{data ? `${data.manager} · ${data.total} installed` : '—'}</span>}>
    {errorView(error)}
    <div className="table-toolbar"><input aria-label="Filter packages" placeholder="Filter by name or version"
      value={query} onChange={event => { setQuery(event.target.value); setPage(0) }} /></div>
    <div className="table-scroll"><table><thead><tr><th>Package</th><th>Version</th></tr></thead>
      <tbody>{matches.slice(currentPage * size, (currentPage + 1) * size).map((row, index) =>
        <tr key={`${row.name}/${row.version}/${index}`}><td>{row.name}</td><td>{row.version}</td></tr>)}</tbody></table></div>
    {!matches.length && !error && <Empty>{!data ? 'Loading inventory…' :
      data.manager === 'Unavailable' ? 'A supported package manager was not detected.' : 'No matching packages.'}</Empty>}
    {pageCount > 1 && <div className="table-toolbar pagination">
      <button disabled={currentPage === 0} onClick={() => setPage(currentPage - 1)}>Previous</button>
      <span>{currentPage + 1} of {pageCount}</span>
      <button disabled={currentPage >= pageCount - 1} onClick={() => setPage(currentPage + 1)}>Next</button>
    </div>}
  </Panel>
}

function ActivityTable({ api, interval }: { api: Api; interval: number }) {
  const fetchActivity = useCallback((signal: AbortSignal) => api.activity(signal), [api])
  const { data, error } = useLoad(fetchActivity, interval)
  return <Panel title="Recent activity">{errorView(error)}
    <div className="table-scroll"><table><thead><tr><th>Time</th><th>Category</th><th>Event</th></tr></thead>
      <tbody>{data?.map((event, index) => <tr key={`${event.time}/${index}`}>
        <td><time dateTime={event.time}>{new Date(event.time).toLocaleString()}</time></td>
        <td>{event.kind}</td><td>{event.message}</td></tr>)}</tbody></table></div>
    {!data?.length && !error && <Empty>{data ? 'No events recorded.' : 'Loading activity…'}</Empty>}
  </Panel>
}

function Assistant({ api }: { api: Api }) {
  const fetchSettings = useCallback((signal: AbortSignal) => api.settings(signal), [api])
  const { data } = useLoad(fetchSettings)
  const [question, setQuestion] = useState('')
  const [useProvider, setProvider] = useState(false)
  const [result, setResult] = useState<Answer>()
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)

  async function ask(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!question.trim() || pending) return
    setError('')
    setResult(undefined)
    setPending(true)
    try { setResult(await api.ask(question.trim(), useProvider && Boolean(data?.providerConfigured))) }
    catch (error) { setError((error as Error).message) }
    finally { setPending(false) }
  }
  return <Panel title="Troubleshooting assistant" action={<span className="pill">{useProvider ? 'AI provider' : 'Offline guides'}</span>}>
    <form className="assistant-form" onSubmit={ask}>
      <label htmlFor="question">Describe the system symptom</label>
      <textarea id="question" rows={4} maxLength={2000} value={question} required
        onChange={event => setQuestion(event.target.value)} placeholder="Example: CPU usage stays high after login." />
      <p className="muted">Suggestions are read-only. Review any system changes separately before applying them.</p>
      {data?.providerConfigured && <label className="check"><input type="checkbox" checked={useProvider}
        onChange={event => setProvider(event.target.checked)} /> Send this question and matching guides to the configured AI provider</label>}
      <button type="submit" className="primary" disabled={pending || !question.trim()}>{pending ? 'Checking guides…' : 'Get guidance'}</button>
    </form>
    {errorView(error)}
    {result && <div className="answer" aria-live="polite">
      <h3>{result.mode === 'provider' ? 'Provider response' : result.mode === 'fallback' ? 'Offline guidance · provider unavailable' : 'Offline guidance'}</h3>
      <p>{result.text}</p><small>Guides consulted · {result.sources.map(source => source.replace('.md', '')).join(', ')}</small>
    </div>}
  </Panel>
}

function Preferences({ api, units, refresh, updateUnits, updateRefresh }: {
  api: Api; units: Units; refresh: string; updateUnits: (value: Units) => void; updateRefresh: (value: string) => void
}) {
  const fetchSettings = useCallback((signal: AbortSignal) => api.settings(signal), [api])
  const { data, error } = useLoad(fetchSettings)
  return <Panel title="Dashboard settings">
    {errorView(error)}
    <div className="settings">
      <label>Storage units<select value={units} onChange={event => updateUnits(event.target.value as Units)}>
        <option value="binary">Binary (GiB)</option><option value="decimal">Decimal (GB)</option>
      </select></label>
      <label>Dashboard refresh<select value={refresh} onChange={event => updateRefresh(event.target.value)}>
        <option value="5">5 seconds</option><option value="15">15 seconds</option><option value="30">30 seconds</option>
      </select></label>
      <div><span>Agent sampling</span><strong>{data ? `Every ${data.sampleMillis / 1000}s` : '—'}</strong></div>
      <div><span>AI provider</span><strong>{data ? (data.providerConfigured ? 'Configured' : 'Offline only') : '—'}</strong></div>
      <div><span>API reference</span><a href="/openapi.json" target="_blank" rel="noreferrer">OpenAPI schema ↗</a></div>
    </div>
  </Panel>
}
