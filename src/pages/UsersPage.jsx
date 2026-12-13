import { useCallback, useEffect, useState } from 'react'
import { AlertCircle, ChevronLeft, ChevronRight, RefreshCw, Shield, Users } from 'lucide-react'
import { useAuth } from '../context/AuthContext'
import { extractApiError, userApi } from '../services/api'

const ROLES = ['ADMIN', 'ENGINEER', 'VIEWER']
const STATUSES = ['ACTIVE', 'DISABLED']

export function UsersPage() {
  const { user: currentUser, organization } = useAuth()
  const [users, setUsers] = useState([])
  const [page, setPage] = useState(0)
  const [meta, setMeta] = useState({ totalElements: 0, totalPages: 1, first: true, last: true })
  const [loading, setLoading] = useState(true)
  const [savingId, setSavingId] = useState(null)
  const [error, setError] = useState('')

  const loadUsers = useCallback(async targetPage => {
    setLoading(true)
    setError('')
    try {
      const response = await userApi.listUsers(targetPage, 20)
      const data = response.data
      setUsers(data?.content || [])
      setMeta({
        totalElements: data?.totalElements ?? 0,
        totalPages: Math.max(1, data?.totalPages ?? 1),
        first: data?.first ?? true,
        last: data?.last ?? true,
      })
    } catch (err) {
      setError(extractApiError(err, 'Failed to load organization users.').message)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadUsers(page)
  }, [loadUsers, page])

  async function handleRoleChange(targetId, nextRole) {
    setSavingId(targetId)
    setError('')
    try {
      const response = await userApi.updateUserRole(targetId, nextRole)
      setUsers(current => current.map(item => (item.id === targetId ? response.data : item)))
    } catch (err) {
      setError(extractApiError(err, 'Unable to update user role.').message)
    } finally {
      setSavingId(null)
    }
  }

  async function handleStatusChange(targetId, nextStatus) {
    setSavingId(targetId)
    setError('')
    try {
      const response = await userApi.updateUserStatus(targetId, nextStatus)
      setUsers(current => current.map(item => (item.id === targetId ? response.data : item)))
    } catch (err) {
      setError(extractApiError(err, 'Unable to update user status.').message)
    } finally {
      setSavingId(null)
    }
  }

  return (
    <div className="page-content">
      <div className="page-header">
        <div>
          <div className="eyebrow">ORGANIZATION ADMINISTRATION</div>
          <h1>Team &amp; access</h1>
          <p>Manage roles and account status for members of {organization?.name || 'your organization'}.</p>
        </div>
        <div className="header-actions">
          <button className="button button-secondary" onClick={() => loadUsers(page)} disabled={loading}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </div>

      {error && (
        <div className="auth-alert auth-alert-error" role="alert" style={{ marginBottom: 14 }}>
          <AlertCircle size={15} />
          <span>{error}</span>
        </div>
      )}

      <div className="panel table-panel">
        <div className="data-table user-table">
          <div className="data-table-head">
            <span>MEMBER</span>
            <span>ROLE</span>
            <span>STATUS</span>
            <span>JOINED</span>
            <span />
          </div>
          {loading ? (
            <div className="data-table-row"><span>Loading organization members...</span></div>
          ) : users.length === 0 ? (
            <div className="data-table-row"><span>No users found in this organization.</span></div>
          ) : (
            users.map(member => {
              const isSelf = member.id === currentUser?.id
              return (
                <div className="data-table-row" key={member.id}>
                  <span className="app-name-cell">
                    <span className="app-monogram"><Users size={16} /></span>
                    <span>
                      <strong>{member.fullName} {isSelf && <em className="self-tag">You</em>}</strong>
                      <small>{member.email}</small>
                    </span>
                  </span>
                  <span>
                    <select
                      className="filter-select"
                      aria-label={`Role for ${member.email}`}
                      value={member.role}
                      disabled={savingId === member.id}
                      onChange={e => handleRoleChange(member.id, e.target.value)}
                    >
                      {ROLES.map(role => (
                        <option key={role} value={role}>{role}</option>
                      ))}
                    </select>
                  </span>
                  <span>
                    <select
                      className="filter-select"
                      aria-label={`Status for ${member.email}`}
                      value={member.accountStatus}
                      disabled={savingId === member.id || isSelf}
                      onChange={e => handleStatusChange(member.id, e.target.value)}
                    >
                      {STATUSES.map(status => (
                        <option key={status} value={status}>{status}</option>
                      ))}
                    </select>
                  </span>
                  <span className="muted-cell">
                    {member.createdAt ? new Date(member.createdAt).toLocaleDateString() : '—'}
                  </span>
                  <span className="muted-cell"><Shield size={14} /></span>
                </div>
              )
            })
          )}
        </div>
        <div className="pagination" style={{ padding: '12px 15px', borderTop: '1px solid var(--border-soft)' }}>
          <span>Showing page <strong>{page + 1}</strong> of {meta.totalPages} ({meta.totalElements} members)</span>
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
    </div>
  )
}
