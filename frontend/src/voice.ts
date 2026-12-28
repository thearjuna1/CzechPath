export type RecognitionResultEvent = {
  results: ArrayLike<ArrayLike<{ transcript: string }>>
}

export type RecognitionErrorEvent = {
  error: string
}

export type CzechRecognition = {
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
  SpeechRecognition?: new () => CzechRecognition
  webkitSpeechRecognition?: new () => CzechRecognition
}

export function getCzechVoices(): SpeechSynthesisVoice[] {
  const synthesis = window.speechSynthesis
  if (!synthesis || typeof synthesis.getVoices !== 'function') return []
  return synthesis.getVoices()
    .filter((voice) => voice.lang.toLowerCase().startsWith('cs'))
}

export function speakCzech(text: string, voice: SpeechSynthesisVoice, rate = 1): void {
  const synthesis = window.speechSynthesis
  if (!synthesis || typeof SpeechSynthesisUtterance === 'undefined') {
    throw new Error('Speech playback is not supported by this browser.')
  }
  if (!voice.lang.toLowerCase().startsWith('cs')) {
    throw new Error('Choose a browser voice that supports Czech.')
  }
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'cs-CZ'
  utterance.voice = voice
  utterance.rate = rate
  synthesis.cancel()
  synthesis.speak(utterance)
}

export function createCzechRecognition(): CzechRecognition | null {
  const voiceWindow = window as VoiceWindow
  const Recognition = voiceWindow.SpeechRecognition ?? voiceWindow.webkitSpeechRecognition
  if (!Recognition) return null
  const recognition = new Recognition()
  recognition.lang = 'cs-CZ'
  recognition.interimResults = false
  recognition.maxAlternatives = 3
  return recognition
}
