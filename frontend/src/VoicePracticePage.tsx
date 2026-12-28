import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'
import { createCzechRecognition, getCzechVoices, speakCzech } from './voice'
import type { CzechRecognition } from './voice'

type Prompt = {
  vocabularyId: number
  czechText: string
  pronunciation: string | null
  czechExample: string | null
  meaning: string
  lessonTitle: string
}

type Stats = {
  totalAttempts: number
  matchingAttempts: number
  practicedWords: number
}

type AttemptResponse = {
  vocabularyId: number
  textMatch: boolean
  correctText: string
  matchingAttempts: number
  totalAttempts: number
  practicedWords: number
  idempotent: boolean
}

const words = {
  en: {
    title: 'Czech listening & pronunciation',
    intro: 'Listen to a real browser-provided Czech voice, then practice saying or typing the word.',
    loading: 'Loading published pronunciation prompts…',
    play: 'Play Czech pronunciation',
    noVoice: 'No Czech speech voice is available in this browser. Audio is not being simulated; use the written prompt and typed practice instead.',
    selectVoice: 'Czech voice',
    mic: 'Start Czech speech recognition',
    micUnavailable: 'Speech recognition is unavailable. You can type your answer instead.',
    micNotice: 'Browser speech recognition may use the browser provider. Audio is not sent to CzechPath; only the transcript you submit is checked, and raw transcripts are not stored.',
    transcript: 'Recognized or typed Czech',
    submit: 'Check text match',
    matched: 'The browser transcript matches the expected Czech text.',
    notMatched: 'The text does not match yet. Check the spelling and diacritics, then try again.',
    correctAnswer: 'Expected text',
    stats: 'Your saved practice',
    attempts: 'Attempts',
    matches: 'Text matches',
    words: 'Words practiced',
    previous: 'Previous word',
    next: 'Next word',
    noPrompts: 'No published Czech vocabulary is available to practice yet.',
    lesson: 'Lesson',
    signIn: 'Sign in to save private pronunciation practice.',
    typedOnly: 'Text match only; no phoneme, accent, or pronunciation-quality score is calculated.',
  },
  hi: {
    title: 'चेक सुनना और उच्चारण अभ्यास',
    intro: 'ब्राउज़र में उपलब्ध असली चेक आवाज़ सुनें, फिर बोलकर या लिखकर अभ्यास करें।',
    loading: 'प्रकाशित उच्चारण अभ्यास लोड हो रहे हैं…',
    play: 'चेक उच्चारण सुनें',
    noVoice: 'इस ब्राउज़र में चेक आवाज़ उपलब्ध नहीं है। ऑडियो का अनुकरण नहीं किया जा रहा; लिखित संकेत और टाइप अभ्यास का उपयोग करें।',
    selectVoice: 'चेक आवाज़',
    mic: 'चेक भाषण पहचान शुरू करें',
    micUnavailable: 'भाषण पहचान उपलब्ध नहीं है। आप उत्तर टाइप कर सकते हैं।',
    micNotice: 'ब्राउज़र की भाषण पहचान ब्राउज़र प्रदाता का उपयोग कर सकती है। ऑडियो CzechPath को नहीं भेजा जाता; केवल भेजा गया पाठ जाँचा जाता है और कच्चा पाठ संग्रहीत नहीं होता।',
    transcript: 'पहचाना या टाइप किया गया चेक',
    submit: 'पाठ मिलान जाँचें',
    matched: 'ब्राउज़र का पाठ अपेक्षित चेक पाठ से मेल खाता है।',
    notMatched: 'पाठ अभी मेल नहीं खाता। वर्तनी और डायाक्रिटिक्स जाँचकर फिर कोशिश करें।',
    correctAnswer: 'अपेक्षित पाठ',
    stats: 'आपका सहेजा अभ्यास',
    attempts: 'प्रयास',
    matches: 'पाठ मिलान',
    words: 'अभ्यास किए शब्द',
    previous: 'पिछला शब्द',
    next: 'अगला शब्द',
    noPrompts: 'अभी अभ्यास के लिए कोई प्रकाशित चेक शब्द उपलब्ध नहीं है।',
    lesson: 'पाठ',
    signIn: 'निजी उच्चारण अभ्यास सहेजने के लिए साइन इन करें।',
    typedOnly: 'केवल पाठ मिलान; ध्वनि, लहजे या उच्चारण गुणवत्ता का कोई अंक नहीं दिया जाता।',
  },
} as const

