import { useEffect, useMemo, useState } from 'react'
import {
  Activity, AlertCircle, AlertTriangle, ArrowDownRight, ArrowRight, ArrowUpRight,
  BarChart3, Bell, Blocks, BookOpenText, Check, ChevronDown, ChevronLeft,
  ChevronRight, CircleHelp, Clock3, Command, Copy, Cpu, Database, Download,
  ExternalLink, Filter, Gauge, GitBranch, Globe2, LayoutDashboard, ListFilter,
  LogOut, Menu, Moon, MoreHorizontal, Network, Plus, Search, Settings, ShieldCheck,
  Sparkles, Sun, TerminalSquare, Timer, Users, Waypoints, X, Zap,
} from 'lucide-react'
import { motion, useReducedMotion } from 'framer-motion'
import {
  Area, AreaChart, CartesianGrid, Line, LineChart, ResponsiveContainer,
  Tooltip, XAxis, YAxis,
} from 'recharts'
import { Link, NavLink, Navigate, Route, Routes, useLocation } from 'react-router-dom'
import { useAuth } from './context/AuthContext'
import { ForgotPasswordPage, LoginPage, RegisterPage, ResetPasswordPage } from './pages/AuthPages'
import { UsersPage } from './pages/UsersPage'
import { apiConfigured, extractApiError, userApi } from './services/api'
import './App.css'

const ALL_ROLES = ['ADMIN', 'ENGINEER', 'VIEWER']
const TECHNICAL_ROLES = ['ADMIN', 'ENGINEER']
const ADMIN_ONLY = ['ADMIN']

const navigation = [
  { label: 'Overview', path: '/', icon: LayoutDashboard, section: 'OBSERVE', roles: ALL_ROLES },
  { label: 'Applications', path: '/applications', icon: Blocks, roles: ALL_ROLES },
  { label: 'Logs', path: '/logs', icon: TerminalSquare, roles: TECHNICAL_ROLES },
  { label: 'Incidents', path: '/incidents', icon: AlertCircle, badge: '3', roles: ALL_ROLES },
  { label: 'Root cause analysis', path: '/root-cause', icon: Sparkles, roles: TECHNICAL_ROLES },
  { label: 'Distributed tracing', path: '/traces', icon: Waypoints, roles: TECHNICAL_ROLES },
  { label: 'Metrics', path: '/metrics', icon: BarChart3, roles: TECHNICAL_ROLES },
  { label: 'AI assistant', path: '/assistant', icon: Zap, section: 'WORKSPACE', roles: TECHNICAL_ROLES },
  { label: 'Integrations', path: '/integrations', icon: GitBranch, roles: ADMIN_ONLY },
  { label: 'Reports', path: '/reports', icon: BookOpenText, roles: ALL_ROLES },
  { label: 'Team & access', path: '/users', icon: Users, roles: ADMIN_ONLY },
]

const volume = [
  { time: '09:00', requests: 34, errors: 3 }, { time: '09:10', requests: 39, errors: 4 },
  { time: '09:20', requests: 36, errors: 2 }, { time: '09:30', requests: 48, errors: 4 },
  { time: '09:40', requests: 43, errors: 5 }, { time: '09:50', requests: 56, errors: 4 },
  { time: '10:00', requests: 51, errors: 7 }, { time: '10:10', requests: 63, errors: 5 },
  { time: '10:20', requests: 55, errors: 4 }, { time: '10:30', requests: 68, errors: 8 },
  { time: '10:40', requests: 61, errors: 6 }, { time: '10:50', requests: 76, errors: 5 },
  { time: '11:00', requests: 70, errors: 9 },
]

const incidents = [
  { id: 'INC-2847', title: 'Elevated checkout failure rate', service: 'checkout-api', severity: 'Critical', age: '4m ago', color: 'red' },
  { id: 'INC-2846', title: 'Database connection pool saturation', service: 'user-service', severity: 'High', age: '18m ago', color: 'orange' },
  { id: 'INC-2845', title: 'Increased latency on product search', service: 'search-service', severity: 'Medium', age: '42m ago', color: 'yellow' },
]

const logRows = [
  { time: '11:42:08.321', level: 'ERROR', service: 'checkout-api', message: 'Payment provider request timed out after 3000ms', trace: 'tr_8f2a91c4', id: 'log-9012' },
  { time: '11:42:07.994', level: 'WARN', service: 'payment-gateway', message: 'Retry attempt 2/3 for transaction tx_29a8', trace: 'tr_8f2a91c4', id: 'log-9011' },
  { time: '11:41:58.109', level: 'ERROR', service: 'checkout-api', message: 'Checkout flow failed: upstream dependency unavailable', trace: 'tr_72cd3e10', id: 'log-9010' },
  { time: '11:41:41.672', level: 'INFO', service: 'api-gateway', message: 'POST /v1/checkout completed with status 200', trace: 'tr_47b118d2', id: 'log-9009' },
  { time: '11:41:29.083', level: 'ERROR', service: 'user-service', message: 'Connection acquisition exceeded 2500ms threshold', trace: 'tr_c9a23bd1', id: 'log-9008' },
  { time: '11:40:52.417', level: 'INFO', service: 'inventory-api', message: 'Stock reservation confirmed for sku_7842', trace: 'tr_02f32ac8', id: 'log-9007' },
]

const services = [
  { name: 'api-gateway', kind: 'Gateway', latency: '42ms', rate: '1.8k', health: 'healthy', x: 8, y: 42 },
  { name: 'checkout-api', kind: 'REST API', latency: '284ms', rate: '640', health: 'degraded', x: 39, y: 22 },
  { name: 'user-service', kind: 'gRPC', latency: '126ms', rate: '420', health: 'healthy', x: 39, y: 69 },
  { name: 'payment-gateway', kind: 'External', latency: '812ms', rate: '208', health: 'critical', x: 72, y: 22 },
  { name: 'inventory-api', kind: 'REST API', latency: '68ms', rate: '186', health: 'healthy', x: 72, y: 69 },
]

