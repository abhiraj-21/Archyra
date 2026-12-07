# Archyra backend

Spring Boot 4 / Java 25 API that analyses a GitHub repository, builds its code graph in Neo4j and serves it to the
frontend. This file covers running it, configuring it and the security set-up. Design notes for contributors are in
`CLAUDE.md`; the security design is in `spec/security/spec.md`, the usage limits in `spec/usage/spec-usage.md` and Ask AI in
`spec/ask-ai-backend/spec.md`.

## Running locally

1. Java 25, Docker (for PostgreSQL, Neo4j and the tests) and a C compiler (for the Tree-sitter libraries).
2. `./scripts/build-native.sh` once. It builds the parser libraries into `native/`.
3. Start PostgreSQL and Neo4j, for example
   `docker run -d -p 7687:7687 -e NEO4J_AUTH=neo4j/<password> neo4j:5.26-community` and a PostgreSQL 17 **with pgvector** and a database called
   `archyra`, for example `docker run -d -p 5432:5432 -e POSTGRES_PASSWORD=<password> -e POSTGRES_DB=archyra pgvector/pgvector:pg17`.
   A plain `postgres` image stops the application at startup with a message saying so (Ask AI stores embeddings in a `vector` column).
   An existing database keeps its data when you switch to the pgvector image of the same major version.
4. `./scripts/fetch-embedding-model.sh` once (about 90 MB). It downloads the local embedding model into `models/` (git-ignored); without it the
   application downloads the same files on first start, and fails with a message that names this script if it cannot.
5. Copy `.env.example` to `.env` and fill in the required values (below). `.env` is git-ignored.
6. `./mvnw spring-boot:run` from `backend/` (it reads `.env`, `native/` and `models/` from the working directory). The API is on port 8080.

For email in development run a local SMTP sink, e.g. `docker run -d -p 1025:1025 -p 8025:8025 mailhog/mailhog`, set
`SMTP_HOST=localhost SMTP_PORT=1025 SMTP_AUTH=false SMTP_STARTTLS=false`, and read the mails at http://localhost:8025.

## Configuration

Everything is in `src/main/resources/application.properties`; secrets come from environment variables or `.env`.

| Variable | Required | Meaning |
| --- | --- | --- |
| `DB_USERNAME`, `DB_PASSWORD` | yes | PostgreSQL login (the URL is `jdbc:postgresql://localhost:5432/archyra`) |
| `NEO4J_PASSWORD` | yes | Neo4j password. Optional: `NEO4J_URI`, `NEO4J_USERNAME` |
| `JWT_SECRET` | yes | Signs access tokens. Base64 of at least 32 random bytes: `openssl rand -base64 32`. Startup fails if shorter |
| `JWT_ISSUER` | no | Token issuer, default `archyra` |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | yes | Google login |
| `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` | yes | GitHub login |
| `FRONTEND_BASE_URL` | no | The SPA, default `http://localhost:5173`. Used for email links and the login redirects, never taken from a request |
| `CORS_ALLOWED_ORIGINS` | no | Comma-separated exact origins, default `http://localhost:5173`. `*` is refused |
| `COOKIE_SECURE` | no | `true` by default. Set `false` only for local development over plain HTTP; startup refuses it when the `prod` profile is active |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS`, `MAIL_FROM` | no | Outgoing mail. Defaults point at `localhost:587` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | no | Creates the first administrator at startup if none exists. Remove `ADMIN_PASSWORD` afterwards |
| `NATIVE_LIB_DIR` | no | Where the Tree-sitter libraries are (default `native`) |
| `ANALYSIS_LIMIT` | yes | Lifetime allowance of repository analyses for FREE users (PREMIUM is never capped). Startup fails if missing or negative |
| `USAGE_LEDGER_SECRET` | yes | HMAC key of the usage ledger: when an account is deleted only keyed hashes of its email and linked identities are kept, with the counts used, so deleting and registering again does not reset the free analysis allowance. At least 32 bytes of random text (`openssl rand -base64 48`); startup fails if missing or weak. Keep it stable (changing it makes existing entries unmatchable) and never commit it |
| `AI_KEY_ENCRYPTION_SECRET` | yes | Master secret of the users' own LLM API keys (AES-256-GCM at rest): base64 of exactly 32 random bytes, `openssl rand -base64 32`. Startup fails if missing, not base64, not 32 bytes or obviously weak. Keep it stable (see *Ask AI* → Key encryption for rotation) and never commit it. **No LLM key is configured on the server**: every user brings their own |
| `AI_KEY_ENCRYPTION_KEY_VERSION` | no | The version of `AI_KEY_ENCRYPTION_SECRET` stored with every key it encrypts, default `1`; raise it when you rotate the secret |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` | no | Razorpay API keys (test or live). Without both, billing is off: the app starts, and billing endpoints other than the plans and the status answer `503 BILLING_UNAVAILABLE` (see *Payments*) |
| `RAZORPAY_WEBHOOK_SECRET` | no | The secret of the Razorpay webhook; without it the webhook refuses every delivery |
| `RAZORPAY_PLAN_MONTHLY`, `RAZORPAY_PLAN_YEARLY` | no | Ids of the Razorpay Plans for auto-renew; without them only one-time payments are offered |
| `BILLING_ZONE` | no | IANA zone of billing periods (calendar months and years) and of the dates in billing emails, default `Asia/Kolkata`. An unknown zone fails startup |
| `EMBEDDING_CACHE_DIR`, `EMBEDDING_MODEL_URI`, `EMBEDDING_TOKENIZER_URI` | no | Where the embedding model is cached (default `models`) and where it comes from |

