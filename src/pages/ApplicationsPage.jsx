import { useCallback, useEffect, useState } from 'react'
import {
  AlertCircle, Archive, Blocks, Check, ChevronLeft, ChevronRight,
  Copy, Database, Edit3, KeyRound, Plus, RefreshCw, RotateCw, Search,
  ShieldAlert, Trash2, X,
} from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { applicationApi, extractApiError } from '../services/api'

const APP_TYPES = [
  'WEB_APPLICATION',
  'BACKEND_SERVICE',
  'MOBILE_APPLICATION',
  'MICROSERVICE',
  'OTHER',
]
const ENVIRONMENTS = ['DEVELOPMENT', 'TESTING', 'STAGING', 'PRODUCTION']
const APP_STATUSES = ['ACTIVE', 'INACTIVE', 'ARCHIVED']
const INTEGRATION_TYPES = [
  'REST_API',
  'OPENTELEMETRY',
  'GRAFANA_LOKI',
  'ELASTICSEARCH',
  'FILE_INGESTION',
]

function connectionPillClass(state) {
  if (state === 'CONNECTED') return 'healthy'
  if (state === 'CONNECTION_ERROR') return 'critical'
  if (state === 'CONFIGURATION_REQUIRED' || state === 'NOT_CONNECTED') return 'degraded'
  return ''
}

function formatConnectionLabel(state) {
  switch (state) {
    case 'CONNECTED':
      return 'Connected'
    case 'NOT_CONNECTED':
      return 'Not connected'
    case 'INACTIVE':
      return 'Inactive'
    case 'CONFIGURATION_REQUIRED':
      return 'Configuration required'
    case 'CONNECTION_ERROR':
      return 'Connection error'
    default:
      return state || 'Unknown'
  }
}

