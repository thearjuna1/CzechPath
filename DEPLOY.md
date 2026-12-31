# Deploying CzechPath

One Linux server running Docker. Caddy gets the HTTPS certificate, and MySQL (and optionally the AI model) run beside the app. CI builds and starts this exact setup on every push.

## 1. What you need

- A server with Docker and the Compose plugin. 2 CPU cores and 4 GB of RAM run the site; with the AI tutor, use at least 4 cores and 12 GB.
- A domain whose DNS A record points at the server, with ports 80 and 443 open. Open no other ports except your own SSH.
- An SMTP account for sign-up and password emails.

## 2. Configure

```sh
git clone https://github.com/thearjuna1/CzechPath.git && cd CzechPath
cp deploy/.env.example deploy/.env
chmod 600 deploy/.env
nano deploy/.env   # domain, two database passwords, SMTP, admin email, operator name and contact
```

`openssl rand -hex 24` makes a good password.

## 3. Start

```sh
alias cp-compose='docker compose --env-file deploy/.env -f docker-compose.production.yml -f docker-compose.selfhost.yml'
cp-compose up -d --build --wait
```

**Launch with the AI tutor off:** leave `CZECHPATH_TUTOR_MODEL` empty. The tutor page then says it is switched off and the send button is disabled. Three local models were tested and none was accurate enough for learners ([docs/tutor-evaluation.md](docs/tutor-evaluation.md)).

To try a model privately (not for learners), set `CZECHPATH_TUTOR_MODEL` in `deploy/.env`, then:

```sh
cp-compose --profile tutor up -d --build
```

The first start downloads the model (several GB). `cp-compose logs -f ollama-model` shows progress.

**Launch free:** set `CZECHPATH_ALL_LESSONS_FREE=true` and leave payments off. Every signed-in learner gets every lesson. When you start charging, set it to `false`, set up payments (section 5) and run `cp-compose up -d`. Learners keep their progress, but lessons outside the free preview lock until they buy.

## 4. Become the administrator

1. Set `CZECHPATH_ADMIN_EMAIL` to your address.
2. Register that address on the site and open the verification email.
3. `cp-compose restart backend`, sign in again, open `/admin`.

## 5. Payments

Keep `CZECHPATH_PAYMENTS_ALLOW_LIVE=false` until step 4 below is done.

1. Put your **test** keys in `deploy/.env`, set `CZECHPATH_PAYMENTS_ENABLED=true`, and check them: `python3 tools/payments_check.py deploy/.env`.
2. Add webhooks in each dashboard, and copy each signing secret into `deploy/.env`:
   - Razorpay (Test mode): `https://YOUR-DOMAIN/api/payments/webhooks/razorpay`, events `payment.captured` and `refund.processed`. Keep automatic payment capture on.
   - Dodo (Test mode): `https://YOUR-DOMAIN/api/payments/webhooks/dodo`, events `payment.succeeded` and `refund.succeeded`. Create a one-time product priced to match the site and set its id as `DODO_PAYMENTS_PRODUCT_ID`.
3. `cp-compose up -d` to apply.
4. With each provider: buy with a test card, confirm the account unlocks, refund it from the dashboard, confirm access is removed.
5. To go live: use live keys and live webhooks, set `DODO_PAYMENTS_BASE_URL=https://live.dodopayments.com` and `CZECHPATH_PAYMENTS_ALLOW_LIVE=true`. Providers require published terms, privacy, refund and contact pages: set `CZECHPATH_OPERATOR_NAME`, `CZECHPATH_CONTACT_EMAIL` and `CZECHPATH_REFUND_DAYS`, then read those pages and have them checked for your country. They are a starting point, not legal advice.

## 6. Backups

```sh
sh tools/deploy/backup.sh ~/czechpath-backups/$(date +%F)
sh tools/deploy/restore.sh ~/czechpath-backups/2026-12-31   # overwrites current data
```

Run the backup daily (cron), and copy it to another machine. Keep a copy of `deploy/.env` somewhere safe too.

## 7. Update

```sh
sh tools/deploy/backup.sh ~/czechpath-backups/before-update
git pull
cp-compose up -d --build --wait      # add --profile tutor if you use the tutor
```

Database migrations run on startup. They cannot be rolled back, so to go back, check out the old version and restore the backup.

## Managed database instead

Set `DB_URL` (with `sslMode=VERIFY_IDENTITY`), `DB_USERNAME`, `DB_PASSWORD` and `DB_TRUSTSTORE_PASSWORD`, put the provider's CA in `deploy/mysql-truststore.p12`:

```sh
keytool -importcert -alias db-ca -file ca.pem -keystore deploy/mysql-truststore.p12 -storetype PKCS12
docker compose --env-file deploy/.env -f docker-compose.production.yml -f docker-compose.managed-db.yml up -d --build
```