Fixed behaviour you can tune in `application.properties`: access token 15 min, refresh token 7 days, verification link
24 h, reset link 30 min, 5 failed logins lock an account for 15 min, rate limits (`app.security.rate-limit.*`).

### Provider set-up

Register an OAuth application with each provider and add the redirect URI for the origin the **browser** uses (`{ORIGIN}/login/oauth2/code/{google|github}`). Spring builds it from the request's host, so behind the Vite dev proxy it is the frontend's origin:

| Provider | Where | Redirect URI in local development (through `http://localhost:5173`) |
| --- | --- | --- |
| Google | Google Cloud console → APIs & Services → Credentials → OAuth client of type "Web application" → **Authorized redirect URIs** (any number; "Authorized JavaScript origins" is not needed for this server-side flow) | `http://localhost:5173/login/oauth2/code/google` (keep `http://localhost:8080/login/oauth2/code/google` next to it if you also call the API directly) |
| GitHub | Settings → Developer settings → OAuth Apps → your app → **Authorization callback URL** (a **single** field) | `http://localhost:5173/login/oauth2/code/github` |

- **A GitHub OAuth App holds one callback URL.** It cannot hold both the `:5173` and the `:8080` one. Pointing it at `:5173` stops direct `:8080` sign-in with that app; if both origins are ever needed, register a second OAuth App and keep its own `GITHUB_CLIENT_ID`/`GITHUB_CLIENT_SECRET` in `backend/.env`.
- Always browse via `http://localhost:5173`, not `127.0.0.1` (a different origin gives a different redirect URI and a mismatch).
- `redirect_uri_mismatch` means the provider's list does not contain the exact value the app sent. Check it with `curl -s -o /dev/null -D - http://localhost:5173/oauth2/authorization/github | grep -i ^location` (the `redirect_uri` query parameter is the value to register). Google changes can take a few minutes to apply, and a consent screen in *Testing* mode only admits the listed test users.
- In production use the public API origin, e.g. `https://app.example.com/login/oauth2/code/google`.

Google needs the `openid profile email` scopes and
GitHub `read:user user:email`; they are already configured. Only a **verified** provider email is trusted.

## Ask AI

