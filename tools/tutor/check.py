"""Talks to the tutor through the real API with a real local model and prints every reply.

Needs a running backend, the `mysql` client (MYSQL_HOST, MYSQL_PWD) and the `bcrypt` package.
It creates one verified test account in that database, so point it at a test database only.
"""
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request

import bcrypt

BASE = os.environ.get("BASE_URL", "http://127.0.0.1:8080")
EMAIL, PASSWORD = "tutor-check@example.test", "Tutor-check-passw0rd!"

CASES = [
    # teaching language, scenario, level, what the learner writes
    ("en", "cafe", "A0", "Dobrý den. Káva, prosím."),
    ("en", "introductions", "A1", "Ahoj, já jsem Priya. Jsem z Indie."),
    ("en", "shopping", "A2", "Dobrý den, chci koupit dva chleba a jeden mléko."),
    ("hi", "directions", "A1", "Promiňte, kde je nádraží?"),
    ("en", "interview", "B1", "Pracoval jsem tři roky jako programátor a rád bych se dál rozvíjel."),
    ("en", "free", "B2", "What is the difference between 'jít' and 'chodit'?"),
]


def sql(statement):
    command = ["mysql", "--default-character-set=utf8mb4", "-u", os.environ.get("MYSQL_USER", "root"),
               "-h", os.environ.get("MYSQL_HOST", "127.0.0.1"), "czechpath", "-e", statement]
    subprocess.run(command, check=True)


def main():
    digest = bcrypt.hashpw(PASSWORD.encode(), bcrypt.gensalt(12, prefix=b"2a")).decode()
    sql("INSERT INTO users (email,password_hash,display_name,email_verified,enabled,created_at,updated_at) "
        f"VALUES ('{EMAIL}','{digest}','Tutor Check',1,1,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))")
    cookies = {}

    def send(path, data=None, headers=None):
        headers = dict(headers or {})
        headers["Cookie"] = "; ".join(f"{name}={value}" for name, value in cookies.items())
        try:
            response = urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers), timeout=600)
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

    call("/api/auth/login", {"email": EMAIL, "password": PASSWORD})
    failures = 0
    for teaching, scenario, level, message in CASES:
        started = time.time()
        try:
            reply = call("/api/tutor/chat", {"message": message, "teachingLanguage": teaching,
                                             "scenario": scenario, "level": level, "targetLanguage": "cs"})
            content = reply["assistantMessage"]["content"]
        except Exception as error:  # noqa: BLE001 - report every case
            content, failures = f"FAILED: {error}", failures + 1
        if "CZ:" not in content:
            print("(no CZ: line)")
        print(f"\n=== {level} {scenario} [{teaching}] {time.time() - started:.0f}s\nLearner: {message}\n{content}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
