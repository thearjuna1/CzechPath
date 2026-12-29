import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'

type Flashcard = {
  vocabularyId: number
  czechText: string
  pronunciation: string | null
  czechExample: string | null
  teachingText: string
  secondaryText: string | null
  lessonTitle: string
  repetitions: number
  intervalDays: number
  easeFactor: number
  dueAt: string | null
}

type FlashcardStats = {
  dueCards: number
  newCards: number
  masteredCards: number
  reviewsToday: number
  totalReviews: number
  difficultCards?: number
  forgottenCards?: number
}

type ReviewResponse = {
  vocabularyId: number
  quality: number
  repetitions: number
  intervalDays: number
  easeFactor: number
  dueAt: string
  idempotent: boolean
}

const qualityOptions = [
  { quality: 0, en: 'Again', hi: 'फिर से' },
  { quality: 1, en: 'Very hard', hi: 'बहुत कठिन' },
  { quality: 2, en: 'Hard', hi: 'कठिन' },
  { quality: 3, en: 'Remembered', hi: 'याद आया' },
  { quality: 4, en: 'Easy', hi: 'आसान' },
  { quality: 5, en: 'Perfect', hi: 'बहुत आसान' },
]

const views = [
  { id: 'due', en: 'Due today', hi: 'आज देय' },
  { id: 'difficult', en: 'Difficult', hi: 'कठिन' },
  { id: 'forgotten', en: 'Forgotten', hi: 'भूले हुए' },
  { id: 'recent', en: 'Recent', hi: 'हाल के' },
  { id: 'mastered', en: 'Mastered', hi: 'पक्के याद' },
]

const copy = {
  en: {
    title: 'Czech flashcards',
    intro: 'Recall the Czech word, reveal the answer, then rate how well you remembered it.',
    loading: 'Loading your due cards…',
    showAnswer: 'Show Czech answer',
    hideAnswer: 'Hide Czech answer',
    instructions: 'Choose a rating only after revealing the Czech answer.',
    due: 'Due now',
    new: 'New',
    reviewed: 'Reviews today',
    mastered: 'Long-interval cards',
    saved: 'Review saved',
    nextDue: 'Next review',
    caughtUp: 'You are all caught up.',
    noCards: 'There are no published vocabulary cards available to your account yet.',
    reload: 'Load due cards',
    lesson: 'From',
    login: 'Sign in to review your private flashcards.',
    position: 'Cards remaining',
  },
  hi: {
    title: 'चेक फ्लैशकार्ड',
    intro: 'पहले चेक शब्द याद करें, फिर उत्तर देखें और अपनी याददाश्त के अनुसार अंक दें।',
    loading: 'आपके देय कार्ड लोड हो रहे हैं…',
    showAnswer: 'चेक उत्तर देखें',
    hideAnswer: 'चेक उत्तर छिपाएँ',
    instructions: 'चेक उत्तर देखने के बाद ही याददाश्त का अंक चुनें।',
    due: 'अभी देय',
    new: 'नए',
    reviewed: 'आज के अभ्यास',
    mastered: 'लंबे अंतराल वाले कार्ड',
    saved: 'अभ्यास सहेजा गया',
    nextDue: 'अगला अभ्यास',
    caughtUp: 'आज के सभी देय कार्ड पूरे हो गए।',
    noCards: 'आपके खाते के लिए अभी कोई प्रकाशित शब्दावली कार्ड उपलब्ध नहीं है।',
    reload: 'देय कार्ड लोड करें',
    lesson: 'पाठ',
    login: 'अपने निजी फ्लैशकार्ड देखने के लिए साइन इन करें।',
    position: 'शेष कार्ड',
  },
} as const

