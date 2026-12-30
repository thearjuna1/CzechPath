import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { apiRequest, useAuth } from './auth'
import { useLanguage } from './i18n'
import LanguageAdmin from './LanguageAdmin'
import { languageName } from './learning'

type Text = { title: string; objective: string }
type LessonRow = { id: number; slug: string; level: string; language?: string; title: string | null; published: boolean; preview: boolean }
type Price = { region: string; currency: string; amountMinor: number; displayAmount: string; active: boolean }
type User = { id: number; email: string; name: string; verified: boolean; lifetime: number | boolean }
type Overview = {
  stats: Record<string, number>
  courses: { id: number; level: string; slug?: string; language?: string }[]
  lessons: LessonRow[]
  pricing: Price[]
  users: User[]
  payments: { id: number; email: string; provider: string; currency: string; amountMinor: number; status: string }[]
  audit: { admin: string; action: string; target: string; at: string }[]
}
type Item = Record<string, unknown> & { id?: number }
type Lesson = {
  id: number; slug: string; published: boolean; preview: boolean; estimatedMinutes: number; en: Text; hi: Text
  language?: string; languageName?: string; nativeName?: string
  sections: Item[]; vocabulary: Item[]; exercises: Item[]
}

const newTypes = ['MULTIPLE_CHOICE', 'TRANSLATION', 'FILL_IN_THE_BLANKS', 'WRITING', 'SPEAKING',
  'CORRECT_SPELLING', 'GRAMMAR_CORRECTION', 'SENTENCE_ORDERING', 'SENTENCE_CONSTRUCTION', 'LISTENING_COMPREHENSION',
  'VOCABULARY_RECALL', 'READING_COMPREHENSION', 'WORD_MATCHING']
const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-normal text-slate-900 dark:border-indigo-300/20 dark:bg-slate-900 dark:text-white'
const panel = 'panel mt-5 p-4 first:mt-0'

/** Czech entries keep their short label; other languages are marked with their code. */
const tag = (code?: string) => code && code !== 'cs' ? `${code.toUpperCase()} · ` : ''

/** A level name, with the course address added when a language has several courses at that level. */
function courseLabel(course: { level: string; slug?: string; language?: string }, all: { level: string; language?: string }[]) {
  const shared = all.filter((item) => item.level === course.level && item.language === course.language).length > 1
  return `${tag(course.language)}${course.level}${shared ? ` · ${course.slug}` : ''}`
}

/** One value per line in list fields. */
const lines = (value: string) => value.split('\n').map((line) => line.trim()).filter(Boolean)

type Field = { name: string; label: string; long?: boolean; list?: boolean; optional?: boolean }

function ItemForm({ fields, initial, saveLabel, onSave, onDelete, deleteLabel }: {
  fields: Field[]
  initial: Item
  saveLabel: string
  deleteLabel: string
  onSave: (value: Record<string, unknown>) => Promise<boolean>
  onDelete?: () => void
}) {
  const start = () => Object.fromEntries(fields.map(({ name, list }) => {
    const value = initial[name]
    return [name, list && Array.isArray(value) ? value.join('\n') : String(value ?? '')]
  }))
  const [values, setValues] = useState<Record<string, string>>(start)

  async function submit(event: FormEvent) {
    event.preventDefault()
    const body = Object.fromEntries(fields.map(({ name, list }) => [name, list ? lines(values[name]) : values[name]]))
    const saved = await onSave(body)
    if (saved && initial.id === undefined) setValues(start())
  }

  return <form onSubmit={(event) => void submit(event)} className="grid gap-2 border-t border-slate-200 py-3 dark:border-white/10 sm:grid-cols-2">
    {fields.map(({ name, label, long, list, optional }) => <label key={name} className="text-xs font-bold">
      {label}
      {long || list
        ? <textarea dir="auto" className={field} rows={3} required={!optional && !list} value={values[name]} onChange={(event) => setValues({ ...values, [name]: event.target.value })} />
        : <input dir="auto" className={field} required={!optional} value={values[name]} onChange={(event) => setValues({ ...values, [name]: event.target.value })} />}
    </label>)}
    <div className="flex gap-2 sm:col-span-2">
      <button className="button-primary !px-4 !py-2">{saveLabel}</button>
      {onDelete && <button type="button" className="button-secondary !px-4 !py-2" onClick={onDelete}>{deleteLabel}</button>}
    </div>
  </form>
}

