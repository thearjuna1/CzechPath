import { useEffect, useState } from 'react'
import { Link, NavLink, useLocation } from 'react-router-dom'
import { BookOpen, Globe2, Menu, Moon, Sun, UserRound, X } from 'lucide-react'
import { apiRequest, useAuth } from './auth'
import { useLanguage, type TeachingLanguage } from './i18n'
import { languageName, useLearning, useTarget } from './learning'

export default function Header({ dark, toggleTheme }: { dark: boolean; toggleTheme: () => void }) {
  const { language, setLanguage, t } = useLanguage()
  const { account, logout } = useAuth()
  const { about } = useTarget()
  const { pathname } = useLocation()
  const [menuOpen, setMenuOpen] = useState(false)
  const [logoutError, setLogoutError] = useState('')
  const [admin, setAdmin] = useState(false)
  const accountId = account?.id

  useEffect(() => { setMenuOpen(false) }, [pathname])
  useEffect(() => {
    setAdmin(false)
    if (accountId === undefined) return
    // Only decides whether to show the link; the server enforces the role on every admin request.
    apiRequest<{ access?: string }>('/api/admin/access')
      .then((result) => setAdmin(result?.access === 'ROLE_ADMIN'))
      .catch(() => {})
  }, [accountId])

  const handleLogout = async () => {
    setLogoutError('')
    try {
      await logout()
      setMenuOpen(false)
    } catch (error) {
      setLogoutError(error instanceof Error ? error.message : 'Could not sign out.')
    }
  }

  const study: [string, string][] = [
    ['/dashboard', t('Dashboard')], ['/courses', t('Courses')], ['/flashcards', t('Flashcards')],
    ['/voice', t('Voice practice')], ['/tutor', about(t('Czech tutor'))], ...(admin ? [['/admin', 'Admin'] as [string, string]] : []),
  ]
  const visitor: [string, string][] = [['/', t('Learn')], ['/courses', t('Courses')], ['/pricing', t('Pricing')]]
  const link = ({ isActive }: { isActive: boolean }) => `nav-link ${isActive ? 'nav-active' : ''}`
  // Signed-in navigation has more links, so it needs a wider screen before it fits on one line.
  const wide = account ? 'xl:flex' : 'lg:flex'
  const narrow = account ? 'xl:hidden' : 'lg:hidden'
  const themeButton = <button type="button" className="icon-button" aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'} onClick={toggleTheme}>
    {dark ? <Sun size={18} /> : <Moon size={18} />}
  </button>

  return <header className="sticky top-0 z-20 border-b border-slate-200/70 bg-cream/85 backdrop-blur-xl dark:border-indigo-300/10 dark:bg-[#070b1a]/80">
    <div className="mx-auto flex h-[68px] max-w-7xl items-center justify-between gap-4 px-5 sm:px-8">
      <Link to="/" className="flex shrink-0 items-center gap-2.5" aria-label="CzechPath home">
        <span className="grid h-9 w-9 place-items-center rounded-xl bg-gradient-to-br from-cobalt to-violetglow text-white shadow-glow">
          <BookOpen size={19} strokeWidth={2.5} />
        </span>
        <span className="font-display text-xl font-bold">CzechPath</span>
      </Link>
      <nav className={`hidden items-center gap-6 ${wide}`} aria-label="Main navigation">
        {(account ? study : visitor).map(([to, label]) => <NavLink key={to} to={to} end={to === '/'} className={link}>{label}</NavLink>)}
        {!account && <a href="/#how" className="nav-link">{t('How it works')}</a>}
      </nav>
      <div className={`hidden items-center gap-3 ${wide}`}>
        <LearningSelect />
        <LanguageSelect language={language} onChange={setLanguage} />
        {themeButton}
        {account ? <>
          <NavLink to="/profile" className={(state) => `${link(state)} inline-flex items-center gap-1.5`}><UserRound size={16} aria-hidden="true" /><span className="max-w-28 truncate">{account.displayName}</span></NavLink>
          <button type="button" className="button-secondary !px-4 !py-2 text-sm" onClick={() => void handleLogout()}>{t('Sign out')}</button>
        </> : <>
          <NavLink to="/login" className="nav-link">{t('Sign in')}</NavLink>
          <NavLink to="/register" className="button-primary !px-4 !py-2 text-sm">{t('Create account')}</NavLink>
        </>}
      </div>
      <div className={`flex items-center gap-1 ${narrow}`}>
        {themeButton}
        <button type="button" className="icon-button" aria-expanded={menuOpen} aria-label={menuOpen ? 'Close menu' : 'Open menu'} onClick={() => setMenuOpen(!menuOpen)}>
          {menuOpen ? <X size={21} /> : <Menu size={21} />}
        </button>
      </div>
    </div>
    {logoutError && <div role="alert" className="mx-auto max-w-7xl px-5 pb-3 text-sm text-rose-700">{logoutError}</div>}
    {menuOpen && <nav aria-label="Mobile navigation" className={`reveal max-h-[calc(100vh-68px)] overflow-y-auto border-t border-slate-200 bg-cream px-5 py-4 dark:border-white/10 dark:bg-[#070b1a] ${narrow}`}>
      <div className="flex flex-col">
        {(account ? [...study, ['/profile', t('Profile')] as [string, string], ['/pricing', t('Pricing')] as [string, string]] : visitor).map(([to, label]) =>
          <NavLink key={to} to={to} end={to === '/'} onClick={() => setMenuOpen(false)} className={({ isActive }) => `rounded-lg px-3 py-3 font-semibold ${isActive ? 'bg-cobalt/10 text-cobalt' : ''}`}>{label}</NavLink>)}
        <a onClick={() => setMenuOpen(false)} href="/#how" className="rounded-lg px-3 py-3 font-semibold">{t('How it works')}</a>
        <div className="my-3 flex flex-wrap gap-2"><LearningSelect /><LanguageSelect language={language} onChange={setLanguage} /></div>
        {account
          ? <button type="button" className="button-secondary w-full" onClick={() => void handleLogout()}>{t('Sign out')}</button>
          : <div className="grid gap-2">
            <NavLink onClick={() => setMenuOpen(false)} to="/register" className="button-primary text-center">{t('Create account')}</NavLink>
            <NavLink onClick={() => setMenuOpen(false)} to="/login" className="button-secondary text-center">{t('Sign in')}</NavLink>
          </div>}
      </div>
    </nav>}
  </header>
}

