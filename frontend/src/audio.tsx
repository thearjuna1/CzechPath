import { useEffect, useRef, useState } from 'react'
import { Mic, Square, Volume2 } from 'lucide-react'
import { useAuth } from './auth'
import { useLanguage } from './i18n'
import { useTarget } from './learning'
import { getVoices, speakText } from './voice'

const speeds = [1, 0.75, 0.5]
// Browser voices carry no gender field, so this matches the common Czech voice names.
const maleName = /anton|jakub|male(?!\w)/i
const femaleName = /vlasta|zuzana|iveta|female/i

export function useVoices(locale = 'cs-CZ') {
  const [voices, setVoices] = useState<SpeechSynthesisVoice[]>(() => getVoices(locale))
  useEffect(() => {
    const synthesis = window.speechSynthesis
    if (!synthesis?.addEventListener) return
    const update = () => setVoices(getVoices(locale))
    update()
    synthesis.addEventListener('voiceschanged', update)
    return () => {
      synthesis.removeEventListener('voiceschanged', update)
      synthesis.cancel()
    }
  }, [locale])
  return voices
}

/** Playback with speed control, voice choice and repeat, using the browser's own voices. */
export function SpeakButtons({ text, label }: { text: string; label?: string }) {
  const { account } = useAuth()
  const { language } = useLanguage()
  const { target, about } = useTarget()
  const voices = useVoices(target.speechLocale)
  const [chosen, setChosen] = useState('')
  const [speed, setSpeed] = useState(1)
  const [notice, setNotice] = useState('')
  const preferred = voices.find((voice) =>
    (account?.voiceGender === 'MALE' ? maleName : femaleName).test(voice.name)) ?? voices[0]
  const voice = voices.find((item) => item.voiceURI === chosen) ?? preferred
  const hindi = language === 'hi'

  function play() {
    setNotice('')
    try {
      // Voices can load late, so ask again at the moment of playing.
      const available = voice ?? getVoices(target.speechLocale)[0]
      if (!available) throw new Error('missing')
      speakText(text, available, speed * target.speechRate, target.speechLocale)
    } catch {
      setNotice(about(hindi
        ? 'इस ब्राउज़र में चेक आवाज़ उपलब्ध नहीं है। लिखित पाठ का उपयोग करें।'
        : 'No Czech voice is available in this browser. Use the written text instead.'))
    }
  }

  return <div className="mt-3">
    <div className="flex flex-wrap items-center justify-center gap-2">
      <button type="button" className="button-secondary" onClick={play}>
        <Volume2 size={18} className="mr-2 inline align-text-bottom" aria-hidden="true" />{label ?? (hindi ? 'सुनें / दोहराएँ' : 'Play / repeat')}
      </button>
      <label className="text-xs font-bold">
        <span className="sr-only">{hindi ? 'गति' : 'Speed'}</span>
        <select aria-label={hindi ? 'गति' : 'Speed'} className="rounded-xl border border-slate-200 bg-white px-3 py-3 text-slateink dark:border-white/10 dark:bg-slate-900 dark:text-white" value={speed} onChange={(event) => setSpeed(Number(event.target.value))}>
          {speeds.map((value) => <option key={value} value={value}>{value}×</option>)}
        </select>
      </label>
      {voices.length > 1 && <select aria-label={about(hindi ? 'चेक आवाज़' : 'Czech voice')} className="max-w-full rounded-xl border border-slate-200 bg-white px-3 py-3 text-xs text-slateink dark:border-white/10 dark:bg-slate-900 dark:text-white" value={voice?.voiceURI ?? ''} onChange={(event) => setChosen(event.target.value)}>
        {voices.map((item) => <option key={item.voiceURI} value={item.voiceURI}>{item.name}</option>)}
      </select>}
    </div>
    {notice && <p role="status" className="mt-2 rounded-xl bg-amber/10 p-3 text-sm">{notice}</p>}
  </div>
}

/** Records the learner and plays it back. The recording never leaves the browser. */
export function Recorder() {
  const { language } = useLanguage()
  const [recording, setRecording] = useState(false)
  const [url, setUrl] = useState('')
  const [notice, setNotice] = useState('')
  const recorder = useRef<MediaRecorder | null>(null)
  const mounted = useRef(true)
  const hindi = language === 'hi'
  const supported = typeof MediaRecorder !== 'undefined' && !!navigator.mediaDevices?.getUserMedia

  useEffect(() => () => { if (url) URL.revokeObjectURL(url) }, [url])
  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
      if (recorder.current?.state === 'recording') recorder.current.stop()
    }
  }, [])

  async function start() {
    setNotice('')
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true })
      if (!mounted.current) { stream.getTracks().forEach((track) => track.stop()); return }
      const chunks: Blob[] = []
      const next = new MediaRecorder(stream)
      next.ondataavailable = (event) => chunks.push(event.data)
      next.onstop = () => {
        stream.getTracks().forEach((track) => track.stop())
        if (!mounted.current) return
        setUrl(URL.createObjectURL(new Blob(chunks, { type: next.mimeType })))
        setRecording(false)
      }
      recorder.current = next
      next.start()
      setRecording(true)
    } catch {
      setNotice(hindi ? 'माइक्रोफ़ोन की अनुमति नहीं मिली।' : 'Microphone access was not allowed.')
    }
  }

  if (!supported) {
    return <p className="mt-4 text-sm text-slate-500">{hindi ? 'यह ब्राउज़र रिकॉर्डिंग का समर्थन नहीं करता।' : 'This browser does not support recording.'}</p>
  }
  return <div className="mt-4 rounded-2xl border border-slate-200 p-4 dark:border-white/10">
    <button type="button" className="button-secondary w-full" onClick={() => recording ? recorder.current?.stop() : void start()}>
      {recording ? <Square size={16} className="mr-2 inline" aria-hidden="true" /> : <Mic size={18} className="mr-2 inline align-text-bottom" aria-hidden="true" />}
      {recording ? (hindi ? 'रिकॉर्डिंग रोकें' : 'Stop recording') : (hindi ? 'अपनी आवाज़ रिकॉर्ड करें' : 'Record yourself')}
    </button>
    {notice && <p role="status" className="mt-2 rounded-xl bg-amber/10 p-3 text-sm">{notice}</p>}
    {url && <audio className="mt-3 w-full" controls src={url} aria-label={hindi ? 'आपकी रिकॉर्डिंग' : 'Your recording'} />}
    <p className="mt-2 text-xs text-slate-500">{hindi ? 'रिकॉर्डिंग केवल आपके ब्राउज़र में रहती है; अपलोड या सहेजी नहीं जाती।' : 'The recording stays in your browser. It is not uploaded or saved.'}</p>
  </div>
}
