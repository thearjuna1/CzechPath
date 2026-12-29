import { useEffect, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, Navigate, NavLink, Route, Routes, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ArrowRight, BookOpen, Check, Globe2, Menu, Moon, Sun, X } from 'lucide-react'
import { apiRequest, AuthProvider, useAuth } from './auth'
import FlashcardsPage from './FlashcardsPage'
import VoicePracticePage from './VoicePracticePage'
import TutorPage from './TutorPage'
import AdminPage from './AdminPage'
import PaymentPanel from './PaymentPanel'
import { LanguageProvider, useLanguage } from './i18n'
import { Recorder, SpeakButtons } from './audio'

type TeachingLanguage = 'en' | 'hi'
type Pricing = {
  regionCode: string
  currency: string
  amountMinor: number
  displayAmount: string
}

const previewWords = [
  { czech: 'Ahoj', english: 'Hello', hindi: 'नमस्ते', pronunciation: 'AH-hoy' },
  { czech: 'Děkuji', english: 'Thank you', hindi: 'धन्यवाद', pronunciation: 'DYEH-koo-yee' },
  { czech: 'Prosím', english: 'Please', hindi: 'कृपया', pronunciation: 'PRO-seem' },
]

function App() {
  return <AuthProvider><LanguageProvider><AppContent /></LanguageProvider></AuthProvider>
}

function AppContent() {
  const { language, setLanguage, t } = useLanguage()
  const [dark, setDark] = useState(() => localStorage.getItem('czechpath-theme') === 'dark')

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark)
    localStorage.setItem('czechpath-theme', dark ? 'dark' : 'light')
  }, [dark])

  return (
    <div className="min-h-screen bg-cream text-slateink transition-colors dark:bg-slateink dark:text-white">
      <Header language={language} setLanguage={setLanguage} dark={dark} setDark={setDark} />
      <Routes>
        <Route path="/" element={<Landing language={language} />} />
        <Route path="/pricing" element={<PricingPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/verify-email" element={<VerifyEmailPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/profile" element={<ProfileRoute />} />
        <Route path="/dashboard" element={<DashboardRoute />} />
        <Route path="/flashcards" element={<FlashcardsPage />} />
        <Route path="/voice" element={<VoicePracticePage />} />
        <Route path="/tutor" element={<TutorPage />} />
        <Route path="/admin" element={<AdminPage />} />
        <Route path="/courses" element={<CourseCatalogue />} />
        <Route path="/courses/:slug" element={<LearningPath />} />
        <Route path="/lessons/:slug" element={<LessonPlayer />} />
        <Route path="*" element={<Landing language={language} />} />
      </Routes>
      <footer className="border-t border-slate-200/80 dark:border-white/10">
        <div className="mx-auto flex max-w-7xl flex-col gap-3 px-5 py-8 text-sm text-slate-500 sm:flex-row sm:items-center sm:justify-between sm:px-8">
          <span>© {new Date().getFullYear()} CzechPath. {t("Your journey to Czech fluency.")}</span>
          <span>{t("CzechPath is a learning platform, not an official government CEFR certificate provider.")}</span>
        </div>
      </footer>
    </div>
  )
}

function Header({ language, setLanguage, dark, setDark }: {
  language: TeachingLanguage
  setLanguage: (language: TeachingLanguage) => void
  dark: boolean
  setDark: (dark: boolean) => void
}) {
  const { t } = useLanguage()
  const [menuOpen, setMenuOpen] = useState(false)
  const [logoutError, setLogoutError] = useState('')
  const { account, logout } = useAuth()
  const [admin, setAdmin] = useState(false)
  const accountId = account?.id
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

  return <header className="sticky top-0 z-20 border-b border-slate-200/70 bg-cream/90 backdrop-blur-xl dark:border-white/10 dark:bg-slateink/90">
    <div className="mx-auto flex h-[72px] max-w-7xl items-center justify-between px-5 sm:px-8">
      <Link to="/" className="flex items-center gap-2.5" aria-label="CzechPath home">
        <span className="grid h-10 w-10 place-items-center rounded-2xl bg-cobalt text-white shadow-lg shadow-cobalt/20">
          <BookOpen size={21} strokeWidth={2.5} />
        </span>
        <span className="text-xl font-extrabold tracking-tight">Czech<span className="text-cobalt">Path</span></span>
      </Link>
      <nav className="hidden items-center gap-8 lg:flex" aria-label="Main navigation">
        <NavLink to="/" className={({ isActive }) => `nav-link ${isActive ? 'nav-active' : ''}`}>{t("Learn")}</NavLink>
        <NavLink to="/courses" className={({ isActive }) => `nav-link ${isActive ? 'nav-active' : ''}`}>{t("Courses")}</NavLink>
        <a href="/#preview" className="nav-link">{t("How it works")}</a>
        <NavLink to="/pricing" className={({ isActive }) => `nav-link ${isActive ? 'nav-active' : ''}`}>{t("Pricing")}</NavLink>
      </nav>
      <div className="hidden items-center gap-3 lg:flex">
        <LanguageSelect language={language} onChange={setLanguage} />
        <button className="icon-button" aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'} onClick={() => setDark(!dark)}>
          {dark ? <Sun size={18} /> : <Moon size={18} />}
        </button>
        {account ? <>
          <NavLink to="/dashboard" className="nav-link">{t("Dashboard")}</NavLink>
          <NavLink to="/flashcards" className="nav-link">{t("Flashcards")}</NavLink>
          <NavLink to="/voice" className="nav-link">{t("Voice practice")}</NavLink>
          <NavLink to="/tutor" className="nav-link">{t("Czech tutor")}</NavLink>
          {admin && <NavLink to="/admin" className="nav-link">Admin</NavLink>}
          <NavLink to="/profile" className="nav-link max-w-36 truncate">{account.displayName}</NavLink>
          <button className="button-secondary !px-4 !py-2.5" onClick={() => void handleLogout()}>{t("Sign out")}</button>
        </> : <>
          <NavLink to="/login" className="nav-link">{t("Sign in")}</NavLink>
          <NavLink to="/register" className="button-primary !px-4 !py-2.5">{t("Create account")}</NavLink>
        </>}
      </div>
      <div className="flex items-center gap-2 lg:hidden">
        <button className="icon-button" aria-label={dark ? 'Switch to light mode' : 'Switch to dark mode'} onClick={() => setDark(!dark)}>
          {dark ? <Sun size={18} /> : <Moon size={18} />}
        </button>
        <button className="icon-button" aria-label={menuOpen ? 'Close menu' : 'Open menu'} onClick={() => setMenuOpen(!menuOpen)}>
          {menuOpen ? <X size={21} /> : <Menu size={21} />}
        </button>
      </div>
    </div>
    {logoutError && <div role="alert" className="mx-auto max-w-7xl px-5 pb-3 text-sm text-rose-700 dark:text-rose-200">{logoutError}</div>}
    {menuOpen && <div className="border-t border-slate-200 px-5 py-4 dark:border-white/10 lg:hidden">
      <div className="flex flex-col gap-4">
        <NavLink onClick={() => setMenuOpen(false)} to="/" className="nav-link">{t("Learn")}</NavLink>
        <NavLink onClick={() => setMenuOpen(false)} to="/courses" className="nav-link">{t("Courses")}</NavLink>
        <a onClick={() => setMenuOpen(false)} href="/#preview" className="nav-link">{t("How it works")}</a>
        <NavLink onClick={() => setMenuOpen(false)} to="/pricing" className="nav-link">{t("Pricing")}</NavLink>
        <LanguageSelect language={language} onChange={setLanguage} />
        {account ? <>
          <NavLink onClick={() => setMenuOpen(false)} to="/profile" className="nav-link">{t("Profile")}</NavLink>
          {admin && <NavLink onClick={() => setMenuOpen(false)} to="/admin" className="nav-link">Admin</NavLink>}
          <NavLink onClick={() => setMenuOpen(false)} to="/flashcards" className="nav-link">{t("Flashcards")}</NavLink>
          <NavLink onClick={() => setMenuOpen(false)} to="/voice" className="nav-link">{t("Voice practice")}</NavLink>
          <NavLink onClick={() => setMenuOpen(false)} to="/tutor" className="nav-link">{t("Czech tutor")}</NavLink>
          <NavLink onClick={() => setMenuOpen(false)} to="/dashboard" className="nav-link">{t("Dashboard")}</NavLink>
          <button className="button-secondary w-full" onClick={() => void handleLogout()}>{t("Sign out")}</button>
        </> : <>
          <NavLink onClick={() => setMenuOpen(false)} to="/login" className="nav-link">{t("Sign in")}</NavLink>
          <NavLink onClick={() => setMenuOpen(false)} to="/register" className="button-primary w-full text-center">{t("Create account")}</NavLink>
        </>}
        <a onClick={() => setMenuOpen(false)} href="/#preview" className="button-secondary w-full text-center">{t("Try preview")}</a>
      </div>
    </div>}
  </header>
}

