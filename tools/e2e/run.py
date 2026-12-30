"""Drives the real app in a browser: React, Spring Boot, MySQL and a local mail catcher.

Expects the frontend on :5173 (proxying to the backend), Mailpit on :8025 and the
`mysql` client configured through the MYSQL_* environment variables.
"""
import io
import json
import os
import re
import subprocess
import sys
import urllib.request
import wave

from playwright.sync_api import expect, sync_playwright

BASE = "http://localhost:5173"
EMAIL = "e2e-learner@example.test"
PASSWORD = "A-long-e2e-password-1"
SHOTS = "e2e-screenshots"


def sql(statement):
    subprocess.run(["mysql", "-h", "127.0.0.1", "-u", os.environ["DB_USERNAME"], "czechpath", "-e", statement],
                   check=True, env={**os.environ, "MYSQL_PWD": os.environ["DB_PASSWORD"]})


def verification_link():
    def get(path):
        with urllib.request.urlopen("http://127.0.0.1:8025/api/v1/" + path) as response:
            return json.load(response)

    message = get("messages")["messages"][0]
    return re.search(r"http://\S+/verify-email\?token=\S+", get("message/" + message["ID"])["Text"]).group(0)


def sign_in(page):
    page.goto(BASE + "/login")
    page.fill("input[name=email]", EMAIL)
    page.fill("input[name=password]", PASSWORD)
    page.click("form button[type=submit]")
    expect(page.get_by_role("button", name=re.compile("Sign out|साइन आउट")).first).to_be_visible()


