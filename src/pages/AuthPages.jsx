import { useState } from 'react'
import { Activity, AlertCircle, ArrowRight, CheckCircle2, Lock, Mail, Building2, User } from 'lucide-react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../context/AuthContext'
import { authApi, extractApiError } from '../services/api'

function AuthShell({ title, subtitle, children, footer }) {
  return (
    <div className="auth-shell">
      <div className="auth-card panel">
        <div className="auth-brand">
          <span className="brand-mark"><Activity size={19} strokeWidth={2.6} /></span>
          <span className="brand-name">trace<span>lens</span></span>
        </div>
        <div className="auth-header">
          <h1>{title}</h1>
          <p>{subtitle}</p>
        </div>
        {children}
        {footer && <div className="auth-footer">{footer}</div>}
      </div>
    </div>
  )
}

function ErrorAlert({ error }) {
  if (!error?.message) return null
  return (
    <div className="auth-alert auth-alert-error" role="alert">
      <AlertCircle size={15} />
      <div>
        <strong>{error.message}</strong>
        {error.details?.length > 0 && (
          <ul>
            {error.details.map((item, idx) => (
              <li key={`${item.field}-${idx}`}><code>{item.field}</code>: {item.message}</li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}

export function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)

  const redirectTo = location.state?.from?.pathname || '/'

  async function handleSubmit(event) {
    event.preventDefault()
    setError(null)
    setLoading(true)
    try {
      await login({ email: email.trim(), password })
      navigate(redirectTo, { replace: true })
    } catch (err) {
      setError(extractApiError(err, 'Unable to sign in.'))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell
      title="Sign in to TraceLens"
      subtitle="Access your organization's telemetry, incidents, and root cause investigations."
      footer={
        <>
          <span>New to TraceLens? <Link to="/register" className="text-link">Create an organization</Link></span>
          <Link to="/forgot-password" className="text-link">Forgot password?</Link>
        </>
      }
    >
      <ErrorAlert error={error} />
      <form className="auth-form" onSubmit={handleSubmit}>
        <label className="auth-field">
          <span>Work email</span>
          <div className="auth-input-wrap">
            <Mail size={15} />
            <input
              type="email"
              required
              autoComplete="email"
              placeholder="name@company.io"
              value={email}
              onChange={e => setEmail(e.target.value)}
            />
          </div>
        </label>
        <label className="auth-field">
          <span>Password</span>
          <div className="auth-input-wrap">
            <Lock size={15} />
            <input
              type="password"
              required
              autoComplete="current-password"
              placeholder="Enter your password"
              value={password}
              onChange={e => setPassword(e.target.value)}
            />
          </div>
        </label>
        <button type="submit" className="button button-primary auth-submit" disabled={loading}>
          {loading ? 'Signing in...' : 'Sign in'}
          {!loading && <ArrowRight size={14} />}
        </button>
      </form>
    </AuthShell>
  )
}

export function RegisterPage() {
  const { register } = useAuth()
  const navigate = useNavigate()
  const [fullName, setFullName] = useState('')
  const [organizationName, setOrganizationName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)

  async function handleSubmit(event) {
    event.preventDefault()
    setError(null)
    setLoading(true)
    try {
      await register({
        fullName: fullName.trim(),
        organizationName: organizationName.trim(),
        email: email.trim(),
        password,
      })
      navigate('/', { replace: true })
    } catch (err) {
      setError(extractApiError(err, 'Registration failed.'))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell
      title="Create your workspace"
      subtitle="Register an account and initialize a multi-tenant TraceLens organization."
      footer={<span>Already have an account? <Link to="/login" className="text-link">Sign in</Link></span>}
    >
      <ErrorAlert error={error} />
      <form className="auth-form" onSubmit={handleSubmit}>
        <label className="auth-field">
          <span>Full name</span>
          <div className="auth-input-wrap">
            <User size={15} />
            <input
              type="text"
              required
              minLength={2}
              maxLength={120}
              autoComplete="name"
              placeholder="Alex Rivera"
              value={fullName}
              onChange={e => setFullName(e.target.value)}
            />
          </div>
        </label>
        <label className="auth-field">
          <span>Organization name</span>
          <div className="auth-input-wrap">
            <Building2 size={15} />
            <input
              type="text"
              required
              minLength={2}
              maxLength={120}
              placeholder="Acme Platform"
              value={organizationName}
              onChange={e => setOrganizationName(e.target.value)}
            />
          </div>
        </label>
        <label className="auth-field">
          <span>Work email</span>
          <div className="auth-input-wrap">
            <Mail size={15} />
            <input
              type="email"
              required
              autoComplete="email"
              placeholder="alex@acme.io"
              value={email}
              onChange={e => setEmail(e.target.value)}
            />
          </div>
        </label>
        <label className="auth-field">
          <span>Password</span>
          <div className="auth-input-wrap">
            <Lock size={15} />
            <input
              type="password"
              required
              minLength={8}
              maxLength={128}
              autoComplete="new-password"
              placeholder="Min 8 chars, upper, lower, digit, symbol"
              value={password}
              onChange={e => setPassword(e.target.value)}
            />
          </div>
          <small className="auth-hint">Include uppercase, lowercase, a number, and a special character.</small>
        </label>
        <button type="submit" className="button button-primary auth-submit" disabled={loading}>
          {loading ? 'Creating organization...' : 'Create account'}
          {!loading && <ArrowRight size={14} />}
        </button>
      </form>
    </AuthShell>
  )
}

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [loading, setLoading] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState(null)

  async function handleSubmit(event) {
    event.preventDefault()
    setError(null)
    setMessage('')
    setLoading(true)
    try {
      const response = await authApi.forgotPassword({ email: email.trim() })
      setMessage(response.message || 'If an account with that email exists, password reset instructions have been sent.')
    } catch (err) {
      setError(extractApiError(err, 'Unable to process password reset request.'))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell
      title="Reset your password"
      subtitle="Request a single-use password reset token for your account."
      footer={
        <>
          <Link to="/login" className="text-link">Back to sign in</Link>
          <Link to="/reset-password" className="text-link">Have a reset token?</Link>
        </>
      }
    >
      <ErrorAlert error={error} />
      {message && (
        <div className="auth-alert auth-alert-success" role="status">
          <CheckCircle2 size={15} />
          <span>{message}</span>
        </div>
      )}
      <form className="auth-form" onSubmit={handleSubmit}>
        <label className="auth-field">
          <span>Work email</span>
          <div className="auth-input-wrap">
            <Mail size={15} />
            <input
              type="email"
              required
              autoComplete="email"
              placeholder="name@company.io"
              value={email}
              onChange={e => setEmail(e.target.value)}
            />
          </div>
        </label>
        <button type="submit" className="button button-primary auth-submit" disabled={loading}>
          {loading ? 'Submitting...' : 'Send reset instructions'}
          {!loading && <ArrowRight size={14} />}
        </button>
      </form>
    </AuthShell>
  )
}

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const [token, setToken] = useState(() => searchParams.get('token') || '')
  const [newPassword, setNewPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [success, setSuccess] = useState('')
  const [error, setError] = useState(null)

  async function handleSubmit(event) {
    event.preventDefault()
    setError(null)
    setSuccess('')
    setLoading(true)
    try {
      const response = await authApi.resetPassword({ token: token.trim(), newPassword })
      setSuccess(response.message || 'Password reset successful. You may now sign in.')
      setNewPassword('')
    } catch (err) {
      setError(extractApiError(err, 'Unable to reset password.'))
    } finally {
      setLoading(false)
    }
  }

  return (
    <AuthShell
      title="Set a new password"
      subtitle="Enter your password reset token and choose a strong new password."
      footer={<Link to="/login" className="text-link">Back to sign in</Link>}
    >
      <ErrorAlert error={error} />
      {success && (
        <div className="auth-alert auth-alert-success" role="status">
          <CheckCircle2 size={15} />
          <span>{success}</span>
        </div>
      )}
      <form className="auth-form" onSubmit={handleSubmit}>
        <label className="auth-field">
          <span>Reset token</span>
          <div className="auth-input-wrap">
            <Lock size={15} />
            <input
              type="text"
              required
              placeholder="Paste reset token"
              value={token}
              onChange={e => setToken(e.target.value)}
            />
          </div>
        </label>
        <label className="auth-field">
          <span>New password</span>
          <div className="auth-input-wrap">
            <Lock size={15} />
            <input
              type="password"
              required
              minLength={8}
              maxLength={128}
              autoComplete="new-password"
              placeholder="Min 8 chars, upper, lower, digit, symbol"
              value={newPassword}
              onChange={e => setNewPassword(e.target.value)}
            />
          </div>
        </label>
        <button type="submit" className="button button-primary auth-submit" disabled={loading}>
          {loading ? 'Updating password...' : 'Reset password'}
          {!loading && <ArrowRight size={14} />}
        </button>
      </form>
    </AuthShell>
  )
}
