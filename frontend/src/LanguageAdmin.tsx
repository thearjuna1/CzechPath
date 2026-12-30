/** Add, edit, publish and remove the languages learners can study. No code change is needed. */
import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { apiRequest } from './auth'

type Tx = (english: string, hindi: string) => string

type Language = {
  code: string
  name: string
  nativeName: string
  flag: string | null
  script: string
  direction: string
  speechLocale: string
  speechRate: number
  pronunciationSystem: string | null
  wordSeparation: string
  published: boolean
  levels: string[]
}

type Row = { language: Language; courses: number; lessons: number; publishedLessons: number; learners: number }

const allLevels = ['A0', 'A1', 'A2', 'B1', 'B2', 'C1', 'C2']
const field = 'mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm font-normal text-slate-900 dark:border-indigo-300/20 dark:bg-slate-900 dark:text-white'
const panel = 'panel mt-5 p-4 first:mt-0'

const blank: Language = {
  code: '', name: '', nativeName: '', flag: '', script: 'Latn', direction: 'LTR', speechLocale: '',
  speechRate: 1, pronunciationSystem: '', wordSeparation: 'SPACES', published: false, levels: allLevels,
}

export default function LanguageAdmin({ tx, onChanged }: { tx: Tx; onChanged: () => void }) {
  const [rows, setRows] = useState<Row[] | null>(null)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const load = useCallback(() => apiRequest<Row[]>('/api/admin/languages').then(setRows), [])
  const fail = (reason: unknown) => setError(reason instanceof Error ? reason.message : 'The request could not be completed.')

  useEffect(() => { load().catch(fail) }, [load])

  async function send(path: string, method: string, body?: unknown) {
    setError('')
    setMessage('')
    try {
      await apiRequest(path, { method, ...(body === undefined ? {} : { body: JSON.stringify(body) }) })
      await load()
      onChanged()
      setMessage(tx('Saved.', 'सहेज लिया गया।'))
      return true
    } catch (reason) {
      fail(reason)
      return false
    }
  }

  return <>
    {error && <p role="alert" className="mt-4 rounded-xl bg-rose-50 p-3 text-sm text-rose-700">{error}</p>}
    {message && <p role="status" className="mt-4 text-sm font-bold text-emerald">{message}</p>}
    <section className={panel}>
      <h2 className="font-black">{tx('Languages', 'भाषाएँ')}</h2>
      {!rows && <p>…</p>}
      {rows?.map(({ language, courses, lessons, publishedLessons, learners }) => <details key={language.code} className="mt-2">
        <summary className="cursor-pointer text-sm">
          {language.flag} {language.name} (<span lang={language.code} dir="auto">{language.nativeName}</span>){language.published ? '' : tx(' (hidden)', ' (छिपी हुई)')}
        </summary>
        <p className="mt-2 text-xs text-slate-500">
          {courses} {tx('courses', 'कोर्स')}, {publishedLessons}/{lessons} {tx('lessons published', 'पाठ प्रकाशित')}, {learners} {tx('learners', 'शिक्षार्थी')}
        </p>
        <LanguageForm tx={tx} initial={language} existing onSave={(body) => send(`/api/admin/languages/${language.code}`, 'PUT', body)}
          onDelete={language.code === 'cs' ? undefined : () => {
            if (window.confirm(tx(`Delete ${language.name} and its draft lessons? This cannot be undone.`, `${language.name} और उसके मसौदा पाठ हटाएँ? इसे वापस नहीं लाया जा सकता।`))) {
              void send(`/api/admin/languages/${language.code}`, 'DELETE')
            }
          }} />
      </details>)}
    </section>
    <section className={panel}>
      <details>
        <summary className="cursor-pointer text-sm font-bold">{tx('Add a language', 'भाषा जोड़ें')}</summary>
        <LanguageForm tx={tx} initial={blank} onSave={(body) => send('/api/admin/languages', 'POST', body)} />
      </details>
    </section>
  </>
}