function getInitials(fullName) {
  const parts = (fullName || '').trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

function RoleRoute({ allowedRoles, userRole, children }) {
  if (!allowedRoles.includes(userRole)) {
    return (
      <div className="page-content">
        <div className="panel" style={{ padding: 24, maxWidth: 520 }}>
          <div className="eyebrow">ACCESS CONTROL</div>
          <h2 style={{ margin: '6px 0 8px' }}>Permission required</h2>
          <p style={{ color: 'var(--muted)', margin: '0 0 16px' }}>
            Your current role ({userRole}) does not have access to this workspace section.
          </p>
          <Link to="/" className="button button-primary">Return to overview</Link>
        </div>
      </div>
    )
  }
  return children
}

function App() {
  const { user, organization, initializing, isAuthenticated, logout } = useAuth()
  const [theme, setTheme] = useState(() => localStorage.getItem('tracelens-theme') || 'dark')
  const location = useLocation()

  function toggleTheme() {
    const next = theme === 'dark' ? 'light' : 'dark'
    setTheme(next)
    localStorage.setItem('tracelens-theme', next)
  }

  const isAuthRoute = ['/login', '/register', '/forgot-password', '/reset-password'].includes(location.pathname)

  if (initializing) {
    return (
      <div className={`theme-${theme} auth-shell`}>
        <div className="panel" style={{ padding: '18px 24px', fontSize: 12, color: 'var(--muted)' }}>
          Restoring TraceLens session...
        </div>
      </div>
    )
  }

  if (isAuthRoute) {
    if (isAuthenticated && (location.pathname === '/login' || location.pathname === '/register')) {
      return <Navigate to="/" replace />
    }
    return (
      <div className={`theme-${theme}`}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />
          <Route path="/forgot-password" element={<ForgotPasswordPage />} />
          <Route path="/reset-password" element={<ResetPasswordPage />} />
        </Routes>
      </div>
    )
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return (
    <AuthenticatedShell
      user={user}
      organization={organization}
      theme={theme}
      toggleTheme={toggleTheme}
      onLogout={logout}
    />
  )
}

function AuthenticatedShell({ user, organization, theme, toggleTheme, onLogout }) {
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [searchOpen, setSearchOpen] = useState(false)
  const [notificationsOpen, setNotificationsOpen] = useState(false)
  const location = useLocation()
  const reduceMotion = useReducedMotion()

  const userRole = user?.role || 'VIEWER'
  const visibleNavigation = useMemo(
    () => navigation.filter(item => item.roles.includes(userRole)),
    [userRole],
  )
  const page = visibleNavigation.find(item => item.path === location.pathname)?.label
    ?? (location.pathname === '/settings' ? 'Settings' : 'Overview')
  const orgName = organization?.name || user?.organizationName || 'Organization'
  const initials = getInitials(user?.fullName)

  useEffect(() => {
    function handleShortcut(event) {
      if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault()
        setSearchOpen(true)
      } else if (event.key === 'Escape') {
        setSearchOpen(false)
        setNotificationsOpen(false)
      }
    }
    window.addEventListener('keydown', handleShortcut)
    return () => window.removeEventListener('keydown', handleShortcut)
  }, [])

  return (
    <div className={`app-shell theme-${theme}`}>
      {mobileOpen && <button className="mobile-backdrop" aria-label="Close navigation" onClick={() => setMobileOpen(false)} />}
      <aside className={`sidebar ${collapsed ? 'is-collapsed' : ''} ${mobileOpen ? 'mobile-open' : ''}`}>
        <div className="brand-row">
          <Link className="brand" to="/" aria-label="TraceLens home">
            <span className="brand-mark"><Activity size={19} strokeWidth={2.6} /></span>
            {!collapsed && <span className="brand-name">trace<span>lens</span></span>}
          </Link>
          <button className="icon-button collapse-button" onClick={() => setCollapsed(!collapsed)} aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}>
            {collapsed ? <ChevronRight size={16} /> : <ChevronLeft size={16} />}
          </button>
        </div>
        {!collapsed && (
          <div className="workspace-switch" role="region" aria-label="Active organization">
            <span className="workspace-avatar">{orgName[0]?.toUpperCase() || 'O'}</span>
            <span className="workspace-copy">
              <strong>{orgName}</strong>
              <small>{userRole} access</small>
            </span>
          </div>
        )}
        <nav className="side-nav" aria-label="Main navigation">
          {visibleNavigation.map((item, index) => (
            <div key={item.path}>
              {item.section && <div className="nav-section">{!collapsed && item.section}</div>}
              <NavLink end={item.path === '/'} to={item.path} aria-label={item.label} title={collapsed ? item.label : undefined} onClick={() => setMobileOpen(false)} className={({ isActive }) => `nav-item ${isActive ? 'active' : ''} ${index > 0 && item.section ? 'section-start' : ''}`}>
                <item.icon size={17} strokeWidth={1.85} />
                {!collapsed && <span>{item.label}</span>}
                {!collapsed && item.badge && <span className="nav-badge">{item.badge}</span>}
                {collapsed && item.badge && <span className="collapsed-dot" />}
              </NavLink>
            </div>
          ))}
          <div className="nav-section settings-section">{!collapsed && 'PREFERENCES'}</div>
          <NavLink to="/settings" aria-label="Settings" title={collapsed ? 'Settings' : undefined} onClick={() => setMobileOpen(false)} className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}>
            <Settings size={17} strokeWidth={1.85} />{!collapsed && <span>Settings</span>}
          </NavLink>
        </nav>
        {!collapsed && <div className="sidebar-bottom">
          <div className="plan-card"><div className="plan-heading"><span>Monthly events</span><span>72%</span></div><div className="plan-track"><span /></div><small>7.2M of 10M events</small></div>
          <div className="profile-row-wrap">
            <Link to="/settings" className="profile-button" aria-label="Account settings">
              <span className="profile-avatar">{initials}</span>
              <span className="profile-copy">
                <strong>{user?.fullName}</strong>
                <small>{user?.email}</small>
              </span>
            </Link>
            <button className="icon-button" onClick={onLogout} aria-label="Sign out" title="Sign out">
              <LogOut size={16} />
            </button>
          </div>
        </div>}
      </aside>

      <main className="main-shell">
        <header className="topbar">
          <div className="topbar-left"><button className="icon-button mobile-menu" onClick={() => setMobileOpen(true)} aria-label="Open navigation"><Menu size={19} /></button><div className="breadcrumbs"><span>{orgName}</span><ChevronRight size={14} /><strong>{page}</strong></div></div>
          <div className="topbar-actions">
            <button className="search-trigger" onClick={() => setSearchOpen(true)}><Search size={15} /><span>Search anything...</span><kbd><Command size={10} /> K</kbd></button>
            <span className="topbar-divider" />
            <label className="select-wrap app-select"><Blocks size={14} /><select aria-label="Application"><option>All applications</option><option>Storefront</option><option>Payments API</option></select><ChevronDown size={13} /></label>
            <label className="select-wrap env-select"><span className="env-dot" /><select aria-label="Environment"><option>Production</option><option>Staging</option><option>Development</option></select><ChevronDown size={13} /></label>
            <button className="icon-button theme-toggle" onClick={toggleTheme} aria-label={`Switch to ${theme === 'dark' ? 'light' : 'dark'} theme`}>{theme === 'dark' ? <Sun size={17} /> : <Moon size={17} />}</button>
            <div className="notification-wrap"><button className="icon-button notification-button" onClick={() => setNotificationsOpen(!notificationsOpen)} aria-label="Notifications"><Bell size={17} /><i /></button>
              {notificationsOpen && <div className="notification-popover"><strong>Notifications</strong><p><span className="status-dot red-dot" />Critical incident detected in checkout-api</p><p><span className="status-dot yellow-dot" />Error budget is below 20%</p></div>}
            </div>
          </div>
        </header>
        <motion.div key={location.pathname} className="page-scroll" initial={{ opacity: 0, y: reduceMotion ? 0 : 4 }} animate={{ opacity: 1, y: 0 }} transition={{ duration: reduceMotion ? 0 : 0.16 }}><Routes>
          <Route path="/" element={<Dashboard user={user} />} />
          <Route path="/applications" element={<Applications />} />
          <Route path="/logs" element={<RoleRoute allowedRoles={TECHNICAL_ROLES} userRole={userRole}><Logs /></RoleRoute>} />
          <Route path="/incidents" element={<Incidents />} />
          <Route path="/root-cause" element={<RoleRoute allowedRoles={TECHNICAL_ROLES} userRole={userRole}><RootCause /></RoleRoute>} />
          <Route path="/traces" element={<RoleRoute allowedRoles={TECHNICAL_ROLES} userRole={userRole}><Traces /></RoleRoute>} />
          <Route path="/metrics" element={<RoleRoute allowedRoles={TECHNICAL_ROLES} userRole={userRole}><Metrics /></RoleRoute>} />
          <Route path="/assistant" element={<RoleRoute allowedRoles={TECHNICAL_ROLES} userRole={userRole}><Assistant user={user} /></RoleRoute>} />
          <Route path="/integrations" element={<RoleRoute allowedRoles={ADMIN_ONLY} userRole={userRole}><Integrations /></RoleRoute>} />
          <Route path="/reports" element={<Reports />} />
          <Route path="/users" element={<RoleRoute allowedRoles={ADMIN_ONLY} userRole={userRole}><UsersPage /></RoleRoute>} />
          <Route path="/settings" element={<SettingsPage theme={theme} onThemeChange={toggleTheme} />} />
          <Route path="*" element={<Dashboard user={user} />} />
        </Routes></motion.div>
      </main>
      {searchOpen && <SearchModal items={visibleNavigation} onClose={() => setSearchOpen(false)} />}
    </div>
  )
}

function PageHeader({ eyebrow, title, description, actions }) {
  return <div className="page-header"><div>{eyebrow && <div className="eyebrow">{eyebrow}</div>}<h1>{title}</h1>{description && <p>{description}</p>}</div><div className="header-actions">{actions}</div></div>
}

function DemoLabel() {
  return <span className="demo-label"><span /> DEMO DATA · LOCAL</span>
}

