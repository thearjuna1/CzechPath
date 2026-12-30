import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Navigate } from 'react-router-dom'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'
import { SpeakButtons } from './audio'
import { retitle, useLearning, useTarget, withQuery } from './learning'
import { createRecognition } from './voice'

type Conversation = {
  id: number
  title: string
  teachingLanguage: 'en' | 'hi'
  updatedAt: string
  version: number
  scenario?: string
  level?: string
}

type Scenario = { id: string; title: string; titleHi: string; minLevel: string }
type Usage = { usedToday: number; dailyLimit: number; suggestedLevel: string; available?: boolean }
const levels = ['A0', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2']

type Message = {
  id: number
  role: 'user' | 'assistant'
  content: string
  createdAt: string
}

type ChatResponse = {
  conversation: Conversation
  userMessage: Message
  assistantMessage: Message
}

const copy = {
  en: {
    title: 'Your Czech tutor',
    intro: 'Ask about Czech words, grammar, or everyday phrases. Replies come from the configured local model.',
    notice: 'Messages are sent to the local tutor configured by CzechPath and saved to your account until you delete the conversation. Do not include sensitive personal information.',
    unavailable: 'No conversation history yet. Start with a question such as “When do I use dobrý den?”',
    newChat: 'New conversation',
    conversations: 'Your conversations',
    input: 'Ask your Czech tutor',
    send: 'Send question',
    sending: 'Thinking…',
    delete: 'Delete conversation',
    signIn: 'Sign in to use your private Czech tutor.',
    tutor: 'Czech tutor',
  },
  hi: {
    title: 'आपके चेक भाषा शिक्षक',
    intro: 'चेक शब्दों, व्याकरण या रोज़मर्रा के वाक्यांशों के बारे में पूछें। उत्तर कॉन्फ़िगर किए गए स्थानीय मॉडल से आते हैं।',
    notice: 'संदेश CzechPath द्वारा कॉन्फ़िगर किए गए स्थानीय शिक्षक को भेजे जाते हैं और बातचीत हटाने तक आपके खाते में सहेजे जाते हैं। संवेदनशील निजी जानकारी न भेजें।',
    unavailable: 'अभी कोई बातचीत नहीं है। “dobrý den कब उपयोग करें?” जैसे प्रश्न से शुरू करें।',
    newChat: 'नई बातचीत',
    conversations: 'आपकी बातचीत',
    input: 'अपने चेक शिक्षक से पूछें',
    send: 'प्रश्न भेजें',
    sending: 'सोच रहा है…',
    delete: 'बातचीत हटाएँ',
    signIn: 'निजी चेक शिक्षक का उपयोग करने के लिए साइन इन करें।',
    tutor: 'चेक शिक्षक',
  },
} as const

/** Lines the tutor marks with the language's tag ("CZ:" for Czech) are read aloud; explanations are not. */
function spokenLines(content: string, code: string) {
  const tag = code === 'cs' ? 'CZ:' : `${code.toUpperCase()}:`
  return content.split('\n').filter((line) => line.startsWith(tag)).map((line) => line.slice(tag.length).trim()).join(' ')
}

export default function TutorPage() {
  const { account, loading: accountLoading } = useAuth()
  const { language } = useLanguage()
  const { query } = useLearning()
  const { target, about } = useTarget()
  const text = retitle(copy[language], about)
  const [scenarios, setScenarios] = useState<Scenario[]>([])
  const [usage, setUsage] = useState<Usage | null>(null)
  const [scenario, setScenario] = useState('free')
  const [level, setLevel] = useState('')
  const [conversations, setConversations] = useState<Conversation[]>([])
  const [conversationId, setConversationId] = useState<number | null>(null)
  const [messages, setMessages] = useState<Message[]>([])
  const [draft, setDraft] = useState('')
  const [loading, setLoading] = useState(true)
  const [sending, setSending] = useState(false)
  const [error, setError] = useState('')

  const loadConversations = useCallback(async () => {
    const items = await apiRequest<Conversation[]>(withQuery('/api/tutor/conversations', query))
    setConversations(items)
    return items
  }, [query])

  useEffect(() => {
    if (!account) {
      setLoading(false)
      return
    }
    let active = true
    apiRequest<Conversation[]>(withQuery('/api/tutor/conversations', query))
      .then((items) => {
        if (!active) return
        setConversations(items)
        setConversationId(items.length ? items[0].id : null)
      })
      .catch((reason: unknown) => {
        if (active) setError(reason instanceof Error ? reason.message : 'Could not load tutor conversations.')
      })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [account, query])

  useEffect(() => {
    if (!account) return
    // Optional extras: the chat still works if these cannot be loaded.
    apiRequest<Scenario[]>('/api/tutor/scenarios').then((list) => setScenarios(Array.isArray(list) ? list : [])).catch(() => {})
    apiRequest<Usage>(withQuery('/api/tutor/usage', query)).then(setUsage).catch(() => {})
  }, [account, query])

  useEffect(() => {
    if (conversationId === null) {
      setMessages([])
      return
    }
    let active = true
    apiRequest<Message[]>(`/api/tutor/conversations/${conversationId}/messages`)
      .then((items) => { if (active) setMessages(items) })
      .catch((reason: unknown) => {
        if (active) setError(reason instanceof Error ? reason.message : 'Could not load this conversation.')
      })
    return () => { active = false }
  }, [conversationId])

  const chosenLevel = level || usage?.suggestedLevel || 'A0'
  const off = usage?.available === false
  const current = conversations.find((item) => item.id === conversationId)

  function dictate() {
    const recognition = createRecognition(target.speechLocale)
    if (!recognition) {
      setError(language === 'hi' ? 'इस ब्राउज़र में भाषण पहचान उपलब्ध नहीं है।' : 'Speech recognition is not available in this browser.')
      return
    }
    recognition.onresult = (event) => setDraft(event.results[0]?.[0]?.transcript ?? '')
    recognition.onerror = () => setError(language === 'hi' ? 'आवाज़ पहचानी नहीं जा सकी।' : 'Speech was not recognised.')
    recognition.start()
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const message = draft.trim()
    if (!message || sending) return
    setError('')
    setSending(true)
    try {
      const response = await apiRequest<ChatResponse>('/api/tutor/chat', {
        method: 'POST',
        body: JSON.stringify({ conversationId, message, teachingLanguage: language,
          ...(query ? { targetLanguage: target.code } : {}),
          ...(conversationId === null ? { scenario, level: chosenLevel } : {}), }),
      })
      setConversationId(response.conversation.id)
      setMessages((current) => [...current, response.userMessage, response.assistantMessage])
      setDraft('')
      await loadConversations()
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'The tutor could not answer right now.')
    } finally {
      setSending(false)
      apiRequest<Usage>(withQuery('/api/tutor/usage', query)).then(setUsage).catch(() => {})
    }
  }

  async function deleteConversation() {
    if (conversationId === null) return
    try {
      await apiRequest<void>(`/api/tutor/conversations/${conversationId}`, { method: 'DELETE' })
      const remaining = conversations.filter((item) => item.id !== conversationId)
      setConversations(remaining)
      setConversationId(remaining[0]?.id ?? null)
      setMessages([])
      setError('')
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Could not delete the conversation.')
    }
  }

  if (accountLoading || loading) {
    return <main className="mx-auto max-w-5xl px-5 py-12" aria-live="polite">{text.sending}</main>
  }
  if (!account) return <main className="mx-auto max-w-5xl px-5 py-12"><p>{text.signIn}</p><Navigate to="/login" replace /></main>

  return <main className="mx-auto min-h-[70vh] max-w-6xl px-5 py-10 sm:px-8 sm:py-14">
    <h1 className="mt-2 text-4xl font-bold">{text.title}</h1>
    <p className="mt-3 max-w-3xl text-slate-600 dark:text-slate-300">{text.intro}</p>
    <p className="mt-4 rounded-2xl bg-amber/20 p-4 text-sm leading-6">{text.notice}</p>
    {off && <p role="status" className="mt-4 rounded-2xl bg-slate-100 p-4 font-semibold dark:bg-white/10">{language === 'hi'
      ? 'इस साइट पर ट्यूटर अभी बंद है, इसलिए नए संदेश नहीं भेजे जा सकते। पाठ, फ़्लैशकार्ड और आवाज़ अभ्यास सामान्य रूप से चलते हैं।'
      : 'The tutor is switched off on this site, so new messages cannot be sent. Lessons, flashcards and voice practice work as usual.'}</p>}

    {error && <p role="alert" className="mt-5 rounded-2xl bg-rose-50 p-4 text-sm text-rose-700 dark:bg-rose-950/40 dark:text-rose-200">{error}</p>}

    <div className="mt-5 flex flex-wrap items-end gap-3">
      <label className="text-sm font-bold">{language === 'hi' ? 'रोल-प्ले' : 'Role-play'}
        <select className="mt-1 block max-w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-slateink dark:border-white/10 dark:bg-slate-900 dark:text-white" disabled={conversationId !== null}
          value={current?.scenario ?? scenario} onChange={(event) => setScenario(event.target.value)}>
          {scenarios.map((item) => <option key={item.id} value={item.id} disabled={levels.indexOf(current?.level ?? chosenLevel) < levels.indexOf(item.minLevel)}>
            {language === 'hi' ? item.titleHi : item.title} ({item.minLevel}+)</option>)}
        </select>
      </label>
      <label className="text-sm font-bold">{language === 'hi' ? 'स्तर' : 'Level'}
        <select className="mt-1 block rounded-xl border border-slate-200 bg-white px-3 py-2 text-slateink dark:border-white/10 dark:bg-slate-900 dark:text-white" disabled={conversationId !== null}
          value={current?.level ?? chosenLevel} onChange={(event) => {
            setLevel(event.target.value)
            const picked = scenarios.find((item) => item.id === scenario)
            if (picked && levels.indexOf(event.target.value) < levels.indexOf(picked.minLevel)) setScenario('free')
          }}>
          {levels.map((code) => <option key={code} value={code}>{code}</option>)}
        </select>
      </label>
      {usage && <p className="text-sm text-slate-500">{language === 'hi' ? 'आज के संदेश' : 'Messages today'}: {usage.usedToday} / {usage.dailyLimit}</p>}
    </div>

    <div className="mt-7 grid gap-6 lg:grid-cols-[260px_minmax(0,1fr)]">
      <aside className="panel p-4">
        <button className="button-primary w-full" onClick={() => { setConversationId(null); setMessages([]); setError('') }}>
          {text.newChat}
        </button>
        <h2 className="mb-3 mt-6 text-sm font-bold text-slate-500">{text.conversations}</h2>
        <ul className="space-y-2">
          {conversations.map((conversation) => <li key={conversation.id}>
            <button
              className={`w-full rounded-2xl px-3 py-3 text-left text-sm font-semibold ${conversation.id === conversationId ? 'bg-cobalt/10 text-cobalt' : 'hover:bg-slate-100 dark:hover:bg-white/10'}`}
              onClick={() => { setConversationId(conversation.id); setMessages([]); setError('') }}
            >{conversation.title}</button>
          </li>)}
        </ul>
      </aside>

      <section className="flex min-h-[430px] flex-col panel p-4 sm:p-6" aria-label={text.title}>
        <div className="flex-1 space-y-4 overflow-y-auto" aria-live="polite">
          {messages.length === 0 && <p className="rounded-2xl bg-cream p-4 text-slate-600 dark:bg-white/5 dark:text-slate-300">{target.code === 'cs' ? text.unavailable
            : language === 'hi' ? 'अभी कोई बातचीत नहीं है। रोज़मर्रा के किसी वाक्य के बारे में पूछें।'
              : 'No conversation history yet. Start with a question about an everyday phrase.'}</p>}
          {messages.map((message) => <article key={message.id} className={`max-w-[95%] whitespace-pre-wrap rounded-2xl p-4 sm:max-w-[85%] ${message.role === 'user' ? 'ml-auto bg-cobalt text-white' : 'bg-cream text-slateink dark:bg-white/10 dark:text-white'}`}>
            <p className="text-xs font-bold opacity-70">{message.role === 'user' ? account.displayName : text.tutor}</p>
            <p dir="auto" className="mt-2 leading-7">{message.content}</p>
            {message.role === 'assistant' && spokenLines(message.content, target.code) && <SpeakButtons text={spokenLines(message.content, target.code)} />}
          </article>)}
        </div>
        <form className="mt-5 space-y-3" onSubmit={(event) => void submit(event)}>
          <label className="sr-only" htmlFor="tutor-message">{text.input}</label>
          <textarea
            id="tutor-message"
            dir="auto"
            className="min-h-24 w-full rounded-2xl border border-slate-200 bg-white p-4 outline-none focus:border-cobalt dark:border-white/10 dark:bg-slateink"
            maxLength={2000}
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            placeholder={text.input}
          />
          <button type="button" className="button-secondary" onClick={dictate}>{about(language === 'hi' ? 'चेक में बोलें' : 'Speak in Czech')}</button>
          <div className="flex flex-wrap justify-between gap-3">
            {conversationId !== null && <button type="button" className="button-secondary" onClick={() => void deleteConversation()}>{text.delete}</button>}
            <button className="button-primary ml-auto" type="submit" disabled={off || sending || !draft.trim()}>
              {sending ? text.sending : text.send}
            </button>
          </div>
        </form>
      </section>
    </div>
  </main>
}