function LanguageSelect({ language, onChange }: { language: TeachingLanguage; onChange: (language: TeachingLanguage) => void }) {
  const { t } = useLanguage()
  return <label className="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-3 py-2 text-sm font-semibold dark:border-white/10 dark:bg-white/5">
    <Globe2 size={16} className="text-cobalt" />
    <span className="sr-only">{t("Teaching language")}</span>
    <select aria-label="Teaching language" value={language} onChange={(event) => onChange(event.target.value as TeachingLanguage)} className="cursor-pointer bg-transparent outline-none dark:text-white dark:[color-scheme:dark]">
      <option value="en">English</option>
      <option value="hi">हिन्दी</option>
    </select>
  </label>
}

function Landing({ language }: { language: TeachingLanguage }) {
  const { t } = useLanguage()
  return <main>
    <section className="relative overflow-hidden">
      <div className="pointer-events-none absolute -right-28 -top-32 h-96 w-96 rounded-full bg-amber/15 blur-3xl" />
      <div className="pointer-events-none absolute -left-28 top-48 h-80 w-80 rounded-full bg-cobalt/10 blur-3xl" />
      <div className="mx-auto grid max-w-7xl items-center gap-12 px-5 py-16 sm:px-8 sm:py-24 lg:grid-cols-[1.05fr_.95fr] lg:gap-20 lg:py-28">
        <div className="relative">
          <div className="mb-6 inline-flex items-center gap-2 rounded-full border border-amber/30 bg-amber/10 px-4 py-2 text-sm font-bold text-amber-700 dark:text-amber-300">
            <span aria-hidden="true">✦</span> A little Czech, a lot of confidence
          </div>
          <h1 className="max-w-2xl text-5xl font-black leading-[1.04] tracking-tight sm:text-6xl lg:text-[4.35rem]">
            Your journey to <span className="text-cobalt">Czech</span> fluency starts here.
          </h1>
          <p className="mt-6 max-w-xl text-lg leading-8 text-slate-600 dark:text-slate-300">
            Learn real Czech, one joyful step at a time. Bite-sized lessons, helpful practice, and a path from your first ahoj to confident conversation.
          </p>
          <div className="mt-8 flex flex-col gap-3 sm:flex-row">
            <a href="#preview" className="button-primary inline-flex items-center justify-center gap-2">{t("Try the free preview")} <ArrowRight size={18} /></a>
            <a href="/#preview" className="button-secondary inline-flex items-center justify-center">{t("See the 3-word preview")}</a>
          </div>
          <div className="mt-8 flex flex-wrap gap-x-5 gap-y-2 text-sm font-semibold text-slate-600 dark:text-slate-300">
            <span className="inline-flex items-center gap-1.5"><Check size={16} className="text-emerald" /> Start at any level</span>
            <span className="inline-flex items-center gap-1.5"><Check size={16} className="text-emerald" /> Learn in English or Hindi</span>
          </div>
        </div>
        <div className="relative mx-auto w-full max-w-lg">
          <div className="absolute -right-3 top-10 z-10 rotate-6 rounded-2xl bg-amber px-4 py-3 font-extrabold text-slateink shadow-card sm:-right-6">Dobrý den! <span aria-hidden="true">👋</span></div>
          <div className="rounded-[2rem] border border-white bg-white p-5 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-7">
            <div className="flex items-center justify-between">
              <div>
                <p className="text-xs font-bold uppercase tracking-[.18em] text-slate-400">{t("Your first steps")}</p>
                <h2 className="mt-1 text-xl font-extrabold">{t("Czech, made friendly")}</h2>
              </div>
              <span className="rounded-2xl bg-crimson/10 px-3 py-2 text-2xl" aria-label="Czech flag">🇨🇿</span>
            </div>
            <div className="mt-6 space-y-3">
              {previewWords.map((word, index) => <div key={word.czech} className="flex items-center justify-between rounded-2xl bg-cream px-4 py-4 dark:bg-white/5">
                <div>
                  <div className="flex items-baseline gap-2">
                    <span className="text-lg font-extrabold">{word.czech}</span>
                    <span className="text-xs font-medium text-slate-400">{word.pronunciation}</span>
                  </div>
                  <span className="text-sm text-slate-600 dark:text-slate-300">{language === 'en' ? word.english : word.hindi}</span>
                </div>
                <span className={`grid h-9 w-9 place-items-center rounded-xl text-sm font-extrabold ${index === 0 ? 'bg-cobalt text-white' : index === 1 ? 'bg-amber text-slateink' : 'bg-emerald text-white'}`}>{index + 1}</span>
              </div>)}
            </div>
            <div className="mt-5 flex items-center gap-3 rounded-2xl bg-cobalt/5 p-4 dark:bg-cobalt/15">
              <span className="text-2xl">✨</span>
              <p className="text-sm font-semibold leading-5 text-slate-700 dark:text-slate-200">{t("Three useful words down. Your Czech story is just beginning.")}</p>
            </div>
          </div>
          <div className="absolute -bottom-5 -left-4 rounded-2xl bg-white px-4 py-3 shadow-card dark:bg-slate-800 sm:-left-8"><span className="mr-2">🔥</span><span className="font-extrabold">1 day</span><span className="ml-1 text-sm text-slate-500">streak preview</span></div>
        </div>
      </div>
    </section>
    <section id="preview" className="bg-white/70 py-16 dark:bg-white/[.03] sm:py-20">
      <div className="mx-auto max-w-7xl px-5 sm:px-8">
        <div className="mx-auto max-w-2xl text-center">
          <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">{t("Small lessons. Real progress.")}</p>
          <h2 className="mt-3 text-3xl font-black tracking-tight sm:text-4xl">{t("Czech that fits your life")}</h2>
          <p className="mt-4 text-slate-600 dark:text-slate-300">{t("A clear learning path, explanations in the language you know, and practice that helps new words stick.")}</p>
        </div>
        <div className="mt-10 grid gap-5 md:grid-cols-3">
          {[
            ['🧭', t("A path that makes sense"), t("Build your skills step by step, from the very beginning through upper-intermediate Czech.")],
            ['💬', t("Learn your way"), t("Switch between English and Hindi explanations whenever you need a different perspective.")],
            ['🌱', t("Progress that feels good"), t("Short practice sessions help you build a steady habit without overwhelming your day.")],
          ].map(([icon, title, text]) => <article key={title} className="rounded-3xl border border-slate-100 bg-white p-6 shadow-card/40 dark:border-white/10 dark:bg-white/5">
            <span className="text-3xl" aria-hidden="true">{icon}</span>
            <h3 className="mt-4 text-lg font-extrabold">{title}</h3>
            <p className="mt-2 leading-6 text-slate-600 dark:text-slate-300">{text}</p>
          </article>)}
        </div>
      </div>
    </section>
    <section className="mx-auto max-w-7xl px-5 py-16 sm:px-8 sm:py-20">
      <div className="flex flex-col items-start justify-between gap-6 rounded-[2rem] bg-cobalt px-7 py-9 text-white sm:flex-row sm:items-center sm:px-10 sm:py-12">
        <div><p className="font-bold text-white/70">{t("Your next chapter starts with ahoj.")}</p><h2 className="mt-2 text-3xl font-black">{t("Ready to find your CzechPath?")}</h2></div>
        <Link to="/pricing" className="inline-flex shrink-0 items-center gap-2 rounded-2xl bg-white px-5 py-3.5 font-extrabold text-cobalt hover:bg-cream">{t("Explore pricing")} <ArrowRight size={18} /></Link>
      </div>
    </section>
  </main>
}

