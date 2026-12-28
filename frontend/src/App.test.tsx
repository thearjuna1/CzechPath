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

  it('toggles dark theme and persists the preference', async () => {
    const user = userEvent.setup()
    renderApp()

    await user.click(screen.getAllByRole('button', { name: 'Switch to dark mode' })[0])

    expect(document.documentElement).toHaveClass('dark')
    expect(localStorage.getItem('czechpath-theme')).toBe('dark')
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
    expect(screen.getByText('First Lesson')).toBeInTheDocument()
    expect(screen.getByText('80%')).toBeInTheDocument()
    expect(screen.getAllByText(/Learner/).length).toBeGreaterThan(0)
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

    expect(await screen.findByRole('heading', { name: 'Your learner profile' })).toBeInTheDocument()
    expect(screen.getByText(/learner@example\.test · Verified/)).toBeInTheDocument()
    expect(screen.getByDisplayValue('हिन्दी')).toBeInTheDocument()
  })
})