Repository-aware chat (V1). After an analysis completes, its code is cut into chunks (captured while the clone still exists), embedded
**locally** (an ONNX MiniLM model inside the JVM, no key, no rate limit) and stored in PostgreSQL with pgvector. A question is answered by
hybrid retrieval (names looked up in the graph, nearest vectors, one hop of graph neighbours) and a chat model, which cites numbered
context items that the server maps back to verified graph nodes. Test code is not indexed. Analyses made before this feature are not
indexed either: re-analyze them.

**Bring your own key.** The server holds **no** LLM key and spends nothing on questions: each user pastes an API key for the provider they
choose (the Ask AI tab or Settings → AI provider key), and their questions go to that provider with their key and use their own quota. No
question is ever retried on another provider, and nothing is shared between users (one user's rate limit or refused key never affects
another). Indexing, retrieval and embeddings are local and need no key. Without a key, chat answers `409 AI_KEY_REQUIRED` and nothing is sent.

| Provider (id) | Where a user gets a key | Default model | How the key is checked | Notes |
| --- | --- | --- | --- | --- |
| Anthropic (`anthropic`) | https://platform.claude.com/docs/en/get-api-key | `claude-haiku-5-5` | `GET /v1/models` | Messages API (`x-api-key`, `anthropic-version: 2026-10-21`), low effort, no sampling parameters. Paid |
| Cohere (`cohere`) | https://dashboard.cohere.com/api-keys | `command-a-plus-05-2026` | one-line completion | OpenAI-compatibility endpoint. Trial keys are non-commercial use only |
| Gemini (`gemini`) | https://aistudio.google.com/apikey | `gemini-3.6-flash` | `GET /v1beta/models` | Dedicated SDK adapter. Free tier; free-tier prompts may be used by Google |
| Gonka (`gonka`) | https://gonkabroker.com | `zai-org/GLM-5.3-Flash` | one-line completion | The key needs SMS verification with a real phone number |
| Groq (`groq`) | https://console.groq.com/keys | `openai/gpt-oss-120b` | `GET /models` | Free plan; small context budget (its per-minute token limit) |
| Kilo (`kilo`) | https://app.kilo.ai | `kilo-auto/free` | one-line completion | Its free router may use providers that log prompts |
| LLM7 (`llm7`) | https://token.llm7.io | `mistral-Nemo-Instruct-2407` | one-line completion | Small daily allowance; no privacy statement found |
| NVIDIA NIM (`nvidia-nim`) | https://build.nvidia.com | `openai/gpt-oss-20b` | one-line completion | For prototyping; NVIDIA logs what is sent to hosted endpoints |
| OpenAI (`openai`) | https://platform.openai.com/api-keys | `gpt-6-luna` | `GET /models` | Chat completions with `max_completion_tokens`, no temperature, `reasoning_effort=none`. Paid |
| OpenRouter (`openrouter`) | https://openrouter.ai/keys | `google/gemma-4-31b-it:free` | `GET /key` | Default is a free model; a user who types a paid model pays for it with their credits |
| Z AI (`zai`) | https://z.ai/manage-apikey/apikey-list | `glm-4.7-flash` | one-line completion | Free GLM Flash, one request at a time; thinking switched off |

**Not offered:** Cloudflare Workers AI (its base URL needs the account id, not just a key) and OVHcloud AI Endpoints (anonymous, no key).
A user may type another model (Advanced); it must match `[A-Za-z0-9][A-Za-z0-9._:/@+-]{0,99}`. Base URLs come only from `application.properties`,
never from a user. Model ids change often: change the block in `application.properties`, never Java code. **Adding a provider** that speaks the
OpenAI protocol is one block `archyra.ai.providers.<id>.*` (`display-name`, `base-url`, `model`, `max-context-tokens`, `key-url` (https),
`free-tier-note`, and `validation=completion` when its model list is public); `enabled=false` hides one. Startup refuses a broken block with a
message naming the setting.