function PricingPage() {
  const { t } = useLanguage()
  const [pricing, setPricing] = useState<Pricing[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const controller = new AbortController()
    fetch('/api/public/pricing', { signal: controller.signal })
      .then((response) => {
        if (!response.ok) throw new Error(`Pricing service returned ${response.status}`)
        return response.json() as Promise<Pricing[]>
      })
      .then(setPricing)
      .catch((reason: unknown) => {
        if (reason instanceof DOMException && reason.name === 'AbortError') return
        setError('Regional pricing is temporarily unavailable. Please try again when the service is online.')
      })
      .finally(() => setLoading(false))
    return () => controller.abort()
  }, [])

  return <main className="mx-auto min-h-[70vh] max-w-7xl px-5 py-16 sm:px-8 sm:py-24">
    <div className="mx-auto max-w-3xl text-center">
      <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">{t("One payment. Keep learning.")}</p>
      <h1 className="mt-3 text-4xl font-black tracking-tight sm:text-5xl">{t("Simple, regional pricing")}</h1>
      <p className="mt-5 text-lg leading-8 text-slate-600 dark:text-slate-300">{t("Planned lifetime pricing: ₹499 INR in India and 200 CZK in every other country.")}</p>
    </div>
    <div className="mx-auto mt-10 max-w-3xl rounded-[2rem] border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-10">
      <div className="flex flex-col justify-between gap-4 border-b border-slate-100 pb-6 dark:border-white/10 sm:flex-row sm:items-center">
        <div><span className="inline-flex rounded-full bg-emerald/10 px-3 py-1 text-xs font-extrabold uppercase tracking-wide text-emerald">{t("Planned lifetime access")}</span><h2 className="mt-3 text-2xl font-black">{t("CzechPath, all the way")}</h2></div>
        <div className="text-left sm:text-right"><span className="text-sm font-semibold text-slate-500">{t("One-time lifetime price")}</span><div className="text-3xl font-black text-cobalt">{t("Price preview")}</div></div>
      </div>
      <ul className="grid gap-3 py-6 text-sm font-semibold sm:grid-cols-2">
        {['Planned CEFR learning path from A0 to B2', 'Designed for English or Hindi learners', 'Planned lessons, practice, and revision', 'One-time lifetime price; no subscription'].map((feature) => <li key={feature} className="flex items-start gap-2"><Check size={18} className="mt-0.5 shrink-0 text-emerald" />{t(feature)}</li>)}
      </ul>
      {loading ? <div role="status" className="rounded-2xl bg-cream p-4 text-sm text-slate-500 dark:bg-white/5">{t("Loading regional prices…")}</div> :
        error ? <div role="alert" className="rounded-2xl bg-rose-50 p-4 text-sm font-medium text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{t(error)}</div> :
          <div className="grid gap-3 sm:grid-cols-2" aria-label="Regional pricing">
            {pricing.map((item) => <div key={item.regionCode} className="flex items-center justify-between rounded-2xl bg-cream px-4 py-3 dark:bg-white/5">
              <span className="font-bold">{t(regionLabel(item.regionCode))}</span><span className="font-extrabold text-cobalt">{item.displayAmount}</span>
            </div>)}
          </div>}
      <PaymentPanel />
    </div>
  </main>
}

function regionLabel(code: string) {
  const labels: Record<string, string> = { IN: 'India', DEFAULT: 'All other countries' }
  return labels[code] ?? code
}

const inputClass = 'mt-1 w-full rounded-xl border border-slate-200 bg-white px-4 py-3 text-slateink outline-none focus:border-cobalt focus:ring-4 focus:ring-cobalt/15 dark:border-white/15 dark:bg-slate-900 dark:text-white'

function AuthPanel({ title, children }: { title: string; children: ReactNode }) {
  const { t } = useLanguage()
  return <main className="mx-auto flex min-h-[70vh] max-w-xl items-center px-5 py-12 sm:px-8">
    <section className="w-full rounded-[2rem] border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-10">
      <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">{t("CzechPath account")}</p>
      <h1 className="mt-2 text-3xl font-black">{title}</h1>
      {children}
    </section>
  </main>
}

function FormMessage({ error, success }: { error: string; success: string }) {
  if (error) return <p role="alert" className="mt-4 rounded-xl bg-rose-50 p-3 text-sm font-medium text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>
  if (success) return <p role="status" className="mt-4 rounded-xl bg-emerald/10 p-3 text-sm font-medium text-emerald-800 dark:text-emerald-200">{success}</p>
  return null
}

function LoginPage() {
  const { t } = useLanguage()
  const { account, login } = useAuth()
  const navigate = useNavigate()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  if (account) return <Navigate to="/profile" replace />

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    try {
      await login(String(data.get('email')), String(data.get('password')))
      navigate('/profile')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not sign in.')
    } finally {
      setBusy(false)
    }
  }

  return <AuthPanel title={t("Welcome back")}>
    <form className="mt-6 space-y-4" onSubmit={submit}>
      <label className="block text-sm font-bold">{t("Email")}
        <input className={inputClass} type="email" name="email" autoComplete="email" required maxLength={254} />
      </label>
      <label className="block text-sm font-bold">{t("Password")}
        <input className={inputClass} type="password" name="password" autoComplete="current-password" required maxLength={72} />
      </label>
      <FormMessage error={error} success="" />
      <button className="button-primary w-full" type="submit" disabled={busy}>{busy ? 'Signing in…' : t("Sign in")}</button>
    </form>
    <p className="mt-5 text-sm text-slate-600 dark:text-slate-300"><Link className="font-bold text-cobalt" to="/forgot-password">{t("Forgot your password?")}</Link></p>
    <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">{t("New to CzechPath?")} <Link className="font-bold text-cobalt" to="/register">{t("Create an account")}</Link></p>
    <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">Need another verification email? <Link className="font-bold text-cobalt" to="/forgot-password">Request account help</Link></p>
  </AuthPanel>
}

function RegisterPage() {
  const { t } = useLanguage()
  const { account, register, resendVerification } = useAuth()
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [email, setEmail] = useState('')
  const [busy, setBusy] = useState(false)
  if (account) return <Navigate to="/profile" replace />

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const displayName = String(data.get('displayName')).trim()
    const address = String(data.get('email')).trim()
    const password = String(data.get('password'))
    if (password !== String(data.get('confirmPassword'))) {
      setError('The passwords do not match.')
      return
    }
    setBusy(true)
    setError('')
    try {
      setEmail(address)
      setSuccess(await register(displayName, address, password))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not create the account.')
    } finally {
      setBusy(false)
    }
  }

  async function resend() {
    setError('')
    try {
      setSuccess(await resendVerification(email))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not send a verification email.')
    }
  }

  return <AuthPanel title={t("Create your account")}>
    <p className="mt-2 text-sm leading-6 text-slate-600 dark:text-slate-300">Use an email you can open in the local Mailpit inbox to verify your account.</p>
    {success ? <>
      <FormMessage error={error} success={success} />
      <button className="button-secondary mt-4 w-full" type="button" onClick={() => void resend()}>{t("Send verification link again")}</button>
    </> : <form className="mt-6 space-y-4" onSubmit={submit}>
      <label className="block text-sm font-bold">{t("Name")}
        <input className={inputClass} type="text" name="displayName" autoComplete="name" required maxLength={100} />
      </label>
      <label className="block text-sm font-bold">{t("Email")}
        <input className={inputClass} type="email" name="email" autoComplete="email" required maxLength={254} />
      </label>
      <label className="block text-sm font-bold">{t("Password")}
        <input className={inputClass} type="password" name="password" autoComplete="new-password" required minLength={12} maxLength={72} />
        <span className="mt-1 block text-xs font-normal text-slate-500">{t("Use at least 12 characters.")}</span>
      </label>
      <label className="block text-sm font-bold">{t("Confirm password")}
        <input className={inputClass} type="password" name="confirmPassword" autoComplete="new-password" required minLength={12} maxLength={72} />
      </label>
      <FormMessage error={error} success="" />
      <button className="button-primary w-full" type="submit" disabled={busy}>{busy ? 'Creating account…' : t("Create account")}</button>
    </form>}
    <p className="mt-5 text-sm text-slate-600 dark:text-slate-300">{t("Already registered?")} <Link className="font-bold text-cobalt" to="/login">{t("Sign in")}</Link></p>
  </AuthPanel>
}

