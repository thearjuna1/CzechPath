import { apiRequest } from './auth'
import { useAllFree, PolicyLinks, PolicyPage, policyPaths } from './policies'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent, ReactNode } from 'react'
import { Link, Navigate, Route, Routes, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { ArrowRight, Check, CheckCircle2, ChevronLeft, CircleAlert, Clock, Lock, Trophy } from 'lucide-react'
import { AuthProvider, useAuth } from './auth'
import FlashcardsPage from './FlashcardsPage'
import VoicePracticePage from './VoicePracticePage'
import TutorPage from './TutorPage'
import AdminPage from './AdminPage'
import PaymentPanel from './PaymentPanel'
import { LanguageProvider, useLanguage, type TeachingLanguage } from './i18n'
import Dashboard from './Dashboard'
import Header from './Header'
import Landing from './Landing'
import { Backdrop } from './ui'
import { Recorder, SpeakButtons } from './audio'
import { LearningProvider, TargetProvider, useLearning, withQuery, type Target, languageName } from './learning'
import { createRecognition } from './voice'

type Pricing = {
  regionCode: string
  currency: string
  amountMinor: number
  displayAmount: string
}

function App() {
  return <AuthProvider><LanguageProvider><LearningProvider><AppContent /></LearningProvider></LanguageProvider></AuthProvider>
}

function AppContent() {
  const { t } = useLanguage()
  const { pathname } = useLocation()
  // Dark unless the learner has chosen otherwise; only an explicit choice is stored.
  const [dark, setDark] = useState(() => localStorage.getItem('czechpath-theme') !== 'light')

  useEffect(() => {
    document.documentElement.classList.toggle('dark', dark)
    document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#070b1a' : '#f4f5fc')
  }, [dark])
  const toggleTheme = () => {
    localStorage.setItem('czechpath-theme', dark ? 'light' : 'dark')
    setDark(!dark)
  }
  // New pages start at the top; "#section" links keep their target.
  useEffect(() => { if (!window.location.hash) document.documentElement.scrollTop = 0 }, [pathname])

  return (
    <div className="relative isolate flex min-h-screen flex-col">
      <Backdrop />
      <Header dark={dark} toggleTheme={toggleTheme} />
      <div key={pathname} className="page flex-1">
        <Routes>
          <Route path="/" element={<Landing />} />
          <Route path="/pricing" element={<PricingPage />} />
          {policyPaths.map((path) => <Route key={path} path={path} element={<PolicyPage />} />)}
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
          <Route path="*" element={<Landing />} />
        </Routes>
      </div>
      <footer className="border-t border-slate-200/80 dark:border-indigo-300/10">
        <div className="mx-auto flex max-w-7xl flex-col gap-5 px-5 py-10 text-sm text-slate-500 sm:px-8 md:flex-row md:items-start md:justify-between">
          <div>
            <p className="font-display text-lg font-bold text-slateink dark:text-white">CzechPath</p>
            <p className="mt-1">{t("Your journey to Czech fluency.")}</p>
          </div>
          <nav aria-label="Footer" className="flex flex-wrap gap-x-6 gap-y-2">
            <Link className="nav-link" to="/courses">{t("Course catalogue")}</Link>
            <Link className="nav-link" to="/pricing">{t("Lifetime pricing")}</Link>
            <a className="nav-link" href="/#how">{t("About learning here")}</a>
            <PolicyLinks />
          </nav>
          <p className="max-w-xs">© {new Date().getFullYear()} CzechPath. {t("CzechPath is a learning platform, not an official government CEFR certificate provider.")}</p>
        </div>
      </footer>
    </div>
  )
}

function DeleteAccount() {
  const { t } = useLanguage()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function remove(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const password = String(new FormData(event.currentTarget).get('password'))
    setBusy(true)
    setError('')
    try {
      await apiRequest('/api/users/me/delete', { method: 'POST', body: JSON.stringify({ password }) })
      window.location.assign('/')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not delete your account.')
      setBusy(false)
    }
  }

  return <details className="mt-8 border-t border-slate-200 pt-4 dark:border-white/10">
    <summary className="cursor-pointer text-sm font-bold text-rose-700 dark:text-rose-300">{t('Delete my account')}</summary>
    <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">{t('This erases your profile, progress and tutor chats, and ends lifetime access. It cannot be undone. Payment records are kept without your name or email.')}</p>
    <form className="mt-3 space-y-3" onSubmit={remove}>
      <label className="block text-sm font-bold">{t('Enter your password to confirm')}
        <input className={inputClass} type="password" name="password" autoComplete="current-password" required />
      </label>
      {error && <p role="alert" className="text-sm text-rose-700 dark:text-rose-300">{error}</p>}
      <button className="button-secondary w-full" disabled={busy}>{t('Delete my account permanently')}</button>
    </form>
  </details>
}

function PricingPage() {
  const { t } = useLanguage()
  const allFree = useAllFree()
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

  if (allFree) {
    return <main className="mx-auto min-h-[70vh] max-w-3xl px-5 py-24 text-center sm:px-8">
      <h1 className="text-4xl font-bold tracking-tight sm:text-5xl">{t("Every lesson is free right now")}</h1>
      <p className="mt-5 text-lg leading-8 text-slate-600 dark:text-slate-300">{t("Create an account or sign in to open all lessons. Nothing to pay.")}</p>
      <Link to="/courses" className="button-primary mt-8 inline-block">{t("See the courses")}</Link>
    </main>
  }

  return <main className="mx-auto min-h-[70vh] max-w-7xl px-5 py-16 sm:px-8 sm:py-24">
    <div className="mx-auto max-w-3xl text-center">
      <p className="text-sm font-semibold text-cobalt">{t("One payment. Keep learning.")}</p>
      <h1 className="mt-3 text-4xl font-bold tracking-tight sm:text-5xl">{t("Simple, regional pricing")}</h1>
      <p className="mt-5 text-lg leading-8 text-slate-600 dark:text-slate-300">{t("Planned lifetime pricing: ₹499 INR in India and 200 CZK in every other country.")}</p>
    </div>
    <div className="mx-auto mt-10 max-w-3xl panel p-6 sm:p-10">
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
    <section className="panel spotlight w-full p-6 sm:p-10">
      <p className="text-sm font-semibold text-cobalt">{t("CzechPath account")}</p>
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
    <DeleteAccount />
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
  target?: Target | null
}

function CourseCatalogue() {
  const { language, t } = useLanguage()
  const [courses, setCourses] = useState<CourseSummary[]>([])
  const [error, setError] = useState('')
  const { query } = useLearning()

  useEffect(() => {
    fetch(withQuery(`/api/curriculum/courses?language=${language}`, query))
      .then(async (response) => {
        if (!response.ok) throw new Error(`Could not load courses (${response.status}).`)
        return await response.json() as CourseSummary[]
      })
      .then(setCourses)
      .catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'Could not load courses.'))
  }, [language, query])

  return <main className="mx-auto min-h-[70vh] max-w-7xl px-5 py-12 sm:px-8 sm:py-16">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div>
        <p className="text-sm font-semibold text-cobalt">{t("CEFR learning paths")}</p>
        <h1 className="mt-2 text-4xl font-bold">{t("Course catalogue")}</h1>
      </div>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>}
    <div className="mt-8 grid gap-5 md:grid-cols-2 lg:grid-cols-3">
      {courses.map((course) => <article key={course.id} className="panel spotlight flex flex-col p-6">
        <span className="font-display text-5xl font-bold text-cobalt">{course.cefrCode}</span>
        <h2 className="mt-4 text-xl font-bold">{course.title}</h2>
        <p className="mb-5 mt-3 flex-1 text-sm leading-6 text-slate-600 dark:text-slate-300">{course.description}</p>
        <Link to={`/courses/${course.slug}`} className="button-primary inline-flex w-full justify-center">{t("Open learning path")}</Link>
      </article>)}
    </div>
  </main>
}