function downloadSampleCsv(filename, columns, rows) {
  const quote = value => `"${String(value).replaceAll('"', '""')}"`
  const csv = [columns, ...rows].map(row => row.map(quote).join(',')).join('\r\n')
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function Dashboard({ user }) {
  const [range, setRange] = useState('Last 1 hour')
  const [showInsight, setShowInsight] = useState(true)
  const firstName = (user?.fullName || '').trim().split(/\s+/)[0] || 'there'
  const metricCards = [
    { title: 'Total requests', value: '2.84M', change: '+12.8%', direction: 'up', tone: 'good', icon: Activity, color: 'blue', unit: 'req / hour' },
    { title: 'Error rate', value: '0.42%', change: '-0.08%', direction: 'down', tone: 'good', icon: AlertTriangle, color: 'red', unit: 'vs. 0.50% prior' },
    { title: 'Avg. latency', value: '128', suffix: 'ms', change: '-8.3%', direction: 'down', tone: 'good', icon: Timer, color: 'cyan', unit: 'vs. 139ms prior' },
    { title: 'P95 latency', value: '384', suffix: 'ms', change: '+2.1%', direction: 'up', tone: 'bad', icon: Gauge, color: 'purple', unit: 'vs. 376ms prior' },
    { title: 'Active incidents', value: '3', change: '+1 today', direction: 'up', tone: 'bad', icon: AlertCircle, color: 'orange', unit: '1 critical · 1 high' },
    { title: 'Healthy services', value: '18', suffix: '/ 21', change: '85.7%', direction: 'none', tone: 'neutral', icon: ShieldCheck, color: 'green', unit: '3 need attention' },
  ]
  return <div className="page-content dashboard-page">
    <PageHeader eyebrow="SAMPLE TELEMETRY · LOCAL PREVIEW" title={`Welcome back, ${firstName}`} description="Here's what's happening across your services." actions={<><DemoLabel /><label className="button button-secondary range-control"><Clock3 size={14} /><select aria-label="Time range" value={range} onChange={event => setRange(event.target.value)}><option>Last 1 hour</option><option>Last 6 hours</option><option>Last 24 hours</option></select><ChevronDown size={14} /></label><button className="button button-primary" onClick={() => downloadSampleCsv('tracelens-requests-demo.csv', ['time', 'requests_k', 'errors_k'], volume.map(row => [row.time, row.requests, row.errors]))}><Download size={14} />Export sample</button></>} />
    <div className="status-banner"><span className="status-pulse" /><div><strong>Service degradation detected</strong><span>  ·  18 of 21 services healthy · 3 need attention</span></div><span className="status-updated">Sample status</span><Link to="/incidents" aria-label="View incidents"><ArrowRight size={15} /></Link></div>
    <div className="metric-grid">{metricCards.map((metric, i) => <MetricCard key={metric.title} metric={metric} index={i} />)}</div>
    <div className="dashboard-grid">
      <section className="panel traffic-panel">
        <div className="panel-heading"><div><h2>Request volume</h2><p>Incoming requests across all services</p></div><div className="chart-legend"><span><i className="legend-blue" />Requests</span><span><i className="legend-red" />Errors</span><button className="icon-button small-icon" aria-label="Chart options unavailable in preview" disabled><MoreHorizontal size={17} /></button></div></div>
        <div className="chart-summary"><strong>48.2k</strong><span>requests / min</span><span className="change-positive"><ArrowUpRight size={13} /> 8.4%</span></div>
        <div className="traffic-chart"><ResponsiveContainer width="100%" height="100%"><AreaChart data={volume} margin={{ top: 10, right: 4, bottom: 0, left: -20 }}>
          <defs><linearGradient id="requestFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#4388ff" stopOpacity={0.25} /><stop offset="100%" stopColor="#4388ff" stopOpacity={0} /></linearGradient></defs>
          <CartesianGrid stroke="var(--chart-grid)" vertical={false} /><XAxis dataKey="time" tick={{ fill: 'var(--muted)', fontSize: 11 }} axisLine={false} tickLine={false} interval={2} /><YAxis tick={{ fill: 'var(--muted)', fontSize: 11 }} axisLine={false} tickLine={false} tickFormatter={v => `${v}k`} />
          <Tooltip contentStyle={{ background: 'var(--tooltip-bg)', border: '1px solid var(--border)', borderRadius: 8, color: 'var(--text)' }} labelStyle={{ color: 'var(--muted)' }} />
          <Area type="monotone" dataKey="requests" name="Requests" stroke="#4388ff" strokeWidth={2} fill="url(#requestFill)" activeDot={{ r: 4, fill: '#4388ff' }} />
          <Line type="monotone" dataKey="errors" name="Errors" stroke="#f06464" strokeWidth={1.7} dot={false} activeDot={{ r: 3 }} />
        </AreaChart></ResponsiveContainer></div>
        <div className="chart-footnote"><span><i className="live-dot" />Live data stream</span><span>09:00 — 11:00 UTC</span></div>
      </section>
      <section className="panel service-panel">
        <div className="panel-heading"><div><h2>Service health</h2><p>Status across your architecture</p></div><Link to="/applications" className="text-link">View all <ArrowRight size={13} /></Link></div>
        <div className="service-list">{services.slice(0, 4).map(s => <div className="service-row" key={s.name}><span className={`service-icon ${s.health}`}><Blocks size={15} /></span><span className="service-name"><strong>{s.name}</strong><small>{s.kind}</small></span><span className={`health-pill ${s.health}`}><i />{s.health}</span><span className="service-latency">{s.latency}</span><span className="service-requests">{s.rate} rpm</span></div>)}</div>
        <div className="service-footer"><span className="status-dot green-dot" /> 18 healthy <span className="status-dot yellow-dot" /> 2 degraded <span className="status-dot red-dot" /> 1 critical</div>
      </section>
      <section className="panel incidents-panel">
        <div className="panel-heading"><div><h2>Recent incidents</h2><p>Issues that may need your attention</p></div><Link to="/incidents" className="text-link">View all <ArrowRight size={13} /></Link></div>
        <div className="incident-list">{incidents.map(item => <Link className="incident-row" to="/incidents" key={item.id}><span className={`severity-mark ${item.color}`} /><span className="incident-copy"><strong>{item.title}</strong><small>{item.id} <span>·</span> {item.service}</small></span><span className={`severity-text ${item.color}`}>{item.severity}</span><span className="incident-age">{item.age}</span><ChevronRight size={15} className="row-chevron" /></Link>)}</div>
      </section>
      <section className="panel dependency-panel">
        <div className="panel-heading"><div><h2>Service dependencies</h2><p>Request flow across connected services</p></div><Link to="/traces" className="text-link">Explore traces <ArrowRight size={13} /></Link></div>
        <DependencyGraph />
        <div className="dependency-legend"><span><i className="legend-blue" />Healthy</span><span><i className="legend-yellow" />Degraded</span><span><i className="legend-red" />Critical</span></div>
      </section>
      <section className="panel logs-panel">
        <div className="panel-heading"><div><h2>Recent error events</h2><p>Latest errors from your applications</p></div><Link to="/logs" className="text-link">Open log explorer <ArrowRight size={13} /></Link></div>
        <LogTable rows={logRows.slice(0, 4)} compact />
      </section>
      {showInsight && <section className="insight-card"><div className="insight-icon"><Sparkles size={16} /></div><div className="insight-body"><div className="insight-title">Operational insight <span>DEMO</span></div><p>Checkout errors increased <strong>18%</strong> in the last hour. Most failures correlate with elevated payment-gateway latency.</p><Link to="/root-cause">Review incident evidence <ArrowRight size={13} /></Link></div><button className="icon-button small-icon" aria-label="Dismiss operational insight" onClick={() => setShowInsight(false)}><X size={17} /></button></section>}
    </div>
    <div className="data-disclaimer"><CircleHelp size={13} /> This workspace uses sample data for preview only. Connect an API to view your telemetry. <span>{apiConfigured ? 'API base URL configured' : 'API not configured'}</span></div>
  </div>
}

function MetricCard({ metric, index }) {
  const Icon = metric.icon
  const tiny = [12, 17, 14, 21, 16, 23, 18, 26, 19, 28, 22, 30].map((v, i) => ({ i, v: v + ((index * 3 + i) % 8) }))
  return <div className="metric-card"><div className="metric-top"><span>{metric.title}</span><span className={`metric-icon ${metric.color}`}><Icon size={15} /></span></div><div className="metric-value">{metric.value}<small>{metric.suffix}</small></div><div className="metric-bottom"><span className={metric.tone === 'good' ? 'change-positive' : metric.tone === 'bad' ? 'change-negative' : 'change-neutral'}>{metric.direction === 'up' ? <ArrowUpRight size={13} /> : metric.direction === 'down' ? <ArrowDownRight size={13} /> : null}{metric.change}</span><span className="metric-context">{metric.unit}</span></div><div className={`metric-spark ${metric.color}`}><ResponsiveContainer width="100%" height="100%"><LineChart data={tiny}><Line type="monotone" dataKey="v" stroke="currentColor" strokeWidth={1.5} dot={false} /></LineChart></ResponsiveContainer></div></div>
}

function DependencyGraph({ compact = false }) {
  return <div className={`dependency-canvas ${compact ? 'compact-canvas' : ''}`}>
    <svg className="dependency-lines" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
      <defs><marker id="arrow" markerWidth="5" markerHeight="5" refX="3" refY="2.5" orient="auto"><path d="M0,0 L5,2.5 L0,5" fill="none" stroke="var(--line-color)" strokeWidth="1" /></marker></defs>
      <path d="M16 49 C25 49 26 29 38 29" /><path d="M16 50 C25 50 26 75 38 75" />
      <path d="M48 29 C57 29 61 29 70 29" className="line-alert" /><path d="M48 73 C57 73 61 73 70 73" />
      <path d="M79 34 C84 43 84 57 78 67" className="line-soft" />
    </svg>
    {services.map(service => <div key={service.name} className={`dependency-node ${service.health}`} style={{ left: `${service.x}%`, top: `${service.y}%` }} title={`${service.name}: ${service.latency}`}><span className="node-glyph"><Blocks size={14} /></span><span className="node-copy"><strong>{service.name}</strong><small>{service.latency}</small></span><i /></div>)}
  </div>
}

function LogTable({ rows, compact = false }) {
  const [expanded, setExpanded] = useState(null)
  return <div className={`log-table ${compact ? 'compact' : ''}`}><div className="log-table-head"><span>TIME</span><span>LEVEL</span><span>SERVICE</span><span>MESSAGE</span><span>TRACE</span></div>{rows.map(row => <div key={row.id}><div className="log-row"><button className="log-cell-button log-time" aria-expanded={expanded === row.id} onClick={() => setExpanded(expanded === row.id ? null : row.id)}>{row.time}</button><span className={`log-level ${row.level.toLowerCase()}`}>{row.level}</span><span className="log-service">{row.service}</span><button className="log-cell-button log-message" aria-expanded={expanded === row.id} onClick={() => setExpanded(expanded === row.id ? null : row.id)}>{row.message}</button><Link to="/traces" className="trace-link">{row.trace}</Link></div>{expanded === row.id && <div className="log-expanded"><span>event.id</span><code>{row.id}</code><span>trace.id</span><code>{row.trace}</code><span>environment</span><code>production</code><span>message</span><code>{row.message}</code></div>}</div>)}</div>
}

function Applications() {
  const [query, setQuery] = useState('')
  const filtered = services.filter(s => s.name.includes(query.toLowerCase()))
  return <div className="page-content"><PageHeader eyebrow="SERVICE CATALOG" title="Applications" description="Monitor health and performance across your services." actions={<><DemoLabel /><button className="button button-primary" disabled title="Application registration requires the backend API contract"><Plus size={15} /> Register application</button></>} />
    <div className="toolbar"><div className="inline-search"><Search size={15} /><input placeholder="Search applications..." value={query} onChange={e => setQuery(e.target.value)} /></div><button className="button button-secondary" disabled title="Health filtering requires the backend API contract"><Filter size={14} /> All status <ChevronDown size={13} /></button><button className="button button-secondary" disabled title="Sorting is not available for the preview catalog"><ListFilter size={14} /> Sort by <ChevronDown size={13} /></button><span className="toolbar-count">{filtered.length} applications</span></div>
    <div className="panel table-panel"><div className="data-table app-table"><div className="data-table-head"><span>APPLICATION</span><span>HEALTH</span><span>ENVIRONMENTS</span><span>ERROR RATE</span><span>LATENCY</span><span>LAST ACTIVE</span><span /></div>{filtered.map((s, i) => <div className="data-table-row" key={s.name}><span className="app-name-cell"><span className={`app-monogram tone-${i}`}><Blocks size={17} /></span><span><strong>{s.name}</strong><small>{s.kind} · {i === 0 ? '3' : i === 1 ? '5' : '2'} services</small></span></span><span><span className={`health-pill ${s.health}`}><i />{s.health}</span></span><span className="env-chips"><i /> production <i /> staging</span><span className={s.health === 'critical' ? 'text-red' : ''}>{s.health === 'critical' ? '2.41%' : i ? '0.18%' : '0.04%'}</span><span>{s.latency}</span><span className="muted-cell">{i + 1} min ago</span><button className="icon-button small-icon" aria-label={`Options for ${s.name}`} disabled><MoreHorizontal size={16} /></button></div>)}</div></div>
    <div className="empty-note"><Database size={15} /> Preview catalog is illustrative. Register an application after connecting your backend API.</div>
  </div>
}

function Logs() {
  const [level, setLevel] = useState('All levels')
  const [query, setQuery] = useState('')
  const [page, setPage] = useState(0)
  const filtered = logRows.filter(row => (level === 'All levels' || row.level === level.toUpperCase()) && `${row.message} ${row.service} ${row.trace}`.toLowerCase().includes(query.toLowerCase()))
  const pageSize = 4
  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize))
  const visibleRows = filtered.slice(page * pageSize, (page + 1) * pageSize)
  return <div className="page-content"><PageHeader eyebrow="OBSERVABILITY" title="Log explorer" description="Search, filter, and correlate logs across your services." actions={<><DemoLabel /><button className="button button-secondary"><Clock3 size={14} /> Last 1 hour <ChevronDown size={13} /></button><button className="button button-primary" onClick={() => downloadSampleCsv('tracelens-logs-demo.csv', ['time', 'level', 'service', 'message', 'trace_id'], filtered.map(row => [row.time, row.level, row.service, row.message, row.trace]))}><Download size={14} /> Export sample</button></>} />
    <div className="panel log-explorer-panel"><div className="log-filterbar"><div className="log-query"><TerminalSquare size={15} /><input value={query} onChange={e => { setQuery(e.target.value); setPage(0) }} placeholder="Search logs or enter a query... e.g. level:error service:checkout" /><kbd>⌘ ↵</kbd></div><select className="filter-select" value={level} onChange={e => { setLevel(e.target.value); setPage(0) }}><option>All levels</option><option>Error</option><option>Warn</option><option>Info</option></select><button className="button button-secondary" disabled title="Service filtering requires a connected API"><Blocks size={14} /> All services <ChevronDown size={13} /></button><button className="button button-secondary" disabled title="Environment filtering requires a connected API"><Globe2 size={14} /> Production <ChevronDown size={13} /></button></div><div className="log-results-bar"><span>{filtered.length} {filtered.length === 1 ? 'event' : 'events'} <span>in the last hour</span></span><span><i className="live-dot" /> Sample data <button className="icon-button small-icon" aria-label="Log options unavailable in preview" disabled><MoreHorizontal size={16} /></button></span></div><LogTable rows={visibleRows} /><div className="pagination"><span>Showing <strong>{filtered.length ? page * pageSize + 1 : 0}–{Math.min((page + 1) * pageSize, filtered.length)}</strong> of {filtered.length} sample events</span><div><button className="button button-secondary" disabled={page === 0} onClick={() => setPage(page - 1)}><ChevronLeft size={14} /> Previous</button><button className="button button-secondary" disabled={page + 1 >= pageCount} onClick={() => setPage(page + 1)}>Next <ChevronRight size={14} /></button><button className="button button-secondary" onClick={() => { setQuery(''); setLevel('All levels'); setPage(0) }}>Clear filters <X size={14} /></button></div></div><button className="button button-secondary log-export" onClick={() => downloadSampleCsv('tracelens-logs-demo.csv', ['time', 'level', 'service', 'message', 'trace_id'], filtered.map(row => [row.time, row.level, row.service, row.message, row.trace]))}><Download size={14} /> Export sample logs</button></div>
    <div className="data-disclaimer"><CircleHelp size={13} /> Sample logs are for interface preview only and are not from a live service.</div>
  </div>
}