function VerifyEmailPage() {
  const { t } = useLanguage()
  const { verifyEmail } = useAuth()
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const [message, setMessage] = useState('Verifying your email…')
  const [error, setError] = useState('')
  const started = useRef(false)

  useEffect(() => {
    if (!token) {
      setError('The verification link is missing its token.')
      return
    }
    if (started.current) return
    started.current = true
    verifyEmail(token).then(setMessage).catch((reason: unknown) => {
      setError(reason instanceof Error ? reason.message : 'Could not verify this email.')
    })
  }, [token, verifyEmail])

  return <AuthPanel title={t("Verify your email")}>
    <FormMessage error={error} success={error ? '' : message} />
    {!error && <p className="mt-5 text-sm text-slate-600 dark:text-slate-300"><Link className="font-bold text-cobalt" to="/login">{t("Continue to sign in")}</Link></p>}
  </AuthPanel>
}

function ForgotPasswordPage() {
  const { t } = useLanguage()
  const { requestPasswordReset } = useAuth()
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const email = String(new FormData(event.currentTarget).get('email'))
    setBusy(true)
    setError('')
    try {
      setSuccess(await requestPasswordReset(email))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not request a password reset.')
    } finally {
      setBusy(false)
    }
  }

  return <AuthPanel title={t("Reset your password")}>
    <p className="mt-2 text-sm leading-6 text-slate-600 dark:text-slate-300">Enter your account email. If it is verified, a reset link will be sent to Mailpit.</p>
    <form className="mt-6 space-y-4" onSubmit={submit}>
      <label className="block text-sm font-bold">{t("Email")}
        <input className={inputClass} type="email" name="email" autoComplete="email" required maxLength={254} />
      </label>
      <FormMessage error={error} success={success} />
      <button className="button-primary w-full" type="submit" disabled={busy}>{busy ? 'Sending…' : t("Send reset link")}</button>
    </form>
    <p className="mt-5 text-sm text-slate-600 dark:text-slate-300"><Link className="font-bold text-cobalt" to="/login">{t("Back to sign in")}</Link></p>
  </AuthPanel>
}

function ResetPasswordPage() {
  const { t } = useLanguage()
  const { resetPassword } = useAuth()
  const [params] = useSearchParams()
  const token = params.get('token') ?? ''
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    const password = String(data.get('password'))
    if (password !== String(data.get('confirmPassword'))) {
      setError('The passwords do not match.')
      return
    }
    setBusy(true)
    setError('')
    try {
      setSuccess(await resetPassword(token, password))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not reset the password.')
    } finally {
      setBusy(false)
    }
  }

  return <AuthPanel title={t("Choose a new password")}>
    {!token ? <FormMessage error="This reset link is missing its token." success="" /> : <>
      <form className="mt-6 space-y-4" onSubmit={submit}>
        <label className="block text-sm font-bold">{t("New password")}
          <input className={inputClass} type="password" name="password" autoComplete="new-password" required minLength={12} maxLength={72} />
        </label>
        <label className="block text-sm font-bold">{t("Confirm new password")}
          <input className={inputClass} type="password" name="confirmPassword" autoComplete="new-password" required minLength={12} maxLength={72} />
        </label>
        <FormMessage error={error} success={success} />
        <button className="button-primary w-full" type="submit" disabled={busy}>{busy ? 'Updating…' : t("Update password")}</button>
      </form>
      {success && <p className="mt-5 text-sm"><Link className="font-bold text-cobalt" to="/login">Sign in with the new password</Link></p>}
    </>}
  </AuthPanel>
}

function ProfileRoute() {
  const { account, loading } = useAuth()
  if (loading) return <main className="mx-auto max-w-3xl px-5 py-16"><p role="status">Loading your account…</p></main>
  if (!account) return <Navigate to="/login" replace />
  return <ProfilePage />
}

function ProfilePage() {
  const { t } = useLanguage()
  const { account, updateAccount, uploadAvatar } = useAuth()
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [busy, setBusy] = useState(false)

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const file = new FormData(event.currentTarget).get('avatar')
    if (!(file instanceof File) || file.size === 0) {
      setError('Choose a PNG or JPEG image first.')
      return
    }
    setBusy(true)
    setError('')
    setSuccess('')
    try {
      await uploadAvatar(file)
      setSuccess('Your profile photo was updated.')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not upload your profile photo.')
    } finally {
      setBusy(false)
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    setBusy(true)
    setError('')
    setSuccess('')
    try {
      await updateAccount({
        displayName: String(data.get('displayName')).trim(),
        teachingLanguage: String(data.get('teachingLanguage')) as TeachingLanguage,
        dailyXpGoal: Number(data.get('dailyXpGoal')),
        timezone: String(data.get('timezone')).trim(),
        voiceGender: String(data.get('voiceGender')) as 'FEMALE' | 'MALE',
      })
      setSuccess(t("Your profile and preferences were saved."))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not save your profile.')
    } finally {
      setBusy(false)
    }
  }

  return <AuthPanel title={t("Your learner profile")}>
    <p className="mt-2 break-all text-sm text-slate-600 dark:text-slate-300">{account?.email} · {account?.emailVerified ? t('Verified') : t('Not verified')}</p>
    <form className="mt-5 space-y-3" onSubmit={upload}>
      {account?.avatarUrl && <img src={account.avatarUrl} alt="Your profile" className="h-20 w-20 rounded-full object-cover" />}
      <label className="block text-sm font-bold">Profile photo (PNG or JPEG, up to 2 MB)
        <input className={`${inputClass} file:mr-3 file:rounded-lg file:border-0 file:bg-cobalt/10 file:px-3 file:py-2 file:font-bold file:text-cobalt`} type="file" name="avatar" accept="image/png,image/jpeg" required />
      </label>
      <button className="button-secondary w-full" type="submit" disabled={busy}>{busy ? 'Uploading…' : t("Upload photo")}</button>
    </form>
    <form className="mt-6 space-y-4" onSubmit={submit}>
      <label className="block text-sm font-bold">{t("Display name")}
        <input className={inputClass} type="text" name="displayName" defaultValue={account?.displayName} required maxLength={100} />
      </label>
      <label className="block text-sm font-bold">{t("Teaching language")}
        <select className={inputClass} name="teachingLanguage" defaultValue={account?.teachingLanguage}>
          <option value="en">English</option><option value="hi">हिन्दी</option>
        </select>
      </label>
      <label className="block text-sm font-bold">{t("Daily learning goal (XP)")}
        <input className={inputClass} type="number" name="dailyXpGoal" min={10} max={1000} step={10} defaultValue={account?.dailyXpGoal} required />
      </label>
      <label className="block text-sm font-bold">{t("Timezone")}
        <input className={inputClass} type="text" name="timezone" defaultValue={account?.timezone} maxLength={64} placeholder="Europe/Prague" required />
      </label>
      <label className="block text-sm font-bold">{t("Preferred voice")}
        <select className={inputClass} name="voiceGender" defaultValue={account?.voiceGender}>
          <option value="FEMALE">{t("Female")}</option><option value="MALE">{t("Male")}</option>
        </select>
      </label>
      <FormMessage error={error} success={success} />
      <button className="button-primary w-full" type="submit" disabled={busy}>{busy ? 'Saving…' : t("Save profile")}</button>
    </form>
  </AuthPanel>
}

type CourseSummary = {
  id: number
  slug: string
  cefrCode: string
  sortOrder: number
  title: string
  description: string
}