**Saving a key** (`PUT /api/v1/ai/key`) makes one cheap real call to the provider (above) before anything is stored: a refused key is
`400 INVALID_API_KEY`, a refused model `400 INVALID_MODEL`, no answer `502 PROVIDER_UNREACHABLE`, and nothing is saved in any of them. Saving and
testing (`POST /ai/key/test`) are limited to 5 a minute per user **and** per IP, so the server cannot be used to try stolen keys. A key is never
returned by any API (only the provider, its last four characters, the model, the status and times), never logged, and administrators see only
counts per provider (`GET /api/v1/admin/ai/providers`). Deleting an account deletes the key.

**When the provider says no** (never retried elsewhere): a refused key (401/403) marks the key `INVALID` and answers `409 AI_KEY_REJECTED` until
the user saves a new one; a rate limit is `429 PROVIDER_RATE_LIMITED` with the provider's `Retry-After`; an account out of credit or quota (402, or
a 429 with a quota code) is `402 PROVIDER_QUOTA_EXHAUSTED`; a timeout, a 5xx or an unknown model is `502 PROVIDER_UNAVAILABLE`.

**Key encryption.** AES-256-GCM with a random 12-byte IV per key and the user id and provider id as authenticated data (a copied ciphertext does
not open for another user). The master secret is `AI_KEY_ENCRYPTION_SECRET`. To rotate it: set `archyra.ai.keys.retired-secrets.<old version>`
(e.g. `ARCHYRA_AI_KEYS_RETIREDSECRETS_1`) to the old secret, put a new one in `AI_KEY_ENCRYPTION_SECRET` and raise `AI_KEY_ENCRYPTION_KEY_VERSION`;
each key is re-encrypted with the new secret the next time it is used. Losing the secret makes every stored key unreadable: users see
"Your API key was rejected" and paste it again.

**Limits.** Ask AI has **no allowance** on any plan; everyone gets 10 questions per minute (`app.security.rate-limit.ai-chat-per-user-per-minute`).
A question that nothing in the repository relates to ("write me a poem") is stopped before it reaches the provider: `422 QUESTION_NOT_ANSWERABLE`,
nothing sent or stored (it still takes a token of the per-minute limit). `archyra.ai.retrieval.min-similarity` decides what "related" means and was
calibrated with the real embedding model (numbers in `Architecture.md`): re-measure it if you change the model. "What is this project about?" is
answered from the project's README and manifests (captured at analysis time) and a few facts about its languages, modules and classes. Tuning keys
(`archyra.ai.*`) are in `application.properties`.

**Running at no cost.** On a home server the only AI setting is `AI_KEY_ENCRYPTION_SECRET`: embeddings run in the JVM and every question is paid
for by the asking user's own provider account (many providers above have a free tier).

**Privacy.** Questions and code excerpts are sent to the provider the user chose, under that user's key and the provider's terms; some free tiers
log prompts or use them to improve their products (the notes above; the UI shows them). Archyra only clones public GitHub repositories. Nothing
sent or received is ever written to the logs, and API keys never are.

**Embedding model.** `scripts/fetch-embedding-model.sh` downloads `all-MiniLM-L6-v2` (384 dimensions). Its size is fixed by the
`code_chunks.embedding` column: startup fails if a configured model differs. (The `spring-ai-transformers` jar contains only a 133-byte
pointer instead of the model, so the download is always needed.)

### Deployment notes

- **Same site.** The refresh cookie is `SameSite=Strict`, so the SPA and the API must share a registrable domain
  (`localhost:5173` + `localhost:8080`, or `app.example.com` + `api.example.com`). On different sites the cookie
  strategy has to be redesigned; do not just loosen the cookie.
- **HTTPS.** Run production over HTTPS with `COOKIE_SECURE=true` and `FRONTEND_BASE_URL=https://...`.
- **Behind a reverse proxy** keep `server.forward-headers-strategy=native`. Do not switch it to `framework`: in Spring 7 that
  lets any client choose its own IP address and escape the rate limits. Proxies outside the private ranges must be listed
  in `server.tomcat.remoteip.internal-proxies`.