function Incidents() {
  const [tab, setTab] = useState('Active')
  const [selected, setSelected] = useState(incidents[0].id)
  return <div className="page-content"><PageHeader eyebrow="RELIABILITY" title="Incidents" description="Triage and investigate service disruptions." actions={<><DemoLabel /><button className="button button-primary" disabled title="Incident creation requires the backend API contract"><Plus size={15} /> Create incident</button></>} />
    <div className="incident-summary-grid"><SummaryTile label="Active incidents" value="3" color="red" icon={AlertCircle} /><SummaryTile label="Acknowledged" value="2" color="orange" icon={Check} /><SummaryTile label="Resolved today" value="12" color="green" icon={ShieldCheck} /><SummaryTile label="Mean time to resolve" value="18m" color="blue" icon={Timer} /></div>
    <div className="incident-workspace panel"><div className="incident-list-pane"><div className="incident-tabs">{['Active', 'Resolved', 'All'].map(t => <button className={tab === t ? 'selected' : ''} key={t} onClick={() => setTab(t)}>{t}{t === 'Active' && <span>3</span>}</button>)}</div>{(tab === 'Resolved' ? incidents.slice(2) : incidents).map(item => <button key={item.id} className={`incident-select ${selected === item.id ? 'chosen' : ''}`} onClick={() => setSelected(item.id)}><span className={`severity-mark ${item.color}`} /><span><strong>{item.title}</strong><small>{item.id} · {item.service}</small><small>{item.age} <span className={`severity-text ${item.color}`}> · {item.severity}</span></small></span></button>)}</div><div className="incident-detail"><div className="detail-eyebrow"><span className="severity-mark red" /> ACTIVE INCIDENT <span>·</span> {selected}</div><h2>{incidents.find(i => i.id === selected)?.title ?? incidents[0].title}</h2><p className="detail-description">Elevated errors detected in the checkout flow. Service telemetry indicates intermittent upstream timeouts affecting payment authorization.</p><div className="detail-meta"><span><small>SEVERITY</small><b className="text-red">● Critical</b></span><span><small>STATUS</small><b>Investigating</b></span><span><small>STARTED</small><b>11:38 UTC · 4 min ago</b></span></div><div className="detail-section-title">Affected services <span>2</span></div><div className="affected-services"><span><Blocks size={15} /> checkout-api <i className="health-dot red-dot" /></span><span><Blocks size={15} /> payment-gateway <i className="health-dot yellow-dot" /></span></div><div className="detail-section-title">Incident timeline</div><div className="timeline"><div><i className="timeline-dot red-dot" /><span><strong>Failure rate crossed 2% threshold</strong><small>11:38:24 UTC · Alert triggered</small></span></div><div><i className="timeline-dot blue-dot" /><span><strong>Incident created automatically</strong><small>11:38:26 UTC · TraceLens alerting</small></span></div><div><i className="timeline-dot gray-dot" /><span><strong>Investigation in progress</strong><small>Awaiting connected incident evidence</small></span></div></div>    <div className="detail-actions"><Link className="button button-primary" to="/root-cause"><Sparkles size={15} /> View root cause analysis</Link><button className="button button-secondary" disabled title="Incident actions require the backend API contract"><Check size={14} /> Acknowledge</button></div><div className="evidence-disclaimer"><AlertTriangle size={13} /> Example incident record. No live alert source is connected.</div></div></div>
  </div>
}

