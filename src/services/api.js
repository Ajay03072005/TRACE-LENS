import axios from 'axios'

const baseURL = import.meta.env.VITE_API_BASE_URL?.trim()

export const apiConfigured = Boolean(baseURL)

export const apiClient = axios.create({
  baseURL: baseURL || undefined,
  timeout: 15_000,
  headers: { Accept: 'application/json' },
})

apiClient.interceptors.response.use(
  response => response,
  error => {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      window.dispatchEvent(new CustomEvent('tracelens:auth-required'))
    }
    return Promise.reject(error)
  },
)