- **Rate limits are per instance** (in memory). Before running several instances move them to a shared store (Redis).
- **Schema.** Tables are created by Hibernate (`spring.jpa.hibernate.ddl-auto=update`). That is fine for development and
  must not be used in production; add migrations (Flyway) first.
- **pgvector.** The database needs the `vector` extension. The application runs `CREATE EXTENSION IF NOT EXISTS vector` at startup, which needs
  a role allowed to do that (the database owner on most managed services), or run it once as a superuser.
- **Embedding model files** must be present on the server (`models/` or the `EMBEDDING_*` settings) and the JVM needs about 300 MB for it.
- **Pre-accounts data.** On startup, analyses created before accounts existed (no owner) are deleted with their graphs.

## Deleting an account and the usage ledger

A signed-in user can delete their account from Settings (`POST /api/v1/users/me/delete` with the password, or `delete-request` then `delete-confirm` with an emailed link for accounts that only use Google or GitHub). Everything the person owns is removed: the account, sessions, linked sign-in methods, the encrypted AI provider key, every analysis with its graph, Ask AI index and conversations. (Ask AI questions are not counted, so the ledger keeps analyses only; old Ask AI rows from before "bring your own key" restore nothing.)

**What stays.** So that deleting and registering again does not reset the free analysis allowance, the number of analyses already used is kept in a **usage ledger** (`usage_ledger`), indefinitely, for abuse prevention, together with **the link of each repository that still holds a credit** (`usage_ledger_repository`: only the canonical repository URL and when it was analysed; no code, graph, chunks, answers, conversations, email or user id). Both are stored under **keyed hashes** (HMAC-SHA256) of the normalised email and of each linked Google/GitHub identity and cannot be matched to a person without `USAGE_LEDGER_SECRET`. When the same email (a `+tag` variant, or for Gmail also a dotted variant) or the same Google/GitHub identity returns, whether by registering, signing in for the first time or linking the identity to another account, the counts are restored (counts only go up) and the repositories come back as **"Not analysed" entries**, silently: the person can *Analyse* one (it uses the credit already spent and charges nothing more) or *Delete* it (a free user gets that credit back). A returning user is always on the FREE plan: Premium is not carried over. Deleting an account **overwrites** what its keys remember with its current state (so deleting an entry first and the account later leaves the lower count and the matching entries). Ledger rows written before the entries existed restore counts only. This is disclosed in the delete dialog and in the emails of the deletion.

**Upgrading a database.** Hibernate's `ddl-auto=update` creates the new `usage_ledger_repository` table but never relaxes the `CHECK` it created on `analyses.status`; the application widens it at startup (`AnalysisSchemaUpgrade`, idempotent) so the new `NOT_ANALYZED` status can be stored.

Keep `USAGE_LEDGER_SECRET` stable and secret: changing it makes existing ledger entries unmatchable, and losing the database together with the secret would let someone test guessed emails against it. The ledger has no admin UI.

## Payments (Premium through Razorpay)

Spec: `spec/razorpay-premium/spec.md`. A signed-in user buys Premium on `/upgrade`: **700 INR a month or 7000 INR a year** (inclusive of
taxes; `archyra.billing.prices.*`, the client never sends an amount), as a **one-time payment** (a Razorpay Order: one period, renewed by
hand) or **auto-renew** (a Razorpay Subscription on a Plan). Razorpay's Standard Checkout shows the payment methods enabled on the account
(cards, UPI, netbanking, wallets). A paid period moves `users.plan_expires_at` to `max(now, current end)` plus one calendar month or year in
`BILLING_ZONE` (default `Asia/Kolkata`), so renewing early never loses days.