function SummaryTile({ label, value, color, icon: Icon }) {
  return <div className="panel summary-tile"><span className={`metric-icon ${color}`}><Icon size={15} /></span><div><small>{label}</small><strong>{value}</strong></div></div>
}

function RootCause() {
  const [open, setOpen] = useState('hypothesis')
  return <div className="page-content root-cause-page"><PageHeader eyebrow="AI-ASSISTED INVESTIGATION" title="Root cause analysis" description="Evidence-first incident analysis. Hypotheses are clearly separated from verified telemetry." actions={<><DemoLabel /><button className="button button-secondary" disabled title="Incident history is unavailable without a backend"><Clock3 size={14} /> Incident history <ChevronDown size={13} /></button></>} />
    <div className="rca-incident-banner"><span className="severity-mark red" /><div><div className="rca-banner-id">INC-2847 <span className="health-pill critical"><i />Critical</span><span className="health-pill degraded"><i />Investigating</span></div><strong>Elevated checkout failure rate</strong><small>checkout-api · Started 11:38 UTC · 4 minutes ago</small></div><Link to="/incidents" className="text-link">Open incident <ExternalLink size={13} /></Link></div>
    <div className="rca-layout"><div className="rca-main-column">
      <section className="panel rca-summary-card"><div className="rca-section-title"><span className="ai-orb"><Sparkles size={16} /></span><div><h2>AI investigation summary</h2><p>Generated from linked demo evidence · Not a live analysis</p></div><span className="confidence"><strong>—</strong><small>CONFIDENCE</small></span></div><div className="hypothesis-callout"><span className="hypothesis-label"><Sparkles size={13} /> HYPOTHESIS · DEMO ONLY</span><p>A possible upstream timeout in <strong>payment-gateway</strong> may be contributing to checkout failures. The displayed sample events show timeout and retry messages, but this workspace has no connected telemetry to verify a causal relationship.</p></div><div className="verified-callout"><ShieldCheck size={15} /><div><strong>Verified evidence</strong><p>No live evidence has been provided. Sample logs shown below are illustrative and cannot confirm this hypothesis.</p></div></div></section>
      <section className="panel"><div className="panel-heading"><div><h2>Investigation timeline</h2><p>Events shown here are illustrative examples</p></div><span className="panel-tag">SAMPLE</span></div><div className="timeline rca-timeline"><div><i className="timeline-dot red-dot" /><span><strong>Checkout failure-rate alert</strong><small>11:38:24 UTC · Sample trigger</small></span><em>Alert</em></div><div><i className="timeline-dot yellow-dot" /><span><strong>Payment provider timeout event</strong><small>11:40:52 UTC · Example log record</small></span><em>Unverified</em></div><div><i className="timeline-dot blue-dot" /><span><strong>Retries observed in sample events</strong><small>11:42:07 UTC · Example log record</small></span><em>Unverified</em></div></div></section>
      <section className="panel evidence-panel"><div className="panel-heading"><div><h2>Supporting evidence</h2><p>Sample records only · not linked to any real incident</p></div><span className="evidence-count">2 examples</span></div>{logRows.slice(0, 2).map(row => <button key={row.id} className={`evidence-row ${open === row.id ? 'expanded' : ''}`} onClick={() => setOpen(open === row.id ? '' : row.id)}><span className={`log-level ${row.level.toLowerCase()}`}>{row.level}</span><span className="evidence-text"><strong>{row.message}</strong><small>{row.time} · {row.service} · {row.trace}</small>{open === row.id && <code>{`{ "event_id": "${row.id}", "source": "local demo fixture", "verified": false }`}</code>}</span><ChevronDown size={15} /></button>)}</section>
    </div><aside className="rca-side-column">
      <section className="panel"><div className="panel-heading"><div><h2>Probable causes</h2><p>Unverified hypotheses</p></div></div><button className="cause-card" onClick={() => setOpen(open === 'hypothesis' ? '' : 'hypothesis')}><span className="cause-number">01</span><span><strong>Upstream payment timeout</strong><small>Potential dependency latency</small></span><ChevronDown size={14} /></button>{open === 'hypothesis' && <p className="cause-explain">Requires real trace and service metrics before assigning causality.</p>}<div className="cause-card muted-cause"><span className="cause-number">02</span><span><strong>Connection pool pressure</strong><small>Not enough evidence</small></span></div><div className="no-confidence"><span>Confidence score</span><strong>Unavailable</strong><small>Connect a model and incident evidence</small></div></section>
      <section className="panel"><div className="panel-heading"><div><h2>Service impact</h2><p>Sample dependency context</p></div></div><DependencyGraph compact /></section>
      <section className="panel remediation-panel"><div className="panel-heading"><div><h2>Suggested next steps</h2><p>Investigation guidance, not a fix</p></div></div><div className="suggestion"><span>1</span>Inspect real traces for payment-provider spans</div><div className="suggestion"><span>2</span>Compare upstream latency against baseline</div><div className="suggestion"><span>3</span>Review retry and timeout configuration</div><button className="button button-secondary full-button" onClick={() => navigator.clipboard?.writeText('Inspect payment provider traces and compare upstream latency against baseline.')}><Copy size={14} /> Copy investigation checklist</button></section>
    </aside></div>
    <div className="data-disclaimer"><CircleHelp size={13} /> RCA content is explicitly marked as sample or hypothesis. No AI model or backend evidence source is connected.</div>
  </div>
}

function Traces() {
  const [query, setQuery] = useState('')
  const [span, setSpan] = useState('payment-authorize')
  const spans = [{ name: 'POST /v1/checkout', service: 'api-gateway', start: 0, width: 84, depth: 0, duration: '842ms', status: 'ok' }, { name: 'checkout.process', service: 'checkout-api', start: 8, width: 75, depth: 1, duration: '764ms', status: 'ok' }, { name: 'user.getProfile', service: 'user-service', start: 12, width: 22, depth: 2, duration: '186ms', status: 'ok' }, { name: 'payment-authorize', service: 'payment-gateway', start: 36, width: 44, depth: 2, duration: '512ms', status: 'error' }, { name: 'POST /authorize', service: 'stripe-adapter', start: 43, width: 31, depth: 3, duration: '384ms', status: 'error' }, { name: 'inventory.reserve', service: 'inventory-api', start: 79, width: 13, depth: 2, duration: '92ms', status: 'ok' }]
  const normalizedQuery = query.trim().toLowerCase()
  const traceMatches = !normalizedQuery || 'tr_8f2a91c4'.includes(normalizedQuery)
  const matchingSpans = spans.filter(item => `${item.name} ${item.service} ${item.status}`.toLowerCase().includes(normalizedQuery))
  const visibleSpans = traceMatches ? spans : matchingSpans
  const selectedSpan = span ? visibleSpans.find(item => item.name === span) ?? visibleSpans[0] : undefined
  const latencySpans = spans.filter(item => item.depth === 1 || item.depth === 2)
  return <div className="page-content"><PageHeader eyebrow="OBSERVABILITY" title="Distributed tracing" description="Follow requests across services and pinpoint latency bottlenecks." actions={<><DemoLabel /><button className="button button-secondary"><Clock3 size={14} /> Last 1 hour <ChevronDown size={13} /></button></>} />
    <form className="trace-searchbar panel" onSubmit={event => event.preventDefault()}><Search size={16} /><input value={query} onChange={e => setQuery(e.target.value)} placeholder="Search this sample by trace ID, service, operation, or status..." aria-label="Search traces" /><button className="button button-secondary" type="button" onClick={() => setQuery('')}>Clear</button></form>
    {normalizedQuery && <div className="trace-search-result">{visibleSpans.length ? `Showing ${visibleSpans.length} matching span${visibleSpans.length === 1 ? '' : 's'} in the local sample trace.` : 'No sample traces or spans match this search.'}</div>}
    {visibleSpans.length > 0 && <>
    <div className="trace-overview-grid"><div className="panel trace-meta"><span className="eyebrow">SELECTED TRACE</span><strong>tr_8f2a91c4</strong><small>POST /v1/checkout · Started 11:42:08 UTC</small><div className="trace-tags"><span className="health-pill critical"><i />Error</span><span>6 spans</span><span>5 services</span></div></div><div className="panel trace-kpi"><small>Total duration</small><strong>842 <span>ms</span></strong><div><ArrowUpRight size={13} /> 2.4× slower than baseline</div></div><div className="panel trace-kpi"><small>Slowest span</small><strong>512 <span>ms</span></strong><div>payment-authorize</div></div><div className="panel trace-kpi"><small>Error spans</small><strong className="text-red">2 <span>/ 6</span></strong><div>Across 2 services</div></div></div>
    <section className="panel waterfall-panel"><div className="panel-heading"><div><h2>Trace waterfall</h2><p>Click a span to inspect its details</p></div><div className="waterfall-scale"><span>0ms</span><span>200ms</span><span>400ms</span><span>600ms</span><span>800ms</span></div></div><div className="waterfall"><div className="waterfall-head"><span>SPAN / SERVICE</span><div className="waterfall-ruler"><i /><i /><i /><i /><i /></div><span>DURATION</span></div>{visibleSpans.map(s => <button key={s.name} className={`span-row ${selectedSpan?.name === s.name ? 'active-span' : ''}`} onClick={() => setSpan(s.name)}><span className="span-label" style={{ paddingLeft: `${s.depth * 15 + 10}px` }}><span className="span-branch">{s.depth ? '↳' : ''}</span><span><strong>{s.name}</strong><small>{s.service}</small></span></span><span className="span-track"><i className={s.status} style={{ left: `${s.start}%`, width: `${s.width}%` }} /></span><span className={`span-duration ${s.status === 'error' ? 'text-red' : ''}`}>{s.duration}</span></button>)}</div>{selectedSpan && <div className="span-detail"><div><span className="span-detail-icon"><Network size={15} /></span><span><strong>{selectedSpan.name}</strong><small>Service span · {selectedSpan.service}</small></span></div><span className={`health-pill ${selectedSpan.status === 'error' ? 'critical' : 'healthy'}`}><i />{selectedSpan.status === 'error' ? 'Error' : 'Healthy'}</span><span className="span-detail-duration">{selectedSpan.duration}</span><button className="icon-button small-icon" aria-label="Close span details" onClick={() => setSpan('')}><X size={15} /></button></div>}</section>
    <div className="trace-bottom-grid"><section className="panel"><div className="panel-heading"><div><h2>Service map</h2><p>Services in this trace</p></div></div><DependencyGraph /></section><section className="panel latency-panel"><div className="panel-heading"><div><h2>Latency breakdown</h2><p>Time spent per service</p></div></div>{latencySpans.map(s => <div className="latency-row" key={s.name}><span>{s.service}</span><div><i style={{ width: `${parseInt(s.duration, 10) / 764 * 100}%` }} /></div><strong>{s.duration}</strong></div>)}</section></div>
    <div className="data-disclaimer"><CircleHelp size={13} /> Trace and span details are illustrative examples. Connect a tracing backend to query real traces.</div>
    </>}
  </div>
}

