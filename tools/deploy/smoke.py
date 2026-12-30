"""Uses a deployed stack on https://localhost the way a new learner would (CI only: needs Mailpit).

With --existing it signs in to the account made by an earlier run, to prove the data is still there.
"""
import json
import re
import ssl
import sys
import time
import urllib.error
import urllib.request

BASE = "https://localhost"
EMAIL, PASSWORD = "smoke@example.com", "Smoke-check-passw0rd!"
context = ssl._create_unverified_context()  # Caddy signs "localhost" with its own certificate.
cookies = {}


def send(path, data=None, headers=None, raw=False):
    headers = dict(headers or {})
    headers["Cookie"] = "; ".join(f"{name}={value}" for name, value in cookies.items())
    with urllib.request.urlopen(urllib.request.Request(BASE + path, data, headers), context=context, timeout=60) as response:
        for header in response.headers.get_all("Set-Cookie") or []:
            name, _, value = header.split(";")[0].partition("=")
            cookies[name] = value
        body = response.read()
        return body.decode() if raw else json.loads(body or "null")


def post(path, body):
    token = send("/api/auth/csrf")["token"]
    try:
        return send(path, json.dumps(body).encode(), {"Content-Type": "application/json", "X-XSRF-TOKEN": token})
    except urllib.error.HTTPError as error:
        print(f"{path} -> {error.code} {error.read()[:200]}; cookies held: {sorted(cookies)}; "
              f"token matches cookie: {cookies.get('XSRF-TOKEN') == token}")
        raise


def mail(path):
    with urllib.request.urlopen("http://127.0.0.1:8025/api/v1/" + path, timeout=30) as response:
        return json.load(response)


def main():
    for attempt in range(60):
        try:
            send("/api/public/health")
            break
        except (OSError, urllib.error.HTTPError):
            time.sleep(3)
    for path in ("/", "/privacy", "/lessons/hello-and-polite-words"):
        assert '<div id="root">' in send(path, raw=True), path
    assert send("/api/public/site")["operatorName"] == "CI"
    assert {course["cefrCode"] for course in send("/api/curriculum/courses?language=en")} >= {"A0", "C2"}
    if "--existing" not in sys.argv:
        post("/api/auth/register", {"displayName": "Smoke", "email": EMAIL, "password": PASSWORD})
        for attempt in range(30):
            messages = mail("messages")["messages"]
            if messages:
                break
            time.sleep(2)
        text = mail("message/" + messages[0]["ID"])["Text"]
        token = re.search(r"https://localhost/verify-email\?token=(\S+)", text).group(1)
        post("/api/auth/verify-email", {"token": token})
    post("/api/auth/login", {"email": EMAIL, "password": PASSWORD})
    assert send("/api/users/me")["email"] == EMAIL
    assert send("/api/curriculum/lessons/hello-and-polite-words?language=en")["exercises"]
    print("Deployment check passed.")


if __name__ == "__main__":
    main()
