import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import App from './App'

afterEach(() => {
  cleanup()
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  localStorage.clear()
  document.documentElement.classList.remove('dark')
})

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL) => {
    if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
    if (String(input) === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
    return jsonResponse({ message: 'Unexpected request.' }, 404)
  }))
})

function jsonResponse(payload: unknown, status = 200) {
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => JSON.stringify(payload),
    json: async () => payload,
  } as Response
}

function renderApp(path = '/') {
  return render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>)
}

describe('CzechPath public pages', () => {
  it('offers account registration without claiming lessons or progress are implemented', () => {
    renderApp()

    expect(screen.getByRole('link', { name: 'Create account' })).toHaveAttribute('href', '/register')
    expect(screen.getByRole('link', { name: 'Sign in' })).toHaveAttribute('href', '/login')
    expect(screen.queryByRole('link', { name: /30-second/i })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'See the 3-word preview' })).toHaveAttribute('href', '/#preview')
    expect(screen.getByText('streak preview')).toBeInTheDocument()
  })

  it('shows the three-word Czech preview and switches its translation to Hindi', async () => {
    const user = userEvent.setup()
    renderApp()

    expect(screen.getByText('Děkuji')).toBeInTheDocument()
    await user.selectOptions(screen.getByRole('combobox', { name: 'Teaching language' }), 'hi')

    expect(screen.getByText('नमस्ते')).toBeInTheDocument()
    expect(screen.getByText('धन्यवाद')).toBeInTheDocument()
    expect(screen.getByText('कृपया')).toBeInTheDocument()
  })

  it('loads regional pricing from the public API and reports failures clearly', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: async () => [
        { regionCode: 'IN', currency: 'INR', amountMinor: 49900, displayAmount: '₹499' },
        { regionCode: 'DEFAULT', currency: 'CZK', amountMinor: 20000, displayAmount: '200 Kč' },
      ],
    }))
    renderApp('/pricing')

    expect(await screen.findByText('₹499')).toBeInTheDocument()
    expect(screen.getByText('200 Kč')).toBeInTheDocument()
    expect(screen.getByText('India')).toBeInTheDocument()
    expect(screen.getByText('All other countries')).toBeInTheDocument()
    expect(screen.getByLabelText('Regional pricing').children).toHaveLength(2)
    expect(screen.getByText('Planned lifetime access')).toBeInTheDocument()
    expect(screen.getByText(/no payment is taken and no learning access is granted/i)).toBeInTheDocument()

    cleanup()
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    renderApp('/pricing')
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Regional pricing is temporarily unavailable'))
  })

  it('starts dark and remembers a switch to light', async () => {
    const user = userEvent.setup()
    renderApp()

    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem('czechpath-theme')).toBeNull()
    await user.click(screen.getAllByRole('button', { name: 'Switch to light mode' })[0])

    expect(document.documentElement).not.toHaveClass('dark')
    expect(localStorage.getItem('czechpath-theme')).toBe('light')
  })

  it('shows what each CEFR level covers including C1 and C2', async () => {
    const user = userEvent.setup()
    renderApp()

    await user.click(screen.getByRole('button', { name: 'C1' }))
    expect(screen.getByRole('heading', { name: 'C1: Advanced' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Browse courses' })).toHaveAttribute('href', '/courses')
    await user.click(screen.getByRole('button', { name: 'B1' }))
    expect(screen.getByRole('link', { name: 'Browse courses' })).toHaveAttribute('href', '/courses')
  })

  it('suggests the next unfinished lesson and today\'s goal on the dashboard', async () => {
    const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Prague' }).format(new Date())
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path === '/api/auth/me') return jsonResponse({ id: 8, email: 'l@example.test', emailVerified: true, displayName: 'Learner',
        teachingLanguage: 'en', dailyXpGoal: 20, timezone: 'Europe/Prague', voiceGender: 'FEMALE', avatarUrl: null })
      if (path === '/api/gamification/progress') return jsonResponse({
        totalXp: 30, level: 1, xpIntoLevel: 30, xpForNextLevel: 100, levelProgressPercent: 30, currentStreak: 1, longestStreak: 1,
        dailyXpGoal: 20, weeklyXpGoal: 140, weeklyXp: 10, lessonsCompleted: 1, exercisesCompleted: 3, accuracyPercent: 100,
        cefrProgress: [{ code: 'A0', completed: 1, total: 5, percent: 20 }], achievements: [], notifications: [], unreadNotifications: 0,
        weeklyActivity: [{ date: today, xp: 10, exercises: 3, lessons: 1 }],
      })
      if (path === '/api/gamification/leaderboard') return jsonResponse({ weekStart: today, entries: [] })
      if (path === '/api/curriculum/courses?language=en') return jsonResponse([{ slug: 'a0', cefrCode: 'A0' }])
      if (path === '/api/curriculum/courses/a0?language=en') return jsonResponse({ units: [{ title: 'Start', lessons: [
        { slug: 'done', title: 'Done already', status: 'COMPLETED' }, { slug: 'numbers', title: 'Numbers', status: 'NOT_STARTED' }] }] })
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/dashboard')

    expect(await screen.findByRole('heading', { name: 'Numbers' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open lesson' })).toHaveAttribute('href', '/lessons/numbers')
    expect(screen.getByRole('progressbar', { name: 'Daily goal' })).toHaveAttribute('aria-valuenow', '50')
  })

  it('renders the thirteen Phase 4 exercise type labels in a real lesson response', async () => {
    const types = [
      'MULTIPLE_CHOICE', 'TRANSLATION', 'FILL_IN_THE_BLANKS', 'WORD_MATCHING',
      'SENTENCE_ORDERING', 'LISTENING_COMPREHENSION', 'CORRECT_SPELLING',
      'VOCABULARY_RECALL', 'GRAMMAR_CORRECTION', 'SENTENCE_CONSTRUCTION',
      'READING_COMPREHENSION', 'WRITING', 'SPEAKING',
    ]
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      if (String(input).includes('/api/curriculum/lessons/')) return jsonResponse({
        id: 1,
        slug: 'hello-and-polite-words',
        title: 'Hello and polite words',
        objective: 'Practice Czech greetings.',
        summary: 'A real preview lesson.',
        preview: true,
        premiumLocked: false,
        estimatedMinutes: 8,
        sections: [],
        vocabulary: [],
        exercises: types.map((type, index) => ({
          id: index + 1,
          exerciseType: type,
          sortOrder: index + 1,
          promptCzech: type,
          promptText: type.replaceAll('_', ' '),
          feedbackText: 'A real feedback explanation.',
          options: type === 'MULTIPLE_CHOICE' ? ['Ahoj', 'Dobrý den'] : [],
        })),
      })
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/lessons/hello-and-polite-words')

    for (let index = 0; index < types.length; index++) {
      const type = types[index]
      expect(await screen.findAllByText(type.replaceAll('_', ' '), { exact: false })).not.toHaveLength(0)
      if (index < types.length - 1) {
        await userEvent.setup().click(screen.getByRole('button', { name: 'Next' }))
      }
    }
  })

  it('submits registration with a CSRF token and explains that email verification is next', async () => {
    const user = userEvent.setup()
    const fetchMock = vi.mocked(fetch)
    fetchMock.mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      if (String(input) === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
      if (String(input) === '/api/auth/register') {
        expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('csrf-test-token')
        expect(JSON.parse(String(init?.body))).toMatchObject({ email: 'learner@example.test', displayName: 'Learner' })
        return jsonResponse({ message: 'Check your email to verify the account.' }, 202)
      }
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/register')

    await user.type(screen.getByLabelText('Name'), 'Learner')
    await user.type(screen.getByLabelText('Email'), 'learner@example.test')
    const passwordInput = document.querySelector<HTMLInputElement>('input[name="password"]')
    if (!passwordInput) throw new Error('Registration password field is missing.')
    await user.type(passwordInput, 'CzechPath!safe123')
    await user.type(screen.getByLabelText('Confirm password'), 'CzechPath!safe123')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Check your email to verify the account.')
    expect(screen.getByRole('button', { name: 'Send verification link again' })).toBeInTheDocument()
  })

  it('shows real gamification fields on the student dashboard', async () => {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({
        id: 8,
        email: 'learner@example.test',
        emailVerified: true,
        displayName: 'Learner',
        teachingLanguage: 'en',
        dailyXpGoal: 20,
        timezone: 'Europe/Prague',
        voiceGender: 'FEMALE',
        avatarUrl: null,
      })
      if (String(input) === '/api/gamification/progress') return jsonResponse({
        totalXp: 125,
        level: 2,
        xpIntoLevel: 25,
        xpForNextLevel: 100,
        levelProgressPercent: 25,
        currentStreak: 3,
        longestStreak: 5,
        dailyXpGoal: 20,
        weeklyXpGoal: 140,
        weeklyXp: 125,
        lessonsCompleted: 2,
        exercisesCompleted: 20,
        accuracyPercent: 80,
        cefrProgress: [{ code: 'A0', completed: 2, total: 2, percent: 100 }],
        achievements: [{ code: 'FIRST_LESSON', name: 'First Lesson', description: 'Complete one lesson.', icon: 'graduation', unlocked: true, unlockedAt: '2026-12-28T00:00:00Z' }],
        notifications: [{ id: 1, type: 'ACHIEVEMENT', title: 'First Lesson', message: 'You unlocked First Lesson.', read: false, createdAt: '2026-12-28T00:00:00Z' }],
        unreadNotifications: 1,
        weeklyActivity: [{ date: '2026-12-28', xp: 125, exercises: 20, lessons: 2 }],
      })
      if (String(input) === '/api/gamification/leaderboard') return jsonResponse({
        weekStart: '2026-12-28',
        entries: [{ rank: 1, displayName: 'Learner', weeklyXp: 125, isCurrentUser: true }],
      })
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/dashboard')

    expect(await screen.findByText('125 total XP')).toBeInTheDocument()
    // Shown twice on purpose: the achievement and its notification.
    expect(screen.getAllByText('First Lesson')).toHaveLength(2)
    expect(screen.getByText('80%')).toBeInTheDocument()
    expect(screen.getAllByText(/Learner/).length).toBeGreaterThan(0)
  })

  it('reveals a database-backed flashcard and saves the chosen SM-2 rating', async () => {
    const user = userEvent.setup()
    const card = {
      vocabularyId: 31,
      czechText: 'Děkuji',
      pronunciation: 'DYEH-koo-yee',
      czechExample: 'Děkuji za pomoc.',
      teachingText: 'Thank you',
      secondaryText: 'Use for thanks',
      lessonTitle: 'Hello and polite words',
      repetitions: 0,
      intervalDays: 0,
      easeFactor: 2.5,
      dueAt: null,
    }
    let reviewed = false
    const fetchMock = vi.mocked(fetch)
    fetchMock.mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path === '/api/auth/me') return jsonResponse({
        id: 8,
        email: 'learner@example.test',
        emailVerified: true,
        displayName: 'Learner',
        teachingLanguage: 'en',
        dailyXpGoal: 20,
        timezone: 'Europe/Prague',
        voiceGender: 'FEMALE',
        avatarUrl: null,
      })
      if (path === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
      if (path === '/api/flashcards/due?limit=50&language=en') return jsonResponse(reviewed ? [] : [card])
      if (path === '/api/flashcards/stats') return jsonResponse({
        dueCards: 0, newCards: reviewed ? 0 : 1, masteredCards: 0,
        reviewsToday: reviewed ? 1 : 0, totalReviews: reviewed ? 1 : 0,
      })
      if (path === '/api/flashcards/31/review') {
        expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('csrf-test-token')
        expect(JSON.parse(String(init?.body))).toMatchObject({ quality: 5 })
        reviewed = true
        return jsonResponse({
          vocabularyId: 31, quality: 5, repetitions: 1, intervalDays: 1,
          easeFactor: 2.6, dueAt: '2026-12-29T10:00:00Z', idempotent: false,
        })
      }
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/flashcards')

    expect(await screen.findByText('Thank you')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Show Czech answer' }))
    expect(screen.getByText('Děkuji')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Perfect · 5' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Review saved')
    expect(await screen.findByText('You are all caught up.')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledWith('/api/flashcards/31/review', expect.objectContaining({
      method: 'POST',
      credentials: 'same-origin',
    }))
  })

  it('uses the typed pronunciation fallback and submits text for backend comparison', async () => {
    const user = userEvent.setup()
    let submittedTranscript = ''
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path === '/api/auth/me') return jsonResponse({
        id: 8,
        email: 'learner@example.test',
        emailVerified: true,
        displayName: 'Learner',
        teachingLanguage: 'hi',
        dailyXpGoal: 20,
        timezone: 'Asia/Kolkata',
        voiceGender: 'FEMALE',
        avatarUrl: null,
      })
      if (path === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
      if (path === '/api/voice/prompts?limit=50&language=hi') return jsonResponse([{
        vocabularyId: 31,
        czechText: 'Děkuji',
        pronunciation: 'DYEH-koo-yee',
        czechExample: 'Děkuji za pomoc.',
        meaning: 'धन्यवाद',
        lessonTitle: 'Hello and polite words',
      }])
      if (path === '/api/voice/stats') return jsonResponse({
        totalAttempts: 0, matchingAttempts: 0, practicedWords: 0,
      })
      if (path === '/api/voice/practice/31') {
        submittedTranscript = JSON.parse(String(init?.body)).transcript
        return jsonResponse({
          vocabularyId: 31,
          textMatch: submittedTranscript === 'Děkuji',
          correctText: 'Děkuji',
          matchingAttempts: 1,
          totalAttempts: 1,
          practicedWords: 1,
          idempotent: false,
        })
      }
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/voice')

    expect(await screen.findByText('चेक सुनना और उच्चारण अभ्यास')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'चेक भाषण पहचान शुरू करें' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('आप उत्तर टाइप कर सकते हैं')
    await user.type(screen.getByLabelText('पहचाना या टाइप किया गया चेक'), 'Děkuji')
    await user.click(screen.getByRole('button', { name: 'पाठ मिलान जाँचें' }))

    expect(await screen.findByRole('status')).toHaveTextContent('ब्राउज़र का पाठ अपेक्षित चेक पाठ से मेल खाता है')
    expect(submittedTranscript).toBe('Děkuji')
  })

  it('sends bilingual tutor questions through the authenticated API and renders the real response', async () => {
    const user = userEvent.setup()
    let saved = false
    let sentBody: Record<string, unknown> | null = null
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = String(input)
      if (path === '/api/auth/me') return jsonResponse({
        id: 8,
        email: 'learner@example.test',
        emailVerified: true,
        displayName: 'Learner',
        teachingLanguage: 'hi',
        dailyXpGoal: 20,
        timezone: 'Asia/Kolkata',
        voiceGender: 'FEMALE',
        avatarUrl: null,
      })
      if (path === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
      if (path === '/api/tutor/conversations') return jsonResponse(saved ? [{
        id: 9,
        title: 'Děkuji का अर्थ क्या है?',
        teachingLanguage: 'hi',
        updatedAt: '2026-12-28T12:00:00Z',
        version: 0,
      }] : [])
      if (path === '/api/tutor/chat') {
        expect(new Headers(init?.headers).get('X-XSRF-TOKEN')).toBe('csrf-test-token')
        sentBody = JSON.parse(String(init?.body)) as Record<string, unknown>
        saved = true
        return jsonResponse({
          conversation: {
            id: 9, title: 'Děkuji का अर्थ क्या है?', teachingLanguage: 'hi',
            updatedAt: '2026-12-28T12:00:00Z', version: 0,
          },
          userMessage: { id: 11, role: 'user', content: 'Děkuji का अर्थ क्या है?', createdAt: '2026-12-28T12:00:00Z' },
          assistantMessage: { id: 12, role: 'assistant', content: 'Děkuji का अर्थ धन्यवाद है।', createdAt: '2026-12-28T12:00:01Z' },
        })
      }
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/tutor')

    expect(await screen.findByRole('heading', { name: 'आपके चेक भाषा शिक्षक' })).toBeInTheDocument()
    await user.type(screen.getByLabelText('अपने चेक शिक्षक से पूछें'), 'Děkuji का अर्थ क्या है?')
    await user.click(screen.getByRole('button', { name: 'प्रश्न भेजें' }))

    expect(await screen.findByText('Děkuji का अर्थ धन्यवाद है।')).toBeInTheDocument()
    expect(sentBody).toMatchObject({ message: 'Děkuji का अर्थ क्या है?', teachingLanguage: 'hi', conversationId: null })
    expect(screen.getByRole('button', { name: 'बातचीत हटाएँ' })).toBeInTheDocument()
  })

  it('says the tutor is switched off and disables sending when no model is set', async () => {
    const user = userEvent.setup()
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path === '/api/auth/me') return jsonResponse({
        id: 8, email: 'learner@example.test', emailVerified: true, displayName: 'Learner',
        teachingLanguage: 'en', dailyXpGoal: 20, timezone: 'Asia/Kolkata', voiceGender: 'FEMALE', avatarUrl: null,
      })
      if (path === '/api/tutor/conversations') return jsonResponse([])
      if (path === '/api/tutor/usage') return jsonResponse({ usedToday: 0, dailyLimit: 30, suggestedLevel: 'A0', available: false })
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/tutor')

    expect(await screen.findByText(/tutor is switched off/)).toBeInTheDocument()
    await user.type(screen.getByRole('textbox'), 'Ahoj')
    expect(screen.getByRole('button', { name: 'Send question' })).toBeDisabled()
  })

  it('offers no price and says lessons are free when the site is set to free', async () => {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      const path = String(input)
      if (path === '/api/public/site') return jsonResponse({ operatorName: '', contactEmail: '', refundDays: null, allLessonsFree: true })
      if (path === '/api/public/pricing') return jsonResponse([])
      return jsonResponse({ message: 'Unexpected request.' }, 401)
    })
    renderApp('/pricing')

    expect(await screen.findByRole('heading', { name: 'Every lesson is free right now' })).toBeInTheDocument()
    expect(screen.queryByText('Simple, regional pricing')).not.toBeInTheDocument()
  })

  it('logs in through the API and displays the authenticated learner profile', async () => {
    const user = userEvent.setup()
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      if (String(input) === '/api/auth/csrf') return jsonResponse({ token: 'csrf-test-token' })
      if (String(input) === '/api/auth/login') return jsonResponse({
        id: 8,
        email: 'learner@example.test',
        emailVerified: true,
        displayName: 'Learner',
        teachingLanguage: 'hi',
        dailyXpGoal: 30,
        timezone: 'Asia/Kolkata',
        voiceGender: 'FEMALE',
      })
      return jsonResponse({ message: 'Unexpected request.' }, 404)
    })
    renderApp('/login')

    await user.type(screen.getByLabelText('Email'), 'learner@example.test')
    await user.type(screen.getByLabelText('Password'), 'CzechPath!safe123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('heading', { name: 'आपकी विद्यार्थी प्रोफ़ाइल' })).toBeInTheDocument()
    expect(screen.getByText(/learner@example\.test · सत्यापित/)).toBeInTheDocument()
    expect(screen.getAllByDisplayValue('हिन्दी').length).toBeGreaterThanOrEqual(2)
  })

  it('keeps the header language on course pages', async () => {
    const seen: string[] = []
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      seen.push(String(input))
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      return jsonResponse([])
    })
    localStorage.setItem('czechpath-language', 'hi')
    renderApp('/courses')

    expect(await screen.findByRole('heading', { name: 'कोर्स सूची' })).toBeInTheDocument()
    expect(seen).toContain('/api/curriculum/courses?language=hi')
    localStorage.removeItem('czechpath-language')
  })

  it('builds word matching from separate word and meaning lists', async () => {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      return jsonResponse({
        id: 1, slug: 'x', title: 'Matching', objective: 'o', summary: 's', preview: true,
        premiumLocked: false, estimatedMinutes: 5, sections: [], vocabulary: [],
        exercises: [{ id: 1, exerciseType: 'WORD_MATCHING', sortOrder: 1, promptCzech: '', promptText: 'Match',
          options: ['Ahoj', 'Prosím'], matchOptions: ['Hello', 'Please'] }],
      })
    })
    renderApp('/lessons/x')

    expect(await screen.findByRole('combobox', { name: 'Ahoj' })).toHaveTextContent('Please')
    expect(screen.getByRole('combobox', { name: 'Prosím' })).toHaveTextContent('Hello')
  })

  it('does not offer completion for a lesson with no exercises', async () => {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      return jsonResponse({
        id: 2, slug: 'y', title: 'Empty', objective: 'o', summary: 's', preview: true,
        premiumLocked: false, estimatedMinutes: 5, sections: [], vocabulary: [], exercises: [],
      })
    })
    renderApp('/lessons/y')

    expect(await screen.findByText(/cannot be completed yet/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Complete lesson' })).not.toBeInTheDocument()
  })
})