function Metrics() {
  const chartData = volume.map((d, i) => ({ ...d, cpu: 38 + (i * 7 % 21), memory: 52 + (i * 5 % 17), latency: 110 + (i * 31 % 90) }))
  return <div className="page-content"><PageHeader eyebrow="OBSERVABILITY" title="Metrics" description="Monitor infrastructure and service-level performance." actions={<><DemoLabel /><button className="button button-secondary" disabled title="Service filters require live telemetry"><Blocks size={14} /> All services <ChevronDown size={13} /></button><button className="button button-secondary" disabled title="Time-series range filters require live telemetry"><Clock3 size={14} /> Last 6 hours <ChevronDown size={13} /></button></>} />
    <div className="metric-grid metrics-grid">{[{ title: 'CPU utilization', value: '42.8%', change: '-2.1%', direction: 'down', tone: 'good', color: 'blue', icon: Cpu }, { title: 'Memory usage', value: '68.2%', change: '+1.4%', direction: 'up', tone: 'bad', color: 'purple', icon: Database }, { title: 'Request throughput', value: '4,821', change: '+8.4%', direction: 'up', tone: 'good', color: 'cyan', icon: Activity }, { title: 'Availability', value: '99.96%', change: '+0.02%', direction: 'up', tone: 'good', color: 'green', icon: ShieldCheck }].map((m, i) => <MetricCard key={m.title} metric={{ ...m, unit: 'vs. previous period' }} index={i} />)}</div>
    <div className="metrics-chart-grid">{[{ title: 'CPU utilization', key: 'cpu', color: '#4388ff', unit: '%' }, { title: 'Memory usage', key: 'memory', color: '#9b7bff', unit: '%' }, { title: 'Response latency', key: 'latency', color: '#38c6d9', unit: 'ms' }, { title: 'Request throughput', key: 'requests', color: '#29c78a', unit: 'k req/min' }].map(chart => <section className="panel metric-chart-card" key={chart.key}><div className="panel-heading"><div><h2>{chart.title}</h2><p>Storefront · production</p></div><button className="icon-button small-icon" aria-label="Chart options unavailable in preview" disabled><MoreHorizontal size={17} /></button></div><strong className="metric-chart-value">{chart.key === 'requests' ? '4.82k' : chart.key === 'latency' ? '128ms' : chart.key === 'cpu' ? '42.8%' : '68.2%'}</strong><div className="metric-chart"><ResponsiveContainer width="100%" height="100%"><AreaChart data={chartData}><defs><linearGradient id={`fill-${chart.key}`} x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor={chart.color} stopOpacity={0.24} /><stop offset="100%" stopColor={chart.color} stopOpacity={0} /></linearGradient></defs><CartesianGrid stroke="var(--chart-grid)" vertical={false} /><XAxis dataKey="time" hide /><YAxis hide /><Tooltip contentStyle={{ background: 'var(--tooltip-bg)', border: '1px solid var(--border)', borderRadius: 8 }} /><Area dataKey={chart.key} stroke={chart.color} fill={`url(#fill-${chart.key})`} strokeWidth={2} /></AreaChart></ResponsiveContainer></div><div className="chart-footnote"><span>6 hours ago</span><span>Now</span></div></section>)}</div><div className="data-disclaimer"><CircleHelp size={13} /> Metrics are demo values. Live monitoring requires a configured telemetry API.</div>
  </div>
}

function Assistant({ user }) {
  const [question, setQuestion] = useState('')
  const [asked, setAsked] = useState([])
  const suggestions = ['Why did my application fail?', 'What caused the latency increase?', 'Which service has the most errors?', 'Explain a stack trace']
  const initials = getInitials(user?.fullName)
  return <div className="page-content assistant-page"><PageHeader eyebrow="TRACE INTELLIGENCE" title="AI assistant" description="Ask questions about your system and investigate with evidence." actions={<DemoLabel />} />
    <div className="assistant-layout"><aside className="panel assistant-history"><div className="history-heading"><strong>Conversations</strong><button className="icon-button small-icon" aria-label="New conversation" onClick={() => setAsked([])}><Plus size={16} /></button></div><button className="history-item active"><Sparkles size={14} /><span><strong>Checkout failures</strong><small>Today · Demo context</small></span></button><button className="history-item"><Activity size={14} /><span><strong>Latency investigation</strong><small>Yesterday · Demo context</small></span></button><div className="assistant-api-note"><AlertTriangle size={14} /><span>AI is not connected. Questions will not be sent or answered.</span></div></aside><section className="panel assistant-chat"><div className="chat-top"><div className="ai-orb"><Sparkles size={16} /></div><div><strong>TraceLens AI</strong><small>Evidence-grounded assistant · unavailable</small></div><span className="health-pill degraded"><i />Not connected</span></div><div className="chat-content"><div className="assistant-welcome"><div className="ai-orb large"><Sparkles size={20} /></div><h2>Investigate with context</h2><p>Connect an AI backend to analyze incidents, logs, traces, and service health. No responses are fabricated in this preview.</p></div><div className="suggestion-grid">{suggestions.map(s => <button key={s} onClick={() => setQuestion(s)}><span>{s}</span><ArrowUpRight size={14} /></button>)}</div>{asked.map((q, i) => <div className="chat-message user-message" key={`${q}-${i}`}><span className="profile-avatar">{initials}</span><p>{q}</p></div>)}</div><form className="chat-input" onSubmit={e => { e.preventDefault(); if (question.trim()) { setAsked([...asked, question.trim()]); setQuestion('') } }}><input value={question} onChange={e => setQuestion(e.target.value)} placeholder="Ask a question about your system..." /><button type="submit" className="button button-primary" disabled={!question.trim()}><ArrowRight size={15} /> Send</button></form></section></div>
    <div className="data-disclaimer"><CircleHelp size={13} /> Questions are kept in this local UI session only and are not sent to an AI service.</div>
  </div>
}

