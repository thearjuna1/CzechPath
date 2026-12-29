import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import type { ReactNode } from 'react'
import { useAuth } from './auth'
import { hindi } from './hindi'

export type TeachingLanguage = 'en' | 'hi'

type LanguageValue = {
  language: TeachingLanguage
  setLanguage: (language: TeachingLanguage) => void
  /** English is the key; missing Hindi entries fall back to it. */
  t: (english: string) => string
}

const LanguageContext = createContext<LanguageValue | null>(null)
const storageKey = 'czechpath-language'

export function LanguageProvider({ children }: { children: ReactNode }) {
  const { account, updateAccount } = useAuth()
  const [language, setState] = useState<TeachingLanguage>(() =>
    localStorage.getItem(storageKey) === 'hi' ? 'hi' : 'en')

  // A signed-in learner's saved preference wins (login, or a profile change).
  const saved = account?.teachingLanguage
  useEffect(() => { if (saved) setState(saved) }, [saved])

  useEffect(() => {
    localStorage.setItem(storageKey, language)
    document.documentElement.lang = language
  }, [language])

  const setLanguage = useCallback((next: TeachingLanguage) => {
    setState(next)
    if (account) {
      updateAccount({
        displayName: account.displayName,
        teachingLanguage: next,
        dailyXpGoal: account.dailyXpGoal,
        timezone: account.timezone,
        voiceGender: account.voiceGender,
      }).catch(() => { /* the choice still applies in this browser */ })
    }
  }, [account, updateAccount])

  const t = useCallback((english: string) =>
    language === 'hi' ? hindi[english] ?? english : english, [language])

  const value = useMemo(() => ({ language, setLanguage, t }), [language, setLanguage, t])
  return <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>
}

export function useLanguage() {
  const value = useContext(LanguageContext)
  if (!value) throw new Error('useLanguage must be used inside LanguageProvider')
  return value
}
