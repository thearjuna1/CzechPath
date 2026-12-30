export type RecognitionResultEvent = {
  results: ArrayLike<ArrayLike<{ transcript: string }>>
}

export type RecognitionErrorEvent = {
  error: string
}

export type SpeechRecognizer = {
  lang: string
  interimResults: boolean
  maxAlternatives: number
  onresult: ((event: RecognitionResultEvent) => void) | null
  onerror: ((event: RecognitionErrorEvent) => void) | null
  onend: (() => void) | null
  start: () => void
  stop: () => void
}

type VoiceWindow = Window & {
  SpeechRecognition?: new () => SpeechRecognizer
  webkitSpeechRecognition?: new () => SpeechRecognizer
}

export function getVoices(locale = 'cs-CZ'): SpeechSynthesisVoice[] {
  const synthesis = window.speechSynthesis
  if (!synthesis || typeof synthesis.getVoices !== 'function') return []
  return synthesis.getVoices().filter((voice) => matches(voice, locale))
}

function matches(voice: SpeechSynthesisVoice, locale: string) {
  return voice.lang.toLowerCase().startsWith(locale.split('-')[0].toLowerCase())
}

export function speakText(text: string, voice: SpeechSynthesisVoice, rate = 1, locale = 'cs-CZ'): void {
  const synthesis = window.speechSynthesis
  if (!synthesis || typeof SpeechSynthesisUtterance === 'undefined') {
    throw new Error('Speech playback is not supported by this browser.')
  }
  if (!matches(voice, locale)) {
    throw new Error('Choose a browser voice that supports this language.')
  }
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = locale
  utterance.voice = voice
  utterance.rate = rate
  synthesis.cancel()
  synthesis.speak(utterance)
}

export function createRecognition(locale = 'cs-CZ'): SpeechRecognizer | null {
  const voiceWindow = window as VoiceWindow
  const Recognition = voiceWindow.SpeechRecognition ?? voiceWindow.webkitSpeechRecognition
  if (!Recognition) return null
  const recognition = new Recognition()
  recognition.lang = locale
  recognition.interimResults = false
  recognition.maxAlternatives = 3
  return recognition
}
