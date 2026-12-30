import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Bell, Flame, Layers, Lock, Mic, Trophy } from 'lucide-react'
import { useAuth } from './auth'
import { useLanguage } from './i18n'
import { languageName, useLearning, useTarget, withQuery } from './learning'
import { Ring } from './ui'

type Progress = {
  totalXp:number; level:number; xpIntoLevel:number; xpForNextLevel:number; levelProgressPercent:number
  currentStreak:number; longestStreak:number; dailyXpGoal:number; weeklyXpGoal:number; weeklyXp:number
  lessonsCompleted:number; exercisesCompleted:number; accuracyPercent:number
  cefrProgress:{code:string;completed:number;total:number;percent:number}[]
  achievements:{code:string;name:string;description:string;icon:string;unlocked:boolean;unlockedAt:string|null}[]
  notifications:{id:number;type:string;title:string;message:string;read:boolean;createdAt:string}[]
  unreadNotifications:number
  weeklyActivity:{date:string;xp:number;exercises:number;lessons:number}[]
  languageCode?:string
  languages?:{code:string;name:string;nativeName:string;xp:number;currentStreak:number;longestStreak:number;lessonsCompleted:number}[]
}
type Board = { weekStart:string; entries:{rank:number;displayName:string;weeklyXp:number;isCurrentUser:boolean}[] }
type Next = { title: string; unit: string; level: string; slug: string; started: boolean }

/** Today as YYYY-MM-DD in the learner's own timezone. */
function today(timeZone?: string) {
  try {
    return new Intl.DateTimeFormat('en-CA', { timeZone }).format(new Date())
  } catch {
    return new Intl.DateTimeFormat('en-CA').format(new Date())
  }
}

async function getJson<T>(path: string): Promise<T> {
  const response = await fetch(path, { credentials: 'same-origin' })
  if (!response.ok) throw new Error(String(response.status))
  return await response.json() as T
}

/** The first unfinished lesson in the learner's lowest unfinished level. */
function useNextLesson(cefr: Progress['cefrProgress'] | undefined, language: string, query: string) {
  const [next, setNext] = useState<Next | null>(null)
  const level = cefr?.find((item) => item.total > 0 && item.completed < item.total)?.code
  useEffect(() => {
    if (!level) return
    let current = true
    async function load() {
      const courses = await getJson<{ slug: string; cefrCode: string }[]>(withQuery(`/api/curriculum/courses?language=${language}`, query))
      const course = courses.find((item) => item.cefrCode === level)
      if (!course) return
      const detail = await getJson<{ units: { title: string; lessons: { slug: string; title: string; status: string }[] }[] }>(`/api/curriculum/courses/${course.slug}?language=${language}`)
      for (const unit of detail.units) {
        const lesson = unit.lessons.find((item) => item.status !== 'COMPLETED')
        if (lesson) {
          if (current) setNext({ title: lesson.title, unit: unit.title, level: level!, slug: lesson.slug, started: lesson.status === 'IN_PROGRESS' })
          return
        }
      }
    }
    // The dashboard still works without a suggestion; the card then links to the course list.
    load().catch(() => {})
    return () => { current = false }
  }, [level, language, query])
  return { next, level }
}

function useFlashcardCounts(query: string) {
  const [counts, setCounts] = useState<{ dueCards: number; newCards: number } | null>(null)
  useEffect(() => {
    getJson<{ dueCards: number; newCards: number }>(withQuery('/api/flashcards/stats', query))
      .then((value) => { if (typeof value?.dueCards === 'number') setCounts(value) })
      .catch(() => {})
  }, [query])
  return counts
}

