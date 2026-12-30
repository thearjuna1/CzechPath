"""Checks your TEST payment keys by creating a real test order and checkout. No money moves.

Run from the repository root:  python3 tools/payments_check.py  [path to env file, default .env]
"""
import base64
import json
import sys
import urllib.error
import urllib.request


def settings(path):
    values = {}
    with open(path, encoding="utf-8") as file:
        for line in file:
            key, found, value = line.strip().partition("=")
            if found and not key.startswith("#"):
                values[key] = value.strip().strip('"').strip("'")
    return values


def post(url, auth, body):
    request = urllib.request.Request(url, json.dumps(body).encode(), {
        "Authorization": auth, "Content-Type": "application/json", "User-Agent": "CzechPath"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def razorpay(env):
    key, secret = env.get("RAZORPAY_KEY_ID", ""), env.get("RAZORPAY_KEY_SECRET", "")
    if not key or not secret:
        return "not configured"
    if not key.startswith("rzp_test_"):
        return "FAILED: this is not a test key (it should start with rzp_test_)"
    basic = "Basic " + base64.b64encode(f"{key}:{secret}".encode()).decode()
    order = post("https://api.razorpay.com/v1/orders", basic, {"amount": 100, "currency": "INR", "receipt": "check"})
    return f"OK, test order {order['id']}"


def dodo(env):
    key, product = env.get("DODO_PAYMENTS_API_KEY", ""), env.get("DODO_PAYMENTS_PRODUCT_ID", "")
    if not key or not product:
        return "not configured"
    base = env.get("DODO_PAYMENTS_BASE_URL") or "https://test.dodopayments.com"
    if base != "https://test.dodopayments.com":
        return "FAILED: DODO_PAYMENTS_BASE_URL is not the test address, so nothing was sent"
    session = post(base + "/checkouts", "Bearer " + key, {
        "product_cart": [{"product_id": product, "quantity": 1}],
        "customer": {"email": "check@example.com", "name": "Key check"}})
    return f"OK, test checkout {session['checkout_url']}"


def main():
    env = settings(sys.argv[1] if len(sys.argv) > 1 else ".env")
    failed = False
    for name, check in (("Razorpay", razorpay), ("Dodo Payments", dodo)):
        try:
            result = check(env)
        except urllib.error.HTTPError as error:
            result = f"FAILED: {error.code} {error.read().decode(errors='replace')[:300]}"
        except OSError as error:
            result = f"FAILED: {error}"
        failed |= result.startswith("FAILED")
        webhook = {"Razorpay": "RAZORPAY_WEBHOOK_SECRET", "Dodo Payments": "DODO_PAYMENTS_WEBHOOK_KEY"}[name]
        missing = "" if result == "not configured" or env.get(webhook) else f" (also set {webhook})"
        print(f"{name}: {result}{missing}")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
