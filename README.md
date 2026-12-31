# CzechPath

**Your journey to Czech fluency.** CzechPath is a mobile-first Czech-learning platform planned for English- and Hindi-speaking learners, from pre-beginner (A0) through B2, plus short C1 and C2 courses. Administrators can add further learning languages.

> CzechPath is a learning platform and does not issue an official government CEFR certificate.

## Phase 1 foundation

Phase 1 provides a React/TypeScript public landing page and pricing page, theme and teaching-language previews, a Spring Boot public API, and a small Flyway foundation migration for roles, CEFR levels, and pricing. Tables are added by later phase migrations when needed. Pricing is a one-time lifetime price of ₹499 INR in India and 200 CZK everywhere else. Checkout is off by default (see Payments); seeded prices do not grant access or prove a payment.

## Phase 2 account access

Phase 2 adds registration, email verification, login/logout, password recovery, learner profiles and locally stored PNG/JPEG avatars, teaching-language and learning preferences, and role-based API access. New users receive `ROLE_STUDENT`; public registration cannot grant admin access. Passwords are BCrypt-hashed, sessions are stored in MySQL, and state-changing requests require the CSRF token provided by `/api/auth/csrf`. Verification and password-reset email is sent to local Mailpit at `http://localhost:8025`; no paid email service is used.

Set `APP_BASE_URL` to the frontend origin used in verification/reset links. In local development, the session cookie is HttpOnly and `SESSION_COOKIE_SECURE=false`; set it to `true` behind HTTPS in production. Phase 2's in-process Bucket4j limits are per application instance and are not a substitute for a shared production rate-limit store.

## Phase 3 curriculum

Phase 3 provides database-backed A0-B2 course catalogue and learning paths, units, real starter Czech lessons, English/Hindi translations, vocabulary, lesson sections, small lesson exercises, free-preview lessons, premium access checks and persisted lesson completion/XP progress.

The live preview lesson is explicitly free. Other starter lessons are premium until a learner has lifetime access. Test entitlement data must only come from an explicit server-side source after payment verification in later phases; the frontend never grants access.

## Phase 4 exercise engine

The exercise engine serves 13 real database-backed exercise types. Submissions are validated by the backend, never by frontend XP or score values. Attempts, individual answers, mistakes and scores persist in MySQL. The lesson player has question progress, previous/next navigation, retry controls, instant feedback and an exercise-set score summary.

Translation alternatives, Czech diacritics, word matching, sentence ordering, listening fallback, writing validation and speech text matching are supported at the database and API level. Listening use browser speech synthesis only when a Czech voice exists. Speaking use browser recognition or typed text only and does not claim acoustic or phoneme scoring.

## Phase 4 exercises

Phase 4 adds database-backed attempt tracking and the 13 interactive exercise types: multiple choice, translation, fill in the blanks, word matching, sentence ordering, listening comprehension, correct spelling, vocabulary recall, grammar correction, sentence construction, reading comprehension, writing and speaking.

Exercise submissions are validated on the backend and stored in MySQL together with scores, mistakes and timestamps. Czech text comparison uses Unicode normalization and preserves Czech diacritics for spelling. Listening uses browser speech synthesis when available. Speaking uses browser Web Speech recognition only for text comparison; it does not claim acoustic or phoneme-level scoring.

## Phase 5 gamification

Phase 5 adds server-calculated XP, levels, timezone-aware streaks, weekly XP goals, achievements, notifications, CEFR progress, accuracy statistics and a privacy-safe weekly leaderboard. XP is awarded only through idempotent backend transactions. Daily streak and activity records prevent duplicate rewards.

All gamification endpoints require authentication. Leaderboard participation is optional and email addresses are never returned. The dashboard reads MySQL-backed values only.

## Phase 6 flashcards and Phase 7 voice practice

Flashcards reuse published vocabulary and persist each learner's SM-2 schedule and review history. Voice practice uses browser-provided Czech speech synthesis and recognition when available, with an honest typed-answer fallback. CzechPath stores text-match outcomes, not raw audio or transcripts, and does not claim accent or phoneme scoring.

## Phase 8 local AI tutor

The tutor is wired to a locally hosted Ollama-compatible `/api/chat` endpoint. Set `CZECHPATH_TUTOR_BASE_URL` and `CZECHPATH_TUTOR_MODEL` in the backend environment; the model setting is required and no model or external AI service is installed or activated by CzechPath. Conversations and messages are stored per account in MySQL and can be deleted. If the local model is not configured or available, the API reports an explicit service-unavailable error rather than returning scripted tutor text.

When the backend runs directly on the same host as Ollama, the default endpoint is `http://localhost:11434`. If the backend runs in a container, configure a reachable local host address such as `http://host.docker.internal:11434` only when the host service is intentionally accessible from that container.

