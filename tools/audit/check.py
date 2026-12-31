"""Pre-launch audit of the production containers on https://localhost (CI only: needs Mailpit).

Reports every finding instead of stopping at the first one.
"""
import json
import re
import ssl
import subprocess
import time
import traceback
import urllib.error
import urllib.request
from collections import Counter
from http.cookiejar import CookieJar

from playwright.sync_api import sync_playwright

BASE = "https://localhost"
PASSWORD = "Audit-passw0rd-long!"
ADMIN, LEARNER = "admin@example.com", "learner@example.com"
findings, passed = [], []


def check(ok, name, detail=""):
    (passed if ok else findings).append(name)
    if not ok:
        print(f"FINDING: {name} {detail}"[:600], flush=True)


class Client:
    def __init__(self):
        self.jar = CookieJar()
        context = ssl._create_unverified_context()
        self.opener = urllib.request.build_opener(urllib.request.HTTPSHandler(context=context),
                                                  urllib.request.HTTPCookieProcessor(self.jar))

    def call(self, path, body=None, method=None, headers=None, csrf=True):
        headers = dict(headers or {})
        data = None
        if body is not None or method in ("POST", "PUT", "DELETE"):
            if csrf:
                headers["X-XSRF-TOKEN"] = self.call("/api/auth/csrf")[1]["token"]
            headers.setdefault("Content-Type", "application/json")
            data = json.dumps(body or {}).encode()
        request = urllib.request.Request(BASE + path, data, headers, method=method)
        try:
            response = self.opener.open(request, timeout=60)
        except urllib.error.HTTPError as error:
            response = error
        text = response.read().decode(errors="replace")
        try:
            parsed = json.loads(text or "null")
        except ValueError:
            parsed = text
        return response.status, parsed, response.headers


def mail(path):
    with urllib.request.urlopen("http://127.0.0.1:8025/api/v1/" + path, timeout=30) as response:
        return json.load(response)


def mail_token(address, page):
    for _ in range(30):
        for message in mail("messages")["messages"] or []:
            if message["To"][0]["Address"] == address:
                found = re.search(rf"{BASE}/{page}\?token=(\S+)", mail("message/" + message["ID"])["Text"])
                if found:
                    return found.group(1)
        time.sleep(2)
    raise RuntimeError(f"no {page} email for {address}")


def account(email):
    client = Client()
    status, body, _ = client.call("/api/auth/register",
                                  {"displayName": email.split("@")[0], "email": email, "password": PASSWORD})
    check(status < 300, f"register {email}", f"{status} {body}")
    status, body, _ = client.call("/api/auth/verify-email", {"token": mail_token(email, "verify-email")})
    check(status < 300, f"verify {email}", f"{status} {body}")
    return client


def login(client, email, password=PASSWORD):
    return client.call("/api/auth/login", {"email": email, "password": password})


def access_control():
    anonymous = Client()
    for path in ["/api/users/me", "/api/curriculum/dashboard", "/api/flashcards/due", "/api/tutor/scenarios",
                 "/api/admin/overview", "/api/payments/orders", "/api/gamification/leaderboard", "/api/voice/prompts"]:
        status = anonymous.call(path)[0]
        check(status in (401, 403), f"signed out cannot read {path}", status)
    for path in ["/actuator/env", "/actuator/beans", "/.env", "/api/does-not-exist"]:
        status, body, _ = anonymous.call(path)
        check(status in (401, 403, 404) or '<div id="root">' in str(body), f"{path} not exposed", f"{status} {body}")
    status = anonymous.call("/api/auth/register", {"email": "x@example.com"}, csrf=False)[0]
    check(status == 403, "a post without CSRF token is refused", status)
    for path in ["/api/payments/webhooks/razorpay", "/api/payments/webhooks/dodo"]:
        status, body, _ = anonymous.call(path, {"event": "payment.captured"}, csrf=False)
        check(400 <= status < 500 or status == 503, f"unsigned webhook refused {path}", f"{status} {body}")
    _, _, headers = anonymous.call("/")
    for header in ["Strict-Transport-Security", "X-Content-Type-Options", "X-Frame-Options", "Referrer-Policy",
                   "Content-Security-Policy"]:
        check(headers.get(header) is not None, f"header {header} on the site")
    _, _, headers = anonymous.call("/api/auth/csrf")
    check("Server" not in headers or not re.search(r"\d", headers["Server"]), "no server version shown")