export default function VoicePracticePage() {
  const { account, loading: accountLoading } = useAuth()
  const { language } = useLanguage()
  const text = words[language]
  const [prompts, setPrompts] = useState<Prompt[]>([])
  const [stats, setStats] = useState<Stats | null>(null)
  const [index, setIndex] = useState(0)
  const [voices, setVoices] = useState<SpeechSynthesisVoice[]>([])
  const [selectedVoice, setSelectedVoice] = useState('')
  const [transcript, setTranscript] = useState('')
  const [recording, setRecording] = useState(false)
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [feedback, setFeedback] = useState<AttemptResponse | null>(null)
  const [playbackNotice, setPlaybackNotice] = useState('')
  const recognition = useRef<CzechRecognition | null>(null)
  const pendingRequestId = useRef<string | null>(null)
  const prompt = prompts[index]

  const loadPractice = useCallback(async () => {
    setError('')
    const [availablePrompts, currentStats] = await Promise.all([
      apiRequest<Prompt[]>(`/api/voice/prompts?limit=50&language=${language}`),
      apiRequest<Stats>('/api/voice/stats'),
    ])
    setPrompts(availablePrompts)
    setStats(currentStats)
    setIndex((current) => Math.min(current, Math.max(0, availablePrompts.length - 1)))
  }, [language])

  useEffect(() => {
    if (!account) {
      setLoading(false)
      return
    }
    let active = true
    setLoading(true)
    Promise.all([
      apiRequest<Prompt[]>(`/api/voice/prompts?limit=50&language=${language}`),
      apiRequest<Stats>('/api/voice/stats'),
    ]).then(([availablePrompts, currentStats]) => {
      if (!active) return
      setPrompts(availablePrompts)
      setStats(currentStats)
    }).catch((reason: unknown) => {
      if (active) setError(reason instanceof Error ? reason.message : 'Could not load pronunciation practice.')
    }).finally(() => {
      if (active) setLoading(false)
    })
    return () => { active = false }
  }, [account, language])

  useEffect(() => {
    const updateVoices = () => setVoices(getCzechVoices())
    updateVoices()
    const synthesis = window.speechSynthesis
    if (!synthesis) return
    synthesis.addEventListener('voiceschanged', updateVoices)
    return () => {
      synthesis.removeEventListener('voiceschanged', updateVoices)
      synthesis.cancel()
    }
  }, [])

  useEffect(() => {
    if (!selectedVoice && voices.length > 0) setSelectedVoice(voices[0].voiceURI)
  }, [selectedVoice, voices])

  useEffect(() => () => recognition.current?.stop(), [])

  function changePrompt(nextIndex: number) {
    setIndex(nextIndex)
    setTranscript('')
    setFeedback(null)
    setError('')
    setPlaybackNotice('')
    pendingRequestId.current = null
    recognition.current?.stop()
    recognition.current = null
    setRecording(false)
  }

  function playPrompt() {
    setPlaybackNotice('')
    if (voices.length === 0) {
      setPlaybackNotice(text.noVoice)
      return
    }
    const voice = voices.find((item) => item.voiceURI === selectedVoice)
    if (!voice) {
      setPlaybackNotice(text.noVoice)
      return
    }
    try {
      speakCzech(prompt.czechText, voice)
    } catch (reason) {
      setPlaybackNotice(reason instanceof Error ? reason.message : text.noVoice)
    }
  }

  function startRecognition() {
    setError('')
    const nextRecognition = createCzechRecognition()
    if (!nextRecognition) {
      setError(text.micUnavailable)
      return
    }
    recognition.current?.stop()
    recognition.current = nextRecognition
    nextRecognition.onresult = (event) => {
      const heard = event.results[0]?.[0]?.transcript ?? ''
      setTranscript(heard)
      setRecording(false)
    }
    nextRecognition.onerror = (event) => {
      setError(event.error === 'not-allowed' ? 'Microphone permission was denied. Type your answer instead.' : text.micUnavailable)
      setRecording(false)
    }
    nextRecognition.onend = () => setRecording(false)
    try {
      setRecording(true)
      nextRecognition.start()
    } catch (reason) {
      setRecording(false)
      setError(reason instanceof Error ? reason.message : text.micUnavailable)
    }
  }

  async function submitAttempt() {
    if (!prompt || !transcript.trim() || busy) return
    setBusy(true)
    setError('')
    const requestId = pendingRequestId.current ?? globalThis.crypto.randomUUID()
    pendingRequestId.current = requestId
    try {
      const result = await apiRequest<AttemptResponse>(
        `/api/voice/practice/${prompt.vocabularyId}`,
        { method: 'POST', body: JSON.stringify({ requestId, transcript }) },
      )
      pendingRequestId.current = null
      setFeedback(result)
      setStats((current) => current ? {
        ...current,
        totalAttempts: result.totalAttempts,
        matchingAttempts: result.matchingAttempts,
        practicedWords: result.practicedWords,
      } : current)
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not check this practice attempt.')
    } finally {
      setBusy(false)
    }
  }

  if (accountLoading) return <main className="mx-auto max-w-4xl px-5 py-16"><p role="status">{text.loading}</p></main>
  if (!account) return <Navigate to="/login" replace state={{ message: text.signIn }} />

  return <main className="mx-auto min-h-[70vh] max-w-4xl px-5 py-10 sm:px-8 sm:py-14">
    <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-end">
      <div>
        <p className="text-sm font-extrabold uppercase tracking-[.18em] text-cobalt">CzechPath</p>
        <h1 className="mt-2 text-4xl font-black">{text.title}</h1>
        <p className="mt-3 max-w-2xl text-slate-600 dark:text-slate-300">{text.intro}</p>
      </div>
      <Link to="/dashboard" className="text-sm font-bold text-cobalt">← {language === 'hi' ? 'डैशबोर्ड' : 'Dashboard'}</Link>
    </div>

    {stats && <div className="mt-6 grid grid-cols-3 gap-3">
      {[[text.attempts, stats.totalAttempts], [text.matches, stats.matchingAttempts], [text.words, stats.practicedWords]]
        .map(([label, value]) => <div key={String(label)} className="rounded-2xl bg-white p-4 shadow-card dark:bg-white/5">
          <p className="text-xs font-bold text-slate-500">{label}</p>
          <p className="mt-1 text-2xl font-black text-cobalt">{value}</p>
        </div>)}
    </div>}

    {error && <p role="alert" className="mt-5 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/30 dark:text-rose-200">{error}</p>}
    {loading && <p role="status" className="mt-8">{text.loading}</p>}
    {!loading && !error && !prompt && <section className="mt-8 rounded-3xl bg-white p-8 text-center shadow-card dark:bg-white/5">
      <p className="text-4xl" aria-hidden="true">🎧</p>
      <h2 className="mt-3 text-2xl font-black">{text.noPrompts}</h2>
      <Link to="/courses" className="button-primary mt-5 inline-block">{language === 'hi' ? 'पाठ देखें' : 'Browse lessons'}</Link>
    </section>}

    {prompt && <section className="mt-8 rounded-3xl border border-slate-100 bg-white p-5 shadow-card dark:border-white/10 dark:bg-white/5 sm:p-8">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <span className="rounded-full bg-cobalt/10 px-3 py-1 text-xs font-black text-cobalt">{index + 1} / {prompts.length}</span>
        <span className="text-xs font-bold text-slate-500">{text.lesson}: {prompt.lessonTitle}</span>
      </div>
      <div className="mt-6 rounded-3xl bg-cream px-5 py-8 text-center dark:bg-white/5">
        <p className="text-xs font-black uppercase tracking-wider text-slate-400">{language === 'hi' ? 'अर्थ' : 'Meaning'}</p>
        <h2 className="mt-3 text-3xl font-black">{prompt.meaning}</h2>
        <p className="mt-3 text-sm text-slate-500">{text.typedOnly}</p>
      </div>

      {voices.length > 0 ? <div className="mt-5 flex flex-col gap-3 sm:flex-row">
        <label className="flex-1 text-sm font-bold">{text.selectVoice}
          <select className="mt-2 w-full rounded-xl border border-slate-200 bg-white px-3 py-3 dark:border-white/10 dark:bg-slate-900" value={selectedVoice} onChange={(event) => setSelectedVoice(event.target.value)}>
            {voices.map((voice) => <option key={voice.voiceURI} value={voice.voiceURI}>{voice.name} · {voice.lang}</option>)}
          </select>
        </label>
        <button type="button" className="button-secondary self-end" onClick={playPrompt}>{text.play}</button>
      </div> : <button type="button" className="button-secondary mt-5 w-full" onClick={playPrompt}>{text.play}</button>}
      {playbackNotice && <p role="status" className="mt-3 rounded-xl bg-amber/10 p-3 text-sm text-amber-900 dark:text-amber-100">{playbackNotice}</p>}

      <div className="mt-5 rounded-2xl border border-slate-200 p-4 text-sm text-slate-600 dark:border-white/10 dark:text-slate-300">{text.micNotice}</div>
      <button type="button" className="button-secondary mt-5 w-full" disabled={recording || busy} onClick={startRecognition}>
        {recording ? (language === 'hi' ? 'सुन रहा है…' : 'Listening…') : text.mic}
      </button>
      <label className="mt-5 block text-sm font-bold">{text.transcript}
        <input
          className="mt-2 w-full rounded-xl border border-slate-200 bg-white px-4 py-3 dark:border-white/10 dark:bg-slate-900"
          value={transcript}
          onChange={(event) => { setTranscript(event.target.value); setFeedback(null) }}
          maxLength={200}
          lang="cs"
          autoComplete="off"
        />
      </label>
      <button type="button" className="button-primary mt-3 w-full" disabled={!transcript.trim() || busy} onClick={() => void submitAttempt()}>
        {busy ? (language === 'hi' ? 'जाँच रहा है…' : 'Checking…') : text.submit}
      </button>
      {feedback && <div role="status" className={`mt-4 rounded-2xl p-4 text-sm ${feedback.textMatch ? 'bg-emerald/10 text-emerald-800 dark:text-emerald-200' : 'bg-amber/10 text-amber-900 dark:text-amber-100'}`}>
        <p className="font-black">{feedback.textMatch ? text.matched : text.notMatched}</p>
        {!feedback.textMatch && <p className="mt-1"><strong>{text.correctAnswer}:</strong> <span lang="cs">{feedback.correctText}</span></p>}
        <p className="mt-2 text-xs">{feedback.matchingAttempts} / {feedback.totalAttempts}</p>
      </div>}
      {prompt.pronunciation && <p className="mt-4 text-sm text-slate-500">{prompt.pronunciation}</p>}
      {prompt.czechExample && <p className="mt-2 text-sm italic text-slate-600 dark:text-slate-300" lang="cs">“{prompt.czechExample}”</p>}
      <div className="mt-6 flex gap-3">
        <button type="button" className="button-secondary flex-1" disabled={index === 0} onClick={() => changePrompt(index - 1)}>{text.previous}</button>
        <button type="button" className="button-primary flex-1" disabled={index >= prompts.length - 1} onClick={() => changePrompt(index + 1)}>{text.next}</button>
      </div>
      <button type="button" className="mt-4 w-full text-sm font-bold text-slate-500" onClick={() => void loadPractice()}>
        {language === 'hi' ? 'अभ्यास ताज़ा करें' : 'Refresh practice'}
      </button>
    </section>}
  </main>
}
