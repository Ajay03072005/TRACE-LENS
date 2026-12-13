import { createContext, useCallback, useContext, useEffect, useState } from 'react'
import { authApi, setAccessToken, userApi } from '../services/api'

const AuthContext = createContext(null)

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [organization, setOrganization] = useState(null)
  const [initializing, setInitializing] = useState(true)

  const applyAuthData = useCallback(authData => {
    if (!authData?.accessToken || !authData?.user) {
      return
    }
    setAccessToken(authData.accessToken)
    setUser(authData.user)
    setOrganization(
      authData.organization ?? {
        id: authData.user.organizationId,
        name: authData.user.organizationName,
      },
    )
  }, [])

  const clearSession = useCallback(() => {
    setAccessToken(null)
    setUser(null)
    setOrganization(null)
  }, [])

  useEffect(() => {
    let cancelled = false

    async function restoreSession() {
      try {
        const result = await authApi.refresh()
        if (!cancelled && result?.success && result?.data) {
          applyAuthData(result.data)
        }
      } catch {
        if (!cancelled) {
          clearSession()
        }
      } finally {
        if (!cancelled) {
          setInitializing(false)
        }
      }
    }

    restoreSession()

    function handleAuthRequired() {
      clearSession()
    }

    window.addEventListener('tracelens:auth-required', handleAuthRequired)
    return () => {
      cancelled = true
      window.removeEventListener('tracelens:auth-required', handleAuthRequired)
    }
  }, [applyAuthData, clearSession])

  const login = useCallback(
    async credentials => {
      const result = await authApi.login(credentials)
      applyAuthData(result.data)
      return result
    },
    [applyAuthData],
  )

  const register = useCallback(
    async payload => {
      const result = await authApi.register(payload)
      applyAuthData(result.data)
      return result
    },
    [applyAuthData],
  )

  const logout = useCallback(async () => {
    try {
      await authApi.logout()
    } finally {
      clearSession()
    }
  }, [clearSession])

  const refreshProfile = useCallback(async () => {
    const result = await userApi.getMe()
    if (result?.data) {
      setUser(result.data)
      setOrganization({
        id: result.data.organizationId,
        name: result.data.organizationName,
      })
    }
    return result?.data
  }, [])

  const updateUserState = useCallback(nextUser => {
    if (!nextUser) return
    setUser(nextUser)
    setOrganization({
      id: nextUser.organizationId,
      name: nextUser.organizationName,
    })
  }, [])

  return (
    <AuthContext.Provider
      value={{
        user,
        organization,
        initializing,
        isAuthenticated: Boolean(user),
        login,
        register,
        logout,
        refreshProfile,
        updateUserState,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth must be used inside an AuthProvider')
  }
  return ctx
}
