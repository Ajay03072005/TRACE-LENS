import axios from 'axios'

const configuredBaseURL = import.meta.env.VITE_API_BASE_URL?.trim() || ''

export const apiConfigured = Boolean(configuredBaseURL)

let inMemoryAccessToken = null
let refreshInFlight = null

export function setAccessToken(token) {
  inMemoryAccessToken = token || null
}

export function getAccessToken() {
  return inMemoryAccessToken
}

export const apiClient = axios.create({
  baseURL: configuredBaseURL || undefined,
  timeout: 15_000,
  withCredentials: true,
  headers: {
    Accept: 'application/json',
    'X-Auth-Transport': 'cookie',
  },
})

apiClient.interceptors.request.use(config => {
  if (inMemoryAccessToken) {
    config.headers.Authorization = `Bearer ${inMemoryAccessToken}`
  }
  return config
})

const AUTH_BYPASS_PATHS = [
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
  '/api/v1/auth/forgot-password',
  '/api/v1/auth/reset-password',
]

apiClient.interceptors.response.use(
  response => response,
  async error => {
    const originalRequest = error?.config
    const status = error?.response?.status
    const requestUrl = originalRequest?.url || ''
    const isAuthEndpoint = AUTH_BYPASS_PATHS.some(path => requestUrl.includes(path))

    if (axios.isAxiosError(error) && status === 401 && originalRequest && !originalRequest._retry && !isAuthEndpoint) {
      originalRequest._retry = true
      try {
        if (!refreshInFlight) {
          refreshInFlight = apiClient.post('/api/v1/auth/refresh').finally(() => {
            refreshInFlight = null
          })
        }
        const refreshResponse = await refreshInFlight
        const nextToken = refreshResponse?.data?.data?.accessToken
        if (nextToken) {
          setAccessToken(nextToken)
          originalRequest.headers.Authorization = `Bearer ${nextToken}`
          return apiClient(originalRequest)
        }
      } catch {
        setAccessToken(null)
        window.dispatchEvent(new CustomEvent('tracelens:auth-required'))
      }
    }

    if (axios.isAxiosError(error) && status === 401 && !isAuthEndpoint) {
      setAccessToken(null)
      window.dispatchEvent(new CustomEvent('tracelens:auth-required'))
    }

    return Promise.reject(error)
  },
)

export function extractApiError(error, fallbackMessage = 'Request failed. Please try again.') {
  if (axios.isAxiosError(error)) {
    const payload = error.response?.data
    const apiError = payload?.error
    const message = apiError?.message || payload?.message || error.message || fallbackMessage
    const details = Array.isArray(apiError?.details) ? apiError.details : []
    return { message, details, code: apiError?.code, status: error.response?.status }
  }
  return { message: fallbackMessage, details: [] }
}

export const authApi = {
  register: payload => apiClient.post('/api/v1/auth/register', payload).then(res => res.data),
  login: payload => apiClient.post('/api/v1/auth/login', payload).then(res => res.data),
  refresh: () => apiClient.post('/api/v1/auth/refresh').then(res => res.data),
  logout: () => apiClient.post('/api/v1/auth/logout').then(res => res.data),
  forgotPassword: payload => apiClient.post('/api/v1/auth/forgot-password', payload).then(res => res.data),
  resetPassword: payload => apiClient.post('/api/v1/auth/reset-password', payload).then(res => res.data),
}

export const userApi = {
  getMe: () => apiClient.get('/api/v1/users/me').then(res => res.data),
  updateMe: payload => apiClient.put('/api/v1/users/me', payload).then(res => res.data),
  changePassword: payload => apiClient.put('/api/v1/users/me/change-password', payload).then(res => res.data),
  listUsers: (page = 0, size = 20) =>
    apiClient.get('/api/v1/users', { params: { page, size } }).then(res => res.data),
  updateUserRole: (id, role) => apiClient.put(`/api/v1/users/${id}/role`, { role }).then(res => res.data),
  updateUserStatus: (id, status) => apiClient.put(`/api/v1/users/${id}/status`, { status }).then(res => res.data),
}

export const applicationApi = {
  list: (params = {}) => apiClient.get('/api/v1/applications', { params }).then(res => res.data),
  get: id => apiClient.get(`/api/v1/applications/${id}`).then(res => res.data),
  create: payload => apiClient.post('/api/v1/applications', payload).then(res => res.data),
  update: (id, payload) => apiClient.put(`/api/v1/applications/${id}`, payload).then(res => res.data),
  updateStatus: (id, status) =>
    apiClient.patch(`/api/v1/applications/${id}/status`, { status }).then(res => res.data),
  remove: id => apiClient.delete(`/api/v1/applications/${id}`).then(res => res.data),
  health: id => apiClient.get(`/api/v1/applications/${id}/health`).then(res => res.data),
  activity: id => apiClient.get(`/api/v1/applications/${id}/activity`).then(res => res.data),
  listKeys: appId => apiClient.get(`/api/v1/applications/${appId}/api-keys`).then(res => res.data),
  generateKey: (appId, payload) =>
    apiClient.post(`/api/v1/applications/${appId}/api-keys`, payload).then(res => res.data),
  rotateKey: (appId, keyId, payload = {}) =>
    apiClient.post(`/api/v1/applications/${appId}/api-keys/${keyId}/rotate`, payload).then(res => res.data),
  revokeKey: (appId, keyId) =>
    apiClient.delete(`/api/v1/applications/${appId}/api-keys/${keyId}`).then(res => res.data),
  listIntegrations: (appId, page = 0, size = 50) =>
    apiClient.get(`/api/v1/applications/${appId}/integrations`, { params: { page, size } }).then(res => res.data),
  createIntegration: (appId, payload) =>
    apiClient.post(`/api/v1/applications/${appId}/integrations`, payload).then(res => res.data),
  updateIntegration: (appId, integrationId, payload) =>
    apiClient.put(`/api/v1/applications/${appId}/integrations/${integrationId}`, payload).then(res => res.data),
  updateIntegrationStatus: (appId, integrationId, status) =>
    apiClient
      .patch(`/api/v1/applications/${appId}/integrations/${integrationId}/status`, { status })
      .then(res => res.data),
  deleteIntegration: (appId, integrationId) =>
    apiClient.delete(`/api/v1/applications/${appId}/integrations/${integrationId}`).then(res => res.data),
}