export default function AdminPage() {
  const { account, loading } = useAuth()
  const { language } = useLanguage()
  const tx = (english: string, hindi: string) => language === 'hi' ? hindi : english
  const [overview, setOverview] = useState<Overview | null>(null)
  const [lesson, setLesson] = useState<Lesson | null>(null)
  const [tab, setTab] = useState<'lessons' | 'courses' | 'languages' | 'statistics' | 'pricing' | 'users' | 'payments' | 'audit'>('lessons')
  const [newType, setNewType] = useState(newTypes[0])
  const [course, setCourse] = useState(0)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')

  const fail = (reason: unknown) => setError(reason instanceof Error ? reason.message : 'The request could not be completed.')
  const load = useCallback(() => apiRequest<Overview>('/api/admin/overview').then(setOverview), [])
  const open = (id: number) => apiRequest<Lesson>(`/api/admin/lessons/${id}`).then(setLesson).catch(fail)

  useEffect(() => {
    if (account) load().catch(fail)
  }, [account, load])

  async function change(path: string, method: string, body?: unknown) {
    setError('')
    setMessage('')
    try {
      const result = await apiRequest<{ id?: number }>(path, {
        method, ...(body === undefined ? {} : { body: JSON.stringify(body) }),
      })
      await load()
      const id = result?.id ?? lesson?.id
      if (id) setLesson(await apiRequest<Lesson>(`/api/admin/lessons/${id}`))
      setMessage(tx('Saved.', 'सहेज लिया गया।'))
      return true
    } catch (reason) {
      fail(reason)
      return false
    }
  }

  async function uploadAudio(wordId: number, file: File) {
    setError('')
    setMessage('')
    const body = new FormData()
    body.set('file', file)
    try {
      await apiRequest(`/api/admin/vocabulary/${wordId}/audio`, { method: 'POST', body })
      if (lesson) await open(lesson.id)
      setMessage(tx('Saved.', 'सहेज लिया गया।'))
    } catch (reason) {
      fail(reason)
    }
  }

  function remove(path: string) {
    if (window.confirm(tx('Delete this item? This cannot be undone.', 'इसे हटाएँ? इसे वापस नहीं लाया जा सकता।'))) void change(path, 'DELETE')
  }

  // Field labels name the language the open lesson teaches.
  const targetName = languageName({ code: lesson?.language ?? 'cs', name: lesson?.languageName ?? 'Czech' }, language)
  const save = tx('Save', 'सहेजें')
  const del = tx('Delete', 'हटाएँ')

  if (loading) return <main className="mx-auto max-w-5xl px-5 py-12">…</main>
  if (!account) return <main className="mx-auto max-w-5xl px-5 py-12"><Link to="/login">{tx('Sign in', 'साइन इन करें')}</Link></main>
  if (!overview) return <main className="mx-auto max-w-5xl px-5 py-12">{error ? <p role="alert">{error}</p> : '…'}</main>

  const textFields: Field[] = [{ name: 'title', label: tx('Title', 'शीर्षक') }, { name: 'objective', label: tx('Objective', 'उद्देश्य') }]
  const sectionFields: Field[] = [
    { name: 'titleEn', label: 'Title (English)' }, { name: 'titleHi', label: 'शीर्षक (हिन्दी)' },
    { name: 'bodyEn', label: 'Text (English)', long: true }, { name: 'bodyHi', label: 'पाठ (हिन्दी)', long: true }]
  const wordFields: Field[] = [
    { name: 'czech', label: lesson?.nativeName ?? 'Čeština' }, { name: 'pronunciation', label: tx('Pronunciation', 'उच्चारण'), optional: true },
    { name: 'example', label: tx(`${targetName} example`, `${targetName} उदाहरण`), optional: true },
    { name: 'en', label: 'English' }, { name: 'hi', label: 'हिन्दी' }]
  const exerciseFields: Field[] = [
    { name: 'promptEn', label: 'Instruction (English)' }, { name: 'promptHi', label: 'निर्देश (हिन्दी)' },
    { name: 'promptCzech', label: tx(`${targetName} prompt`, `${targetName} प्रश्न`), optional: true },
    { name: 'answers', label: tx('Correct answers, one per line (main answer first)', 'सही उत्तर, हर पंक्ति में एक (मुख्य पहले)'), list: true },
    { name: 'choices', label: tx('Choices, one per line (multiple choice only)', 'विकल्प, हर पंक्ति में एक'), list: true },
    { name: 'choicesEn', label: tx('English learners: different choices (optional)', 'अंग्रेज़ी शिक्षार्थी: अलग विकल्प (वैकल्पिक)'), list: true },
    { name: 'answersEn', label: tx('English learners: different answers (optional)', 'अंग्रेज़ी शिक्षार्थी: अलग उत्तर (वैकल्पिक)'), list: true },
    { name: 'choicesHi', label: tx('Hindi learners: different choices (optional)', 'हिन्दी शिक्षार्थी: अलग विकल्प (वैकल्पिक)'), list: true },
    { name: 'answersHi', label: tx('Hindi learners: different answers (optional)', 'हिन्दी शिक्षार्थी: अलग उत्तर (वैकल्पिक)'), list: true },
    { name: 'feedbackEn', label: 'Feedback (English)', optional: true }, { name: 'feedbackHi', label: 'टिप्पणी (हिन्दी)', optional: true }]

  function fieldsFor(type: string): Field[] {
    const prompts = exerciseFields.filter((item) => item.name.startsWith('prompt'))
    const feedback = exerciseFields.filter((item) => item.name.startsWith('feedback'))
    if (type === 'WORD_MATCHING') {
      return [...prompts,
        { name: 'pairs', label: `Pairs, one per line: ${lesson?.languageName ?? 'Czech'} = English`, list: true },
        { name: 'pairsHi', label: `जोड़े, हर पंक्ति में एक: ${targetName} = हिन्दी`, list: true },
        ...feedback]
    }
    return type === 'READING_COMPREHENSION'
      ? [...exerciseFields, { name: 'passage', label: tx(`Text to read (${targetName})`, `पढ़ने का पाठ (${targetName})`), long: true }]
      : exerciseFields
  }

  return <main className="mx-auto max-w-6xl px-5 py-10 sm:px-8">
    <h1 className="text-3xl font-black">{tx('Admin dashboard', 'एडमिन डैशबोर्ड')}</h1>
    <dl className="mt-5 grid grid-cols-2 gap-3 sm:grid-cols-5">
      {[['users', tx('Users', 'उपयोगकर्ता')], ['premium', tx('With lifetime access', 'आजीवन पहुँच वाले')],
        ['publishedLessons', tx('Published lessons', 'प्रकाशित पाठ')], ['exerciseAttempts', tx('Exercise attempts', 'अभ्यास प्रयास')],
        ['lessonsCompleted', tx('Lessons completed', 'पूरे किए गए पाठ')]].map(([key, label]) =>
        <div key={key} className="panel p-4"><dt className="text-xs text-slate-500">{label}</dt><dd className="text-2xl font-black">{overview.stats[key] ?? 0}</dd></div>)}
    </dl>
    <div className="mt-6 lg:grid lg:grid-cols-[200px_minmax(0,1fr)] lg:items-start lg:gap-6">
    <div role="group" aria-label={tx('Admin sections', 'एडमिन अनुभाग')} className="flex flex-wrap gap-2 lg:sticky lg:top-24 lg:flex-col">
      {([['lessons', tx('Lessons', 'पाठ')], ['courses', tx('Courses', 'कोर्स')], ['languages', tx('Languages', 'भाषाएँ')], ['statistics', tx('Statistics', 'आँकड़े')], ['pricing', tx('Pricing', 'मूल्य')], ['users', tx('Users', 'उपयोगकर्ता')], ['payments', tx('Payments', 'भुगतान')], ['audit', tx('Activity log', 'गतिविधि')]] as const).map(([key, label]) =>
        <button key={key} aria-pressed={tab === key} className={`rounded-lg px-4 py-2 text-left text-sm font-bold transition ${tab === key ? 'bg-cobalt text-white shadow-glow' : 'border border-slate-200 hover:border-cobalt/50 dark:border-indigo-300/15'}`} onClick={() => setTab(key)}>{label}</button>)}
    </div>
    <div className="mt-4 min-w-0 lg:mt-0">
    {error && <p role="alert" className="mt-4 rounded-xl bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
    {message && <p role="status" className="mt-4 text-sm font-bold text-emerald">{message}</p>}

    {tab === 'lessons' && <>
      <div className={panel}>
        <label className="text-xs font-bold">{tx('Open a lesson', 'पाठ खोलें')}
          <select className={field} value={lesson?.id ?? ''} onChange={(event) => { setMessage(''); setError(''); if (event.target.value) void open(Number(event.target.value)); else setLesson(null) }}>
            <option value="">—</option>
            {overview.lessons.map((row) => <option key={row.id} value={row.id}>{tag(row.language)}{row.level} · {row.title ?? row.slug}{row.published ? '' : tx(' (draft)', ' (मसौदा)')}</option>)}
          </select>
        </label>
        <details className="mt-4">
          <summary className="cursor-pointer text-sm font-bold">{tx('New lesson', 'नया पाठ')}</summary>
          <label className="mt-2 block text-xs font-bold">{tx('Level', 'स्तर')}
            <select className={field} value={course || overview.courses[0]?.id} onChange={(event) => setCourse(Number(event.target.value))}>
              {overview.courses.map((item) => <option key={item.id} value={item.id}>{courseLabel(item, overview.courses)}</option>)}
            </select>
          </label>
          <ItemForm initial={{}} saveLabel={tx('Create draft', 'मसौदा बनाएँ')} deleteLabel={del}
            fields={[{ name: 'slug', label: tx('Web address (a-z, 0-9, hyphens)', 'वेब पता (a-z, 0-9, -)') },
              { name: 'titleEn', label: 'Title (English)' }, { name: 'objectiveEn', label: 'Objective (English)' },
              { name: 'titleHi', label: 'शीर्षक (हिन्दी)' }, { name: 'objectiveHi', label: 'उद्देश्य (हिन्दी)' }]}
            onSave={(value) => change('/api/admin/lessons', 'POST', {
              courseId: course || overview.courses[0]?.id, slug: value.slug,
              en: { title: value.titleEn, objective: value.objectiveEn }, hi: { title: value.titleHi, objective: value.objectiveHi },
            })} />
        </details>
      </div>

      {lesson && <div key={lesson.id}>
        <LessonSettings lesson={lesson} fields={textFields} tx={tx} onSave={(body) => change(`/api/admin/lessons/${lesson.id}`, 'PUT', body)} />
        {([
          ['sections', tx('Explanations', 'व्याख्याएँ'), sectionFields, lesson.sections],
          ['vocabulary', tx('Vocabulary', 'शब्दावली'), wordFields, lesson.vocabulary],
          ['exercises', tx('Exercises', 'अभ्यास'), exerciseFields, lesson.exercises],
        ] as const).map(([kind, heading, fields, items]) => <details key={kind} className={panel}>
          <summary className="cursor-pointer font-black">{heading} ({items.length})</summary>
          {items.map((item) => <details key={`${item.id}`} className="mt-2">
            <summary className="cursor-pointer text-sm">{String(item.titleEn ?? item.czech ?? `${item.type}: ${item.promptEn}`)}</summary>
            <ItemForm fields={kind === 'exercises' ? fieldsFor(String(item.type)) : fields} initial={item} saveLabel={save} deleteLabel={del}
              onSave={(value) => change(`/api/admin/lessons/${lesson.id}/${kind}/${item.id}`, 'PUT', kind === 'exercises' ? { answers: [], choices: [], ...value, type: item.type } : value)}
              onDelete={() => remove(`/api/admin/lessons/${lesson.id}/${kind}/${item.id}`)} />
            {kind === 'vocabulary' && <div className="flex flex-wrap items-center gap-3 pb-3 text-xs">
              <label className="font-bold">{tx('Recording (MP3, OGG or WAV, up to 2 MB)', 'रिकॉर्डिंग (MP3, OGG या WAV, 2 MB तक)')}
                <input type="file" accept="audio/mpeg,audio/ogg,audio/wav" className="mt-1 block max-w-full" onChange={(event) => {
                  const file = event.target.files?.[0]
                  if (file) void uploadAudio(Number(item.id), file)
                  event.target.value = ''
                }} />
              </label>
              {Boolean(item.audio) && <>
                <audio controls preload="none" src={`/api/curriculum/audio/${item.id}`} />
                <button type="button" className="button-secondary !px-4 !py-2" onClick={() => remove(`/api/admin/vocabulary/${item.id}/audio`)}>{tx('Remove recording', 'रिकॉर्डिंग हटाएँ')}</button>
              </>}
            </div>}
          </details>)}
          <details className="mt-3">
            <summary className="cursor-pointer text-sm font-bold">+ {tx('Add', 'जोड़ें')}</summary>
            {kind === 'exercises' && <label className="mt-2 block text-xs font-bold">{tx('Type', 'प्रकार')}
              <select className={field} value={newType} onChange={(event) => setNewType(event.target.value)}>
                {newTypes.map((type) => <option key={type}>{type}</option>)}
              </select>
            </label>}
            <ItemForm key={newType} fields={kind === 'exercises' ? fieldsFor(newType) : fields} initial={{}} saveLabel={tx('Add', 'जोड़ें')} deleteLabel={del}
              onSave={(value) => change(`/api/admin/lessons/${lesson.id}/${kind}`, 'POST', kind === 'exercises' ? { answers: [], choices: [], ...value, type: newType } : value)} />
          </details>
        </details>)}
      </div>}
    </>}

    {tab === 'courses' && <CourseAdmin tx={tx} onChanged={() => void load().catch(fail)} />}
    {tab === 'languages' && <LanguageAdmin tx={tx} onChanged={() => void load().catch(fail)} />}
    {tab === 'statistics' && <Statistics tx={tx} />}

    {tab === 'pricing' && <div className={panel}>
      <p className="text-sm">{tx('Amounts are in the smallest unit (49900 = ₹499).', 'राशि सबसे छोटी इकाई में है (49900 = ₹499)।')}</p>
      {overview.pricing.map((price) => <div key={`${price.region}-${price.amountMinor}-${price.displayAmount}`} className="mt-3">
        <h2 className="font-bold">{price.region} · {price.currency}{price.active ? '' : tx(' (inactive)', ' (निष्क्रिय)')}</h2>
        <ItemForm initial={{ ...price, id: 1 }} saveLabel={save} deleteLabel={del}
          fields={[{ name: 'amountMinor', label: tx('Amount', 'राशि') }, { name: 'displayAmount', label: tx('Shown to learners', 'शिक्षार्थी को दिखेगा') }]}
          onSave={(value) => change(`/api/admin/pricing/${price.region}`, 'PUT', { amountMinor: Number(value.amountMinor), displayAmount: value.displayAmount, active: price.active })} />
        <button className="button-secondary !px-4 !py-2" onClick={() => void change(`/api/admin/pricing/${price.region}`, 'PUT', { amountMinor: price.amountMinor, displayAmount: price.displayAmount, active: !price.active })}>
          {price.active ? tx('Deactivate', 'निष्क्रिय करें') : tx('Activate', 'सक्रिय करें')}
        </button>
      </div>)}
    </div>}

    {tab === 'users' && <ul className={panel}>
      {overview.users.map((user) => <li key={user.id} className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 py-3 text-sm first:border-0 dark:border-white/10">
        <span className="min-w-0 break-all">{user.name} · {user.email}{user.verified ? '' : tx(' (unverified)', ' (असत्यापित)')}</span>
        <button className="button-secondary !px-4 !py-2" onClick={() => {
          if (window.confirm(user.email)) void change(`/api/admin/users/${user.id}/access`, 'PUT', { lifetime: !user.lifetime })
        }}>{user.lifetime ? tx('Remove lifetime access', 'आजीवन पहुँच हटाएँ') : tx('Grant lifetime access', 'आजीवन पहुँच दें')}</button>
      </li>)}
    </ul>}

    {tab === 'payments' && <ul className={panel}>
      {overview.payments.length === 0 && <li className="text-sm">{tx('No payment records yet.', 'अभी कोई भुगतान रिकॉर्ड नहीं।')}</li>}
      {overview.payments.map((payment) => <li key={payment.id} className="break-words py-1 text-sm">#{payment.id} · {payment.email} · {payment.provider} · {(payment.amountMinor / 100).toFixed(2)} {payment.currency} · {payment.status}</li>)}
    </ul>}

    {tab === 'audit' && <ul className={panel}>
      {overview.audit.map((entry, index) => <li key={index} className="break-words py-1 text-sm">{String(entry.at).replace('T', ' ').slice(0, 19)} · {entry.admin} · {entry.action} · {entry.target}</li>)}
    </ul>}
    </div>
    </div>
  </main>
}

type Tx = (english: string, hindi: string) => string
type Entry = { id: number; slug: string; level: string; language?: string; published: boolean; courseId?: number; titleEn: string | null; descriptionEn: string | null; titleHi: string | null; descriptionHi: string | null }
type Catalogue = { levels: { code: string; title: string }[]; courses: Entry[]; units: Entry[] }

function NewCourse({ tx, onCreate }: { tx: Tx; onCreate: (body: unknown) => Promise<boolean> }) {
  const [languages, setLanguages] = useState<{ code: string; name: string; levels: string[] }[]>([])
  const [code, setCode] = useState('cs')
  const [level, setLevel] = useState('')
  useEffect(() => {
    apiRequest<{ language: { code: string; name: string; levels: string[] } }[]>('/api/admin/languages')
      .then((rows) => setLanguages(rows.map((row) => row.language)))
      .catch(() => {})
  }, [])
  const levels = languages.find((item) => item.code === code)?.levels ?? []
  const chosen = levels.includes(level) ? level : levels[0] ?? ''

  return <details className="mt-3"><summary className="cursor-pointer text-sm font-bold">{tx('New course', 'नया कोर्स')}</summary>
    <div className="mt-2 grid gap-2 sm:grid-cols-2">
      <label className="text-xs font-bold">{tx('Language', 'भाषा')}
        <select className={field} value={code} onChange={(event) => setCode(event.target.value)}>
          {languages.map((item) => <option key={item.code} value={item.code}>{item.name}</option>)}
        </select>
      </label>
      <label className="text-xs font-bold">{tx('CEFR level', 'CEFR स्तर')}
        <select className={field} value={chosen} onChange={(event) => setLevel(event.target.value)}>
          {levels.map((item) => <option key={item}>{item}</option>)}
        </select>
      </label>
    </div>
    <ItemForm initial={{}} saveLabel={tx('Create course', 'कोर्स बनाएँ')} deleteLabel=""
      fields={[{ name: 'slug', label: tx('Web address (a-z, 0-9, hyphens)', 'वेब पता (a-z, 0-9, -)') },
        { name: 'titleEn', label: 'Title (English)' }, { name: 'titleHi', label: 'शीर्षक (हिन्दी)' },
        { name: 'descriptionEn', label: 'Description (English)' }, { name: 'descriptionHi', label: 'विवरण (हिन्दी)' }]}
      onSave={(value) => onCreate({ language: code, level: chosen, slug: value.slug,
        en: { title: value.titleEn, description: value.descriptionEn }, hi: { title: value.titleHi, description: value.descriptionHi } })} />
  </details>
}

function CourseAdmin({ tx, onChanged }: { tx: Tx; onChanged: () => void }) {
  const [data, setData] = useState<Catalogue | null>(null)
  const [course, setCourse] = useState(0)
  const [message, setMessage] = useState('')
  const load = useCallback(() => apiRequest<Catalogue>('/api/admin/catalogue').then(setData), [])
  useEffect(() => { load().catch(() => setMessage('The request could not be completed.')) }, [load])

  async function send(path: string, method: string, body: unknown) {
    setMessage('')
    try {
      await apiRequest(path, { method, body: JSON.stringify(body) })
      await load()
      onChanged()
      setMessage(tx('Saved.', 'सहेज लिया गया।'))
      return true
    } catch (reason) {
      setMessage(reason instanceof Error ? reason.message : 'The request could not be completed.')
      return false
    }
  }

  const fields: Field[] = [
    { name: 'titleEn', label: 'Title (English)' }, { name: 'titleHi', label: 'शीर्षक (हिन्दी)' },
    { name: 'descriptionEn', label: 'Description (English)', optional: true }, { name: 'descriptionHi', label: 'विवरण (हिन्दी)', optional: true }]
  const texts = (value: Record<string, unknown>) => ({
    en: { title: value.titleEn, description: value.descriptionEn },
    hi: { title: value.titleHi, description: value.descriptionHi },
  })
  if (!data) return <p className={panel}>{message || '…'}</p>

  const entries = (kind: 'courses' | 'units') => data[kind].map((entry) => <details key={`${kind}-${entry.id}`} className="mt-2">
    <summary className="cursor-pointer text-sm">{tag(entry.language)}{entry.level} · {entry.titleEn ?? entry.slug}{entry.published ? '' : tx(' (draft)', ' (मसौदा)')}</summary>
    <ItemForm initial={{ ...entry }} fields={fields} saveLabel={tx('Save', 'सहेजें')} deleteLabel=""
      onSave={(value) => send(`/api/admin/${kind}/${entry.id}`, 'PUT', { published: entry.published, ...texts(value) })} />
    <button type="button" className="button-secondary !px-4 !py-2" onClick={() => void send(`/api/admin/${kind}/${entry.id}`, 'PUT', {
      published: !entry.published,
      en: { title: entry.titleEn, description: entry.descriptionEn }, hi: { title: entry.titleHi, description: entry.descriptionHi },
    })}>{entry.published ? tx('Unpublish', 'अप्रकाशित करें') : tx('Publish', 'प्रकाशित करें')}</button>
  </details>)

  return <>
    {message && <p role="status" className="mt-4 text-sm font-bold">{message}</p>}
    <section className={panel}><h2 className="font-black">{tx('CEFR levels', 'CEFR स्तर')}</h2>
      {data.levels.map((level) => <ItemForm key={level.code} initial={{ id: 1, title: level.title }} fields={[{ name: 'title', label: level.code }]}
        saveLabel={tx('Save', 'सहेजें')} deleteLabel="" onSave={(value) => send(`/api/admin/levels/${level.code}`, 'PUT', value)} />)}
    </section>
    <section className={panel}><h2 className="font-black">{tx('Courses', 'कोर्स')}</h2>{entries('courses')}
      <NewCourse tx={tx} onCreate={(body) => send('/api/admin/courses', 'POST', body)} />
    </section>
    <section className={panel}><h2 className="font-black">{tx('Units', 'इकाइयाँ')}</h2>{entries('units')}
      <details className="mt-3"><summary className="cursor-pointer text-sm font-bold">{tx('New unit', 'नई इकाई')}</summary>
        <label className="mt-2 block text-xs font-bold">{tx('Level', 'स्तर')}
          <select className={field} value={course || data.courses[0]?.id} onChange={(event) => setCourse(Number(event.target.value))}>
            {data.courses.map((item) => <option key={item.id} value={item.id}>{courseLabel(item, data.courses)}</option>)}
          </select>
        </label>
        <ItemForm initial={{}} fields={[{ name: 'slug', label: tx('Web address (a-z, 0-9, hyphens)', 'वेब पता (a-z, 0-9, -)') }, ...fields]}
          saveLabel={tx('Create draft', 'मसौदा बनाएँ')} deleteLabel=""
          onSave={(value) => send('/api/admin/units', 'POST', { courseId: course || data.courses[0]?.id, slug: value.slug, ...texts(value) })} />
      </details>
    </section>
  </>
}

type Analytics = { newUsers30Days: number; activeLearners7Days: number; lessons: { id: number; title: string; attempts: number; correctPercent: number; completions: number }[] }

function Statistics({ tx }: { tx: Tx }) {
  const [data, setData] = useState<Analytics | null>(null)
  const [error, setError] = useState('')
  useEffect(() => {
    apiRequest<Analytics>('/api/admin/analytics').then(setData).catch((reason: unknown) => setError(reason instanceof Error ? reason.message : 'The request could not be completed.'))
  }, [])
  if (!data) return <p className={panel}>{error || '…'}</p>

  return <section className={panel}>
    <p className="text-sm">{tx('New accounts, last 30 days', 'नए खाते, पिछले 30 दिन')}: <strong>{data.newUsers30Days}</strong></p>
    <p className="text-sm">{tx('Learners active, last 7 days', 'सक्रिय शिक्षार्थी, पिछले 7 दिन')}: <strong>{data.activeLearners7Days}</strong></p>
    <h2 className="mt-4 font-black">{tx('Lessons, hardest first', 'पाठ, सबसे कठिन पहले')}</h2>
    {data.lessons.length === 0 && <p className="text-sm">{tx('No attempts yet.', 'अभी कोई प्रयास नहीं।')}</p>}
    <ul>{data.lessons.map((row) => <li key={row.id} className="py-1 text-sm">{row.title} · {row.correctPercent}% {tx('correct', 'सही')} · {row.attempts} {tx('attempts', 'प्रयास')} · {row.completions} {tx('completions', 'पूरे')}</li>)}</ul>
  </section>
}

function LessonSettings({ lesson, fields, tx, onSave }: {
  lesson: Lesson
  fields: Field[]
  tx: (english: string, hindi: string) => string
  onSave: (body: unknown) => Promise<boolean>
}) {
  const [draft, setDraft] = useState(lesson)
  useEffect(() => { setDraft(lesson) }, [lesson])

  return <form className={panel} onSubmit={(event) => {
    event.preventDefault()
    void onSave({ published: draft.published, preview: draft.preview, estimatedMinutes: draft.estimatedMinutes, en: draft.en, hi: draft.hi })
  }}>
    <div className="grid gap-2 sm:grid-cols-2">
      {(['en', 'hi'] as const).flatMap((code) => fields.map(({ name, label }) => <label key={code + name} className="text-xs font-bold">
        {label} ({code === 'en' ? 'English' : 'हिन्दी'})
        <input required className={field} value={draft[code][name as keyof Text]} onChange={(event) => setDraft({ ...draft, [code]: { ...draft[code], [name]: event.target.value } })} />
      </label>))}
      <label className="text-xs font-bold">{tx('Minutes', 'मिनट')}
        <input type="number" min={1} max={120} required className={field} value={draft.estimatedMinutes} onChange={(event) => setDraft({ ...draft, estimatedMinutes: Number(event.target.value) })} />
      </label>
    </div>
    <label className="mt-3 flex gap-2 text-sm"><input type="checkbox" checked={draft.published} onChange={(event) => setDraft({ ...draft, published: event.target.checked })} />{tx('Published', 'प्रकाशित')}</label>
    <label className="mt-2 flex gap-2 text-sm"><input type="checkbox" checked={draft.preview} onChange={(event) => setDraft({ ...draft, preview: event.target.checked })} />{tx('Free preview', 'मुफ़्त पूर्वावलोकन')}</label>
    <div className="mt-3 flex flex-wrap gap-2">
      <button className="button-primary !px-4 !py-2">{tx('Save lesson', 'पाठ सहेजें')}</button>
      <Link className="button-secondary !px-4 !py-2" to={`/lessons/${lesson.slug}`}>{tx('Preview lesson', 'पाठ देखें')}</Link>
    </div>
  </form>
}