export default function FlashcardsPage() {
  const { account, loading: accountLoading } = useAuth()
  const { language } = useLanguage()
  const text = copy[language]
  const [cards, setCards] = useState<Flashcard[]>([])
  const [stats, setStats] = useState<FlashcardStats | null>(null)
  const [loading, setLoading] = useState(true)
  const [revealed, setRevealed] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [view, setView] = useState('due')
  const pendingRequestId = useRef<string | null>(null)
  const current = cards[0]

  const loadCards = useCallback(async () => {
    setError('')
    const [due, currentStats] = await Promise.all([
      apiRequest<Flashcard[]>(`/api/flashcards/due?limit=50&language=${language}${view === 'due' ? '' : `&view=${view}`}`),
      apiRequest<FlashcardStats>('/api/flashcards/stats'),
    ])
    setCards(due)
    setStats(currentStats)
  }, [language, view])

  useEffect(() => {
    if (!account) {
      setLoading(false)
      return
    }
    let active = true
    setLoading(true)
    Promise.all([
      apiRequest<Flashcard[]>(`/api/flashcards/due?limit=50&language=${language}${view === 'due' ? '' : `&view=${view}`}`),
      apiRequest<FlashcardStats>('/api/flashcards/stats'),
    ]).then(([due, currentStats]) => {
      if (!active) return
      setCards(due)
      setStats(currentStats)
    }).catch((reason: unknown) => {
      if (active) setError(reason instanceof Error ? reason.message : 'Could not load flashcards.')
    }).finally(() => {
      if (active) setLoading(false)
    })
    return () => { active = false }
  }, [account, language, view])

  async function submitReview(quality: number) {
    if (!current || !revealed || busy) return
    setBusy(true)
    setError('')
    setNotice('')
    const requestId = pendingRequestId.current ?? globalThis.crypto.randomUUID()
    pendingRequestId.current = requestId
    try {
      const result = await apiRequest<ReviewResponse>(
        `/api/flashcards/${current.vocabularyId}/review`,
        {
          method: 'POST',
          body: JSON.stringify({ requestId, quality }),
        },
      )
      pendingRequestId.current = null
      setNotice(`${text.saved}. ${text.nextDue}: ${new Intl.DateTimeFormat(
        language === 'hi' ? 'hi-IN' : 'en',
        { dateStyle: 'medium' },
      ).format(new Date(result.dueAt))}.`)
      const remaining = cards.slice(1)
      setCards(remaining)
      setRevealed(false)
      setStats((previous) => previous ? {
        ...previous,
        dueCards: Math.max(0, previous.dueCards - (current.intervalDays > 0 ? 1 : 0)),
        newCards: Math.max(0, previous.newCards - (current.intervalDays === 0 ? 1 : 0)),
        reviewsToday: previous.reviewsToday + (result.idempotent ? 0 : 1),
        totalReviews: previous.totalReviews + (result.idempotent ? 0 : 1),
      } : previous)
      if (remaining.length === 0) {
        try {
          await loadCards()
        } catch (reason) {
          setError(reason instanceof Error ? reason.message : 'Review saved, but cards could not be refreshed.')
        }
      }
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not save this review.')
    } finally {
      setBusy(false)
    }
  }

  if (accountLoading) return <main className="mx-auto max-w-4xl px-5 py-16"><p role="status">{text.loading}</p></main>
  if (!account) return <Navigate to="/login" replace state={{ message: text.login }} />

  const progressCount = stats ? stats.newCards + stats.dueCards : 0
  const canRate = current && (!current.dueAt || new Date(current.dueAt).getTime() <= Date.now())

  return <main className="mx-auto min-h-[70vh] max-w-4xl px-5 py-10 sm:px-8 sm:py-14">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div>
        <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">SM-2</p>
        <h1 className="mt-2 text-4xl font-black">{text.title}</h1>
        <p className="mt-3 max-w-2xl text-slate-600 dark:text-slate-300">{text.intro}</p>
      </div>
      <Link to="/dashboard" className="text-sm font-bold text-cobalt">← {language === 'hi' ? 'डैशबोर्ड' : 'Dashboard'}</Link>
    </div>

    {stats && <div className="mt-6 grid grid-cols-2 gap-3 sm:grid-cols-4">
      {[
        [text.due, stats.dueCards],
        [text.new, stats.newCards],
        [text.reviewed, stats.reviewsToday],
        [text.mastered, stats.masteredCards],
      ].map(([label, value]) => <div key={String(label)} className="rounded-2xl bg-white p-4 shadow-card dark:bg-white/5">
        <p className="text-xs font-bold text-slate-500">{label}</p>
        <p className="mt-1 text-2xl font-black text-cobalt">{value}</p>
      </div>)}
    </div>}

    <div role="group" aria-label={language === 'hi' ? 'दोहराव सूची' : 'Revision list'} className="mt-5 flex flex-wrap gap-2">
      {views.map((item) => <button type="button" key={item.id} aria-pressed={view === item.id}
        className={`rounded-full border px-4 py-2 text-sm font-bold ${view === item.id ? 'border-cobalt bg-cobalt text-white' : 'border-slate-200 bg-white text-slateink dark:border-white/10 dark:bg-white/5 dark:text-white'}`}
        onClick={() => { setView(item.id); setCards([]); setRevealed(false); setNotice(''); pendingRequestId.current = null }}>
        {language === 'hi' ? item.hi : item.en}
        {item.id === 'difficult' && stats?.difficultCards ? ` · ${stats.difficultCards}` : ''}
        {item.id === 'forgotten' && stats?.forgottenCards ? ` · ${stats.forgottenCards}` : ''}
      </button>)}
    </div>

    {error && <p role="alert" className="mt-5 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>}
    {notice && <p role="status" className="mt-5 rounded-2xl bg-emerald/10 p-4 text-sm font-bold text-emerald-800 dark:text-emerald-200">{notice}</p>}
    {loading && <p role="status" className="mt-8">{text.loading}</p>}

    {!loading && !error && !current && <section className="mt-8 rounded-3xl border border-slate-100 bg-white p-8 text-center shadow-card dark:border-white/10 dark:bg-white/5">
      <p className="text-4xl" aria-hidden="true">✨</p>
      <h2 className="mt-3 text-2xl font-black">
        {view !== 'due' ? (language === 'hi' ? 'इस सूची में अभी कोई कार्ड नहीं है।' : 'No cards in this list yet.') : progressCount === 0 && (stats?.totalReviews ?? 0) > 0 ? text.caughtUp : text.noCards}
      </h2>
      <p className="mt-2 text-sm text-slate-500">{text.intro}</p>
      {progressCount > 0 && <button type="button" className="button-secondary mt-5" onClick={() => void loadCards()}>{text.reload}</button>}
      {progressCount === 0 && <Link className="button-primary mt-5 inline-block" to="/courses">{language === 'hi' ? 'पाठ देखें' : 'Browse lessons'}</Link>}
    </section>}

    {current && <section className="mt-8 rounded-3xl border border-slate-100 bg-white p-5 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-8">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-black text-cobalt">{text.position} · {cards.length}</span>
        <span className="text-xs font-bold text-slate-500">{text.lesson}: {current.lessonTitle}</span>
      </div>
      <div className="mt-7 min-h-44 rounded-3xl bg-cream px-5 py-8 text-center dark:bg-white/5 sm:px-8">
        <p className="text-xs font-black uppercase tracking-wider text-slate-400">{language === 'hi' ? 'अर्थ' : 'Meaning'}</p>
        <h2 className="mt-3 text-3xl font-black">{current.teachingText}</h2>
        {current.secondaryText && <p className="mt-2 text-sm text-slate-500">{current.secondaryText}</p>}
        {revealed && <div className="mt-7 border-t border-slate-200 pt-5 dark:border-white/10">
          <p className="text-xs font-black uppercase tracking-wider text-cobalt">{language === 'hi' ? 'चेक' : 'Czech'}</p>
          <p className="mt-2 text-3xl font-black" lang="cs">{current.czechText}</p>
          {current.pronunciation && <p className="mt-2 text-sm text-slate-500">{current.pronunciation}</p>}
          {current.czechExample && <p className="mt-3 text-sm italic text-slate-600 dark:text-slate-300" lang="cs">“{current.czechExample}”</p>}
        </div>}
      </div>
      {!revealed ? <button type="button" className="button-primary mt-5 w-full" onClick={() => setRevealed(true)}>{text.showAnswer}</button> : canRate ? <>
        <p className="mt-5 text-center text-sm font-bold text-slate-600 dark:text-slate-300">{text.instructions}</p>
        <div className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-3">
          {qualityOptions.map((option) => <button
            type="button"
            key={option.quality}
            className="button-secondary !px-3 !py-3 text-sm"
            disabled={busy}
            onClick={() => void submitReview(option.quality)}
          >{language === 'hi' ? option.hi : option.en} · {option.quality}</button>)}
        </div>
        <button type="button" className="mt-4 w-full text-sm font-bold text-slate-500" onClick={() => setRevealed(false)}>{text.hideAnswer}</button>
      </> : <>
        <p className="mt-5 text-center text-sm font-bold text-slate-500">{language === 'hi' ? 'केवल अभ्यास: यह कार्ड अभी देय नहीं है।' : 'Practice only: this card is not due for rating yet.'} {current.dueAt && new Intl.DateTimeFormat(language === 'hi' ? 'hi-IN' : 'en', { dateStyle: 'medium' }).format(new Date(current.dueAt))}</p>
        <button type="button" className="button-secondary mt-3 w-full" onClick={() => { setCards((list) => [...list.slice(1), list[0]]); setRevealed(false) }}>{language === 'hi' ? 'अगला कार्ड' : 'Next card'}</button>
      </>}
    </section>}
  </main>
}