function Integrations() {
  const items = [{ name: 'OpenTelemetry', category: 'Instrumentation', icon: Activity, detail: 'Collect traces, metrics, and logs with vendor-neutral SDKs.', color: 'blue' }, { name: 'Prometheus', category: 'Metrics', icon: Gauge, detail: 'Scrape and query Prometheus-compatible time series.', color: 'orange' }, { name: 'PostgreSQL', category: 'Database', icon: Database, detail: 'Monitor query performance and database health.', color: 'cyan' }, { name: 'Slack', category: 'Notifications', icon: Globe2, detail: 'Route incident alerts to channels and responders.', color: 'purple' }, { name: 'GitHub', category: 'Developer tools', icon: GitBranch, detail: 'Link deployments, commits, and code owners.', color: 'green' }, { name: 'Spring Boot', category: 'Instrumentation', icon: Blocks, detail: 'Instrument Spring services with Micrometer and OTel.', color: 'green' }]
  const [connected, setConnected] = useState(() => localStorage.getItem('tracelens-demo-integrations')?.split(',').filter(Boolean) ?? [])
  const [query, setQuery] = useState('')
  const [wizardIntegration, setWizardIntegration] = useState(null)
  const filtered = items.filter(item => `${item.name} ${item.category} ${item.detail}`.toLowerCase().includes(query.toLowerCase()))
  useEffect(() => {
    localStorage.setItem('tracelens-demo-integrations', connected.join(','))
  }, [connected])
  return <div className="page-content"><PageHeader eyebrow="CONNECT YOUR STACK" title="Integrations" description="Connect the tools and services your team already uses." actions={<DemoLabel />} /><div className="integration-toolbar"><div className="inline-search"><Search size={15} /><input placeholder="Search integrations..." value={query} onChange={event => setQuery(event.target.value)} /></div><span className="toolbar-count">{connected.length} demo setups saved</span></div><div className="integration-grid">{filtered.map(item => <div className="panel integration-card" key={item.name}><div className="integration-card-top"><span className={`integration-icon ${item.color}`}><item.icon size={20} /></span><span className="integration-category">{item.category}</span></div><h2>{item.name}</h2><p>{item.detail}</p><div><button className="button button-secondary" onClick={() => setWizardIntegration(item.name)}><Plus size={14} /> {connected.includes(item.name) ? 'Configure' : 'Set up'}</button>{connected.includes(item.name) && <span className="button-connected integration-saved"><Check size={13} /> Demo setup saved</span>}</div></div>)}</div><div className="data-disclaimer"><CircleHelp size={13} /> Setups are saved in this browser for preview only. No external service is contacted or connected.</div>{wizardIntegration && <IntegrationWizard integration={wizardIntegration} onClose={() => setWizardIntegration(null)} onComplete={() => { setConnected(current => current.includes(wizardIntegration) ? current : [...current, wizardIntegration]); setWizardIntegration(null) }} />}</div>
}

function IntegrationWizard({ integration, onClose, onComplete }) {
  const [step, setStep] = useState(1)
  const [application, setApplication] = useState('Storefront')
  const [method, setMethod] = useState(integration === 'Spring Boot' ? 'Java SDK' : integration === 'OpenTelemetry' ? 'OpenTelemetry' : 'REST API')
  const [environment, setEnvironment] = useState('Production')
  const [configuration, setConfiguration] = useState('')
  const [verification, setVerification] = useState('idle')
  const [copyState, setCopyState] = useState('idle')

  function generateConfiguration() {
    const serviceName = application.toLowerCase().replace(/[^a-z0-9-]/g, '-')
    const config = method === 'REST API'
      ? `curl -X POST "$TRACE_ENDPOINT/v1/events" \\\n  -H "Authorization: Bearer DEMO_TOKEN_NOT_VALID" \\\n  -H "Content-Type: application/json" \\\n  -d '{"service":"${serviceName}","environment":"${environment.toLowerCase()}","message":"example event"}'`
      : `OTEL_SERVICE_NAME=${serviceName}\nOTEL_RESOURCE_ATTRIBUTES=deployment.environment=${environment.toLowerCase()}\nOTEL_EXPORTER_OTLP_ENDPOINT=https://collector.example.invalid\nOTEL_EXPORTER_OTLP_HEADERS=authorization=DEMO_TOKEN_NOT_VALID`
    setConfiguration(config)
  }

  async function copyConfiguration() {
    try {
      await navigator.clipboard.writeText(configuration)
      setCopyState('copied')
    } catch (error) {
      console.error('Unable to copy the demo configuration.', error)
      setCopyState('error')
    }
  }

  function continueWizard() {
    if (step < 6) setStep(step + 1)
    else onComplete()
  }

  return <div className="modal-backdrop wizard-backdrop" role="presentation" onMouseDown={event => { if (event.target === event.currentTarget) onClose() }}><section className="wizard-dialog" role="dialog" aria-modal="true" aria-labelledby="wizard-title">
    <div className="wizard-heading"><div><span className="eyebrow">LOCAL SETUP PREVIEW · NO CONNECTION WILL BE MADE</span><h2 id="wizard-title">Set up {integration}</h2><p>Generate example instructions for your application. Nothing is sent to a server.</p></div><button className="icon-button" aria-label="Close setup wizard" onClick={onClose}><X size={17} /></button></div>
    <div className="wizard-progress" aria-label={`Step ${step} of 6`}>{['Application', 'Method', 'Environment', 'Config', 'Instructions', 'Verify'].map((label, index) => <button key={label} className={step === index + 1 ? 'current' : step > index + 1 ? 'complete' : ''} disabled={index + 1 > step} onClick={() => setStep(index + 1)}><i>{step > index + 1 ? <Check size={11} /> : index + 1}</i><span>{label}</span></button>)}</div>
    <div className="wizard-body">
      {step === 1 && <div className="wizard-step"><h3>Select an application</h3><p>Choose which application these local setup instructions should target.</p><label>Application<select value={application} onChange={event => { setApplication(event.target.value); setConfiguration('') }}><option>Storefront</option><option>Payments API</option></select></label></div>}
      {step === 2 && <div className="wizard-step"><h3>Choose a collection method</h3><p>Pick a starting point for the example configuration.</p><label>Collection method<select value={method} onChange={event => { setMethod(event.target.value); setConfiguration('') }}><option>OpenTelemetry</option><option>REST API</option><option>Java SDK</option><option>Log files</option><option>Docker</option><option>Kubernetes</option></select></label></div>}
      {step === 3 && <div className="wizard-step"><h3>Choose an environment</h3><p>Set the deployment environment attached to the example telemetry.</p><label>Environment<select value={environment} onChange={event => { setEnvironment(event.target.value); setConfiguration('') }}><option>Production</option><option>Staging</option><option>Development</option></select></label></div>}
      {step === 4 && <div className="wizard-step"><h3>Prepare example configuration</h3><p>The output uses a placeholder endpoint and a deliberately invalid demo token. It cannot authenticate or send telemetry.</p><button className="button button-primary" onClick={generateConfiguration}>{configuration ? 'Regenerate example config' : 'Generate example config'}</button>{configuration && <pre className="wizard-code"><code>{configuration}</code></pre>}</div>}
      {step === 5 && <div className="wizard-step"><h3>Integration instructions</h3><p>Use this as a template only. Replace placeholders with values from a real, documented backend before integrating.</p><div className="wizard-instruction"><strong>{method} · {application} · {environment}</strong><span>Configure your collector or SDK with the generated service name and environment attributes. This preview does not provision keys or endpoints.</span></div>{configuration && <div className="wizard-code-wrap"><pre className="wizard-code"><code>{configuration}</code></pre><button className="button button-secondary" onClick={copyConfiguration}><Copy size={14} />{copyState === 'copied' ? 'Copied' : 'Copy config'}</button>{copyState === 'error' && <span role="alert" className="wizard-error">Clipboard access failed. Select and copy the text manually.</span>}</div>}</div>}
      {step === 6 && <div className="wizard-step"><h3>Verify the setup</h3><div className="wizard-verification"><span className={`status-dot ${verification === 'checked' ? 'green-dot' : 'yellow-dot'}`} /><div><strong>{verification === 'checked' ? 'Demo check complete' : 'No telemetry connection'}</strong><p>{verification === 'checked' ? 'This was a local UI simulation only. No event was sent or received.' : 'The backend API is not available in this project, so live verification cannot run.'}</p><small>Last received event: unavailable · Events received: unavailable</small></div></div><button className="button button-secondary" onClick={() => setVerification('checked')}>{verification === 'checked' ? 'Run demo check again' : 'Run local demo check'}</button></div>}
    </div>
    <div className="wizard-footer"><button className="button button-secondary" onClick={() => step === 1 ? onClose() : setStep(step - 1)}>{step === 1 ? 'Cancel' : 'Back'}</button><span>Step {step} of 6</span><button className="button button-primary" disabled={step === 4 && !configuration || step === 5 && !configuration || step === 6 && verification !== 'checked'} onClick={continueWizard}>{step === 6 ? 'Finish local setup' : 'Continue'} <ChevronRight size={14} /></button></div>
  </section></div>
}

