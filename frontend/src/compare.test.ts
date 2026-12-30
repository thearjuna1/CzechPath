import { describe, expect, it } from 'vitest'
import { closestTranscript, compareWords } from './compare'

describe('voice practice comparison', () => {
  it('prefers the guess that matches the expected text', () => {
    expect(closestTranscript([{ transcript: 'dobry den' }, { transcript: 'Dobrý den.' }], 'Dobrý den')).toBe('Dobrý den.')
    expect(closestTranscript([{ transcript: 'ahoj' }], 'Dobrý den')).toBe('ahoj')
    expect(closestTranscript(undefined, 'x')).toBe('')
  })

  it('marks only the words that were missed or wrong', () => {
    expect(compareWords('Máte k tomu námitky', 'mate tomu námitky').map((word) => word.matched)).toEqual([false, false, true, true])
  })
})