describe('browser voice controls', () => {
  it('plays Czech at the chosen speed and says so when recording is unsupported', async () => {
    const spoken: { rate: number; text: string }[] = []
    const voice = { name: 'Vlasta', lang: 'cs-CZ', voiceURI: 'v' }
    vi.stubGlobal('speechSynthesis', { getVoices: () => [voice], speak: (u: { rate: number; text: string }) => spoken.push(u), cancel: () => {}, addEventListener: () => {}, removeEventListener: () => {} })
    vi.stubGlobal('SpeechSynthesisUtterance', class { rate = 1; lang = ''; voice = null; constructor(public text: string) {} })
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      return jsonResponse({ id: 3, slug: 's', title: 'Speak', objective: 'o', summary: 's', preview: true,
        premiumLocked: false, estimatedMinutes: 5, sections: [], vocabulary: [],
        exercises: [{ id: 1, exerciseType: 'SPEAKING', sortOrder: 1, promptCzech: 'Dobrý den', promptText: 'Say it', options: [] }] })
    })
    const user = userEvent.setup()
    renderApp('/lessons/s')

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Speed' }), '0.5')
    await user.click(screen.getByRole('button', { name: /Play \/ repeat/ }))
    expect(spoken[0]).toMatchObject({ text: 'Dobrý den', rate: 0.5 })
    expect(screen.getByText('This browser does not support recording.')).toBeInTheDocument()
  })
})

