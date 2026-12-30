/** Which language is being studied. The explanation language (English or Hindi) lives in i18n. */
import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'

export type Target = {
  code: string
  name: string
  nativeName: string
  flag?: string | null
  direction: string
  speechLocale: string
  speechRate: number
  wordSeparation: string
}

export const CZECH: Target = {
  code: 'cs', name: 'Czech', nativeName: 'Čeština', flag: '🇨🇿', direction: 'LTR',
  speechLocale: 'cs-CZ', speechRate: 1, wordSeparation: 'SPACES',
}

type LearningValue = {
  languages: Target[]
  current: Target
  choose: (code: string) => Promise<void>
}

const LearningContext = createContext<LearningValue>({ languages: [CZECH], current: CZECH, choose: async () => {} })
const TargetContext = createContext<Target | null>(null)
const storageKey = 'czechpath-learning'

export function LearningProvider({ children }: { children: ReactNode }) {
  const { account } = useAuth()
  const accountId = account?.id
  const [languages, setLanguages] = useState<Target[]>([CZECH])
  const [code, setCode] = useState(() => localStorage.getItem(storageKey) ?? CZECH.code)

  useEffect(() => {
    apiRequest<Target[]>('/api/languages')
      .then((list) => { if (Array.isArray(list) && list.some((item) => item?.speechLocale)) setLanguages(list) })
      .catch(() => { /* Czech alone still works */ })
  }, [])

  // A signed-in learner continues with the language saved on the account.
  useEffect(() => {
    if (accountId === undefined) return
    apiRequest<{ current?: string }>('/api/languages/me')
      .then((mine) => {
        if (typeof mine?.current !== 'string') return
        setCode(mine.current)
        localStorage.setItem(storageKey, mine.current)
      })
      .catch(() => {})
  }, [accountId])

  const choose = useCallback(async (next: string) => {
    // Saved first, so pages that reload on the change already see it on the server.
    if (accountId !== undefined) {
      await apiRequest('/api/languages/me', { method: 'PUT', body: JSON.stringify({ code: next }) }).catch(() => {})
    }
    localStorage.setItem(storageKey, next)
    setCode(next)
  }, [accountId])

  const current = languages.find((item) => item.code === code) ?? languages.find((item) => item.code === CZECH.code) ?? CZECH
  const value = useMemo(() => ({ languages, current, choose }), [languages, current, choose])
  return <LearningContext.Provider value={value}>{children}</LearningContext.Provider>
}

export function useLearning() {
  const value = useContext(LearningContext)
  const { languages, current } = value
  /** Added to API calls only when there is more than one language to tell apart. */
  const query = languages.length > 1 ? `target=${current.code}` : ''
  return { ...value, query }
}

export function withQuery(path: string, query: string) {
  return query ? `${path}${path.includes('?') ? '&' : '?'}${query}` : path
}

/** A lesson can set its own language, which may differ from the one currently selected. */
export function TargetProvider({ target, children }: { target?: Target | null; children: ReactNode }) {
  const { current } = useContext(LearningContext)
  return <TargetContext.Provider value={target ?? current}>{children}</TargetContext.Provider>
}

/** The language being taught here, its name in the interface language, and a helper for interface text. */
export function useTarget() {
  const override = useContext(TargetContext)
  const { current } = useContext(LearningContext)
  const { language } = useLanguage()
  const target = override ?? current
  const label = languageName(target, language)
  /** Interface text is written about Czech; this renames it for other languages. */
  const about = useCallback((text: string) => target.code === CZECH.code
    ? text : text.replace(/Czech(?!Path)/g, label).replace(/चेक/g, label), [target.code, label])
  return { target, label, about, dir: target.direction === 'RTL' ? 'rtl' as const : 'ltr' as const }
}

export function languageName(target: Pick<Target, 'code' | 'name'>, interfaceLanguage: string) {
  if (interfaceLanguage !== 'hi') return target.name
  try {
    return new Intl.DisplayNames(['hi'], { type: 'language' }).of(target.code) ?? target.name
  } catch {
    return target.name
  }
}

/** Applies {@link useTarget}'s renaming to every string of a page's text table. */
export function retitle<T extends Record<string, string>>(table: T, about: (text: string) => string): Record<keyof T, string> {
  return Object.fromEntries(Object.entries(table).map(([key, value]) => [key, about(value)])) as Record<keyof T, string>
}
