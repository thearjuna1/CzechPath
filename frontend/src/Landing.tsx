import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, Check, Flame, Headphones, Layers, MessagesSquare, Route, Volume2 } from 'lucide-react'
import { useCzechVoices } from './audio'
import { useLanguage } from './i18n'
import { Ring } from './ui'
import { getCzechVoices, speakCzech } from './voice'

const previewWords = [
  { czech: 'Ahoj', english: 'Hello', hindi: 'नमस्ते', pronunciation: 'AH-hoy' },
  { czech: 'Děkuji', english: 'Thank you', hindi: 'धन्यवाद', pronunciation: 'DYEH-koo-yee' },
  { czech: 'Prosím', english: 'Please', hindi: 'कृपया', pronunciation: 'PRO-seem' },
]

/** `rise` is the height of each star in the path, in percent from the top. */
const levels = [
  { code: 'A0', rise: 82, open: true, name: 'First words', can: 'Greet people, say who you are and read the Czech alphabet.' },
  { code: 'A1', rise: 68, open: true, name: 'Everyday basics', can: 'Order food, ask prices and talk about your family and day.' },
  { code: 'A2', rise: 72, open: true, name: 'Getting around', can: 'Handle shops, transport and appointments, and talk about the past.' },
  { code: 'B1', rise: 46, open: true, name: 'Independent', can: 'Tell stories, give opinions and cope with most situations while travelling.' },
  { code: 'B2', rise: 50, open: true, name: 'Confident', can: 'Follow discussions, argue a point and write clear, detailed messages.' },
  { code: 'C1', rise: 28, open: false, name: 'Advanced', can: 'Work and study in Czech, with idioms and a formal or informal voice.' },
  { code: 'C2', rise: 16, open: false, name: 'Mastery', can: 'Understand nearly everything and express fine shades of meaning.' },
]

export default function Landing() {
  const { t } = useLanguage()
  return <main>
    <section className="mx-auto grid max-w-7xl items-center gap-12 px-5 pb-16 pt-14 sm:px-8 sm:pt-20 lg:grid-cols-[1.1fr_.9fr] lg:pb-24 lg:pt-24">
      <div>
        <h1 className="max-w-2xl text-[2.75rem] font-bold leading-[1.02] sm:text-6xl lg:text-7xl">{t('Learn Czech, from your first ahoj.')}</h1>
        <p className="mt-6 max-w-xl text-lg leading-8 text-slate-600 dark:text-slate-300">{t('Short lessons with explanations in English or Hindi, spaced review, listening and speaking practice, and a clear path from A0 upwards.')}</p>
        <div className="mt-8 flex flex-col gap-3 sm:flex-row">
          <Link to="/lessons/hello-and-polite-words" className="button-primary inline-flex items-center justify-center gap-2">{t('Try the free preview')} <ArrowRight size={18} aria-hidden="true" /></Link>
          <a href="/#preview" className="button-secondary inline-flex items-center justify-center">{t('See the 3-word preview')}</a>
        </div>
        <ul className="mt-8 flex flex-wrap gap-x-6 gap-y-2 text-sm font-semibold text-slate-600 dark:text-slate-300">
          {['Start at any level', 'Learn in English or Hindi'].map((item) => <li key={item} className="inline-flex items-center gap-1.5"><Check size={16} className="text-emerald" aria-hidden="true" /> {t(item)}</li>)}
        </ul>
      </div>
      <WordCard />
    </section>
    <LevelPath />
    <Features />
    <ProgressExample />
    <section className="mx-auto max-w-7xl px-5 py-16 sm:px-8 sm:py-20">
      <div className="panel spotlight flex flex-col items-start justify-between gap-6 px-7 py-9 sm:flex-row sm:items-center sm:px-10 sm:py-12">
        <div><h2 className="text-3xl font-bold">{t('Ready to find your CzechPath?')}</h2><p className="mt-2 text-slate-600 dark:text-slate-300">{t('Your next chapter starts with ahoj.')}</p></div>
        <Link to="/pricing" className="button-primary inline-flex shrink-0 items-center gap-2">{t('Explore pricing')} <ArrowRight size={18} aria-hidden="true" /></Link>
      </div>
    </section>
  </main>
}

function WordCard() {
  const { language, t } = useLanguage()
  const voices = useCzechVoices()
  const [notice, setNotice] = useState('')

  function play(word: string) {
    setNotice('')
    try {
      const voice = voices[0] ?? getCzechVoices()[0]
      if (!voice) throw new Error('missing')
      speakCzech(word, voice, 0.75)
    } catch {
      setNotice(t('No Czech voice is available in this browser. Use the written text instead.'))
    }
  }

  return <div id="preview" className="panel spotlight mx-auto w-full max-w-lg scroll-mt-24 p-5 sm:p-7">
    <h2 className="text-xl font-bold">{t('Your first three words')}</h2>
    <ul className="mt-5 divide-y divide-slate-200 dark:divide-indigo-300/10">
      {previewWords.map((word) => <li key={word.czech} className="flex items-center justify-between gap-4 py-4">
        <div>
          <p lang="cs" className="font-display text-4xl font-bold">{word.czech}</p>
          <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">{language === 'en' ? word.english : word.hindi}<span className="ml-3 text-slate-500">{word.pronunciation}</span></p>
        </div>
        <button type="button" className="button-secondary !rounded-full !p-3" aria-label={`${t('Listen to')} ${word.czech}`} onClick={() => play(word.czech)}><Volume2 size={18} aria-hidden="true" /></button>
      </li>)}
    </ul>
    {notice && <p role="status" className="mt-2 rounded-xl bg-amber/10 p-3 text-sm">{notice}</p>}
  </div>
}