export function ApplicationsPage() {
  const { id: routeAppId } = useParams()
  const navigate = useNavigate()
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'
  const canViewKeys = user?.role === 'ADMIN' || user?.role === 'ENGINEER'

  const [applications, setApplications] = useState([])
  const [page, setPage] = useState(0)
  const [meta, setMeta] = useState({ totalElements: 0, totalPages: 1, first: true, last: true })
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [envFilter, setEnvFilter] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const [selectedId, setSelectedId] = useState(routeAppId || null)
  const [detailApp, setDetailApp] = useState(null)
  const [detailHealth, setDetailHealth] = useState(null)
  const [detailActivity, setDetailActivity] = useState(null)
  const [apiKeys, setApiKeys] = useState([])
  const [integrations, setIntegrations] = useState([])
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState('')

  const [appModal, setAppModal] = useState(null)
  const [keyModalOpen, setKeyModalOpen] = useState(false)
  const [oneTimeKey, setOneTimeKey] = useState(null)
  const [copiedKey, setCopiedKey] = useState(false)
  const [integrationModal, setIntegrationModal] = useState(null)

  const activeAppId = routeAppId || selectedId

  const loadApplications = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await applicationApi.list({
        page,
        size: 20,
        status: statusFilter || undefined,
        environment: envFilter || undefined,
        search: search.trim() || undefined,
      })
      const paged = response.data
      setApplications(paged?.content || [])
      setMeta({
        totalElements: paged?.totalElements ?? 0,
        totalPages: Math.max(1, paged?.totalPages ?? 1),
        first: paged?.first ?? true,
        last: paged?.last ?? true,
      })
    } catch (err) {
      setError(extractApiError(err, 'Unable to load applications.').message)
    } finally {
      setLoading(false)
    }
  }, [page, statusFilter, envFilter, search])

  const loadDetail = useCallback(async appId => {
    if (!appId) return
    setDetailLoading(true)
    setDetailError('')
    try {
      const requests = [
        applicationApi.get(appId),
        applicationApi.health(appId),
        applicationApi.activity(appId),
        applicationApi.listIntegrations(appId, 0, 50),
      ]
      if (canViewKeys) {
        requests.push(applicationApi.listKeys(appId))
      }
      const [appRes, healthRes, activityRes, intRes, keysRes] = await Promise.all(requests)
      setDetailApp(appRes.data)
      setDetailHealth(healthRes.data)
      setDetailActivity(activityRes.data)
      setIntegrations(intRes.data?.content || [])
      setApiKeys(keysRes ? keysRes.data || [] : [])
    } catch (err) {
      setDetailError(extractApiError(err, 'Unable to load application details.').message)
    } finally {
      setDetailLoading(false)
    }
  }, [canViewKeys])

  useEffect(() => {
    loadApplications()
  }, [loadApplications])

  useEffect(() => {
    if (activeAppId) {
      loadDetail(activeAppId)
    } else {
      setDetailApp(null)
      setDetailHealth(null)
      setDetailActivity(null)
      setApiKeys([])
      setIntegrations([])
    }
  }, [activeAppId, loadDetail])

  function selectApplication(appId) {
    setOneTimeKey(null)
    setCopiedKey(false)
    setSelectedId(appId)
    navigate(`/applications/${appId}`)
  }

  function closeDetail() {
    setOneTimeKey(null)
    setCopiedKey(false)
    setSelectedId(null)
    navigate('/applications')
  }

  async function handleStatusChange(appId, nextStatus) {
    setError('')
    try {
      await applicationApi.updateStatus(appId, nextStatus)
      await loadApplications()
      if (activeAppId === appId) await loadDetail(appId)
    } catch (err) {
      setError(extractApiError(err, 'Unable to update application status.').message)
    }
  }

  async function handleDeleteOrArchive(appId) {
    setError('')
    try {
      await applicationApi.remove(appId)
      await loadApplications()
      if (activeAppId === appId) {
        closeDetail()
      }
    } catch (err) {
      setError(extractApiError(err, 'Unable to remove application.').message)
    }
  }

  async function handleRotateKey(keyId) {
    setDetailError('')
    try {
      const response = await applicationApi.rotateKey(activeAppId, keyId, {})
      setOneTimeKey(response.data)
      setCopiedKey(false)
      await loadDetail(activeAppId)
      await loadApplications()
    } catch (err) {
      setDetailError(extractApiError(err, 'Unable to rotate API key.').message)
    }
  }

  async function handleRevokeKey(keyId) {
    setDetailError('')
    try {
      await applicationApi.revokeKey(activeAppId, keyId)
      await loadDetail(activeAppId)
      await loadApplications()
    } catch (err) {
      setDetailError(extractApiError(err, 'Unable to revoke API key.').message)
    }
  }

  async function handleIntegrationStatus(integrationId, status) {
    setDetailError('')
    try {
      await applicationApi.updateIntegrationStatus(activeAppId, integrationId, status)
      await loadDetail(activeAppId)
      await loadApplications()
    } catch (err) {
      setDetailError(extractApiError(err, 'Unable to update integration status.').message)
    }
  }

  async function handleDeleteIntegration(integrationId) {
    setDetailError('')
    try {
      await applicationApi.deleteIntegration(activeAppId, integrationId)
      await loadDetail(activeAppId)
      await loadApplications()
    } catch (err) {
      setDetailError(extractApiError(err, 'Unable to remove integration.').message)
    }
  }

  async function copyOneTimeKey() {
    if (!oneTimeKey?.apiKey) return
    try {
      await navigator.clipboard.writeText(oneTimeKey.apiKey)
      setCopiedKey(true)
    } catch {
      setCopiedKey(false)
    }
  }

  return (
    <div className="page-content">
      <div className="page-header">
        <div>
          <div className="eyebrow">SERVICE CATALOG</div>
          <h1>Applications</h1>
          <p>Register applications, manage ingestion API keys, and track telemetry connection status.</p>
        </div>
        <div className="header-actions">
          <button className="button button-secondary" onClick={loadApplications} disabled={loading}>
            <RefreshCw size={14} /> Refresh
          </button>
          {isAdmin && (
            <button className="button button-primary" onClick={() => setAppModal({ mode: 'create' })}>
              <Plus size={15} /> Register application
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="auth-alert auth-alert-error" role="alert" style={{ marginBottom: 14 }}>
          <AlertCircle size={15} />
          <span>{error}</span>
        </div>
      )}

      <div className="toolbar">
        <div className="inline-search">
          <Search size={15} />
          <input
            placeholder="Search by name or stack..."
            value={search}
            onChange={e => { setSearch(e.target.value); setPage(0) }}
          />
        </div>
        <select
          className="filter-select"
          aria-label="Filter by status"
          value={statusFilter}
          onChange={e => { setStatusFilter(e.target.value); setPage(0) }}
        >
          <option value="">All statuses</option>
          {APP_STATUSES.map(s => <option key={s} value={s}>{s}</option>)}
        </select>
        <select
          className="filter-select"
          aria-label="Filter by environment"
          value={envFilter}
          onChange={e => { setEnvFilter(e.target.value); setPage(0) }}
        >
          <option value="">All environments</option>
          {ENVIRONMENTS.map(env => <option key={env} value={env}>{env}</option>)}
        </select>
        <span className="toolbar-count">{meta.totalElements} applications</span>
      </div>

      <div className="panel table-panel">
        <div className="data-table app-table-live">
          <div className="data-table-head">
            <span>APPLICATION</span>
            <span>CONNECTION</span>
            <span>ENVIRONMENT</span>
            <span>LIFECYCLE</span>
            <span>KEYS / INT.</span>
            <span>UPDATED</span>
            <span />
          </div>
          {loading ? (
            <div className="data-table-row"><span>Loading applications...</span></div>
          ) : applications.length === 0 ? (
            <div className="data-table-row">
              <span>No applications registered for your organization yet.</span>
            </div>
          ) : (
            applications.map((app, i) => (
              <div
                className={`data-table-row ${activeAppId === app.id ? 'selected-row' : ''}`}
                key={app.id}
              >
                <button
                  type="button"
                  className="app-name-cell app-row-trigger"
                  onClick={() => selectApplication(app.id)}
                >
                  <span className={`app-monogram tone-${i % 5}`}><Blocks size={17} /></span>
                  <span>
                    <strong>{app.name}</strong>
                    <small>{app.applicationType} · {app.technologyStack}</small>
                  </span>
                </button>
                <span>
                  <span className={`health-pill ${connectionPillClass(app.connectionStatus)}`}>
                    <i />{formatConnectionLabel(app.connectionStatus)}
                  </span>
                </span>
                <span className="env-chips">{app.environment}</span>
                <span>{app.status}</span>
                <span className="muted-cell">{app.activeApiKeyCount} keys · {app.integrationCount} int.</span>
                <span className="muted-cell">
                  {app.updatedAt ? new Date(app.updatedAt).toLocaleDateString() : '—'}
                </span>
                <span className="row-actions-cell">
                  <button
                    type="button"
                    className="button button-secondary"
                    style={{ minHeight: 26, padding: '0 8px' }}
                    onClick={() => selectApplication(app.id)}
                  >
                    Inspect
                  </button>
                </span>
              </div>
            ))
          )}
        </div>
        <div className="pagination" style={{ padding: '12px 15px', borderTop: '1px solid var(--border-soft)' }}>
          <span>Page <strong>{page + 1}</strong> of {meta.totalPages} ({meta.totalElements} total)</span>
          <div>
            <button className="button button-secondary" disabled={meta.first || loading} onClick={() => setPage(p => Math.max(0, p - 1))}>
              <ChevronLeft size={14} /> Previous
            </button>
            <button className="button button-secondary" disabled={meta.last || loading} onClick={() => setPage(p => p + 1)}>
              Next <ChevronRight size={14} />
            </button>
          </div>
        </div>
      </div>

      {activeAppId && (
        <section className="panel app-detail-panel" aria-label="Application details">
          <div className="panel-heading">
            <div>
              <div className="eyebrow">APPLICATION DETAILS</div>
              <h2>{detailApp?.name || 'Loading...'}</h2>
              <p>{detailApp?.description || detailApp?.technologyStack || 'Connection, API keys, and integrations'}</p>
            </div>
            <div className="header-actions">
              {isAdmin && detailApp && (
                <>
                  {detailApp.status !== 'ARCHIVED' && (
                    <button className="button button-secondary" onClick={() => setAppModal({ mode: 'edit', app: detailApp })}>
                      <Edit3 size={13} /> Edit
                    </button>
                  )}
                  <button
                    className="button button-secondary"
                    onClick={() => handleStatusChange(
                      detailApp.id,
                      detailApp.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE',
                    )}
                  >
                    {detailApp.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                  </button>
                  {detailApp.status !== 'ARCHIVED' && (
                    <button className="button button-secondary" onClick={() => handleStatusChange(detailApp.id, 'ARCHIVED')}>
                      <Archive size={13} /> Archive
                    </button>
                  )}
                  <button className="button button-secondary" onClick={() => handleDeleteOrArchive(detailApp.id)}>
                    <Trash2 size={13} /> Delete
                  </button>
                </>
              )}
              <button className="icon-button" aria-label="Close application details" onClick={closeDetail}>
                <X size={16} />
              </button>
            </div>
          </div>

          {detailError && (
            <div className="auth-alert auth-alert-error" role="alert" style={{ marginTop: 12 }}>
              <AlertCircle size={15} />
              <span>{detailError}</span>
            </div>
          )}

          {detailLoading ? (
            <p style={{ color: 'var(--muted)', marginTop: 14 }}>Loading application details...</p>
          ) : detailApp && detailHealth ? (
            <div className="app-detail-sections">
              <div className="app-health-strip">
                <div className="health-metric">
                  <small>CONNECTION STATUS</small>
                  <span className={`health-pill ${connectionPillClass(detailHealth.connectionStatus)}`}>
                    <i />{formatConnectionLabel(detailHealth.connectionStatus)}
                  </span>
                  <small>{detailHealth.statusReason}</small>
                </div>
                <div className="health-metric">
                  <small>ENVIRONMENT &amp; STACK</small>
                  <strong>{detailApp.environment}</strong>
                  <small>{detailApp.applicationType} · {detailApp.technologyStack}</small>
                </div>
                <div className="health-metric">
                  <small>LAST INGESTION</small>
                  <strong>
                    {detailHealth.lastSuccessfulIngestionAt
                      ? new Date(detailHealth.lastSuccessfulIngestionAt).toLocaleString()
                      : 'None recorded'}
                  </strong>
                  <small>
                    Activity: {detailHealth.lastConnectionActivityAt
                      ? new Date(detailHealth.lastConnectionActivityAt).toLocaleString()
                      : 'Awaiting telemetry'}
                  </small>
                </div>
              </div>

              {oneTimeKey && (
                <div className="auth-alert auth-alert-success one-time-key-banner" role="status">
                  <KeyRound size={16} />
                  <div style={{ flex: 1 }}>
                    <strong>API key created ({oneTimeKey.keyName}) — copy it now. It will never be displayed again.</strong>
                    <div className="one-time-key-code">
                      <code>{oneTimeKey.apiKey}</code>
                      <button type="button" className="button button-secondary" onClick={copyOneTimeKey}>
                        {copiedKey ? <Check size={13} /> : <Copy size={13} />}
                        {copiedKey ? 'Copied' : 'Copy key'}
                      </button>
                      <button
                        type="button"
                        className="button button-secondary"
                        onClick={() => { setOneTimeKey(null); setCopiedKey(false) }}
                      >
                        Dismiss
                      </button>
                    </div>
                  </div>
                </div>
              )}

              {canViewKeys && (
                <div className="detail-subsection">
                  <div className="panel-heading">
                    <div>
                      <h3>API keys</h3>
                      <p>Used by external services to authenticate telemetry ingestion in Phase 3.</p>
                    </div>
                    {isAdmin && detailApp.status === 'ACTIVE' && (
                      <button className="button button-primary" onClick={() => setKeyModalOpen(true)}>
                        <Plus size={14} /> Generate API key
                      </button>
                    )}
                  </div>
                  {apiKeys.length === 0 ? (
                    <div className="empty-note"><KeyRound size={14} /> No API keys generated for this application yet.</div>
                  ) : (
                    <div className="key-list">
                      {apiKeys.map(key => (
                        <div className="key-row" key={key.id}>
                          <div>
                            <strong>{key.keyName}</strong>
                            <small><code>{key.maskedKey}</code> · Status: {key.status}</small>
                            <small>
                              Created {new Date(key.createdAt).toLocaleDateString()}
                              {key.lastUsedAt ? ` · Last used ${new Date(key.lastUsedAt).toLocaleString()}` : ' · Never used'}
                              {key.expiresAt ? ` · Expires ${new Date(key.expiresAt).toLocaleDateString()}` : ''}
                            </small>
                          </div>
                          {isAdmin && key.status !== 'REVOKED' && (
                            <div className="header-actions">
                              {detailApp.status === 'ACTIVE' && (
                                <button className="button button-secondary" onClick={() => handleRotateKey(key.id)}>
                                  <RotateCw size={13} /> Rotate
                                </button>
                              )}
                              <button className="button button-secondary" onClick={() => handleRevokeKey(key.id)}>
                                <ShieldAlert size={13} /> Revoke
                              </button>
                            </div>
                          )}
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}

              <div className="detail-subsection">
                <div className="panel-heading">
                  <div>
                    <h3>Configured integrations</h3>
                    <p>Secrets are encrypted at rest and masked in API responses.</p>
                  </div>
                  {isAdmin && detailApp.status !== 'ARCHIVED' && (
                    <button className="button button-primary" onClick={() => setIntegrationModal({ mode: 'create' })}>
                      <Plus size={14} /> Add integration
                    </button>
                  )}
                </div>
                {integrations.length === 0 ? (
                  <div className="empty-note"><Database size={14} /> No integrations configured for this application.</div>
                ) : (
                  <div className="key-list">
                    {integrations.map(item => (
                      <div className="key-row" key={item.id}>
                        <div>
                          <strong>{item.integrationName}</strong>
                          <small>{item.integrationType} · Status: {item.status}</small>
                          <code>{JSON.stringify(item.configuration)}</code>
                        </div>
                        {isAdmin && (
                          <div className="header-actions">
                            <button
                              className="button button-secondary"
                              onClick={() => setIntegrationModal({ mode: 'edit', integration: item })}
                            >
                              <Edit3 size={13} /> Edit
                            </button>
                            <button
                              className="button button-secondary"
                              onClick={() => handleIntegrationStatus(
                                item.id,
                                item.status === 'DISABLED' ? 'CONFIGURED' : 'DISABLED',
                              )}
                            >
                              {item.status === 'DISABLED' ? 'Enable' : 'Disable'}
                            </button>
                            <button className="button button-secondary" onClick={() => handleDeleteIntegration(item.id)}>
                              <Trash2 size={13} /> Delete
                            </button>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {detailActivity?.recentActivity?.length > 0 && (
                <div className="detail-subsection">
                  <div className="panel-heading">
                    <div>
                      <h3>Recorded lifecycle &amp; connection activity</h3>
                      <p>Actual persisted events for this application.</p>
                    </div>
                  </div>
                  <div className="timeline">
                    {detailActivity.recentActivity.slice(0, 8).map((ev, idx) => (
                      <div key={`${ev.event}-${idx}`}>
                        <i className="timeline-dot blue-dot" />
                        <span>
                          <strong>{ev.category} · {ev.event}</strong>
                          <small>{ev.detail} · {new Date(ev.timestamp).toLocaleString()}</small>
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          ) : null}
        </section>
      )}

      {appModal && (
        <ApplicationFormModal
          mode={appModal.mode}
          initialApp={appModal.app}
          onClose={() => setAppModal(null)}
          onSaved={async saved => {
            setAppModal(null)
            await loadApplications()
            selectApplication(saved.id)
          }}
        />
      )}

      {keyModalOpen && (
        <GenerateApiKeyModal
          applicationId={activeAppId}
          onClose={() => setKeyModalOpen(false)}
          onGenerated={async created => {
            setKeyModalOpen(false)
            setOneTimeKey(created)
            setCopiedKey(false)
            await loadDetail(activeAppId)
            await loadApplications()
          }}
        />
      )}

      {integrationModal && (
        <IntegrationFormModal
          applicationId={activeAppId}
          mode={integrationModal.mode}
          initialIntegration={integrationModal.integration}
          onClose={() => setIntegrationModal(null)}
          onSaved={async () => {
            setIntegrationModal(null)
            await loadDetail(activeAppId)
            await loadApplications()
          }}
        />
      )}
    </div>
  )
}

function ApplicationFormModal({ mode, initialApp, onClose, onSaved }) {
  const [name, setName] = useState(initialApp?.name || '')
  const [description, setDescription] = useState(initialApp?.description || '')
  const [applicationType, setApplicationType] = useState(initialApp?.applicationType || 'BACKEND_SERVICE')
  const [technologyStack, setTechnologyStack] = useState(initialApp?.technologyStack || '')
  const [applicationUrl, setApplicationUrl] = useState(initialApp?.applicationUrl || '')
  const [environment, setEnvironment] = useState(initialApp?.environment || 'PRODUCTION')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    try {
      const payload = {
        name: name.trim(),
        description: description.trim() || null,
        applicationType,
        technologyStack: technologyStack.trim(),
        applicationUrl: applicationUrl.trim() || null,
        environment,
      }
      const response = mode === 'edit'
        ? await applicationApi.update(initialApp.id, payload)
        : await applicationApi.create(payload)
      onSaved(response.data)
    } catch (err) {
      setError(extractApiError(err, 'Unable to save application.').message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="modal-backdrop wizard-backdrop" role="presentation" onMouseDown={e => { if (e.target === e.currentTarget) onClose() }}>
      <section className="wizard-dialog" role="dialog" aria-modal="true" aria-label={mode === 'edit' ? 'Edit application' : 'Register application'}>
        <div className="wizard-heading">
          <div>
            <span className="eyebrow">APPLICATION CATALOG</span>
            <h2>{mode === 'edit' ? 'Update application' : 'Register application'}</h2>
          </div>
          <button className="icon-button" aria-label="Close modal" onClick={onClose}><X size={17} /></button>
        </div>
        <form onSubmit={handleSubmit}>
          <div className="wizard-body modal-form-grid">
            {error && <div className="auth-alert auth-alert-error"><AlertCircle size={15} /><span>{error}</span></div>}
            <label className="auth-field">
              <span>Application name</span>
              <input className="modal-input" required minLength={2} maxLength={120} value={name} onChange={e => setName(e.target.value)} placeholder="checkout-api" />
            </label>
            <label className="auth-field">
              <span>Technology stack</span>
              <input className="modal-input" required minLength={2} maxLength={160} value={technologyStack} onChange={e => setTechnologyStack(e.target.value)} placeholder="Java / Spring Boot" />
            </label>
            <div className="modal-two-col">
              <label className="auth-field">
                <span>Application type</span>
                <select className="modal-input" value={applicationType} onChange={e => setApplicationType(e.target.value)}>
                  {APP_TYPES.map(t => <option key={t} value={t}>{t}</option>)}
                </select>
              </label>
              <label className="auth-field">
                <span>Environment</span>
                <select className="modal-input" value={environment} onChange={e => setEnvironment(e.target.value)}>
                  {ENVIRONMENTS.map(env => <option key={env} value={env}>{env}</option>)}
                </select>
              </label>
            </div>
            <label className="auth-field">
              <span>Application URL (optional)</span>
              <input className="modal-input" type="url" value={applicationUrl} onChange={e => setApplicationUrl(e.target.value)} placeholder="https://api.example.com" />
            </label>
            <label className="auth-field">
              <span>Description (optional)</span>
              <textarea className="modal-input" rows={3} maxLength={1000} value={description} onChange={e => setDescription(e.target.value)} placeholder="Core checkout orchestration service" />
            </label>
          </div>
          <div className="wizard-footer">
            <button type="button" className="button button-secondary" onClick={onClose}>Cancel</button>
            <button type="submit" className="button button-primary" disabled={saving}>
              {saving ? 'Saving...' : mode === 'edit' ? 'Save changes' : 'Register application'}
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}

function GenerateApiKeyModal({ applicationId, onClose, onGenerated }) {
  const [keyName, setKeyName] = useState('')
  const [expiresAt, setExpiresAt] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    try {
      const payload = {
        keyName: keyName.trim(),
        expiresAt: expiresAt ? new Date(expiresAt).toISOString() : null,
      }
      const response = await applicationApi.generateKey(applicationId, payload)
      onGenerated(response.data)
    } catch (err) {
      setError(extractApiError(err, 'Unable to generate API key.').message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="modal-backdrop wizard-backdrop" role="presentation" onMouseDown={e => { if (e.target === e.currentTarget) onClose() }}>
      <section className="wizard-dialog" role="dialog" aria-modal="true" aria-label="Generate API key">
        <div className="wizard-heading">
          <div>
            <span className="eyebrow">API KEY MANAGEMENT</span>
            <h2>Generate ingestion API key</h2>
            <p>The plaintext key is shown once upon creation and stored only as a SHA-256 hash.</p>
          </div>
          <button className="icon-button" aria-label="Close modal" onClick={onClose}><X size={17} /></button>
        </div>
        <form onSubmit={handleSubmit}>
          <div className="wizard-body modal-form-grid">
            {error && <div className="auth-alert auth-alert-error"><AlertCircle size={15} /><span>{error}</span></div>}
            <label className="auth-field">
              <span>Key name</span>
              <input className="modal-input" required minLength={2} maxLength={120} value={keyName} onChange={e => setKeyName(e.target.value)} placeholder="prod-collector-key" />
            </label>
            <label className="auth-field">
              <span>Expiration date (optional)</span>
              <input className="modal-input" type="datetime-local" value={expiresAt} onChange={e => setExpiresAt(e.target.value)} />
            </label>
          </div>
          <div className="wizard-footer">
            <button type="button" className="button button-secondary" onClick={onClose}>Cancel</button>
            <button type="submit" className="button button-primary" disabled={saving}>
              {saving ? 'Generating...' : 'Generate key'}
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}

export function IntegrationFormModal({ applicationId, mode, initialIntegration, presetType, onClose, onSaved }) {
  const [integrationName, setIntegrationName] = useState(initialIntegration?.integrationName || '')
  const [integrationType, setIntegrationType] = useState(initialIntegration?.integrationType || presetType || 'OPENTELEMETRY')
  const [endpoint, setEndpoint] = useState(
    initialIntegration?.configuration?.endpoint
    || initialIntegration?.configuration?.endpointUrl
    || '',
  )
  const [indexPattern, setIndexPattern] = useState(initialIntegration?.configuration?.indexPattern || '')
  const [sourcePath, setSourcePath] = useState(initialIntegration?.configuration?.sourcePath || '')
  const [format, setFormat] = useState(initialIntegration?.configuration?.format || 'json')
  const [bearerToken, setBearerToken] = useState(initialIntegration?.configuration?.bearerToken || '')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  function buildConfig() {
    switch (integrationType) {
      case 'OPENTELEMETRY':
        return { endpoint: endpoint.trim(), ...(bearerToken.trim() ? { bearerToken: bearerToken.trim() } : {}) }
      case 'GRAFANA_LOKI':
        return { endpointUrl: endpoint.trim(), ...(bearerToken.trim() ? { bearerToken: bearerToken.trim() } : {}) }
      case 'ELASTICSEARCH':
        return {
          endpointUrl: endpoint.trim(),
          indexPattern: indexPattern.trim(),
          ...(bearerToken.trim() ? { apiKey: bearerToken.trim() } : {}),
        }
      case 'FILE_INGESTION':
        return { sourcePath: sourcePath.trim(), format }
      case 'REST_API':
      default:
        return { format, ...(endpoint.trim() ? { endpoint: endpoint.trim() } : {}) }
    }
  }

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    try {
      const configuration = buildConfig()
      if (mode === 'edit') {
        await applicationApi.updateIntegration(applicationId, initialIntegration.id, {
          integrationName: integrationName.trim(),
          configuration,
        })
      } else {
        await applicationApi.createIntegration(applicationId, {
          integrationName: integrationName.trim(),
          integrationType,
          configuration,
        })
      }
      onSaved()
    } catch (err) {
      setError(extractApiError(err, 'Unable to save integration.').message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="modal-backdrop wizard-backdrop" role="presentation" onMouseDown={e => { if (e.target === e.currentTarget) onClose() }}>
      <section className="wizard-dialog" role="dialog" aria-modal="true" aria-label="Configure integration">
        <div className="wizard-heading">
          <div>
            <span className="eyebrow">INTEGRATION CONFIGURATION</span>
            <h2>{mode === 'edit' ? 'Update integration' : 'Configure integration'}</h2>
            <p>Registers configuration metadata only. Live ingestion adapters arrive in Phase 3.</p>
          </div>
          <button className="icon-button" aria-label="Close modal" onClick={onClose}><X size={17} /></button>
        </div>
        <form onSubmit={handleSubmit}>
          <div className="wizard-body modal-form-grid">
            {error && <div className="auth-alert auth-alert-error"><AlertCircle size={15} /><span>{error}</span></div>}
            <label className="auth-field">
              <span>Integration name</span>
              <input className="modal-input" required minLength={2} maxLength={120} value={integrationName} onChange={e => setIntegrationName(e.target.value)} placeholder="Production Collector" />
            </label>
            <label className="auth-field">
              <span>Integration type</span>
              <select className="modal-input" value={integrationType} disabled={mode === 'edit'} onChange={e => setIntegrationType(e.target.value)}>
                {INTEGRATION_TYPES.map(t => <option key={t} value={t}>{t}</option>)}
              </select>
            </label>
            {integrationType === 'FILE_INGESTION' ? (
              <label className="auth-field">
                <span>Log source path</span>
                <input className="modal-input" required value={sourcePath} onChange={e => setSourcePath(e.target.value)} placeholder="/var/log/tracelens/app.log" />
              </label>
            ) : (
              <label className="auth-field">
                <span>Endpoint URL {integrationType === 'REST_API' ? '(optional)' : ''}</span>
                <input
                  className="modal-input"
                  required={integrationType !== 'REST_API'}
                  value={endpoint}
                  onChange={e => setEndpoint(e.target.value)}
                  placeholder={integrationType === 'OPENTELEMETRY' ? 'https://otel.example.com:4318' : 'https://logs.example.com'}
                />
              </label>
            )}
            {integrationType === 'ELASTICSEARCH' && (
              <label className="auth-field">
                <span>Index pattern</span>
                <input className="modal-input" required value={indexPattern} onChange={e => setIndexPattern(e.target.value)} placeholder="logs-prod-*" />
              </label>
            )}
            {(integrationType === 'REST_API' || integrationType === 'FILE_INGESTION') && (
              <label className="auth-field">
                <span>Payload format</span>
                <select className="modal-input" value={format} onChange={e => setFormat(e.target.value)}>
                  <option value="json">json</option>
                  <option value="logfmt">logfmt</option>
                  <option value="text">text</option>
                </select>
              </label>
            )}
            {(integrationType === 'OPENTELEMETRY' || integrationType === 'GRAFANA_LOKI' || integrationType === 'ELASTICSEARCH') && (
              <label className="auth-field">
                <span>Credential token / API key (optional, encrypted at rest)</span>
                <input className="modal-input" type="password" value={bearerToken} onChange={e => setBearerToken(e.target.value)} placeholder="Leave blank or keep masked" />
              </label>
            )}
          </div>
          <div className="wizard-footer">
            <button type="button" className="button button-secondary" onClick={onClose}>Cancel</button>
            <button type="submit" className="button button-primary" disabled={saving}>
              {saving ? 'Saving...' : mode === 'edit' ? 'Save changes' : 'Save integration'}
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}