def main():
    os.makedirs(SHOTS, exist_ok=True)
    problems = []
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        page = browser.new_page(viewport={"width": 1280, "height": 900})
        page.on("pageerror", lambda error: problems.append(f"{page.url}: script error {error}"))
        page.on("response", lambda response: response.status >= 500 and problems.append(
            f"HTTP {response.status} from {response.url}"))

        def visit(path, name):
            page.goto(BASE + path)
            page.wait_for_load_state("networkidle")
            expect(page.locator("main").first).to_be_visible()
            page.screenshot(path=f"{SHOTS}/{name}.png", full_page=True)
            for alert in page.get_by_role("alert").all_inner_texts():
                print(f"notice on {path}: {alert}")

        def complete_lesson():
            # Wait for the server's answer: leaving the page sooner would cancel the request.
            with page.expect_response(lambda r: r.url.endswith("/complete") and r.request.method == "POST"):
                page.get_by_role("button", name="Complete lesson").click()

        # Register, verify through the real email, sign in.
        page.goto(BASE + "/register")
        page.fill("input[name=displayName]", "E2E Learner")
        page.fill("input[name=email]", EMAIL)
        page.fill("input[name=password]", PASSWORD)
        page.fill("input[name=confirmPassword]", PASSWORD)
        page.click("form button[type=submit]")
        page.wait_for_load_state("networkidle")
        page.wait_for_timeout(1500)
        page.goto(verification_link())
        page.wait_for_load_state("networkidle")
        sign_in(page)

        for path, name in [("/", "home"), ("/courses", "courses"), ("/pricing", "pricing"),
                           ("/dashboard", "dashboard"), ("/flashcards", "flashcards"), ("/voice", "voice"),
                           ("/tutor", "tutor"), ("/profile", "profile")]:
            visit(path, name)

        # The free lesson: answer the first exercise through the interface.
        visit("/lessons/hello-and-polite-words", "preview-lesson")
        check = page.get_by_role("button", name="Check answer")
        card = check.locator("xpath=..")
        if card.locator("select").count():
            for select in card.locator("select").all():
                select.select_option(index=1)
        elif card.locator("input").count():
            card.locator("input").first.fill("Ahoj")
        else:
            card.locator("div.grid button").first.click()
        check.click()
        page.wait_for_timeout(2000)
        print("exercise card:", card.inner_text().replace("\n", " | "))
        print("alerts:", page.get_by_role("alert").all_inner_texts())
        expect(page.get_by_role("status").filter(has_text=re.compile("Correct|Not quite")).first).to_be_visible()

        # A premium lesson is refused to an ordinary learner.
        locked = page.request.get(BASE + "/api/curriculum/lessons/numbers-and-time?language=en")
        if locked.status == 200:
            problems.append("a premium lesson was readable without access")
        if page.request.get(BASE + "/api/admin/overview").status != 403:
            problems.append("an ordinary learner reached the admin API")

        # Make this account an admin, sign in again, then write and publish a lesson.
        sql("INSERT INTO user_roles (user_id,role_id) SELECT u.id,r.id FROM users u CROSS JOIN roles r "
            f"WHERE u.email='{EMAIL}' AND r.name='ROLE_ADMIN'")
        page.context.clear_cookies()
        sign_in(page)
        visit("/admin", "admin")
        page.get_by_text("New lesson").click()
        form = page.locator("details", has_text="New lesson")
        for label, value in [("Web address", "e2e-draft"), ("Title (English)", "E2E lesson"),
                             ("Objective (English)", "Checks the editor"), ("शीर्षक", "परीक्षण पाठ"),
                             ("उद्देश्य", "संपादक की जाँच")]:
            form.get_by_label(label).fill(value)
        form.get_by_role("button", name="Create draft").click()
        expect(page.get_by_role("status").filter(has_text="Saved")).to_be_visible()
        exercises = page.locator("details", has=page.locator("summary", has_text=re.compile(r"^Exercises"))).first
        exercises.locator("summary").first.click()
        exercises.get_by_text("+ Add").click()
        exercises.get_by_label("Type").select_option("TRANSLATION")
        exercises.get_by_label("Instruction (English)").fill("Say hello")
        exercises.get_by_label("निर्देश").fill("नमस्ते कहें")
        exercises.get_by_label(re.compile("^Correct answers")).fill("Ahoj")
        exercises.get_by_role("button", name="Add").click()
        expect(exercises.locator("summary", has_text="Exercises (1)")).to_be_visible()
        page.get_by_label("Published", exact=True).check()
        page.get_by_role("button", name="Save lesson").click()
        expect(page.get_by_role("status").filter(has_text="Saved")).to_be_visible()
        page.screenshot(path=f"{SHOTS}/admin-lesson.png", full_page=True)
        visit("/lessons/e2e-draft", "new-lesson")
        page.get_by_label("Type your answer in Czech").fill("Ahoj")
        page.get_by_role("button", name="Check answer").click()
        expect(page.get_by_text("Correct · 100%")).to_be_visible()
        complete_lesson()

        # A matching exercise and a recording, added through the editor.
        visit("/admin", "admin-again")
        page.get_by_label("Open a lesson").select_option(label="A0 · E2E lesson")
        exercises = page.locator("details", has=page.locator("summary", has_text=re.compile(r"^Exercises"))).first
        exercises.locator("summary").first.click()
        exercises.get_by_text("+ Add").click()
        exercises.get_by_label("Type").select_option("WORD_MATCHING")
        exercises.get_by_label("Instruction (English)").last.fill("Match the words")
        exercises.get_by_label("निर्देश").last.fill("शब्द मिलाएँ")
        exercises.get_by_label(re.compile("^Pairs, one per line")).fill("Ahoj = Hello\nAno = Yes")
        exercises.get_by_label(re.compile("^जोड़े")).fill("Ahoj = नमस्ते\nAno = हाँ")
        exercises.get_by_role("button", name="Add").click()
        expect(exercises.locator("summary", has_text="Exercises (2)")).to_be_visible()

        words = page.locator("details", has=page.locator("summary", has_text=re.compile(r"^Vocabulary"))).first
        words.locator("summary").first.click()
        words.get_by_text("+ Add").click()
        for label, value in [("Čeština", "Ahoj"), ("English", "Hello"), ("हिन्दी", "नमस्ते")]:
            words.get_by_label(label, exact=True).fill(value)
        words.get_by_role("button", name="Add").click()
        expect(words.locator("summary", has_text="Vocabulary (1)")).to_be_visible()
        words.locator("summary", has_text=re.compile("^Ahoj$")).click()
        silence = io.BytesIO()
        with wave.open(silence, "wb") as sound:
            sound.setnchannels(1)
            sound.setsampwidth(2)
            sound.setframerate(8000)
            sound.writeframes(b"\0\0" * 800)
        words.locator("input[type=file]").set_input_files(
            {"name": "ahoj.wav", "mimeType": "audio/wav", "buffer": silence.getvalue()})
        expect(words.get_by_role("button", name="Remove recording")).to_be_visible()
        visit("/lessons/e2e-draft", "lesson-with-audio")
        source = page.locator("article audio").get_attribute("src")
        if page.request.get(BASE + source).status != 200:
            problems.append("the uploaded recording could not be played")

        for tab, text, name in [("Courses", "CEFR levels", "admin-courses"), ("Statistics", "hardest first", "admin-stats")]:
            visit("/admin", name)
            page.get_by_role("button", name=tab, exact=True).click()
            expect(page.get_by_text(text)).to_be_visible()

        # A second language, added entirely from the admin screens, then studied.
        def saved():
            expect(page.get_by_role("status").filter(has_text="Saved").first).to_be_visible()

        def section(name):
            page.get_by_role("group", name="Admin sections").get_by_role("button", name=name, exact=True).click()

        visit("/admin", "admin-languages")
        section("Languages")
        page.get_by_text("Add a language").click()
        form = page.locator("details", has_text="Add a language")
        for label, value in [("Language code", "de"), ("Name in English", "German"), ("Native name", "Deutsch"),
                             ("Audio voice locale", "de-DE")]:
            form.get_by_label(label).fill(value)
        form.get_by_role("button", name="Add language").click()
        saved()

        section("Courses")
        page.get_by_text("New course").click()
        form = page.locator("details", has_text="New course")
        form.get_by_label("Language").select_option("de")
        form.get_by_label("CEFR level").select_option("A1")
        for label, value in [("Web address", "de-a1"), ("Title (English)", "German A1"), ("शीर्षक", "जर्मन A1"),
                             ("Description (English)", "First German"), ("विवरण", "पहली जर्मन")]:
            form.get_by_label(label).fill(value)
        form.get_by_role("button", name="Create course").click()
        saved()
        # The course and its first unit share a title, so look in the Courses panel only.
        courses = page.locator("section", has=page.get_by_role("heading", name="Courses", exact=True))
        course = courses.locator("details", has=page.locator("summary", has_text="DE · A1 · German A1"))
        course.locator("summary").click()
        course.get_by_role("button", name="Publish", exact=True).click()
        expect(course.get_by_role("button", name="Unpublish")).to_be_visible()

        section("Lessons")
        page.get_by_text("New lesson").click()
        form = page.locator("details", has_text="New lesson")
        form.get_by_label("Level").select_option(label="DE · A1")
        for label, value in [("Web address", "de-hello"), ("Title (English)", "Hallo"),
                             ("Objective (English)", "Greet someone"), ("शीर्षक", "नमस्ते"), ("उद्देश्य", "अभिवादन")]:
            form.get_by_label(label).fill(value)
        form.get_by_role("button", name="Create draft").click()
        expect(page.locator("summary", has_text="Exercises (0)")).to_be_visible()
        exercises = page.locator("details", has=page.locator("summary", has_text=re.compile(r"^Exercises"))).first
        exercises.locator("summary").first.click()
        exercises.get_by_text("+ Add").click()
        exercises.get_by_label("Type").select_option("TRANSLATION")
        exercises.get_by_label("Instruction (English)").fill("Say hello")
        exercises.get_by_label("निर्देश").fill("नमस्ते कहें")
        exercises.get_by_label(re.compile("^Correct answers")).fill("Hallo")
        exercises.get_by_role("button", name="Add").click()
        expect(exercises.locator("summary", has_text="Exercises (1)")).to_be_visible()
        page.get_by_label("Published", exact=True).check()
        page.get_by_role("button", name="Save lesson").click()
        saved()

        section("Languages")
        german = page.locator("details", has=page.locator("summary", has_text="German")).first
        german.locator("summary").click()
        german.get_by_label("Visible to learners").check()
        german.get_by_role("button", name="Save language").click()
        # An older "Saved" notice can still be on screen, so wait for the list itself to update
        # before leaving the page, which would cancel the request.
        expect(german.locator("summary")).not_to_contain_text("(hidden)")

        visit("/courses", "courses-two-languages")
        page.get_by_role("combobox", name="Learning language").select_option("de")
        expect(page.get_by_role("heading", name="German A1")).to_be_visible()
        visit("/lessons/de-hello", "german-lesson")
        page.get_by_label("Type your answer in German").fill("Hallo!")
        page.get_by_role("button", name="Check answer").click()
        expect(page.get_by_text("Correct · 100%")).to_be_visible()
        complete_lesson()
        visit("/dashboard", "dashboard-german")
        expect(page.get_by_role("button", name=re.compile("German.*55 XP"))).to_be_visible()
        for width in (1280, 1440):
            page.set_viewport_size({"width": width, "height": 900})
            if page.evaluate("document.documentElement.scrollWidth") > width:
                problems.append(f"the header is too wide at {width}px with two languages")
        page.set_viewport_size({"width": 1280, "height": 900})
        # Czech is untouched by German study, and switching back restores it.
        # The choice is saved to the account first; leaving the page before then would lose it.
        with page.expect_response(lambda r: r.url.endswith("/api/languages/me") and r.request.method == "PUT"):
            page.get_by_role("combobox", name="Learning language").select_option("cs")
        visit("/courses", "courses-czech-again")
        expect(page.get_by_role("heading", name=re.compile("^A0"))).to_be_visible()

        # Phone width in Hindi.
        page.set_viewport_size({"width": 375, "height": 800})
        page.goto(BASE + "/profile")
        page.get_by_role("button", name="Open menu").click()
        page.locator("header select").last.select_option("hi")
        page.wait_for_load_state("networkidle")
        for path, name in [("/dashboard", "hi-dashboard"), ("/courses", "hi-courses"), ("/flashcards", "hi-flashcards"),
                           ("/voice", "hi-voice"), ("/tutor", "hi-tutor"), ("/admin", "hi-admin")]:
            visit(path, name)
            width = page.evaluate("document.documentElement.scrollWidth")
            if width > 375:
                problems.append(f"{path} is {width}px wide on a 375px screen")
        browser.close()

    if problems:
        print("\n".join(problems))
        sys.exit(1)
    print("End-to-end run passed.")


if __name__ == "__main__":
    main()