type LessonSummary = {
  id: number
  slug: string
  sortOrder: number
  title: string
  objective: string
  preview: boolean
  estimatedMinutes: number
  status: string
}

type UnitSummary = {
  id: number
  slug: string
  sortOrder: number
  title: string
  description: string
  lessons: LessonSummary[]
}

type CourseDetail = CourseSummary & { units: UnitSummary[] }

type Exercise = {
  id: number
  exerciseType: string
  sortOrder: number
  promptCzech: string
  promptText: string
  options: string[]
  matchOptions?: string[]
  passage?: string | null
}

type LessonDetail = {
  id: number
  slug: string
  title: string
  objective: string
  summary: string
  preview: boolean
  premiumLocked: boolean
  estimatedMinutes: number
  sections: { id: number; sectionType: string; sortOrder: number; title: string; body: string }[]
  vocabulary: { id: number; czechText: string; audioUrl?: string | null; pronunciation: string; czechExample: string; primaryText: string; secondaryText: string }[]
  exercises: Exercise[]
}

function CourseCatalogue() {
  const { language, t } = useLanguage()
  const [courses, setCourses] = useState<CourseSummary[]>([])
  const [error, setError] = useState('')

  useEffect(() => {
    fetch(`/api/curriculum/courses?language=${language}`)
      .then(async (response) => {
        if (!response.ok) throw new Error(`Could not load courses (${response.status}).`)
        return await response.json() as CourseSummary[]
      })
      .then(setCourses)
      .catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Could not load courses.'))
  }, [language])

  return <main className="mx-auto min-h-[70vh] max-w-7xl px-5 py-12 sm:px-8 sm:py-16">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div>
        <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">{t("CEFR learning paths")}</p>
        <h1 className="mt-2 text-4xl font-black">{t("Course catalogue")}</h1>
      </div>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>}
    <div className="mt-8 grid gap-5 md:grid-cols-2 lg:grid-cols-3">
      {courses.map((course) => <article key={course.id} className="rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
        <div className="flex items-center justify-between">
          <span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-black text-cobalt">{course.cefrCode}</span>
          <span className="text-xs font-bold text-slate-400">Level {course.sortOrder + 1}</span>
        </div>
        <h2 className="mt-4 text-xl font-black">{course.title}</h2>
        <p className="mt-3 min-h-20 text-sm leading-6 text-slate-600 dark:text-slate-300">{course.description}</p>
        <Link to={`/courses/${course.slug}`} className="button-primary mt-5 inline-flex w-full justify-center">{t("Open learning path")}</Link>
      </article>)}
    </div>
  </main>
}