/** Shown once there is more than one language to study. */
function LearningSelect() {
  const { languages, current, choose } = useLearning()
  const { language, t } = useLanguage()
  if (languages.length < 2) return null
  return <label className="inline-flex items-center gap-2 rounded-lg border border-cobalt/40 bg-white px-3 py-2 text-sm font-semibold dark:bg-white/5">
    <span aria-hidden="true">{current.flag}</span>
    <span className="sr-only">{t('Learning language')}</span>
    <select aria-label="Learning language" value={current.code} onChange={(event) => void choose(event.target.value)} className="max-w-32 cursor-pointer bg-transparent outline-none dark:[color-scheme:dark]">
      {languages.map((item) => <option key={item.code} value={item.code}>{languageName(item, language)}</option>)}
    </select>
  </label>
}

function LanguageSelect({ language, onChange }: { language: TeachingLanguage; onChange: (language: TeachingLanguage) => void }) {
  const { t } = useLanguage()
  return <label className="inline-flex items-center gap-2 rounded-lg border border-slate-300/80 bg-white px-3 py-2 text-sm font-semibold dark:border-indigo-300/20 dark:bg-white/5">
    <Globe2 size={16} className="text-cobalt" aria-hidden="true" />
    <span className="sr-only">{t('Teaching language')}</span>
    <select aria-label="Teaching language" value={language} onChange={(event) => onChange(event.target.value as TeachingLanguage)} className="cursor-pointer bg-transparent outline-none dark:[color-scheme:dark]">
      <option value="en">English</option>
      <option value="hi">हिन्दी</option>
    </select>
  </label>
}