function Reports() {
  const [notice, setNotice] = useState('')
  const reports = [{ name: 'Weekly reliability summary', kind: 'Service health', updated: 'Oct 21, 2024', frequency: 'Weekly' }, { name: 'Incident postmortem · INC-2841', kind: 'Incident review', updated: 'Oct 18, 2024', frequency: 'On demand' }, { name: 'API latency performance', kind: 'Performance', updated: 'Oct 17, 2024', frequency: 'Daily' }, { name: 'Error budget burn rate', kind: 'SLO report', updated: 'Oct 15, 2024', frequency: 'Weekly' }]
  return <div className="page-content"><PageHeader eyebrow="INSIGHTS & SHARING" title="Reports" description="Reliability summaries and performance reports for your team." actions={<><DemoLabel /><button className="button button-primary" onClick={() => setNotice('Report creation is unavailable until a reporting API is connected.')}><Plus size={14} /> Create report</button></>} />{notice && <div className="notice-banner"><CircleHelp size={14} />{notice}<button onClick={() => setNotice('')}><X size={14} /></button></div>}<div className="report-highlight panel"><span className="report-icon"><BarChart3 size={18} /></span><div><span className="eyebrow">LATEST REPORT · DEMO</span><h2>Weekly reliability summary</h2><p>Service health, incident trends, and error budget overview.</p></div><button className="button button-secondary" onClick={() => setNotice('Sample report preview is not available without a backend report source.')}><ExternalLink size={14} /> Preview report</button></div><div className="panel table-panel"><div className="data-table report-table"><div className="data-table-head"><span>REPORT</span><span>TYPE</span><span>LAST UPDATED</span><span>FREQUENCY</span><span /></div>{reports.map(r => <div className="data-table-row" key={r.name}><span className="app-name-cell"><span className="report-row-icon"><BookOpenText size={16} /></span><span><strong>{r.name}</strong><small>Example report</small></span></span><span>{r.kind}</span><span>{r.updated}</span><span>{r.frequency}</span><button className="icon-button small-icon" aria-label={`More options for ${r.name}`} onClick={() => setNotice('Report actions require a configured backend.')}><MoreHorizontal size={16} /></button></div>)}</div></div><div className="data-disclaimer"><CircleHelp size={13} /> Report metadata is demonstrative and does not represent generated or persisted reports.</div></div>
}

function SettingsPage({ theme, onThemeChange }) {
  const { user, organization, updateUserState, logout } = useAuth()
  const [fullName, setFullName] = useState(user?.fullName || '')
  const [profileSaving, setProfileSaving] = useState(false)
  const [profileMessage, setProfileMessage] = useState('')
  const [profileError, setProfileError] = useState('')

  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [passwordSaving, setPasswordSaving] = useState(false)
  const [passwordMessage, setPasswordMessage] = useState('')
  const [passwordError, setPasswordError] = useState('')

  useEffect(() => {
    setFullName(user?.fullName || '')
  }, [user?.fullName])

  async function handleProfileSave(event) {
    event.preventDefault()
    setProfileError('')
    setProfileMessage('')
    setProfileSaving(true)
    try {
      const response = await userApi.updateMe({ fullName: fullName.trim() })
      updateUserState(response.data)
      setProfileMessage('Profile updated.')
    } catch (err) {
      setProfileError(extractApiError(err, 'Unable to update profile.').message)
    } finally {
      setProfileSaving(false)
    }
  }

  async function handleChangePassword(event) {
    event.preventDefault()
    setPasswordError('')
    setPasswordMessage('')
    setPasswordSaving(true)
    try {
      const response = await userApi.changePassword({ currentPassword, newPassword })
      setPasswordMessage(response.message || 'Password updated successfully.')
      setCurrentPassword('')
      setNewPassword('')
    } catch (err) {
      setPasswordError(extractApiError(err, 'Unable to change password.').message)
    } finally {
      setPasswordSaving(false)
    }
  }

  return (
    <div className="page-content">
      <PageHeader eyebrow="WORKSPACE PREFERENCES" title="Settings" description="Manage your profile, security, and appearance preferences." actions={<button className="button button-secondary" onClick={logout}><LogOut size={14} /> Sign out</button>} />
      <div className="settings-layout">
        <aside className="panel settings-nav">
          {['Profile', 'Security', 'Workspace', 'Appearance', 'Notifications'].map((s, i) => (
            <a href={`#${s.toLowerCase()}`} className={i === 0 ? 'selected' : ''} key={s}>{s}</a>
          ))}
        </aside>
        <div className="settings-content">
          <section className="panel settings-section-card" id="profile">
            <div><h2>Profile</h2><p>Update your personal display name within {organization?.name || 'your organization'}.</p></div>
            <form onSubmit={handleProfileSave}>
              <div className="settings-field">
                <label htmlFor="profile-fullname">Full name</label>
                <input id="profile-fullname" required minLength={2} maxLength={120} value={fullName} onChange={e => setFullName(e.target.value)} />
              </div>
              <div className="settings-field">
                <label>Email</label>
                <input value={user?.email || ''} disabled />
                <small>Role: {user?.role} · Status: {user?.accountStatus}</small>
              </div>
              {profileError && <p className="text-red" style={{ marginTop: 10 }}>{profileError}</p>}
              {profileMessage && <p style={{ color: '#59c994', marginTop: 10 }}>{profileMessage}</p>}
              <div className="settings-save" style={{ marginTop: 14 }}>
                <button type="submit" className="button button-primary" disabled={profileSaving}>
                  {profileSaving ? 'Saving...' : 'Save profile'}
                </button>
              </div>
            </form>
          </section>

          <section className="panel settings-section-card" id="security">
            <div><h2>Change password</h2><p>Changing your password invalidates active refresh sessions.</p></div>
            <form onSubmit={handleChangePassword}>
              <div className="settings-field">
                <label htmlFor="current-password">Current password</label>
                <input id="current-password" type="password" required value={currentPassword} onChange={e => setCurrentPassword(e.target.value)} />
              </div>
              <div className="settings-field">
                <label htmlFor="new-password">New password</label>
                <input id="new-password" type="password" required minLength={8} maxLength={128} value={newPassword} onChange={e => setNewPassword(e.target.value)} />
                <small>8–128 characters with uppercase, lowercase, digit, and special character.</small>
              </div>
              {passwordError && <p className="text-red" style={{ marginTop: 10 }}>{passwordError}</p>}
              {passwordMessage && <p style={{ color: '#59c994', marginTop: 10 }}>{passwordMessage}</p>}
              <div className="settings-save" style={{ marginTop: 14 }}>
                <button type="submit" className="button button-primary" disabled={passwordSaving}>
                  {passwordSaving ? 'Updating...' : 'Update password'}
                </button>
              </div>
            </form>
          </section>

          <section className="panel settings-section-card" id="workspace">
            <div><h2>Workspace</h2><p>Organization identity and API connection status.</p></div>
            <div className="settings-field"><label>Organization</label><input value={organization?.name || ''} disabled /></div>
            <div className="settings-field"><label>API connection</label><div className={`connection-state ${apiConfigured ? 'connected' : ''}`}><span className={`status-dot ${apiConfigured ? 'green-dot' : 'yellow-dot'}`} />{apiConfigured ? 'Base URL configured' : 'Using Vite dev proxy (/api)'}<code>{apiConfigured ? import.meta.env.VITE_API_BASE_URL : 'proxy -> http://localhost:8080'}</code></div></div>
          </section>

          <section className="panel settings-section-card" id="appearance">
            <div><h2>Appearance</h2><p>Choose your preferred interface theme.</p></div>
            <button className="appearance-option" onClick={onThemeChange}><span className="appearance-preview"><span /></span><span><strong>{theme === 'dark' ? 'Dark mode' : 'Light mode'}</strong><small>Switch to {theme === 'dark' ? 'light' : 'dark'} theme</small></span><span className="appearance-radio selected"><i /></span></button>
          </section>

          <section className="panel settings-section-card" id="notifications">
            <div><h2>Notifications</h2><p>Choose how this workspace notifies you.</p></div>
            <div className="setting-toggle-row"><span><strong>Critical incident alerts</strong><small>Notify when a critical incident is detected</small></span><button className="toggle-switch on" aria-label="Toggle critical alerts" onClick={e => e.currentTarget.classList.toggle('on')}><i /></button></div>
          </section>
        </div>
      </div>
    </div>
  )
}

function SearchModal({ items, onClose }) {
  const [query, setQuery] = useState('')
  const results = useMemo(() => items.filter(n => n.label.toLowerCase().includes(query.toLowerCase())), [items, query])
  return <div className="modal-backdrop" role="presentation" onMouseDown={e => { if (e.target === e.currentTarget) onClose() }}><section className="command-modal" role="dialog" aria-modal="true" aria-label="Global search"><div className="command-input"><Search size={17} /><input autoFocus placeholder="Search pages..." value={query} onChange={e => setQuery(e.target.value)} /><kbd>ESC</kbd><button className="icon-button small-icon" aria-label="Close search" onClick={onClose}><X size={15} /></button></div><div className="command-results"><small>{query ? 'RESULTS' : 'QUICK NAVIGATION'}</small>{results.map(item => <NavLink key={item.path} to={item.path} onClick={onClose}><item.icon size={16} /><span>{item.label}</span><ArrowUpRight size={13} /></NavLink>)}{results.length === 0 && <p>No pages found for “{query}”</p>}</div><div className="command-foot"><span><kbd>↑</kbd><kbd>↓</kbd> to navigate</span><span><kbd>↵</kbd> to select</span><span><kbd>esc</kbd> to close</span></div></section></div>
}

export default App