- **Confirmation.** The signed webhook (`POST /api/v1/billing/webhook`) is the source of truth; the checkout's verify call does the same
  idempotent work, and whichever comes first extends Premium, exactly once per payment.
- **The end of Premium.** Three days before the end, a user who will not auto-renew gets a reminder email (and the app shows a banner and a
  dialog after sign-in). At the end they are FREE (as before) and get an "expired" email with the deletion date. **Three days after the end**,
  if they did not renew, only their **5 most recently used repositories** are kept (used = created, completed, re-analysed, asked about in
  Ask AI, opened); the rest, and every failed analysis, are deleted with their graphs and conversations. No credit is returned. Five or fewer
  lose nothing. Refunds are recorded but never shorten Premium by themselves: an administrator uses `PUT /api/v1/admin/users/{id}/plan`.
- **Without keys** the application starts normally, `GET /billing/plans` and `/billing/status` answer, every other billing endpoint is
  `503 BILLING_UNAVAILABLE`, and the payment screen says payments are not available.
- Keys, the webhook secret and plan ids are environment variables (below); nothing is committed and nothing about a payment (keys,
  signatures, bodies, emails, amounts) is logged.

### Razorpay dashboard set-up (done by the owner, not the code)

**Test mode and live mode are separate in Razorpay**: each has its own API keys, webhooks with their own secrets, and Plans with their own
ids. The variable names stay the same; only the values change. Use test values everywhere until live mode is activated.

1. **API keys**: Dashboard → Account & Settings → API Keys → generate a key (test, and later live). Put the key id in `RAZORPAY_KEY_ID` and the
   secret in `RAZORPAY_KEY_SECRET`. The key id reaches the browser (Checkout needs it); the secret never leaves the server.
2. **Auto-capture**: Account & Settings → Payment capture → automatic capture, so a payment is captured (and `payment.captured` sent) at once.
3. **Plans** (Subscriptions → Plans → Create): monthly: period `monthly`, interval 1, amount 70000 paise INR; yearly: period `yearly`,
   interval 1, amount 700000 paise INR. Put their ids in `RAZORPAY_PLAN_MONTHLY` and `RAZORPAY_PLAN_YEARLY`. Without them auto-renew is not
   offered (one-time payments still work). Subscriptions and recurring payment methods must be enabled on the account.
4. **Webhook** (Account & Settings → Webhooks → Add): URL `https://<host>/api/v1/billing/webhook` (public HTTPS; in development use a tunnel
   such as `cloudflared tunnel --url http://localhost:8080` or `ngrok http 8080`), a secret of your choice in `RAZORPAY_WEBHOOK_SECRET`, and these
   events: `payment.captured`, `payment.failed`, `order.paid`, `subscription.authenticated`, `subscription.activated`, `subscription.charged`,
   `subscription.pending`, `subscription.halted`, `subscription.cancelled`, `subscription.completed`, `refund.processed`.
5. **Payment methods**: check which methods are enabled on the account (Account & Settings → Payment methods); Checkout shows exactly those.
6. **Live mode** needs Razorpay's account activation (KYC), then live keys, a live webhook (with its own secret) and live Plans.

### Manual test-mode checklist

With test keys, a tunnel to the webhook and the frontend on `http://localhost:5173`:

- [ ] `/upgrade` shows 700 INR and 7000 INR, the saving, and the comparison; Monthly/Annual and One-time/Auto-renew change the button.
- [ ] **Card success**: pay monthly with Razorpay's test card (`4111 1111 1111 1111`, any future expiry, any CVV, OTP as the test page says).
      The screen says "Premium is active until ..."; Settings shows the exact end; the "Premium is active" email arrives; the dashboard shows
      the `payment.captured` and `order.paid` deliveries as 200 and Premium moved only once.
