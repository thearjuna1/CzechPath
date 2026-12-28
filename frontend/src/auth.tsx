import { createContext, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'

export type Account = {
  id: number
  email: string
  emailVerified: boolean
  displayName: string
  teachingLanguage: 'en' | 'hi'
  dailyXpGoal: number
  timezone: string
  voiceGender: 'FEMALE' | 'MALE'
  avatarUrl: string | null
}

type AccountUpdate = Pick<Account, 'displayName' | 'teachingLanguage' | 'dailyXpGoal' | 'timezone' | 'voiceGender'>

export class AuthApiError extends Error {
  constructor(message: string, readonly status: number) {
    super(message)
  }
}

type AuthContextValue = {
  account: Account | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  register: (displayName: string, email: string, password: string) => Promise<string>
  verifyEmail: (token: string) => Promise<string>
  resendVerification: (email: string) => Promise<string>
  requestPasswordReset: (email: string) => Promise<string>
  resetPassword: (token: string, password: string) => Promise<string>
  updateAccount: (update: AccountUpdate) => Promise<void>
  uploadAvatar: (file: File) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

async function csrfToken() {
  const response = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
  const payload = await response.json() as { token?: string; message?: string }
  if (!response.ok || !payload.token) {
    throw new AuthApiError(payload.message ?? 'Could not prepare a secure request.', response.status)
  }
  return payload.token
}

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  const method = (options.method ?? 'GET').toUpperCase()
  const headers = new Headers(options.headers)
  const multipart = typeof FormData !== 'undefined' && options.body instanceof FormData
  if (options.body !== undefined && !multipart) headers.set('Content-Type', 'application/json')
  if (!['GET', 'HEAD', 'OPTIONS'].includes(method)) headers.set('X-XSRF-TOKEN', await csrfToken())
  const response = await fetch(path, { ...options, method, headers, credentials: 'same-origin' })
  if (response.status === 204) return undefined as T
  const text = response.status === 204 ? '' : await response.text()
  let payload: { message?: string } & Record<string, unknown> = {}
  if (text) {
    try {
      payload = JSON.parse(text) as typeof payload
    } catch {
      throw new AuthApiError('The server returned an unreadable response.', response.status)
    }
  }
  if (!response.ok) {
    throw new AuthApiError(payload.message ?? 'The request could not be completed.', response.status)
  }
  return payload as T
}

function jsonBody(value: unknown): string {
  return JSON.stringify(value)
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [account, setAccount] = useState<Account | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    let active = true
    apiRequest<Account | null>('/api/auth/me')
      .then((value) => { if (active) setAccount(value) })
      .catch((error: unknown) => {
        if (active && (!(error instanceof AuthApiError) || error.status !== 401)) setAccount(null)
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [])

  const value = useMemo<AuthContextValue>(() => ({
    account,
    loading,
    async login(email, password) {
      setAccount(await apiRequest<Account>('/api/auth/login', {
        method: 'POST',
        body: jsonBody({ email, password }),
      }))
    },
    async register(displayName, email, password) {
      const result = await apiRequest<{ message: string }>('/api/auth/register', {
        method: 'POST',
        body: jsonBody({ displayName, email, password }),
      })
      return result.message
    },
    async verifyEmail(token) {
      const result = await apiRequest<{ message: string }>('/api/auth/verify-email', {
        method: 'POST',
        body: jsonBody({ token }),
      })
      return result.message
    },
    async resendVerification(email) {
      const result = await apiRequest<{ message: string }>('/api/auth/verification/resend', {
        method: 'POST',
        body: jsonBody({ email }),
      })
      return result.message
    },
    async requestPasswordReset(email) {
      const result = await apiRequest<{ message: string }>('/api/auth/password-reset/request', {
        method: 'POST',
        body: jsonBody({ email }),
      })
      return result.message
    },
    async resetPassword(token, password) {
      const result = await apiRequest<{ message: string }>('/api/auth/password-reset/complete', {
        method: 'POST',
        body: jsonBody({ token, password }),
      })
      return result.message
    },
    async updateAccount(update) {
      setAccount(await apiRequest<Account>('/api/users/me', {
        method: 'PUT',
        body: jsonBody(update),
      }))
    },
    async uploadAvatar(file) {
      const body = new FormData()
      body.set('file', file)
      setAccount(await apiRequest<Account>('/api/users/me/avatar', { method: 'POST', body }))
    },
    async logout() {
      await apiRequest<void>('/api/auth/logout', { method: 'POST' })
      setAccount(null)
    },
  }), [account, loading])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