describe('more than one learning language', () => {
  const language = (code: string, name: string, direction: string) => ({ code, name, nativeName: name, direction, speechLocale: code, speechRate: 1, wordSeparation: 'SPACES' })
  const lessonIn = (code: string, name: string, direction: string) => ({
    id: 9, slug: 'm', title: 'Greetings', objective: 'o', summary: '', preview: true, premiumLocked: false,
    estimatedMinutes: 5, sections: [], vocabulary: [],
    exercises: [{ id: 1, exerciseType: 'TRANSLATION', sortOrder: 1, promptCzech: '', promptText: 'Say hello', options: [] }],
    target: language(code, name, direction),
  })

  it('writes right to left and names the language being learned', async () => {
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      if (String(input) === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      return jsonResponse(lessonIn('ar', 'Arabic', 'RTL'))
    })
    renderApp('/lessons/m')

    const input = await screen.findByRole('textbox', { name: 'Type your answer in Arabic' })
    expect(input).toHaveAttribute('dir', 'rtl')
    expect(input).toHaveAttribute('lang', 'ar')
  })

  it('offers a language switcher and asks for that language\'s courses', async () => {
    const asked: string[] = []
    vi.mocked(fetch).mockImplementation(async (input: RequestInfo | URL) => {
      const url = String(input)
      asked.push(url)
      if (url === '/api/auth/me') return jsonResponse({ message: 'Authentication required.' }, 401)
      if (url === '/api/languages') return jsonResponse([language('cs', 'Czech', 'LTR'), language('de', 'German', 'LTR')])
      return jsonResponse([])
    })
    const user = userEvent.setup()
    renderApp('/courses')

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Learning language' }), 'de')

    await waitFor(() => expect(asked).toContain('/api/curriculum/courses?language=en&target=de'))
    expect(localStorage.getItem('czechpath-learning')).toBe('de')
  })
})
