/** Text comparison for voice practice. It compares words only and does not judge accent. */
const plain = (value: string) => value.normalize('NFC').toLocaleLowerCase().replace(/[^\p{L}\p{M}\p{N}\s]/gu, '').trim()

/** The browser offers several guesses; keep the one that is the expected text, else its first. */
export function closestTranscript(result: ArrayLike<{ transcript: string }> | undefined, expected: string): string {
  const guesses = Array.from(result ?? [], (item) => item.transcript)
  return guesses.find((guess) => plain(guess) === plain(expected)) ?? guesses[0] ?? ''
}

/** Each expected word, and whether it appears in order in what was said. */
export function compareWords(expected: string, said: string): { text: string; matched: boolean }[] {
  const words = expected.trim().split(/\s+/)
  const heard = plain(said).split(/\s+/)
  // Longest common subsequence, so one missing word does not mark all the words after it.
  const length = words.map(() => new Array<number>(heard.length + 1).fill(0))
  length.push(new Array<number>(heard.length + 1).fill(0))
  for (let i = words.length - 1; i >= 0; i -= 1) {
    for (let j = heard.length - 1; j >= 0; j -= 1) {
      length[i][j] = plain(words[i]) === heard[j] ? length[i + 1][j + 1] + 1 : Math.max(length[i + 1][j], length[i][j + 1])
    }
  }
  const matched = new Set<number>()
  for (let i = 0, j = 0; i < words.length && j < heard.length;) {
    if (plain(words[i]) === heard[j]) { matched.add(i); i += 1; j += 1 } else if (length[i + 1][j] >= length[i][j + 1]) i += 1
    else j += 1
  }
  return words.map((text, index) => ({ text, matched: matched.has(index) }))
}
