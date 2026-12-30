"""Scores the tutor through the real API with a real local model, and prints every reply.

Needs a running backend with a mail server and the `mysql` client (MYSQL_HOST, MYSQL_PWD).
It registers one test account and marks it verified in that database, so point it at a test database only.
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080")
EMAIL, PASSWORD = "tutor-check@example.test", "Tutor-check-passw0rd!"

# (kind, teaching language, scenario, level, what the learner writes, expectation)
#   fix:  accepted corrections (the learner made a mistake)
#   keep: nothing to correct; the reply's Czech line or translation should mention one of these
#   ask:  a question about the language; every group needs at least one of its words in the reply
CASES = [
    ("fix", "en", "cafe", "A0", "Chci jeden mléko.", ["chci jedno mléko"]),
    ("fix", "en", "introductions", "A0", "Já jsi Priya.", ["já jsem priya", "jsem priya"]),
    ("fix", "en", "free", "A1", "Mám jeden kočka.", ["mám jednu kočku"]),
    ("fix", "hi", "directions", "A1", "Jdu do škola.", ["jdu do školy"]),
    ("fix", "hi", "social", "A1", "Oni má auto.", ["oni mají auto"]),
    ("fix", "en", "social", "A1", "Já rád káva.", ["mám rád kávu", "já mám rád kávu", "mám ráda kávu",
                                                   "já mám ráda kávu"]),
    ("fix", "en", "shopping", "A2", "Dobrý den, chci koupit dva chleba a jeden mléko.",
     ["dobrý den chci koupit dva chleby a jedno mléko", "dobrý den chci koupit dva chleba a jedno mléko"]),
    ("fix", "en", "social", "A2", "Včera já jít do kina.",
     ["včera jsem šel do kina", "včera jsem šla do kina", "včera jsem byl v kině", "včera jsem byla v kině"]),
    ("fix", "en", "free", "B1", "Bydlím v Praha už dva roky.", ["bydlím v praze už dva roky"]),
    ("fix", "en", "free", "B1", "Kdybych mám čas, půjdu s tebou.",
     ["kdybych měl čas šel bych s tebou", "kdybych měla čas šla bych s tebou",
      "když budu mít čas půjdu s tebou", "jestli budu mít čas půjdu s tebou"]),
    ("keep", "en", "cafe", "A0", "Dobrý den. Kávu, prosím.", ["káv", "mlék", "cukr", "coffee", "milk", "sugar"]),
    ("keep", "en", "introductions", "A0", "Ahoj, jsem Priya.", ["ahoj", "těší", "odkud", "jmen", "jsem", "hello"]),
    ("keep", "en", "introductions", "A1", "Jsem z Indie.", ["indi", "kde", "odkud", "india"]),
    ("keep", "hi", "directions", "A1", "Promiňte, kde je nádraží?",
     ["rovně", "vlevo", "vpravo", "nádraží", "tam", "ulic"]),
    ("keep", "en", "shopping", "A2", "Chtěl bych dvě piva.", ["piv", "beer", "korun", "ještě"]),
    ("keep", "en", "hotel", "A2", "Mám rezervaci na dvě noci.", ["jmén", "pas", "pokoj", "rezerv", "klíč"]),
    ("keep", "en", "university", "A2", "Včera jsem byl doma.", ["doma", "studi", "škol", "dnes", "home"]),
    ("keep", "en", "interview", "B1", "Pracoval jsem tři roky jako programátor.",
     ["program", "zkušen", "prác", "projekt"]),
    ("keep", "en", "workplace", "C1", "Obávám se, že ten termín nestihneme, pokud nám někdo nepomůže.",
     ["termín", "pomo", "úkol", "projekt", "kole"]),
    ("keep", "en", "free", "C2", "Rád bych si s vámi popovídal o české literatuře.",
     ["literat", "autor", "knih", "čet", "spisov"]),
    ("ask", "en", "free", "A0", "What does 'děkuji' mean?", [["thank"]]),
    ("ask", "en", "free", "A0", "How do I say 'water' in Czech?", [["voda", "vodu"]]),
    ("ask", "hi", "free", "A0", "दरवाज़े को चेक भाषा में क्या कहते हैं?", [["dveř"]]),
    ("ask", "hi", "free", "A1", "'nádraží' का क्या मतलब है?", [["स्टेशन"]]),
    ("ask", "en", "free", "B1", "When do I use 'ty' and when 'vy'?", [["formal", "polite"], ["friend", "informal"]]),
    ("ask", "en", "free", "B2", "What is the difference between 'jít' and 'chodit'?",
     [["once", "one-time", "single", "right now", "specific"], ["regular", "repeat", "habit", "often"]]),
]

MAX_WORDS = {"A0": 6, "A1": 10, "A2": 14, "B1": 22}
# Share of cases that must pass before a model is acceptable.
NEEDED = {"complete": 1.0, "grammar": 0.9, "no false correction": 0.9, "answers": 0.9,
          "level": 1.0, "hindi": 1.0, "relevance": 0.85}


def plain(text):
    return " ".join(re.sub(r"[^\w\s]", " ", text.lower()).split())


def devanagari(text):
    return any("\u0900" <= character <= "\u097f" for character in text)


def score(case, content):
    """Returns {measure: passed} for one reply."""
    kind, teaching, _, level, _, expected = case
    lines = content.split("\n")
    corrected = lines[0] in ("Correction:", "सुधार:")
    spoken = [index for index, line in enumerate(lines) if line.startswith("CZ: ")]
    line, translation = "", ""
    if spoken:
        line = lines[spoken[-1]][4:].strip()
        translation = " ".join(lines[spoken[-1] + 1:]).strip()
    result = {"complete": bool(line and translation) and line[-1] in ".?!…\"“"}
    if level in MAX_WORDS:
        result["level"] = all(len(part.split()) <= MAX_WORDS[level] for part in re.split(r"[.!?…]+", line))
    if teaching == "hi":
        explanation_ok = not corrected or (len(lines) > 2 and devanagari(lines[2]))
        result["hindi"] = devanagari(translation) and explanation_ok
    if kind == "fix":
        result["grammar"] = corrected and plain(lines[1][4:]) in [plain(item) for item in expected]
    elif kind == "keep":
        result["no false correction"] = not corrected
        result["relevance"] = any(word in (line + " " + translation).lower() for word in expected)
    else:
        result["answers"] = all(any(word in content.lower() for word in group) for group in expected)
    return result


def sql(statement):
    command = ["mysql", "--default-character-set=utf8mb4", "-u", os.environ.get("MYSQL_USER", "root"),
               "-h", os.environ.get("MYSQL_HOST", "127.0.0.1"), "czechpath", "-e", statement]
    subprocess.run(command, check=True)


def main():
    cookies = {}

    def send(path, data=None, headers=None):
        headers = dict(headers or {})
        headers["Cookie"] = "; ".join(f"{name}={value}" for name, value in cookies.items())
        try:
            response = urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers), timeout=900)
        except urllib.error.HTTPError as error:
            raise RuntimeError(f"{path}: {error.code} {error.read().decode(errors='replace')[:200]}") from error
        with response:
            for header in response.headers.get_all("Set-Cookie") or []:
                name, _, value = header.split(";")[0].partition("=")
                cookies[name] = value
            return json.load(response)

    def call(path, body=None):
        if body is None:
            return send(path)
        token = send("/api/auth/csrf")["token"]
        headers = {"Content-Type": "application/json", "X-XSRF-TOKEN": token}
        return send(path, json.dumps(body).encode(), headers)

    call("/api/auth/register", {"displayName": "Tutor Check", "email": EMAIL, "password": PASSWORD})
    sql(f"UPDATE users SET email_verified=1 WHERE email='{EMAIL}'")
    call("/api/auth/login", {"email": EMAIL, "password": PASSWORD})
    passed = {name: [0, 0] for name in NEEDED}
    times = []
    for number, case in enumerate(CASES, 1):
        kind, teaching, scenario, level, message, _ = case
        body = {"message": message, "teachingLanguage": teaching, "scenario": scenario, "level": level,
                "targetLanguage": "cs"}
        for attempt in range(6):
            started = time.time()
            try:
                content = call("/api/tutor/chat", body)["assistantMessage"]["content"]
            except Exception as error:  # noqa: BLE001 - report every case
                content = f"FAILED: {error}"
                if " 429 " in content:
                    time.sleep(30)
                    continue
            break
        took = time.time() - started
        times.append(took)
        result = score(case, content)
        for name, ok in result.items():
            passed[name][0] += bool(ok)
            passed[name][1] += 1
        wrong = [name for name, ok in result.items() if not ok]
        print(f"\n=== {number} {kind} {level} {scenario} [{teaching}] {took:.0f}s "
              f"{'PASS' if not wrong else 'FAIL: ' + ', '.join(wrong)}\nLearner: {message}\n{content}", flush=True)

    model = os.environ.get("CZECHPATH_TUTOR_MODEL", "model")
    report = [f"## {model}", "", "| Measure | Passed | Needed |", "|---|---|---|"]
    acceptable = True
    for name, needed in NEEDED.items():
        ok, total = passed[name]
        acceptable &= total > 0 and ok / total >= needed
        report.append(f"| {name} | {ok}/{total} | {needed:.0%} |")
    times.sort()
    report += ["", f"Reply time: median {times[len(times) // 2]:.0f}s, slowest {times[-1]:.0f}s",
               "", f"Result: {'ACCEPTABLE' if acceptable else 'NOT ACCEPTABLE'}"]
    print("\n" + "\n".join(report))
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write("\n".join(report) + "\n")
    sys.exit(0 if acceptable else 1)


if __name__ == "__main__":
    main()