def account_flows():
    wrong = Client()
    status, body, _ = login(wrong, LEARNER, "not-the-password-123")
    check(status in (400, 401), "wrong password refused", f"{status} {body}")
    status, body, _ = login(wrong, "nobody@example.com", "not-the-password-123")
    check(status in (400, 401), "unknown email refused like a wrong password", f"{status} {body}")

    email = "reset@example.com"
    client = account(email)
    status = client.call("/api/auth/password-reset/request", {"email": email})[0]
    check(status < 300, "password reset requested", status)
    token = mail_token(email, "reset-password")
    new = PASSWORD + "-new"
    status, body, _ = client.call("/api/auth/password-reset/complete", {"token": token, "password": new})
    check(status < 300, "password reset completed", f"{status} {body}")
    check(client.call("/api/auth/password-reset/complete", {"token": token, "password": new})[0] >= 400,
          "reset link works only once")
    check(login(Client(), email)[0] >= 400, "old password stops working after reset")
    check(login(client, email, new)[0] == 200, "new password works")
    check(client.call("/api/users/me/delete", {"password": "wrong-password-123"})[0] >= 400,
          "deleting needs the right password")
    status, body, _ = client.call("/api/users/me/delete", {"password": new})
    check(status < 300, "account deletion", f"{status} {body}")
    check(client.call("/api/users/me")[0] in (401, 403), "session ends after deletion")
    check(login(Client(), email, new)[0] >= 400, "deleted account cannot sign in")


def pairs_of(lines):
    return dict(line.split(" = ", 1) for line in lines or [])


def lessons(admin, learner):
    courses = learner.call("/api/curriculum/courses?language=en")[1]
    found = []
    for course in courses:
        detail = learner.call(f"/api/curriculum/courses/{course['slug']}?language=en")[1]
        found += [(course["cefrCode"], lesson) for unit in detail["units"] for lesson in unit["lessons"]]
    levels = {level: sum(1 for code, _ in found if code == level) for level in ["A0", "A1", "A2", "B1", "B2", "C1", "C2"]}
    print("lessons per level:", levels)
    total = 0
    for level, lesson in found:
        slug = lesson["slug"]
        source = admin.call(f"/api/admin/lessons/{lesson['id']}")[1]
        answers = {e["id"]: e for e in source["exercises"]}
        for language in ["en", "hi"]:
            status, view, _ = learner.call(f"/api/curriculum/lessons/{slug}?language={language}")
            if status != 200 or view["premiumLocked"]:
                check(False, f"{level} {slug} [{language}] opens", status)
                continue
            check(bool(view["sections"] and view["vocabulary"] and view["exercises"]),
                  f"{level} {slug} [{language}] has text, words and exercises")
            text = [view["title"], view["objective"]] + [s["body"] for s in view["sections"]]
            check(all(text), f"{level} {slug} [{language}] has no empty text")
            if language == "hi":
                for part in text:
                    check(bool(re.search("[\u0900-\u097F]", part)), f"{level} {slug} Hindi text is Hindi", part[:80])
            for exercise in view["exercises"]:
                source_exercise = answers[exercise["id"]]
                kind = exercise["exerciseType"]
                if kind == "WORD_MATCHING":
                    pairs = pairs_of(source_exercise.get("pairsHi" if language == "hi" else "pairs")
                                     or source_exercise.get("pairs"))
                    right = json.dumps(pairs, ensure_ascii=False)
                    check(sorted(pairs.values()) == sorted(exercise["matchOptions"]),
                          f"{level} {slug} #{exercise['id']} [{language}] matching choices fit the answer",
                          f"{pairs} vs {exercise['matchOptions']}")
                else:
                    localized = source_exercise.get("answersHi" if language == "hi" else "answersEn")
                    right = (localized or source_exercise["answers"])[0]
                    if kind in ("SENTENCE_ORDERING", "SENTENCE_CONSTRUCTION"):
                        # Extra decoy words are intended; every word of the answer must be offered.
                        check(not Counter(right.split()) - Counter(exercise["options"]),
                              f"{level} {slug} #{exercise['id']} [{language}] words can build the answer",
                              f"{right!r} from {exercise['options']}")
                        right = json.dumps(right.split(), ensure_ascii=False)
                    elif exercise["options"]:
                        check(right in exercise["options"],
                              f"{level} {slug} #{exercise['id']} [{language}] answer is among the choices",
                              f"{right!r} not in {exercise['options']}")
                for answer, expected in [(right, True), ("zzzz qqqq", False)]:
                    status, result, _ = learner.call(f"/api/curriculum/exercises/{exercise['id']}/submit",
                                                     {"answer": answer, "language": language})
                    total += 1
                    check(status == 200 and result["correct"] == expected,
                          f"{level} {slug} #{exercise['id']} {kind} [{language}] marks {answer!r} as {expected}",
                          f"{status} {result}")
    print(f"lessons: {len(found)}, answers submitted: {total}")
    return [lesson["slug"] for _, lesson in found]