function LanguageForm({ tx, initial, existing, onSave, onDelete }: {
  tx: Tx
  initial: Language
  existing?: boolean
  onSave: (body: Language) => Promise<boolean>
  onDelete?: () => void
}) {
  const [draft, setDraft] = useState(initial)
  const set = <K extends keyof Language>(key: K, value: Language[K]) => setDraft((current) => ({ ...current, [key]: value }))

  async function submit(event: FormEvent) {
    event.preventDefault()
    const saved = await onSave({ ...draft, code: draft.code.trim().toLowerCase() })
    if (saved && !existing) setDraft(blank)
  }

  const text = (key: 'code' | 'name' | 'nativeName' | 'flag' | 'script' | 'speechLocale' | 'pronunciationSystem', label: string, extra: { required?: boolean; pattern?: string; disabled?: boolean } = {}) =>
    <label className="text-xs font-bold">{label}
      <input className={field} dir="auto" value={draft[key] ?? ''} onChange={(event) => set(key, event.target.value)} {...extra} />
    </label>

  return <form onSubmit={(event) => void submit(event)} className="mt-2 grid gap-2 border-t border-slate-200 py-3 dark:border-white/10 sm:grid-cols-2">
    {text('code', tx('Language code (for example de)', 'भाषा कोड (जैसे de)'), { required: true, pattern: '[a-z]{2,3}(-[a-z]{2,4})?', disabled: existing })}
    {text('name', tx('Name in English', 'अंग्रेज़ी में नाम'), { required: true })}
    {text('nativeName', tx('Native name', 'अपनी भाषा में नाम'), { required: true })}
    {text('flag', tx('Flag or icon (emoji)', 'झंडा या चिह्न (इमोजी)'))}
    {text('script', tx('Writing system (Latn, Cyrl, Arab, Deva, Hans…)', 'लिपि (Latn, Cyrl, Arab, Deva, Hans…)'), { required: true, pattern: '[A-Z][a-z]{3}' })}
    <label className="text-xs font-bold">{tx('Text direction', 'लिखने की दिशा')}
      <select className={field} value={draft.direction} onChange={(event) => set('direction', event.target.value)}>
        <option value="LTR">{tx('Left to right', 'बाएँ से दाएँ')}</option>
        <option value="RTL">{tx('Right to left', 'दाएँ से बाएँ')}</option>
      </select>
    </label>
    {text('speechLocale', tx('Audio voice locale (for example de-DE)', 'आवाज़ का लोकेल (जैसे de-DE)'), { required: true })}
    <label className="text-xs font-bold">{tx('Speech speed (0.5 to 1.5)', 'बोलने की गति (0.5 से 1.5)')}
      <input className={field} type="number" min={0.5} max={1.5} step={0.05} required value={draft.speechRate} onChange={(event) => set('speechRate', Number(event.target.value))} />
    </label>
    {text('pronunciationSystem', tx('Pronunciation notation (IPA, pinyin…)', 'उच्चारण लिखने का तरीका (IPA, pinyin…)'))}
    <label className="text-xs font-bold">{tx('Words are separated by', 'शब्द कैसे अलग होते हैं')}
      <select className={field} value={draft.wordSeparation} onChange={(event) => set('wordSeparation', event.target.value)}>
        <option value="SPACES">{tx('Spaces', 'खाली जगह से')}</option>
        <option value="CHARACTERS">{tx('No spaces (Chinese, Japanese, Thai)', 'बिना खाली जगह (चीनी, जापानी, थाई)')}</option>
      </select>
    </label>
    <fieldset className="sm:col-span-2">
      <legend className="text-xs font-bold">{tx('CEFR levels', 'CEFR स्तर')}</legend>
      <div className="mt-1 flex flex-wrap gap-3">
        {allLevels.map((level) => <label key={level} className="flex items-center gap-1 text-sm">
          <input type="checkbox" checked={draft.levels.includes(level)} onChange={(event) =>
            set('levels', allLevels.filter((item) => item === level ? event.target.checked : draft.levels.includes(item)))} />{level}
        </label>)}
      </div>
    </fieldset>
    {existing && draft.code !== 'cs' && <label className="flex gap-2 text-sm sm:col-span-2">
      <input type="checkbox" checked={draft.published} onChange={(event) => set('published', event.target.checked)} />{tx('Visible to learners', 'शिक्षार्थियों को दिखे')}
    </label>}
    <div className="flex gap-2 sm:col-span-2">
      <button className="button-primary !px-4 !py-2">{existing ? tx('Save language', 'भाषा सहेजें') : tx('Add language', 'भाषा जोड़ें')}</button>
      {onDelete && <button type="button" className="button-secondary !px-4 !py-2" onClick={onDelete}>{tx('Delete language', 'भाषा हटाएँ')}</button>}
    </div>
  </form>
}