function LearningPath() {
  const { slug = '' } = useParams()
  const { language, t } = useLanguage()
  const [course, setCourse] = useState<CourseDetail | null>(null)
  const [error, setError] = useState('')

  useEffect(() => {
    fetch(`/api/curriculum/courses/${slug}?language=${language}`)
      .then(async (response) => {
        if (!response.ok) throw new Error(`Could not load this learning path (${response.status}).`)
        return await response.json() as CourseDetail
      })
      .then(setCourse)
      .catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Could not load this learning path.'))
  }, [slug, language])

  return <main className="mx-auto min-h-[70vh] max-w-5xl px-5 py-12 sm:px-8 sm:py-16">
    <Link to="/courses" className="text-sm font-bold text-cobalt">{t("← All courses")}</Link>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700">{error}</p>}
    {course && <>
      <div className="mt-5 flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
        <div><span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-black text-cobalt">{course.cefrCode}</span><h1 className="mt-3 text-4xl font-black">{course.title}</h1><p className="mt-3 max-w-2xl text-slate-600 dark:text-slate-300">{course.description}</p></div>
      </div>
      <div className="mt-8 space-y-5">
        {course.units.map((unit) => <section key={unit.id} className="rounded-3xl border border-slate-100 bg-white p-5 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-7">
          <h2 className="text-xl font-black">{unit.title}</h2>
          {unit.description && <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">{unit.description}</p>}
          <div className="mt-5 space-y-3">
            {unit.lessons.map((lesson) => <Link key={lesson.id} to={`/lessons/${lesson.slug}`} className="flex items-center justify-between gap-4 rounded-2xl bg-cream px-4 py-4 transition hover:bg-cobalt/5 dark:bg-white/5">
              <div><p className="font-extrabold">{lesson.title}</p><p className="mt-1 text-sm text-slate-500">{lesson.objective}</p></div>
              <div className="shrink-0 text-right"><span className={`block rounded-full px-3 py-1 text-xs font-black ${lesson.preview ? 'bg-emerald/10 text-emerald' : 'bg-amber/10 text-amber-700'}`}>{lesson.preview ? 'Free preview' : t("Premium")}</span><span className="mt-1 block text-xs text-slate-400">{lesson.estimatedMinutes} min</span></div>
            </Link>)}
          </div>
        </section>)}
      </div>
    </>}
  </main>
}

function DashboardRoute() {
  const { t } = useLanguage()
  const { account, loading } = useAuth()
  if (loading) return <main className="mx-auto max-w-5xl px-5 py-16"><p role="status">{t("Loading dashboard…")}</p></main>
  if (!account) return <Navigate to="/login" replace />
  return <Dashboard />
}

function Dashboard() {
  const { t } = useLanguage()
  const [dashboard, setDashboard] = useState<{
    totalXp:number; level:number; xpIntoLevel:number; xpForNextLevel:number; levelProgressPercent:number
    currentStreak:number; longestStreak:number; dailyXpGoal:number; weeklyXpGoal:number; weeklyXp:number
    lessonsCompleted:number; exercisesCompleted:number; accuracyPercent:number
    cefrProgress:{code:string;completed:number;total:number;percent:number}[]
    achievements:{code:string;name:string;description:string;icon:string;unlocked:boolean;unlockedAt:string|null}[]
    notifications:{id:number;type:string;title:string;message:string;read:boolean;createdAt:string}[]
    unreadNotifications:number
    weeklyActivity:{date:string;xp:number;exercises:number;lessons:number}[]
  }|null>(null)
  const [leaderboard, setLeaderboard] = useState<{weekStart:string;entries:{rank:number;displayName:string;weeklyXp:number;isCurrentUser:boolean}[]}|null>(null)
  const [error, setError] = useState('')
  const [privacyBusy, setPrivacyBusy] = useState(false)

  useEffect(() => {
    Promise.all([
      fetch('/api/gamification/progress', { credentials: 'same-origin' }).then(async (response) => {
        if (!response.ok) throw new Error(`Could not load progress (${response.status}).`)
        return await response.json()
      }),
      fetch('/api/gamification/leaderboard', { credentials: 'same-origin' }).then(async (response) => {
        if (!response.ok) throw new Error(`Could not load leaderboard (${response.status}).`)
        return await response.json()
      }),
    ]).then(([progress, board]) => {
      setDashboard(progress)
      setLeaderboard(board)
    }).catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Could not load dashboard.'))
  }, [])

  async function markRead(id: number) {
    try {
      const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
      const csrf = await csrfResponse.json() as { token: string }
      const response = await fetch(`/api/gamification/notifications/${id}/read`, {
        method: 'PUT',
        credentials: 'same-origin',
        headers: { 'X-XSRF-TOKEN': csrf.token },
      })
      if (!response.ok) throw new Error('Could not mark notification as read.')
      setDashboard((current) => current ? {
        ...current,
        unreadNotifications: Math.max(0, current.unreadNotifications - 1),
        notifications: current.notifications.map((notification) =>
          notification.id === id ? { ...notification, read: true } : notification),
      } : current)
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not update notification.')
    }
  }

  async function setLeaderboardPrivacy(participate: boolean) {
    setPrivacyBusy(true)
    setError('')
    try {
      const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
      const csrf = await csrfResponse.json() as { token: string }
      const response = await fetch('/api/gamification/privacy', {
        method: 'PUT',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.token },
        body: JSON.stringify({ participate, displayNameMode: 'DISPLAY_NAME' }),
      })
      if (!response.ok) throw new Error('Could not update leaderboard privacy.')
      const boardResponse = await fetch('/api/gamification/leaderboard', { credentials: 'same-origin' })
      if (boardResponse.ok) setLeaderboard(await boardResponse.json())
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not update privacy.')
    } finally {
      setPrivacyBusy(false)
    }
  }

  return <main className="mx-auto min-h-[70vh] max-w-6xl px-5 py-12 sm:px-8 sm:py-16">
    <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">{t("Student dashboard")}</p>
    <h1 className="mt-2 text-4xl font-black">{t("Your learning journey")}</h1>
    <div className="mt-5 flex flex-wrap gap-3">
      <Link to="/flashcards" className="button-primary inline-flex">{t("Review flashcards")}</Link>
      <Link to="/voice" className="button-secondary inline-flex">{t("Listening & speaking")}</Link>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700">{error}</p>}
    {dashboard && <>
      <div className="mt-8 grid gap-4 sm:grid-cols-3">
        {[[t("Total XP"), dashboard.totalXp], [t("Current level"), dashboard.level], [t("Lessons completed"), dashboard.lessonsCompleted], [t("Exercises completed"), dashboard.exercisesCompleted], [t("Accuracy"), dashboard.accuracyPercent + '%'], [t("Streak"), dashboard.currentStreak + ' ' + t('days')]].map(([label,value]) => <div key={String(label)} className="rounded-3xl bg-white p-5 shadow-card dark:bg-white/5"><p className="text-sm text-slate-500">{label}</p><p className="mt-2 text-3xl font-black text-cobalt">{value}</p></div>)}
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-[1.25fr_.75fr]">
        <section className="rounded-3xl bg-cobalt p-6 text-white shadow-card">
          <div className="flex items-end justify-between gap-4"><div><p className="text-sm font-bold text-white/70">{t('Level')} {dashboard.level}</p><h2 className="mt-1 text-2xl font-black">{dashboard.totalXp} {t('total XP')}</h2></div><span className="text-sm font-bold">{dashboard.xpIntoLevel}/{dashboard.xpForNextLevel} XP</span></div>
          <div className="mt-5 h-3 overflow-hidden rounded-full bg-white/20"><div className="h-full rounded-full bg-amber transition-all duration-700" style={{ width: `${dashboard.levelProgressPercent}%` }} /></div>
        </section>
        <section className="rounded-3xl bg-white p-6 shadow-card dark:bg-white/5">
          <p className="text-sm font-bold text-slate-500">{t("Weekly goal")}</p>
          <p className="mt-2 text-2xl font-black">{dashboard.weeklyXp} / {dashboard.weeklyXpGoal} XP</p>
          <div className="mt-4 h-3 overflow-hidden rounded-full bg-slate-100 dark:bg-white/10"><div className="h-full rounded-full bg-emerald transition-all" style={{ width: `${Math.min(100, dashboard.weeklyXpGoal ? dashboard.weeklyXp * 100 / dashboard.weeklyXpGoal : 0)}%` }} /></div>
          <p className="mt-3 text-sm text-slate-500">{dashboard.weeklyXp >= dashboard.weeklyXpGoal ? 'Weekly goal completed' : `${Math.max(0, dashboard.weeklyXpGoal - dashboard.weeklyXp)} ${t('XP remaining')}`}</p>
        </section>
      </div>
      <section className="mt-6 rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
        <div className="flex items-center justify-between"><h2 className="text-xl font-black">{t("Weekly activity")}</h2><span className="text-sm font-bold text-cobalt">{dashboard.weeklyXp} XP</span></div>
        <div className="mt-5 grid grid-cols-7 gap-2">
          {dashboard.weeklyActivity.map((day) => <div key={day.date} className="text-center"><div className="mx-auto flex h-20 items-end rounded-xl bg-slate-100 p-1 dark:bg-white/10"><div className="w-full rounded-lg bg-cobalt transition-all" style={{ height: `${day.xp ? Math.max(12, Math.min(100, day.xp * 2)) : 4}%` }} /></div><span className="mt-2 block text-xs font-bold text-slate-500">{day.date.slice(5)}</span></div>)}
        </div>
      </section>
      <section className="mt-6 rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
        <h2 className="text-xl font-black">{t("CEFR progress")}</h2>
        <div className="mt-5 space-y-4">{dashboard.cefrProgress.map((level) => <div key={level.code}><div className="flex justify-between text-sm"><span className="font-bold">{level.code}</span><span className="text-slate-500">{level.completed}/{level.total} {t('lessons')}</span></div><div className="mt-2 h-2.5 overflow-hidden rounded-full bg-slate-100 dark:bg-white/10"><div className="h-full rounded-full bg-emerald" style={{ width: `${level.percent}%` }} /></div></div>)}</div>
      </section>
      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
          <div className="flex items-center justify-between"><h2 className="text-xl font-black">{t("Achievements")}</h2><span className="text-sm text-slate-500">{dashboard.achievements.filter((item) => item.unlocked).length}/{dashboard.achievements.length}</span></div>
          <div className="mt-5 grid gap-3 sm:grid-cols-2">{dashboard.achievements.map((item) => <article key={item.code} className={`rounded-2xl p-4 ${item.unlocked ? 'bg-amber/10' : 'bg-slate-50 opacity-60 dark:bg-white/5'}`}><p className="font-black">{item.unlocked ? '🏆' : '🔒'} {item.name}</p><p className="mt-1 text-xs leading-5 text-slate-500">{item.description}</p></article>)}</div>
        </section>
        <section className="rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
          <div className="flex items-center justify-between"><h2 className="text-xl font-black">{t("Notifications")}</h2><span className="rounded-full bg-crimson/10 px-3 py-1 text-xs font-bold text-crimson">{dashboard.unreadNotifications} {t('unread')}</span></div>
          <div className="mt-4 space-y-3">{dashboard.notifications.length === 0 ? <p className="text-sm text-slate-500">{t("No notifications yet.")}</p> : dashboard.notifications.map((item) => <button type="button" key={item.id} onClick={() => void markRead(item.id)} className={`w-full rounded-2xl p-4 text-left ${item.read ? 'bg-slate-50 dark:bg-white/5' : 'bg-cobalt/5 ring-1 ring-cobalt/20'}`}><p className="font-bold">{item.title}</p><p className="mt-1 text-sm text-slate-500">{item.message}</p></button>)}</div>
        </section>
      </div>
      {leaderboard && <section className="mt-6 rounded-3xl border border-slate-100 bg-white p-6 shadow-card dark:border-white/10 dark:bg-white/5">
        <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center"><div><p className="text-xs font-bold uppercase text-slate-400">{t("Weekly leaderboard")}</p><h2 className="mt-1 text-xl font-black">{t("Top learners")}</h2></div><div className="flex gap-2"><button type="button" disabled={privacyBusy} className="button-secondary !px-3 !py-2 text-sm" onClick={() => void setLeaderboardPrivacy(false)}>{t("Hide me")}</button><button type="button" disabled={privacyBusy} className="button-primary !px-3 !py-2 text-sm" onClick={() => void setLeaderboardPrivacy(true)}>Show me</button></div></div>
        <div className="mt-5 space-y-2">{leaderboard.entries.length === 0 ? <p className="text-sm text-slate-500">{t("No ranked activity for this week yet.")}</p> : leaderboard.entries.map((entry) => <div key={entry.rank} className={`flex items-center justify-between rounded-2xl px-4 py-3 ${entry.isCurrentUser ? 'bg-cobalt text-white' : 'bg-slate-50 dark:bg-white/5'}`}><span className="font-black">#{entry.rank} {entry.displayName}</span><span className="font-bold">{entry.weeklyXp} XP</span></div>)}</div>
      </section>}
    </>}
  </main>
}

function LessonPlayer() {
  const { slug = '' } = useParams()
  const { language, t } = useLanguage()
  const [lesson, setLesson] = useState<LessonDetail | null>(null)
  const [error, setError] = useState('')
  const [answers, setAnswers] = useState<Record<number | string, string>>({})
  const [completion, setCompletion] = useState('')
  const [exerciseFeedback, setExerciseFeedback] = useState<Record<number, { correct: boolean; score: number; feedback: string; correctAnswer: string }>>({})
  const [orderAnswers, setOrderAnswers] = useState<Record<number, string[]>>({})
  const [currentExerciseIndex, setCurrentExerciseIndex] = useState(0)
  const { account } = useAuth()
  const navigate = useNavigate()

  useEffect(() => {
    setError('')
    setCompletion('')
    setAnswers({})
    setOrderAnswers({})
    setExerciseFeedback({})
    setCurrentExerciseIndex(0)
    fetch(`/api/curriculum/lessons/${slug}?language=${language}`, { credentials: 'same-origin' })
      .then(async (response) => {
        if (response.status === 403) throw new Error(t("This premium lesson requires lifetime access."))
        if (response.status === 401) throw new Error(t("Sign in to open this premium lesson."))
        if (!response.ok) throw new Error(`Could not load the lesson (${response.status}).`)
        return await response.json() as LessonDetail
      })
      .then(setLesson)
      .catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Could not load the lesson.'))
  }, [slug, language])

  async function completeLesson() {
    setError('')
    setCompletion('')
    try {
      const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
      const csrf = await csrfResponse.json() as { token: string }
      const body = { answers: (lesson?.exercises ?? []).map((exercise) => ({ exerciseId: exercise.id, answer: answers[exercise.id] ?? '' })) }
      const response = await fetch(`/api/curriculum/lessons/${slug}/complete`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.token },
        body: JSON.stringify(body),
      })
      if (!response.ok) {
        const payload = await response.json() as { message?: string }
        throw new Error(payload.message ?? 'Lesson completion failed.')
      }

      setCompletion(t("Lesson completed. Your progress and XP are saved."))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Lesson completion failed.')
    }
  }

  async function submitExercise(exercise: Exercise) {
    setError('')
    try {
      let answer = answers[exercise.id] ?? ''
      if (exercise.exerciseType === 'SENTENCE_ORDERING' || exercise.exerciseType === 'SENTENCE_CONSTRUCTION') {
        answer = JSON.stringify(orderAnswers[exercise.id] ?? [])
      }
      if (exercise.exerciseType === 'WORD_MATCHING') {
        const pairs: Record<string, string> = {}
        exercise.options.forEach((czech) => {
          pairs[czech] = answers[exercise.id + '_' + czech] ?? ''
        })
        answer = JSON.stringify(pairs)
      }
      const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'same-origin' })
      const csrf = await csrfResponse.json() as { token: string }
      const response = await fetch(`/api/curriculum/exercises/${exercise.id}/submit`, {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.token },
        body: JSON.stringify({ answer, language }),
      })
      const payload = await response.json() as {
        correct: boolean
        scorePercent: number
        feedback: string
        correctAnswer: string
        message?: string
      }
      if (!response.ok) throw new Error(payload.message ?? 'Exercise submission failed.')
      setExerciseFeedback((current) => ({
        ...current,
        [exercise.id]: {
          correct: payload.correct,
          score: payload.scorePercent,
          feedback: payload.feedback,
          correctAnswer: payload.correctAnswer,
        },
      }))
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Exercise submission failed.')
    }
  }

  function startSpeaking(exercise: Exercise) {
    const speechWindow = window as typeof window & {
      SpeechRecognition?: new () => {
        lang: string
        interimResults: boolean
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void
        onerror: () => void
        start: () => void
      }
      webkitSpeechRecognition?: new () => {
        lang: string
        interimResults: boolean
        onresult: (event: { results: ArrayLike<ArrayLike<{ transcript: string }>> }) => void
        onerror: () => void
        start: () => void
      }
    }
    const Recognition = speechWindow.SpeechRecognition ?? speechWindow.webkitSpeechRecognition
    if (!Recognition) {
      setError('Speech recognition is not supported by this browser. Text comparison can still be used by typing the phrase.')
      return
    }
    const recognition = new Recognition()
    recognition.lang = 'cs-CZ'
    recognition.interimResults = false
    recognition.onresult = (event) => {
      const transcript = event.results[0]?.[0]?.transcript ?? ''
      setAnswers((current) => ({ ...current, [exercise.id]: transcript }))
    }
    recognition.onerror = () => setError('Speech recognition was unavailable. Please retry or type the phrase.')
    recognition.start()
  }

  return <main className="mx-auto min-h-[70vh] max-w-4xl px-5 py-10 sm:px-8 sm:py-14">
    <div className="flex items-center justify-between gap-4">
      <button type="button" className="text-sm font-bold text-cobalt" onClick={() => navigate(-1)}>{t("← Back")}</button>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}{lesson === null && !account && <span className="block"><Link className="font-bold text-cobalt" to="/pricing">{t("View lifetime pricing")}</Link></span>}</p>}
    {lesson && <>
      <article className="mt-6">
        <span className={`rounded-full px-3 py-1 text-xs font-black ${lesson.preview ? 'bg-emerald/10 text-emerald' : 'bg-cobalt/10 text-cobalt'}`}>{lesson.preview ? 'Free preview' : t("Lifetime lesson")}</span>
        <h1 className="mt-4 text-4xl font-black">{lesson.title}</h1>
        <p className="mt-3 text-lg text-slate-600 dark:text-slate-300">{lesson.objective}</p>
        {lesson.summary && <p className="mt-3 text-sm leading-6 text-slate-500">{lesson.summary}</p>}
      </article>
      <div className="mt-8 space-y-5">
        {lesson.sections.map((section) => <section key={section.id} className="rounded-3xl bg-white p-5 shadow-card dark:bg-white/5 sm:p-7"><p className="text-xs font-black uppercase tracking-wider text-cobalt">{section.sectionType}</p><h2 className="mt-2 text-xl font-black">{section.title}</h2><p className="mt-3 whitespace-pre-wrap leading-7 text-slate-600 dark:text-slate-300">{section.body}</p></section>)}
      </div>
      {lesson.vocabulary.length > 0 && <section className="mt-6 rounded-3xl bg-white p-5 shadow-card dark:bg-white/5 sm:p-7"><h2 className="text-xl font-black">{t("Vocabulary")}</h2><div className="mt-4 grid gap-3 sm:grid-cols-2">{lesson.vocabulary.map((word) => <article key={word.id} className="rounded-2xl bg-cream p-4 dark:bg-white/5"><p lang="cs" className="text-lg font-black">{word.czechText}</p><SpeakButtons text={word.czechText} />{word.audioUrl && <audio controls preload="none" src={word.audioUrl} className="mt-2 w-full" aria-label={word.czechText} />}{word.pronunciation && <p className="mt-1 text-xs text-slate-400">{word.pronunciation}</p>}<p className="mt-2 text-sm font-bold">{word.primaryText}</p>{word.secondaryText && <p className="mt-1 text-xs text-slate-500">{word.secondaryText}</p>}{word.czechExample && <p className="mt-3 text-sm italic text-slate-600 dark:text-slate-300">“{word.czechExample}”</p>}</article>)}</div></section>}
      {lesson.exercises.length > 0 && <section className="mt-6 rounded-3xl border border-cobalt/15 bg-cobalt/5 p-5 sm:p-7">
        <h2 className="text-xl font-black">{t("Check your understanding")}</h2>
        <div className="mt-3 flex items-center gap-3">
          <span className="text-sm font-bold">{t('Question')} {currentExerciseIndex + 1} {t('of')} {lesson.exercises.length}</span>
          <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-200 dark:bg-white/10"><div className="h-full rounded-full bg-cobalt transition-all" style={{ width: `${((currentExerciseIndex + 1) / lesson.exercises.length) * 100}%` }} /></div>
        </div>
        {lesson.exercises.slice(currentExerciseIndex, currentExerciseIndex + 1).map((exercise) => {
          const result = exerciseFeedback[exercise.id]
          const choiceTypes = ['MULTIPLE_CHOICE', 'VOCABULARY_RECALL', 'READING_COMPREHENSION', 'LISTENING_COMPREHENSION']
          return <div key={exercise.id} className="mt-5 rounded-2xl bg-white p-4 dark:bg-slate-900/40">
            <p className="text-xs font-black uppercase text-cobalt">{exercise.exerciseType.replaceAll('_', ' ')}</p>
            <p className="mt-2 font-bold">{exercise.promptText}</p>
            {exercise.passage && <p lang="cs" className="mt-3 rounded-xl bg-cream p-4 leading-7 text-slateink">{exercise.passage}</p>}
            {['MULTIPLE_CHOICE','CORRECT_SPELLING','GRAMMAR_CORRECTION','FILL_IN_THE_BLANKS'].includes(exercise.exerciseType) && exercise.promptCzech && <p lang="cs" className="mt-2 text-lg">{exercise.promptCzech}</p>}
            {exercise.exerciseType === 'LISTENING_COMPREHENSION' && <SpeakButtons text={exercise.promptCzech} label={t('Play Czech audio')} />}
            {exercise.exerciseType === 'SPEAKING' && <><SpeakButtons text={exercise.promptCzech} /><Recorder /></>}
            {exercise.exerciseType === 'WORD_MATCHING' && <div className="mt-3 grid gap-3 sm:grid-cols-2">
              {exercise.options.map((czech) => <label key={czech} className="rounded-xl border border-slate-200 p-3 text-sm font-bold dark:border-white/10">
                <span lang="cs">{czech}</span>
                <select aria-label={czech} className="mt-2 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 dark:border-white/10 dark:bg-slate-900" value={answers[exercise.id + '_' + czech] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id + '_' + czech]: event.target.value }))}>
                  <option value="">{t("Choose meaning")}</option>{(exercise.matchOptions ?? []).map((meaning) => <option key={meaning} value={meaning}>{meaning}</option>)}
                </select>
              </label>)}
            </div>}
            {exercise.exerciseType === 'SENTENCE_ORDERING' && <div className="mt-3">
              <div className="flex flex-wrap gap-2">{exercise.options.map((word, tile) => <button type="button" key={`${word}-${tile}`} disabled={(orderAnswers[exercise.id] ?? []).filter((item) => item === word).length >= exercise.options.filter((item) => item === word).length} className="rounded-xl border border-cobalt/20 bg-white px-3 py-2 font-bold text-slateink disabled:opacity-40" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [...(current[exercise.id] ?? []), word] }))}>{word}</button>)}</div>
              <p className="mt-3 min-h-12 rounded-xl border border-slate-200 p-3">{(orderAnswers[exercise.id] ?? []).join(' ')}</p>
              <button type="button" className="mt-2 text-sm font-bold text-rose-700" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [] }))}>{t("Clear sentence")}</button>
            </div>}
            {exercise.exerciseType === 'SENTENCE_CONSTRUCTION' && <div className="mt-3">
              <div className="flex flex-wrap gap-2">{exercise.options.map((word, tile) => <button type="button" key={`${word}-${tile}`} disabled={(orderAnswers[exercise.id] ?? []).filter((item) => item === word).length >= exercise.options.filter((item) => item === word).length} className="rounded-xl border border-cobalt/20 bg-white px-3 py-2 font-bold text-slateink disabled:opacity-40" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [...(current[exercise.id] ?? []), word] }))}>{word}</button>)}</div>
              <p className="mt-3 min-h-12 rounded-xl border border-slate-200 p-3">{(orderAnswers[exercise.id] ?? []).join(' ')}</p>
              <button type="button" className="mt-2 text-sm font-bold text-rose-700" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [] }))}>{t("Clear sentence")}</button>
            </div>}
            {choiceTypes.includes(exercise.exerciseType) && <div className="mt-3 grid gap-2 sm:grid-cols-3">
              {exercise.options.map((option) => <button type="button" key={option} onClick={() => setAnswers((current) => ({ ...current, [exercise.id]: option }))} className={`rounded-xl border px-4 py-3 text-sm font-bold ${answers[exercise.id] === option ? 'border-cobalt bg-cobalt text-white' : 'border-slate-200 bg-white dark:border-white/10 dark:bg-slate-900'}`}>{option}</button>)}
            </div>}
            {exercise.exerciseType === 'FILL_IN_THE_BLANKS' && <input className={inputClass} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} aria-label={t('Fill the blank')} placeholder={t('Fill the blank')} />}
            {['TRANSLATION','CORRECT_SPELLING','GRAMMAR_CORRECTION','WRITING','SPEAKING'].includes(exercise.exerciseType) && <div className="mt-3">
              {exercise.exerciseType === 'SPEAKING' && <button type="button" className="button-secondary mb-3" onClick={() => startSpeaking(exercise)}>{t("Record speaking")}</button>}
              <input className={inputClass} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} lang="cs" aria-label={t('Type your answer in Czech')} placeholder={exercise.exerciseType === 'SPEAKING' ? t('Speech transcript appears here') : t('Type your answer in Czech')} />
            </div>}
            {exercise.exerciseType === 'MULTIPLE_CHOICE' && exercise.options.length === 0 && <input className={inputClass} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} />}
            <button type="button" className="button-primary mt-4 w-full" onClick={() => void submitExercise(exercise)}>{t("Check answer")}</button>
            {result && <div role="status" className={`mt-3 rounded-xl p-3 text-sm ${result.correct ? 'bg-emerald/10 text-emerald-800 dark:text-emerald-200' : 'bg-amber/10 text-amber-800 dark:text-amber-200'}`}>
              <p className="font-black">{result.correct ? t('Correct') : t('Not quite')} · {result.score}%</p>
              <p className="mt-1">{result.feedback}</p>
              {!result.correct && <p className="mt-1 font-bold">{t('Correct answer')}: {result.correctAnswer}</p>}
            </div>}
            {result && <button type="button" className="button-secondary mt-3 w-full" onClick={() => {
              setExerciseFeedback((current) => {
                const next = { ...current }
                delete next[exercise.id]
                return next
              })
              setAnswers((current) => ({ ...current, [exercise.id]: '' }))
              setOrderAnswers((current) => ({ ...current, [exercise.id]: [] }))
            }}>{t("Retry this exercise")}</button>}
            <div className="mt-4 flex gap-3">
              <button type="button" className="button-secondary flex-1" disabled={currentExerciseIndex === 0} onClick={() => setCurrentExerciseIndex((index) => Math.max(0, index - 1))}>{t("Previous")}</button>
              <button type="button" className="button-primary flex-1" disabled={currentExerciseIndex >= lesson.exercises.length - 1} onClick={() => setCurrentExerciseIndex((index) => Math.min(lesson.exercises.length - 1, index + 1))}>{t("Next")}</button>
            </div>
          </div>
        })}
      </section>}
      {completion && <p role="status" className="mt-5 rounded-2xl bg-emerald/10 p-4 text-sm font-bold text-emerald-800 dark:text-emerald-200">{completion}</p>}
      {lesson.exercises.length > 0 && lesson.exercises.every((exercise) => exerciseFeedback[exercise.id]) && <div className="mt-6 rounded-3xl bg-slateink p-6 text-center text-white dark:bg-cobalt">
        <p className="text-sm font-bold uppercase tracking-wider text-white/70">{t("Exercise set score")}</p>
        <p className="mt-2 text-4xl font-black">{Math.round(lesson.exercises.reduce((sum, exercise) => sum + (exerciseFeedback[exercise.id]?.score ?? 0), 0) / lesson.exercises.length)}%</p>
        <p className="mt-2 text-sm text-white/80">{lesson.exercises.filter((exercise) => exerciseFeedback[exercise.id]?.correct).length} / {lesson.exercises.length} {t('answers correct')}</p>
      </div>}
      {lesson.exercises.length === 0 ? <p role="status" className="mt-6 rounded-2xl bg-amber/10 p-4 text-sm font-bold">{t('This lesson is still being written, so it cannot be completed yet.')}</p> : account ? <button type="button" className="button-primary mt-6 w-full" onClick={() => void completeLesson()} disabled={lesson.exercises.some((exercise) => !exerciseFeedback[exercise.id]?.correct)}>{t("Complete lesson")}</button> : <div className="mt-6"><Link to="/login" className="button-primary w-full text-center">{t("Sign in to save progress")}</Link></div>}
    </>}
  </main>
}

export default App