export default function Dashboard() {
  const { t, language } = useLanguage()
  const { account } = useAuth()
  const [dashboard, setDashboard] = useState<Progress|null>(null)
  const [leaderboard, setLeaderboard] = useState<Board|null>(null)
  const [error, setError] = useState('')
  const [privacyBusy, setPrivacyBusy] = useState(false)
  const { languages, query, choose } = useLearning()
  const { about } = useTarget()
  const { next, level } = useNextLesson(dashboard?.cefrProgress, language, query)
  const cards = useFlashcardCounts(query)

  useEffect(() => {
    Promise.all([
      fetch(withQuery('/api/gamification/progress', query), { credentials: 'same-origin' }).then(async (response) => {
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
  }, [query])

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

  const todayXp = dashboard?.weeklyActivity.find((day) => day.date === today(account?.timezone))?.xp ?? 0
  const best = Math.max(dashboard?.dailyXpGoal ?? 0, ...(dashboard?.weeklyActivity.map((day) => day.xp) ?? []), 1)

  return <main className="mx-auto min-h-[70vh] max-w-6xl px-5 py-10 sm:px-8 sm:py-14">
    <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
      <div>
        <h1 className="break-words text-3xl font-bold sm:text-4xl">{t('Welcome back')}, {account?.displayName}</h1>
        <p className="mt-2 text-slate-600 dark:text-slate-300">{about(t('Learning Czech'))}{level && <span className="ml-3 rounded-full bg-cobalt/15 px-3 py-1 text-sm font-bold text-cobalt">{level}</span>}</p>
      </div>
      <Link to="/courses" className="button-secondary !py-2.5 text-center">{t('All courses')}</Link>
    </div>
    {error && <p role="alert" className="mt-6 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>}

    <div className="mt-8 grid gap-4 lg:grid-cols-[1.5fr_1fr]">
      <section className="panel spotlight flex flex-col justify-between gap-6 p-6 sm:p-8">
        <div>
          <p className="text-sm font-semibold text-slate-500">{next?.started ? t('Continue learning') : t('Your next lesson')}</p>
          <h2 className="mt-2 text-2xl font-bold sm:text-3xl">{next ? next.title : t('Pick up where you like')}</h2>
          <p className="mt-2 text-sm text-slate-500">{next ? `${next.level} · ${next.unit}` : t('Choose a course and open any lesson.')}</p>
        </div>
        <Link to={next ? `/lessons/${next.slug}` : '/courses'} className="button-primary inline-flex w-fit items-center gap-2">{next ? t('Open lesson') : t('Browse courses')} <ArrowRight size={18} aria-hidden="true" /></Link>
      </section>
      {dashboard && <section className="panel flex flex-wrap items-center justify-center gap-6 p-6">
        <Ring percent={dashboard.dailyXpGoal ? todayXp * 100 / dashboard.dailyXpGoal : 0} label={t('Daily goal')}>
          <span className="font-display text-3xl font-bold">{todayXp}</span><span className="block text-xs text-slate-500">/ {dashboard.dailyXpGoal} XP</span>
        </Ring>
        <div>
          <h2 className="text-lg font-bold">{t('Daily goal')}</h2>
          <p className="mt-3 flex items-center gap-2 text-2xl font-bold"><Flame size={22} className="text-amber" aria-hidden="true" />{dashboard.currentStreak} {t('days')}</p>
          <p className="text-sm text-slate-500">{t('Streak')}. {t('Best')}: {dashboard.longestStreak}</p>
        </div>
      </section>}
    </div>

    {languages.length > 1 && (dashboard?.languages?.length ?? 0) > 0 && <section className="panel mt-4 p-6">
      <h2 className="text-xl font-bold">{t('Your languages')}</h2>
      <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        {dashboard!.languages!.map((item) => <button type="button" key={item.code} aria-pressed={item.code === dashboard!.languageCode} onClick={() => void choose(item.code)}
          className={`rounded-xl border p-4 text-left ${item.code === dashboard!.languageCode ? 'border-cobalt bg-cobalt/10' : 'border-slate-200 dark:border-white/10'}`}>
          <span className="block font-bold">{languageName(item, language)} <span className="text-sm font-normal text-slate-500" lang={item.code} dir="auto">{item.nativeName}</span></span>
          <span className="mt-1 block text-sm text-slate-500">{item.xp} XP, {item.currentStreak} {t('day streak')}, {item.lessonsCompleted} {t('lessons')}</span>
        </button>)}
      </div>
    </section>}

    <div className="mt-4 grid gap-4 sm:grid-cols-2">
      <Link to="/flashcards" className="panel spotlight flex items-center gap-4 p-5">
        <Layers size={26} className="shrink-0 text-cobalt" aria-hidden="true" />
        <span><span className="block font-bold">{t('Review flashcards')}</span><span className="block text-sm text-slate-500">{cards ? `${cards.dueCards} ${t('due')}, ${cards.newCards} ${t('new')}` : t('Keep old words fresh.')}</span></span>
      </Link>
      <Link to="/voice" className="panel spotlight flex items-center gap-4 p-5">
        <Mic size={26} className="shrink-0 text-cobalt" aria-hidden="true" />
        <span><span className="block font-bold">{t('Listening & speaking')}</span><span className="block text-sm text-slate-500">{t('Hear a word, say it back and compare.')}</span></span>
      </Link>
    </div>

    {dashboard && <>
      <dl className="panel mt-4 grid grid-cols-2 gap-y-5 p-6 sm:grid-cols-5">
        {[[t('Total XP'), dashboard.totalXp], [t('Current level'), dashboard.level], [t('Lessons completed'), dashboard.lessonsCompleted], [t('Exercises completed'), dashboard.exercisesCompleted], [t('Accuracy'), dashboard.accuracyPercent + '%']].map(([label, value]) =>
          <div key={String(label)}><dt className="text-sm text-slate-500">{label}</dt><dd className="mt-1 font-display text-3xl font-bold">{value}</dd></div>)}
      </dl>
      <div className="mt-4 grid gap-4 lg:grid-cols-2">
        <section className="panel p-6">
          <div className="flex flex-wrap items-end justify-between gap-3"><div><p className="text-sm font-semibold text-slate-500">{t('Level')} {dashboard.level}</p><h2 className="mt-1 text-2xl font-bold">{dashboard.totalXp} {t('total XP')}</h2></div><span className="text-sm font-bold">{dashboard.xpIntoLevel}/{dashboard.xpForNextLevel} XP</span></div>
          <Bar percent={dashboard.levelProgressPercent} />
        </section>
        <section className="panel p-6">
          <p className="text-sm font-semibold text-slate-500">{t('Weekly goal')}</p>
          <p className="mt-1 text-2xl font-bold">{dashboard.weeklyXp} / {dashboard.weeklyXpGoal} XP</p>
          <Bar percent={dashboard.weeklyXpGoal ? dashboard.weeklyXp * 100 / dashboard.weeklyXpGoal : 0} />
          <p className="mt-3 text-sm text-slate-500">{dashboard.weeklyXp >= dashboard.weeklyXpGoal ? t('Weekly goal completed') : `${Math.max(0, dashboard.weeklyXpGoal - dashboard.weeklyXp)} ${t('XP remaining')}`}</p>
        </section>
        <section className="panel p-6">
          <h2 className="text-xl font-bold">{t('Weekly activity')}</h2>
          <div className="mt-5 grid grid-cols-7 gap-2">
            {dashboard.weeklyActivity.map((day) => <div key={day.date} className="text-center"><div title={`${day.xp} XP`} className="mx-auto flex h-24 items-end rounded-lg bg-slate-100 p-1 dark:bg-white/5"><div className="w-full rounded-md bg-gradient-to-t from-cobalt to-aqua transition-all" style={{ height: `${day.xp ? Math.max(12, day.xp * 100 / best) : 4}%` }} /></div><span className="mt-2 block text-[0.7rem] font-semibold text-slate-500">{day.date.slice(5)}</span></div>)}
          </div>
        </section>
        <section className="panel p-6">
          <h2 className="text-xl font-bold">{t('CEFR progress')}</h2>
          <div className="mt-5 space-y-3">{dashboard.cefrProgress.map((item) => <div key={item.code}><div className="flex justify-between text-sm"><span className="font-bold">{item.code}</span><span className="text-slate-500">{item.completed}/{item.total} {t('lessons')}</span></div><Bar percent={item.percent} thin /></div>)}</div>
        </section>
        <section className="panel p-6">
          <div className="flex items-center justify-between"><h2 className="text-xl font-bold">{t('Achievements')}</h2><span className="text-sm text-slate-500">{dashboard.achievements.filter((item) => item.unlocked).length}/{dashboard.achievements.length}</span></div>
          <div className="mt-5 grid gap-3 sm:grid-cols-2">{dashboard.achievements.map((item) => <article key={item.code} className={`rounded-xl border p-4 ${item.unlocked ? 'border-amber/40 bg-amber/10' : 'border-dashed border-slate-300 dark:border-white/15'}`}>
            <p className="flex items-center gap-2 font-bold">{item.unlocked ? <Trophy size={16} className="shrink-0 text-amber" aria-hidden="true" /> : <Lock size={16} className="shrink-0 text-slate-500" aria-hidden="true" />}<span>{item.name}</span><span className="sr-only">{item.unlocked ? t('unlocked') : t('locked')}</span></p>
            <p className="mt-1 text-xs leading-5 text-slate-500">{item.description}</p></article>)}</div>
        </section>
        <section className="panel p-6">
          <div className="flex items-center justify-between"><h2 className="flex items-center gap-2 text-xl font-bold"><Bell size={18} aria-hidden="true" />{t('Notifications')}</h2><span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-bold text-cobalt">{dashboard.unreadNotifications} {t('unread')}</span></div>
          <div className="mt-4 space-y-3">{dashboard.notifications.length === 0 ? <p className="text-sm text-slate-500">{t('No notifications yet.')}</p> : dashboard.notifications.map((item) => <button type="button" key={item.id} onClick={() => void markRead(item.id)} className={`w-full rounded-xl p-4 text-left transition ${item.read ? 'bg-slate-100 dark:bg-white/5' : 'bg-cobalt/10 ring-1 ring-cobalt/30'}`}><p className="font-bold">{item.title}</p><p className="mt-1 text-sm text-slate-500">{item.message}</p></button>)}</div>
        </section>
      </div>
      {leaderboard && <section className="panel mt-4 p-6">
        <div className="flex flex-col justify-between gap-3 sm:flex-row sm:items-center"><div><h2 className="text-xl font-bold">{t('Weekly leaderboard')}</h2><p className="text-sm text-slate-500">{t('Top learners')}</p></div><div className="flex gap-2"><button type="button" disabled={privacyBusy} className="button-secondary !px-3 !py-2 text-sm" onClick={() => void setLeaderboardPrivacy(false)}>{t('Hide me')}</button><button type="button" disabled={privacyBusy} className="button-secondary !px-3 !py-2 text-sm" onClick={() => void setLeaderboardPrivacy(true)}>{t('Show me')}</button></div></div>
        <div className="mt-5 space-y-2">{leaderboard.entries.length === 0 ? <p className="text-sm text-slate-500">{t('No ranked activity for this week yet.')}</p> : leaderboard.entries.map((entry) => <div key={entry.rank} className={`flex items-center justify-between gap-3 rounded-xl px-4 py-3 ${entry.isCurrentUser ? 'bg-cobalt text-white' : 'bg-slate-100 dark:bg-white/5'}`}><span className="min-w-0 truncate font-bold">#{entry.rank} {entry.displayName}</span><span className="shrink-0 font-bold">{entry.weeklyXp} XP</span></div>)}</div>
      </section>}
    </>}
  </main>
}

function Bar({ percent, thin }: { percent: number; thin?: boolean }) {
  return <div className={`overflow-hidden rounded-full bg-slate-200 dark:bg-white/10 ${thin ? 'mt-1.5 h-2' : 'mt-4 h-3'}`}>
    <div className="h-full rounded-full bg-gradient-to-r from-cobalt to-aqua transition-all duration-700" style={{ width: `${Math.max(0, Math.min(100, percent))}%` }} />
  </div>
}