function LevelPath() {
  const { t } = useLanguage()
  const [chosen, setChosen] = useState(0)
  const level = levels[chosen]
  const x = (index: number) => (index + 0.5) * (100 / levels.length)
  return <section aria-labelledby="path-title" className="mx-auto max-w-7xl px-5 py-12 sm:px-8 sm:py-16">
    <h2 id="path-title" className="max-w-xl text-3xl font-bold sm:text-4xl">{t('One path, seven levels')}</h2>
    <p className="mt-3 max-w-xl text-slate-600 dark:text-slate-300">{t('Choose a star to see what you can do at that level.')}</p>
    <div className="relative mt-6 h-44 sm:h-56">
      <svg className="absolute inset-0 h-full w-full" viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
        <polyline points={levels.map((item, index) => `${x(index)},${item.rise}`).join(' ')} fill="none" stroke="#818cf8" strokeOpacity="0.45" strokeWidth="1.5" vectorEffect="non-scaling-stroke" />
      </svg>
      {levels.map((item, index) => <button type="button" key={item.code} aria-pressed={index === chosen} onClick={() => setChosen(index)}
        style={{ left: `${x(index)}%`, top: `${item.rise}%` }}
        className={`absolute grid h-11 w-11 -translate-x-1/2 -translate-y-1/2 place-items-center rounded-full border text-sm font-bold transition sm:h-14 sm:w-14 ${
          index === chosen ? 'border-aqua bg-cobalt text-white shadow-glow'
            : `bg-cream hover:border-cobalt dark:bg-slate-900 ${item.open ? 'border-cobalt/50' : 'border-dashed border-slate-400 text-slate-500'}`}`}>
        {item.code}
      </button>)}
    </div>
    <div key={level.code} aria-live="polite" className="panel reveal mt-6 flex flex-col justify-between gap-4 p-6 sm:flex-row sm:items-center">
      <div>
        <h3 className="font-display text-2xl font-bold">{level.code}: {t(level.name)}</h3>
        <p className="mt-2 max-w-2xl text-slate-600 dark:text-slate-300">{t(level.can)}</p>
      </div>
      {level.open
        ? <Link to="/courses" className="button-secondary shrink-0 text-center">{t('Browse courses')}</Link>
        : <span className="shrink-0 rounded-full border border-dashed border-slate-400 px-4 py-2 text-sm font-bold text-slate-500">{t('Planned, not available yet')}</span>}
    </div>
  </section>
}

function Features() {
  const { t } = useLanguage()
  const features = [
    { Icon: Route, title: 'A path that makes sense', text: 'Lessons build step by step, with vocabulary, grammar and exercises in each one.', span: 'md:col-span-2' },
    { Icon: Layers, title: 'Words that stick', text: 'Flashcards come back just before you would forget them.', span: '' },
    { Icon: Headphones, title: 'Listen and speak', text: 'Hear Czech at three speeds, record yourself and compare.', span: '' },
    { Icon: MessagesSquare, title: 'Practise conversations', text: 'Role-play everyday situations with a tutor that runs on a local model when one is set up.', span: 'md:col-span-2' },
  ]
  return <section id="how" aria-labelledby="how-title" className="mx-auto max-w-7xl scroll-mt-20 px-5 py-12 sm:px-8 sm:py-16">
    <h2 id="how-title" className="text-3xl font-bold sm:text-4xl">{t('How you learn here')}</h2>
    <div className="mt-8 grid gap-4 md:grid-cols-3">
      {features.map(({ Icon, title, text, span }) => <article key={title} className={`panel spotlight p-6 ${span}`}>
        <Icon size={26} className="text-cobalt" aria-hidden="true" />
        <h3 className="mt-4 font-display text-xl font-bold">{t(title)}</h3>
        <p className="mt-2 max-w-xl leading-7 text-slate-600 dark:text-slate-300">{t(text)}</p>
      </article>)}
    </div>
  </section>
}

function ProgressExample() {
  const { t } = useLanguage()
  return <section aria-labelledby="progress-title" className="mx-auto grid max-w-7xl items-center gap-10 px-5 py-12 sm:px-8 lg:grid-cols-2">
    <div>
      <h2 id="progress-title" className="text-3xl font-bold sm:text-4xl">{t('See your progress add up')}</h2>
      <p className="mt-3 max-w-lg leading-7 text-slate-600 dark:text-slate-300">{t('Set a daily goal, earn XP for correct answers and keep a streak going. Your dashboard shows where you are in every level.')}</p>
    </div>
    <figure className="panel flex flex-wrap items-center justify-center gap-8 p-7">
      <Ring percent={70} label={t('Example daily goal')}><span className="font-display text-2xl font-bold">14</span><span className="block text-xs text-slate-500">/ 20 XP</span></Ring>
      <div>
        <p className="flex items-center gap-2 font-display text-2xl font-bold"><Flame size={22} className="text-amber" aria-hidden="true" />{t('1 day')}</p>
        <p className="text-sm text-slate-500">{t('streak preview')}</p>
      </div>
      <figcaption className="w-full text-center text-xs text-slate-500">{t('Example only, not your data.')}</figcaption>
    </figure>
  </section>
}