- [ ] **UPI success**: pay with the test VPA `success@razorpay`. **UPI failure**: `failure@razorpay` shows Razorpay's reason and changes nothing.
- [ ] **Dismiss**: closing the Checkout window says nothing was charged.
- [ ] **Subscription, first charge**: Auto-renew monthly with the test card; Premium starts, Settings says auto-renew is on with the next
      charge date, `subscription.activated` and `subscription.charged` are 200, and Premium moved once. *Cancel auto-renew* keeps Premium until
      the end and Settings says it will not be charged again.
- [ ] **Halt**: in the dashboard, make a test subscription's charge fail until it is halted (or use Razorpay's subscription test tools);
      `subscription.halted` is 200, the subscription shows as not renewing, and the reminder banner appears near the end.
- [ ] A webhook resent from the dashboard (same event id) changes nothing.

## For the frontend

- **Registering an existing address** answers the same `202` as a new one (never an "already registered" error). Show the generic "check your inbox" screen, with links to sign in and to reset the password; the owner is emailed separately.
- **Google or GitHub sign-in** is a full-page navigation to `{API}/oauth2/authorization/google` (or `github`).
  Afterwards the browser lands on `{FRONTEND_BASE_URL}/auth/callback`, or on `/login?error=<code>` with one of
  `oauth_failed`, `oauth_email_unverified`, `oauth_account_disabled`, `oauth_cancelled` (show friendly messages).
- **`/auth/callback` page:** `GET /api/v1/auth/csrf` (use `credentials: 'include'`; it returns `{ headerName, token }` and
  sets the `XSRF-TOKEN` cookie), then `POST /api/v1/auth/refresh` with `credentials: 'include'` and the header
  `X-XSRF-TOKEN: <token>`. The response is `{ accessToken, tokenType, expiresIn }`, exactly like a password login.
- **Keep the access token in memory only** (not `localStorage`) and send `Authorization: Bearer <accessToken>`.
- **On app start and on any 401:** try the refresh once, then send the user to the login page. Do not run two refreshes at the
  same time: the second one uses an already-rotated token and is treated as theft, which ends the session.
- **`403 PREMIUM_FEATURE`:** show an upgrade prompt. The UI may hide premium controls, but the server is the authority.
  FREE users may call `GET .../graph` with no parameters, `nodeType`, `relationshipType` or `level=BEGINNER` only.
- **Errors** are always `{ "code": "...", "message": "..." }`. `429 RATE_LIMITED` carries a `Retry-After` header (seconds).
- **Verification and reset links** are `{FRONTEND_BASE_URL}/verify-email?token=...` and `/reset-password?token=...`; read the
  token, post it to `/api/v1/auth/verify-email` or `/reset-password`, then remove it from the address bar.

## Tests

`./mvnw test` runs everything (Docker must be running: PostgreSQL and Neo4j start through Testcontainers). Use
`./mvnw clean test` after changing signatures, so no stale test classes survive. Opt-in network tests:
`ARCHYRA_NETWORK_TESTS=true ./mvnw test -Dtest='GitClonerTest,RealRepositoryAnalysisTest'`.

The Ask AI tests use the pgvector image (`pgvector/pgvector:pg17`) and the real embedding model; the first run downloads the model (about 90 MB)
into `models/`. The chat tests use WireMock as the fake provider servers (one per configured provider, in the Gemini, OpenAI-compatible and Anthropic wire formats); each test user saves their own key through the real `PUT /ai/key`. Every Spring context holds a PostgreSQL and a Neo4j
container, so on a small Docker VM (8 GB) the AI test classes close their context when they finish, Spring's test context cache is bounded (`src/test/resources/spring.properties`) and Neo4j's memory is capped; if classes fail with "connection refused" the VM probably ran out of memory (`docker events --filter event=oom`). Opt-in smoke test against one real
provider with a real key (the key check and one real grounded question; it spends a little of that account's quota; the key is never
printed): `ARCHYRA_AI_LIVE_TESTS=true ARCHYRA_AI_LIVE_PROVIDER=anthropic ARCHYRA_AI_LIVE_KEY=... ./mvnw test -Dtest=AiLiveSmokeTest`.