def screens(slugs, course_slugs):
    public = ["/", "/courses", "/pricing", "/privacy", "/terms", "/refunds", "/contact", "/login", "/register",
              "/forgot-password", "/no-such-page"]
    private = ["/dashboard", "/flashcards", "/voice", "/tutor", "/profile", "/admin"]
    private += [f"/courses/{s}" for s in course_slugs] + [f"/lessons/{s}" for s in slugs]
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        for language in ["en", "hi"]:
            context = browser.new_context(viewport={"width": 360, "height": 740}, ignore_https_errors=True)
            context.add_init_script(f"localStorage.setItem('czechpath-language','{language}')")
            page = context.new_page()
            errors = []
            page.on("pageerror", lambda error: errors.append(f"script error: {error}"))
            page.on("response", lambda r: r.status >= 500 and errors.append(f"HTTP {r.status} {r.url}"))

            page.on("console", lambda m: "Content Security Policy" in m.text and errors.append(m.text))

            def visit(path):
                errors.clear()
                page.goto(BASE + path)
                page.wait_for_load_state("networkidle")
                width = page.evaluate("document.documentElement.scrollWidth")
                check(width <= 360, f"[{language}] {path} fits a 360px phone", f"is {width}px")
                check(not errors, f"[{language}] {path} has no errors", errors[:3])
                check(page.locator("main").count() > 0 and len(page.locator("main").first.inner_text()) > 20,
                      f"[{language}] {path} shows content")
                unnamed = page.evaluate("""[...document.querySelectorAll('button,a,input,select,textarea')]
                    .filter(e => e.offsetParent && e.type !== 'hidden' && !(e.textContent||'').trim()
                      && !e.getAttribute('aria-label') && !e.getAttribute('aria-labelledby') && !e.labels?.length
                      && !e.querySelector('img[alt]:not([alt=""])')).map(e => e.outerHTML.slice(0,120))""")
                check(not unnamed, f"[{language}] {path} controls all have names", unnamed[:3])
                name = re.sub(r"\W+", "-", path).strip("-") or "home"
                if not path.startswith("/lessons/") or slugs.index(path[9:]) % 8 == 0:
                    page.screenshot(path=f"audit-screenshots/{language}-{name}.png", full_page=True)

            for path in public:
                visit(path)
            page.goto(BASE + "/login")
            page.fill("input[name=email]", ADMIN)
            page.fill("input[name=password]", PASSWORD)
            page.click("form button[type=submit]")
            page.wait_for_load_state("networkidle")
            page.wait_for_timeout(1000)
            for path in private:
                visit(path)
            context.close()
            time.sleep(61)  # the sign-in limit
        browser.close()


def rate_limit():
    statuses = [Client().call("/api/auth/login", {"email": "nobody@example.com", "password": "wrong-password-123"},
                              headers={"X-Forwarded-For": f"10.0.0.{n}"})[0] for n in range(14)]
    check(429 in statuses, "sign-in guessing is limited even with a forged address header", statuses)


def step(name, function, *args):
    print(f"--- {name}", flush=True)
    try:
        return function(*args)
    except Exception:
        traceback.print_exc()
        check(False, f"audit step '{name}' finished")


def main():
    admin = account(ADMIN)
    subprocess.run("$COMPOSE restart backend && $COMPOSE up -d --wait --wait-timeout 300", shell=True, check=True)
    check(login(admin, ADMIN)[0] == 200, "admin sign-in")
    check(admin.call("/api/admin/overview")[0] == 200, "the configured email becomes admin")
    time.sleep(61)
    learner = account(LEARNER)
    check(login(learner, LEARNER)[0] == 200, "learner sign-in")
    check(learner.call("/api/admin/overview")[0] == 403, "learner cannot use the admin API")
    status, view, _ = learner.call("/api/curriculum/lessons/numbers-and-time?language=en")
    check(status != 200 or (view["premiumLocked"] and not view["exercises"]), "premium lesson locked without access")
    status, body, _ = learner.call("/api/payments/checkout",
                                   {"region": "IN", "idempotencyKey": "audit-checkout-000001"})
    check(400 <= status < 500 or status == 503, "checkout refused while payments are off", f"{status} {body}")
    status, body, _ = learner.call("/api/tutor/chat", {"message": "Ahoj", "teachingLanguage": "en"})
    check(status != 200, "tutor gives no reply while no model is configured", f"{status} {body}")
    print("tutor off response:", status, body)
    step("access control", access_control)
    time.sleep(61)
    step("account flows", account_flows)
    me = learner.call("/api/users/me")[1]
    status, body, _ = admin.call(f"/api/admin/users/{me['id']}/access", {"lifetime": True}, method="PUT")
    check(status < 300, "admin grants lifetime access", f"{status} {body}")
    slugs = step("lessons and answers", lessons, admin, learner) or []
    courses = [c["slug"] for c in learner.call("/api/curriculum/courses?language=en")[1]]
    time.sleep(61)
    step("phone screens", screens, slugs, courses)
    step("rate limit", rate_limit)
    print(f"\nAUDIT: {len(passed)} checks passed, {len(findings)} findings")
    for finding in findings:
        print(" -", finding[:300])
    raise SystemExit(1 if findings else 0)


if __name__ == "__main__":
    main()