## Curriculum

37 lessons with English and Hindi support: five each for A0 to B2 and six each for C1 and C2. This is a compact course, not a complete syllabus for every level. The project owner confirmed on 30 December 2026 that the C1 and C2 lessons were reviewed and approved.

## Learning languages

Czech is the built-in language. Each course belongs to a language, and its units, lessons and exercises follow it. The learning language (Czech, German and so on) is separate from the explanation language (English or Hindi).

To add a language, open `/admin`:

1. **Languages**: add it, with its script, text direction, speech locale and how words are separated. It starts hidden.
2. **Courses**: create a course for one of its levels and publish it.
3. **Lessons**: add a lesson with at least one exercise and publish it.
4. **Languages**: tick **Visible to learners**.

Each language keeps its own progress, XP and streak, and XP also counts towards an overall total. One lifetime purchase covers every language. A language can be deleted only while no learner has data in it; otherwise it can be hidden. Czech cannot be deleted or hidden. API calls take `target=<code>`; without it, the learner's saved language applies, and Czech for visitors.

## Upgrading an existing database

Migrations V22 to V26 run on startup. V22 marks existing courses and learner data as Czech. V23 to V25 add the C1 and C2 lessons, and V26 adds refund tracking. MySQL cannot roll back most schema changes, so **take a database backup first**.

## Known limits

- No other language than Czech has course content yet.
- Explanations and the interface are available in English and Hindi only.
- Voice practice compares words. It does not score accent or individual sounds. Voices and recognition depend on the learner's browser.
- The AI tutor should stay off for learners: none of the three tested local models passed ([docs/tutor-evaluation.md](docs/tutor-evaluation.md)). With no model set, the tutor page says it is switched off.
- Payments have been tested against local stand-ins only until you run the test-mode steps in DEPLOY.md.

## Voice and tutor limits

Voices, speech recognition and recording depend on the browser and the operating system; a Czech voice may need to be installed. Recordings stay in the browser and are not uploaded. The tutor offers role-play scenarios and CEFR levels, limited to 30 messages a day and 3000 a month (`CZECHPATH_TUTOR_DAILY_LIMIT`, `CZECHPATH_TUTOR_MONTHLY_LIMIT`).

## Admin dashboard

Register and verify an account, set `CZECHPATH_ADMIN_EMAIL` to its email, restart the backend, then sign in again and open `/admin`. Admins can edit levels, courses, units and lessons, upload pronunciation recordings (stored in `AUDIO_STORAGE_DIR`, played in the lesson view), view learning statistics, edit prices, grant or remove lifetime access, and see payment records and the activity log. Removing access removes it from every source, including purchases, but does not refund anything.

## End-to-end test

`tools/e2e/run.py` drives the real app in a browser. CI runs it on every push with a temporary database and mail catcher.

## Payments

Off by default. `.env.example` lists the settings. Razorpay handles the India region and Dodo Payments all others. Access is granted or revoked only by signed provider webhooks. Live keys are refused unless `CZECHPATH_PAYMENTS_ALLOW_LIVE=true`; live payments carry provider fees. Check test keys with `python3 tools/payments_check.py`, and follow DEPLOY.md before going live.

Known limits: learners choose their own pricing region; the Dodo price is the one set on the product in its dashboard.

## Requirements

- Java 21
- Maven 3.9+
- Node.js 26+ and npm (required by the current jsdom test environment)
- Docker Desktop with Docker Compose

## Local setup

1. Copy `.env.example` to `.env` and replace both database password placeholders with different, unique local values. `.env` is ignored by Git.
2. Start MySQL 8.4 and Mailpit:

   ```powershell
   docker compose up -d mysql mailpit
   ```

3. Start the backend (Flyway applies the schema on startup):

   ```powershell
   cd backend
   mvn spring-boot:run
   ```

4. In a second terminal, install and start the frontend:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

5. Run the automated checks:

   ```powershell
   cd frontend
   npm test
   npm run build
   ```

   ```powershell
   cd backend
   mvn test
   ```

The CzechPath MySQL container is published only on `127.0.0.1:3307`; it does not bind to port 3306 used by a separately installed MySQL server. The UI is served at `http://localhost:5173`. The API health endpoint is `http://localhost:8080/api/public/health`; regional prices are available at `http://localhost:8080/api/public/pricing`. Mailpit's local inbox is at `http://localhost:8025`.

## Deployment

See [DEPLOY.md](DEPLOY.md). Learners can delete their own account from the profile page.

## External services

No payment or AI response is simulated. The tutor only calls the configured local model endpoint. Speech uses browser features; no Azure Speech or OpenAI API is used. Razorpay and Dodo stay disabled without your own keys.