function LearningPath() {
  const { slug = '' } = useParams()
  const { language, t } = useLanguage()
  const allFree = useAllFree()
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
        <div><span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-black text-cobalt">{course.cefrCode}</span><h1 className="mt-3 text-4xl font-bold">{course.title}</h1><p className="mt-3 max-w-2xl text-slate-600 dark:text-slate-300">{course.description}</p></div>
      </div>
      <div className="mt-8 space-y-5">
        {course.units.map((unit) => <section key={unit.id} className="panel p-5 sm:p-7">
          <h2 className="text-xl font-black">{unit.title}</h2>
          {unit.description && <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">{unit.description}</p>}
          <div className="mt-5 space-y-3">
            {unit.lessons.map((lesson) => <Link key={lesson.id} to={`/lessons/${lesson.slug}`} className="spotlight flex items-center justify-between gap-4 rounded-xl border border-slate-200 px-4 py-4 dark:border-indigo-300/10">
              <span className="flex min-w-0 items-start gap-3">
                {lesson.status === 'COMPLETED' ? <CheckCircle2 size={20} className="mt-0.5 shrink-0 text-emerald" aria-label={t('Completed')} />
                  : lesson.preview || allFree ? <ArrowRight size={20} className="mt-0.5 shrink-0 text-cobalt" aria-hidden="true" />
                  : <Lock size={20} className="mt-0.5 shrink-0 text-slate-500" aria-hidden="true" />}
                <span><span className="block font-bold">{lesson.title}</span><span className="mt-1 block text-sm text-slate-500">{lesson.objective}</span></span>
              </span>
              <span className="shrink-0 text-right"><span className={`block rounded-full px-3 py-1 text-xs font-bold ${lesson.preview || allFree ? 'bg-emerald/10 text-emerald' : 'bg-amber/10 text-amber-700'}`}>{allFree ? t('Free') : lesson.preview ? t('Free preview') : t("Premium")}</span><span className="mt-1.5 inline-flex items-center gap-1 text-xs text-slate-500"><Clock size={12} aria-hidden="true" />{lesson.estimatedMinutes} min</span></span>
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
  const { current } = useLearning()
  const target = lesson?.target ?? current
  const targetProps = { lang: target.code, dir: target.direction === 'RTL' ? 'rtl' as const : 'ltr' as const }
  const joiner = target.wordSeparation === 'CHARACTERS' ? '' : ' '
  const about = (text: string) => target.code === 'cs' ? text : text.replace(/Czech(?!Path)/g, languageName(target, language)).replace(/चेक/g, languageName(target, language))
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
    const recognition = createRecognition(target.speechLocale)
    if (!recognition) {
      setError('Speech recognition is not supported by this browser. Text comparison can still be used by typing the phrase.')
      return
    }
    recognition.maxAlternatives = 1
    recognition.onresult = (event) => {
      const transcript = event.results[0]?.[0]?.transcript ?? ''
      setAnswers((current) => ({ ...current, [exercise.id]: transcript }))
    }
    recognition.onerror = () => setError('Speech recognition was unavailable. Please retry or type the phrase.')
    recognition.start()
  }

  return <main className="mx-auto min-h-[70vh] max-w-3xl px-5 py-10 sm:px-8 sm:py-14">
    <div className="flex items-center justify-between gap-4">
      <button type="button" className="inline-flex items-center gap-1 text-sm font-bold text-cobalt" onClick={() => navigate(-1)}><ChevronLeft size={16} aria-hidden="true" />{t("Back")}</button>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}{lesson === null && !account && <span className="block"><Link className="font-bold text-cobalt" to="/pricing">{t("View lifetime pricing")}</Link></span>}</p>}
    {lesson && <TargetProvider target={lesson.target}>
      <article className="mt-6">
        <span className={`rounded-full px-3 py-1 text-xs font-black ${lesson.preview ? 'bg-emerald/10 text-emerald' : 'bg-cobalt/10 text-cobalt'}`}>{lesson.preview ? 'Free preview' : t("Lifetime lesson")}</span>
        <h1 className="mt-4 text-4xl font-bold">{lesson.title}</h1>
        <p className="mt-3 text-lg text-slate-600 dark:text-slate-300">{lesson.objective}</p>
        {lesson.summary && <p className="mt-3 text-sm leading-6 text-slate-500">{lesson.summary}</p>}
      </article>
      <div className="mt-8 space-y-5">
        {lesson.sections.map((section) => <section key={section.id} className="panel p-5 sm:p-7"><h2 className="text-xl font-bold">{section.title}</h2><p className="mt-3 whitespace-pre-wrap leading-7 text-slate-600 dark:text-slate-300">{section.body}</p></section>)}
      </div>
      {lesson.vocabulary.length > 0 && <section className="mt-6 panel p-5 sm:p-7"><h2 className="text-xl font-black">{t("Vocabulary")}</h2><div className="mt-4 grid gap-3 sm:grid-cols-2">{lesson.vocabulary.map((word) => <article key={word.id} className="rounded-2xl bg-cream p-4 dark:bg-white/5"><p {...targetProps} className="text-lg font-black">{word.czechText}</p><SpeakButtons text={word.czechText} />{word.audioUrl && <audio controls preload="none" src={word.audioUrl} className="mt-2 w-full" aria-label={word.czechText} />}{word.pronunciation && <p className="mt-1 text-xs text-slate-500">{word.pronunciation}</p>}<p className="mt-2 text-sm font-bold">{word.primaryText}</p>{word.secondaryText && <p className="mt-1 text-xs text-slate-500">{word.secondaryText}</p>}{word.czechExample && <p dir="auto" className="mt-3 text-sm italic text-slate-600 dark:text-slate-300">“{word.czechExample}”</p>}</article>)}</div></section>}
      {lesson.exercises.length > 0 && <section className="panel mt-6 p-5 sm:p-7">
        <h2 className="text-xl font-black">{t("Check your understanding")}</h2>
        <div className="mt-3 flex items-center gap-3">
          <span className="text-sm font-bold">{t('Question')} {currentExerciseIndex + 1} {t('of')} {lesson.exercises.length}</span>
          <div className="h-2 flex-1 overflow-hidden rounded-full bg-slate-200 dark:bg-white/10"><div className="h-full rounded-full bg-gradient-to-r from-cobalt to-aqua transition-all duration-500" style={{ width: `${((currentExerciseIndex + 1) / lesson.exercises.length) * 100}%` }} /></div>
        </div>
        {lesson.exercises.slice(currentExerciseIndex, currentExerciseIndex + 1).map((exercise) => {
          const result = exerciseFeedback[exercise.id]
          const choiceTypes = ['MULTIPLE_CHOICE', 'VOCABULARY_RECALL', 'READING_COMPREHENSION', 'LISTENING_COMPREHENSION']
          return <div key={exercise.id} className="reveal mt-5 rounded-2xl border border-slate-200 bg-white p-4 dark:border-indigo-300/15 dark:bg-slate-900/70 sm:p-6">
            <p className="text-xs font-bold capitalize text-cobalt">{exercise.exerciseType.toLowerCase().replaceAll('_', ' ')}</p>
            <p className="mt-2 text-lg font-bold">{exercise.promptText}</p>
            {exercise.passage && <p {...targetProps} className="mt-3 rounded-xl bg-cream p-4 leading-7 text-slateink">{exercise.passage}</p>}
            {['MULTIPLE_CHOICE','CORRECT_SPELLING','GRAMMAR_CORRECTION','FILL_IN_THE_BLANKS'].includes(exercise.exerciseType) && exercise.promptCzech && <p {...targetProps} className="mt-2 text-lg">{exercise.promptCzech}</p>}
            {exercise.exerciseType === 'LISTENING_COMPREHENSION' && <SpeakButtons text={exercise.promptCzech} label={about(t('Play Czech audio'))} />}
            {exercise.exerciseType === 'SPEAKING' && <><SpeakButtons text={exercise.promptCzech} /><Recorder /></>}
            {exercise.exerciseType === 'WORD_MATCHING' && <div className="mt-3 grid gap-3 sm:grid-cols-2">
              {exercise.options.map((czech) => <label key={czech} className="rounded-xl border border-slate-200 p-3 text-sm font-bold dark:border-white/10">
                <span {...targetProps} className="block">{czech}</span>
                <select aria-label={czech} className="mt-2 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 dark:border-white/10 dark:bg-slate-900" value={answers[exercise.id + '_' + czech] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id + '_' + czech]: event.target.value }))}>
                  <option value="">{t("Choose meaning")}</option>{(exercise.matchOptions ?? []).map((meaning) => <option key={meaning} value={meaning}>{meaning}</option>)}
                </select>
              </label>)}
            </div>}
            {exercise.exerciseType === 'SENTENCE_ORDERING' && <div className="mt-3">
              <div dir={targetProps.dir} className="flex flex-wrap gap-2">{exercise.options.map((word, tile) => <button type="button" key={`${word}-${tile}`} disabled={(orderAnswers[exercise.id] ?? []).filter((item) => item === word).length >= exercise.options.filter((item) => item === word).length} className="rounded-xl border border-cobalt/20 bg-white px-3 py-2 font-bold text-slateink disabled:opacity-40" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [...(current[exercise.id] ?? []), word] }))}>{word}</button>)}</div>
              <p {...targetProps} className="mt-3 min-h-12 rounded-xl border border-slate-200 p-3">{(orderAnswers[exercise.id] ?? []).join(joiner)}</p>
              <button type="button" className="mt-2 text-sm font-bold text-rose-700" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [] }))}>{t("Clear sentence")}</button>
            </div>}
            {exercise.exerciseType === 'SENTENCE_CONSTRUCTION' && <div className="mt-3">
              <div dir={targetProps.dir} className="flex flex-wrap gap-2">{exercise.options.map((word, tile) => <button type="button" key={`${word}-${tile}`} disabled={(orderAnswers[exercise.id] ?? []).filter((item) => item === word).length >= exercise.options.filter((item) => item === word).length} className="rounded-xl border border-cobalt/20 bg-white px-3 py-2 font-bold text-slateink disabled:opacity-40" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [...(current[exercise.id] ?? []), word] }))}>{word}</button>)}</div>
              <p {...targetProps} className="mt-3 min-h-12 rounded-xl border border-slate-200 p-3">{(orderAnswers[exercise.id] ?? []).join(joiner)}</p>
              <button type="button" className="mt-2 text-sm font-bold text-rose-700" onClick={() => setOrderAnswers((current) => ({ ...current, [exercise.id]: [] }))}>{t("Clear sentence")}</button>
            </div>}
            {choiceTypes.includes(exercise.exerciseType) && <div className="mt-3 grid gap-2 sm:grid-cols-3">
              {exercise.options.map((option) => <button type="button" key={option} onClick={() => setAnswers((current) => ({ ...current, [exercise.id]: option }))} dir="auto" className={`rounded-xl border px-4 py-3 text-sm font-bold ${answers[exercise.id] === option ? 'border-cobalt bg-cobalt text-white' : 'border-slate-200 bg-white dark:border-white/10 dark:bg-slate-900'}`}>{option}</button>)}
            </div>}
            {exercise.exerciseType === 'FILL_IN_THE_BLANKS' && <input className={inputClass} {...targetProps} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} aria-label={t('Fill the blank')} placeholder={t('Fill the blank')} />}
            {['TRANSLATION','CORRECT_SPELLING','GRAMMAR_CORRECTION','WRITING','SPEAKING'].includes(exercise.exerciseType) && <div className="mt-3">
              {exercise.exerciseType === 'SPEAKING' && <button type="button" className="button-secondary mb-3" onClick={() => startSpeaking(exercise)}>{t("Record speaking")}</button>}
              <input className={inputClass} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} {...targetProps} aria-label={about(t('Type your answer in Czech'))} placeholder={exercise.exerciseType === 'SPEAKING' ? t('Speech transcript appears here') : about(t('Type your answer in Czech'))} />
            </div>}
            {exercise.exerciseType === 'MULTIPLE_CHOICE' && exercise.options.length === 0 && <input className={inputClass} value={answers[exercise.id] ?? ''} onChange={(event) => setAnswers((current) => ({ ...current, [exercise.id]: event.target.value }))} />}
            <button type="button" className="button-primary mt-4 w-full" onClick={() => void submitExercise(exercise)}>{t("Check answer")}</button>
            {result && <div role="status" className={`reveal mt-3 rounded-xl border p-4 text-sm ${result.correct ? 'border-emerald/50 bg-emerald/10 text-emerald-800 dark:text-emerald-200' : 'border-amber/50 bg-amber/10 text-amber-800 dark:text-amber-200'}`}>
              <p className="flex items-center gap-2 text-base font-bold">{result.correct ? <Check size={18} aria-hidden="true" /> : <CircleAlert size={18} aria-hidden="true" />}<span>{result.correct ? t('Correct') : t('Not quite')} · {result.score}%</span></p>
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
      {completion && <div className="panel reveal mt-5 p-6 text-center">
        <Trophy size={34} className="mx-auto text-amber" aria-hidden="true" />
        <p role="status" className="mt-3 text-lg font-bold">{completion}</p>
        <div className="mt-4 flex flex-col justify-center gap-3 sm:flex-row"><Link to="/dashboard" className="button-primary">{t('Go to dashboard')}</Link><Link to="/courses" className="button-secondary">{t('All courses')}</Link></div>
      </div>}
      {lesson.exercises.length > 0 && lesson.exercises.every((exercise) => exerciseFeedback[exercise.id]) && <div className="reveal mt-6 rounded-3xl bg-gradient-to-br from-[#312e81] to-[#4c1d95] p-6 text-center text-white">
        <p className="text-sm font-bold text-white/80">{t("Exercise set score")}</p>
        <p className="mt-2 text-4xl font-bold">{Math.round(lesson.exercises.reduce((sum, exercise) => sum + (exerciseFeedback[exercise.id]?.score ?? 0), 0) / lesson.exercises.length)}%</p>
        <p className="mt-2 text-sm text-white/80">{lesson.exercises.filter((exercise) => exerciseFeedback[exercise.id]?.correct).length} / {lesson.exercises.length} {t('answers correct')}</p>
      </div>}
      {lesson.exercises.length === 0 ? <p role="status" className="mt-6 rounded-2xl bg-amber/10 p-4 text-sm font-bold">{t('This lesson is still being written, so it cannot be completed yet.')}</p> : account ? <button type="button" className="button-primary mt-6 w-full" onClick={() => void completeLesson()} disabled={lesson.exercises.some((exercise) => !exerciseFeedback[exercise.id]?.correct)}>{t("Complete lesson")}</button> : <div className="mt-6"><Link to="/login" className="button-primary w-full text-center">{t("Sign in to save progress")}</Link></div>}
    </TargetProvider>}
  </main>
}

export default App
