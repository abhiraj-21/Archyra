# Archyra
> *The architecture behind your code*
>

# Versions

## V0.1 | Codebase Understanding

- Goal: Give Archyra a repository and get a structured representation of it.

---

- [x]  Accept a GitHub repository
- [x]  Analyze the repository
- [x]  Detect files, classes, methods, imports and references
- [x]  Identify relationships between classes/files
- [x]  Build the internal code graph
- [x]  Portray the relationships visually
- [x]  Show basic technology/framework information (detected during analysis, returned as `technologies` by `GET /analyses/{id}/repository` and shown on the repository Overview)

---

- The important thing here is that **Archyra is already doing something genuinely useful without AI**.
- For ex:

    ```tsx
    UserController
          │
          ▼
     UserService
          │
          ▼
     UserRepository
          │
          ▼
       Database
    ```


## V0.5 | Product Foundation

- Goal: Turning the engineering prototype into a service

---

- [x]  Google authentication (plus GitHub and email/password)
- [x]  User accounts
- [x]  Repository history
- [x]  Usage tracking
- [x]  Free usage limits
- [x]  Admin dashboard
- [x]  Total users
- [x]  Active users
- [x]  Premium users
- [x]  Analysis statistics
- [x]  Basic account/settings page

---

- Users should be able to store some data regarding the repositories they have analysed for future references.

## V1 | AI Codebase Explorer

- Goal: Make the AI identity of Archyra visible

---

- [ ]  **Ask AI** (backend and UI built, see "Ask AI" below; every user brings their own provider API key and the server holds none, see "Decision: Ask AI with the user's own key")
- [ ]  Repository-aware questions, Relationship explanations, Architecture explanations. For example:
    - "How does authentication work?"
    - "Where does a request to `/users` go?"
    - "What classes depend on `PaymentService`?"
    - "Explain this class"
    - "What is the role of this module?"
- [ ]  RAG over the repository/code graph
- [ ]  Refined, modular frontend

---

- The graph tells AI what exists and how things are connected. AI explains what those relationships mean.

    ```tsx
    Repository
         ↓
    Static Analysis
         ↓
    Code Graph
         ↓
     ┌───────────────┐
     │               │
    Graph         Code Context
     │               │
     └───────┬───────┘
             ↓
            AI
             ↓
       Explanation
    ```


---

- [ ]  Deploy Archyra
- [ ]  Put it in resume
- [ ]  Make a linkedin post about it.

## V2 | Interactive Architecture Graph

- Goal: Make the graph explorable.

---

- What it mean?
    - At the first level:

    ```
              UserController
                    │
                    ▼
               UserService
              ↙          ↘
     UserRepository    EmailService
           │                │
           ▼                ▼
       Database          Mail API
    ```

  Then the user clicks:

  **`UserService`**

  Archyra zooms into that class and generates a new graph based on its methods.

  For example:

    ```
                     UserService
                         │
            ┌────────────┼────────────┐
            ▼            ▼            ▼
         getUser()   createUser()  deleteUser()
            │            │            │
            ▼            ▼            ▼
     UserRepository  UserRepository UserRepository
                         │
                         ▼
                      UserMapper
    ```

  And clicking `createUser()` could take you another level deeper:

    ```
    createUser()
         │
         ├── validateUser()
         │
         ├── UserRepository.save()
         │
         ├── PasswordEncoder.encode()
         │
         └── EmailService.send()
    ```

- It should only be available for the premium users.

---

- [ ]  Click node → expand
- [ ]  Double-click → enter node
- [ ]  Hover → relationship information
- [ ]  Search class/method
- [ ]  Filter relationship types
- [ ]  Hide unrelated nodes
- [ ]  Backtrack through exploration
- [ ]  Zoom in/out
- [ ]  Highlight dependency paths
- [ ]  Colour should communicate semantics:
    - class
    - interface
    - external dependency
    - database
    - API
    - method
    - inheritance
    - dependency
    - method call

## V3 | Adaptive Architecture

- Goal: Different graphs for different expertise level. (Beginner, Intermediate, Advanced)
- The free tier should only have the beginner graphs.

---

- Make the difference between free and premium features:


    | Feature | Free | Premium |
    | --- | --- | --- |
    | Repository analysis | ✅ | ✅ |
    | Basic architecture graph | ✅ | ✅ |
    | Actual classes/modules | ✅ | ✅ |
    | Basic relationships | ✅ | ✅ |
    | Ask AI | Limited | More |
    | Interactive graph | ❌ | ✅ |
    | Class → method exploration | ❌ | ✅ |
    | Method-level dependencies | ❌ | ✅ |
    | Deep relationship exploration | ❌ | ✅ |
    | Beginner graph | ✅ | ✅ |
    | Intermediate graph | ❌/limited | ✅ |
    | Expert graph | ❌ | ✅ |
    | Advanced graph filters | ❌ | ✅ |


---

# Technologies

- Backend
    - Java 25 (LTS)
    - Spring Boot
    - Spring Security
    - JWT
    - Maven
- Database
    - PostgreSQL
    - Spring Data JPA
    - Hibernate
- Graph database
    - Neo4j (the code graph; Cypher through Spring Data Neo4j's `Neo4jClient`)
- Frontend
    - Node.js 22 or newer (`engines` in `frontend/package.json`)
    - React
    - Typescript
    - Vite
    - Tailwind
    - React Router
    - TanStack Query
    - Playwright (end-to-end tests and the screenshot capture script)
- Graph Visualization
    - React Flow (`@xyflow/react`; the backend gives JSON like `{edges: [], nodes: []}`)
    - dagre (`@dagrejs/dagre`) for the layered, top-to-bottom layout, run in a Web Worker. Foundations are on top: `DEPENDS_ON` is drawn from the dependency to the dependent (arrowhead at the dependent) and ranks the dependency higher; `EXTENDS`, `IMPLEMENTS` and `REFERENCES` rank the parent, interface or referenced type higher too; `CALLS`, `IMPORTS` and `CONTAINS` rank source above target. The API and stored graph are unchanged (`frontend/DESIGN-NOTES.md` → Graph layout)
    - Custom Graph UI from V2
- Code Analysis Engine
    - Tree-sitter, via the official Java binding `io.github.tree-sitter:jtreesitter` (0.27.0)
- Vector Databse
    - PostgreSQL + pgvector
- AI
    - Spring AI
- LLM
    - V1 Ask AI answers with the user's own API key ("bring your own key"): Anthropic (Claude), OpenAI, Gemini, Groq, OpenRouter, Z AI, Cohere, NVIDIA NIM, LLM7, Kilo or Gonka, chosen by the user; the server holds no LLM key (see "Decision: Ask AI with the user's own key")
- Github Integration
    - Github API
    - Git
- Payment
    - Razorpay
- Background Processing (Needed after there are multiple users using the product and server is taking a lot of time to give output)
    - Reddis
    - RabbitMQ

## Notes

### Decision: Tree-sitter binding and Java version (2026-11-14)

- **Chosen:** the official `io.github.tree-sitter:jtreesitter` binding (0.27.0), with the project on **Java 25 (LTS)**.
- **Why Java 25:** jtreesitter uses Java's Foreign Function & Memory API. Versions 0.26.0 and later are compiled for Java 23, and 0.25.6 is the last release that runs on Java 22. Java 22 and 23 are non-LTS releases that no longer get updates, so the project moved to Java 25, the current LTS, which can use the latest binding.
- **Rejected:** the JNI-based `tree-sitter-ng` binding (it would keep Java 21 but isn't the official binding), and Java 22 with jtreesitter 0.25.6 (an outdated binding on an unsupported Java release).
- **Consequences:**
    - jtreesitter does not bundle native code. The tree-sitter runtime library and each language grammar must be available as native shared libraries at runtime, and be packaged for deployment.
    - The JVM needs `--enable-native-access=ALL-UNNAMED` to avoid native-access warnings, and to keep working once those warnings become errors.

### Decision: Code graph semantics for V0.1 (2026-11-15)

- **Node ids** (`nodeId`, scoped by `analysisId`): `repository:<name>`, `module:<package>`, `file:<path>`, `class:<qualified name>`, `interface:<qualified name>`, `method:<qualified name>#<name>(<parameter types>)`, `function:<path>#<name>(<parameter types>)`. External nodes are prefixed `external:`, for example `external:class:java.util.List`. Neo4j internal ids are never exposed.
- **Modules** are Java packages (`(default)` for the default package). Containment is `Repository → Module → File → Class/Interface/Function → Method`, with nested types contained in their enclosing type. Enums and records are `Class` nodes and annotation types are `Interface` nodes; the node property `kind` keeps the original declaration kind.
- **Relationships:**
    - `EXTENDS` and `IMPLEMENTS` between types.
    - `IMPORTS` from a file to the file that declares the imported type (external imports point to an external node).
    - `REFERENCES` from a class (field types) or method (signature, locals, `new`, including generic type arguments) to the types it mentions.
    - `CALLS` between methods, resolved from the declared type of the receiver (field, parameter, local, `this`, `super`, unqualified or static call), including inherited methods.
    - `DEPENDS_ON` between classes and interfaces **of the repository only**, derived from `REFERENCES` and `CALLS`. It is the relationship that draws the architecture: the frontend draws it from the dependency to the dependent (foundations on top: repository above service above controller), while the stored edge keeps `source` = the dependent and `target` = the dependency; external types are never `DEPENDS_ON` targets.
- **External and unresolved targets:** a target outside the repository becomes a node with `external: true` (for example an imported `java.util.List`, or a call on it) instead of being dropped. Heritage that cannot be resolved at all (such as `extends Exception` without an import) also becomes an external node. A reference with no import and no declaration in the repository (a `java.lang` type, a generic type parameter) produces no node. Calls whose receiver type cannot be determined (chained expressions such as `a.b().c()`, accessors generated by Lombok or records) are counted and skipped. Resolution is by declared type, not a full type checker; on `spring-petclinic` roughly a third of calls stay unresolved. Graph endpoints should exclude `external` nodes unless asked for them.
- **Languages:** see "Multi-language analysis" below. An analysis with no parsable file fails with a clear reason.
- **Pipeline and failures:** status and progress live in PostgreSQL (`analyses`); the graph lives in Neo4j. Stages run in the background on a bounded executor, a full queue returns `503 SERVICE_BUSY`, and every error ends as `FAILED` with a user-safe reason.

### Decision: Multi-language analysis (2026-11-15)

- **Goal:** analyse mixed repositories (backend, frontend, mobile, data science, smart contracts, infrastructure), not only Java, without changing the pipeline per language.
- **Analysed languages:** Java, Kotlin, Python, JavaScript/JSX, TypeScript/TSX, Go, Rust, C#, PHP, Ruby, Solidity, Vue and Svelte single-file components (the `<script>` blocks, with original line numbers), Jupyter notebooks (code cells joined as Python). Swift, Dart, C, C++, Scala, R, Julia, shell, SQL, HCL, Dockerfile, HTML and CSS are detected and counted in the language statistics but contribute no code nodes. Adding one is an extractor plus a row in the native build script.
- **Design:** every language is an extractor on a shared `TreeSitterExtractor` base; the IR is language-neutral (`moduleName`, `ImportIR` as symbol/module/wildcard bindings, `Declaration` FULL/PARTIAL/EXTENSION, more `TypeKind`s) and name resolution is generic. Only the mapping from an import specifier to a module of the repository is per language (`ModuleResolver`).
- **Concepts are not forced:** languages without classes (Go, JS scripts, Python scripts) produce `Function` nodes contained in their `File`; Go receiver methods and Rust `impl` blocks merge into their struct; C# `partial` and Ruby reopened classes merge. Top-level script statements are not attributed to a synthetic function.
- **Imports:** `IMPORTS` links a file to the files it imports in any language, following re-exports (Python `__init__`, JS barrels). An unresolved import becomes an external **Module** node (`external:module:numpy`, `external:module:react`) in languages that import modules, and an external Class node in languages that import types (Java, Kotlin, C#, PHP). A call into an external module becomes an external `Function` node.
- **Module dependencies:** `DEPENDS_ON` also connects Module nodes (derived from imports across modules), so function-oriented languages still get an architecture view. Class `DEPENDS_ON` remains class to class within the repository.
- **Resolution limits (static, no type checker):** receivers are typed from declarations, annotations, constructor-parameter properties, `new`/constructor calls and the declared return type of the called function; dynamic languages (Python, JS, Ruby) resolve less than typed ones. Calls on unknown receivers are counted and skipped. Python `self.x` fields are typed from `__init__`; Ruby `@x` from `X.new`.
- **Technologies:** frameworks, libraries and tools are detected from manifests, files, framework languages and imports, using `technologies.tsv` (a data file, one row per library). Languages (with file counts and an `analysed` flag) and technologies (with category, ecosystem and evidence file) are stored in the PostgreSQL `analysis_metadata` table for the repository information endpoint, which returns the technologies as `name` and `category` (the evidence file and ecosystem stay internal). Detection is best effort and never fails an analysis.

### Decision: One session-boot path (2026-11-19)

- **Problem:** after a Google/GitHub login the app could stay on "Opening Archyra". The OAuth callback page ran a second session hydration (a second `POST /auth/refresh`, then `queryClient.clear()`) while the first boot's `/users/me` query was mounted; the clear aborted the in-flight request and left the observer on a removed query, so the guard waited forever. It is a race, seen in development and in a production build. Evidence: `spec/oauth-login-hydration-and-account-linking/root-cause.md`.
- **Chosen:** `hooks/session.tsx` is the only hydration path: csrf → refresh → `/users/me` (seeded into the cache) as a module-level single flight, so exactly one refresh happens per page load whatever StrictMode or remounts do. `/auth/callback` only waits for it: authenticated goes to the remembered destination, no session goes to `/login?error=oauth_failed`.
- **Never spin forever:** the whole boot has a 10 s timeout that aborts the in-flight auth requests and shows a retry screen (*Try again*, *Back to sign in*). A `403 CSRF_TOKEN_INVALID` on refresh or logout refetches the CSRF token and retries once (never on a 401).
- **Rule:** never `queryClient.clear()` and then rely on a refetch while `useQuery` observers are mounted; clear, then `setQueryData`.

### Decision: Account linking is a separate handshake mode (2026-11-19)

- **Chosen:** linking a provider to a signed-in account reuses the OAuth2 chain but is switched on only by a short-lived, single-use link intent that is bound to the asking browser with an HttpOnly cookie, never by the provider's email. In link mode the account resolver is not called.
- **Why the cookie:** without it, an attacker could send a victim a crafted authorization URL and attach the victim's provider identity to the attacker's account.
- **Rejected:** auto-linking by email in link mode (the person proved control of the provider by completing the login while signed in, so no email match is needed and a different email is allowed), account merging (an identity already linked elsewhere is refused without naming the owner), and a "set password" flow for OAuth-only users (they use Forgot password).
- **Consequences:** one identity per provider per user (unique `(user_id, provider)`); unlinking never removes the last way to sign in; both actions email the owner after commit. Endpoint behaviour is under User → Linked sign-in methods.

### Decision: Deleting an account keeps a usage ledger (2026-11-19)

Spec: `spec/account-deletion/spec.md`.

- **Problem:** deleting a user used to delete `user_usage`, so someone who had used all their free analyses and AI questions could delete the account, register again and start from zero, repeatedly spending our API keys. (Since 2026-12-07 Ask AI is not counted, users bring their own key: the ledger keeps only the analysis count; old `AI_QUERY` rows stay as they were and restore nothing. Deleting an account also deletes the user's encrypted provider key.)
- **Chosen:** deleting an account removes the person's data and **keeps their consumption** in `usage_ledger` (`identity_key` varchar(64), `usage_type`, `used_count`, `updated_at`; unique `(identity_key, usage_type)`). A key is `HMAC-SHA256(secret, value)` (hex) of the normalised email and of every linked `provider:providerUserId`. The secret is `archyra.usage.ledger-secret` (env `USAGE_LEDGER_SECRET`, required, at least 32 bytes, startup fails otherwise), so a leaked database cannot be matched against guessed emails. No email, name, repository URL or content is stored, and raw values and keys are never logged.
- **Email normalisation** (`usage/LedgerKeys`, one function for every creation path): trim and lower-case; for `gmail.com` and `googlemail.com` (one mailbox) also drop the dots of the local part and everything from `+`, and treat both domains as `gmail.com`; for every other domain drop only a `+tag`.
- **Restore.** Whenever a user is created (email registration, a first Google or GitHub sign-in) the maximum remembered `used_count` per usage type over all of the user's keys is written into the new `user_usage` rows, in the same transaction as the user, so there is no window with zero counts. Linking an identity to an existing account (Settings, or a social login that matches an account by email) merges: the account's count becomes the maximum of its own and the ledger's for the new identity's key (this stops "delete, sign up with another email, link the old Google identity"). Counts only go up. The restore is silent: registration is still the generic `202`, and no response, email or log mentions it. `UsageLedgerService` owns this (and not `UsageService`, so `user/` can call it without a bean cycle through the entitlement service); it is the only code besides `UsageService` that writes `user_usage`.
- **No refunds.** Account deletion removes analyses through `AnalysisPurgeService`, which never returns a credit (a refund would let deleting lower the recorded count); the ordinary `DELETE /analyses/{id}` is unchanged and still refunds a free user. The ledger is written first, before anything is removed.
- **Weekly counts (2026-11-20).** `usage_ledger.window_start` is added: a weekly type (`AI_QUERY`) is stored with the window its count belongs to, and a restore only takes it when that is the current window (an older window, or an entry without one, restores 0). Lifetime types are unchanged. See "Decision: Ask AI questions are a weekly allowance".
- **Plans.** The ledger stores counts, not the plan: a returning user is FREE with the restored counts. PREMIUM is not carried over (the confirm dialog says so).
- **Retention.** The ledger is kept indefinitely (anti-abuse): a small, non-reversible record, disclosed in the confirm dialog and the README. No admin UI.
- **Authorisation.** A bearer token alone never deletes an account. An account **with a password** sends it (a wrong one is `401 INVALID_CREDENTIALS` and counts towards the same lockout as a failed login). An account **without** one (Google or GitHub only) asks for an emailed confirmation link (a one-time token of purpose `ACCOUNT_DELETE`, 15 minutes, single use, only for the user who asked). The wrong flow for the account type is `400 DELETE_METHOD_MISMATCH`.
- **Neo4j is outside the PostgreSQL transaction.** The deletion records the analysis ids in `pending_graph_purges` in its own transaction, and the graphs are dropped **after the commit** (outside any transaction); a graph that could not be dropped stays in the table and a sweep (`archyra.analysis.graph-purge-sweep-interval`, 10 minutes) retries it, so the account deletion never fails because of Neo4j and no graph is left behind. Only ids are logged.
- **Chosen where the spec left room:** an analysis that is still queued or running makes the deletion `409 ANALYSIS_IN_PROGRESS` (its pipeline would otherwise write into a deleted row); the access token of a deleted account is rejected at once (`security/RevokedSubjects`, in memory like the rate limiter, one hour) because a stateless token would otherwise live out its 15 minutes and let a "deleted" user start analyses and ask questions with fresh counters the ledger never sees; a database from before `ACCOUNT_DELETE` gets its `one_time_tokens.purpose` CHECK widened at startup (`OneTimeTokenSchemaUpgrade`).
- **Rejected:** keeping the user row as a tombstone (it would keep the email); a per-email cooldown before re-registering (the restore makes it unnecessary and the spec asks for none); storing the plan in the ledger.

### Decision: A returning user gets their repositories back as not-analysed entries (2026-11-20)

Amends "Decision: Deleting an account keeps a usage ledger"; spec: `spec/account-deletion/spec.md` (amendment note at its top).

- **Problem:** restoring only the count made a returning user feel the loss: credits spent, nothing to show for them. They should get back the repositories those credits were spent on, without any analysed content, and decide what to do with each.
- **Retained data (`usage_ledger_repository`, entity `usage/RetainedRepository`):** `id`, `identity_key` varchar(64) (indexed), `repository_url` varchar(200), `created_at` (when the analysis was created, to restore the newest first). Only the canonical repository URL: no graph, code, chunks, answers, conversations, email, user id or analysis id. One row per analysis **per identity key**, so a repository paid for twice appears twice. URLs are never logged next to a user id or a key hash.
- **Which repositories:** at deletion, one entry per analysis of the user with `quota_charged = true` and `quota_refunded = false` (completed ones, and restored entries that were never analysed; a `FAILED` analysis was refunded and does not qualify; a running one already blocks the deletion with `409 ANALYSIS_IN_PROGRESS`; a `NOT_ANALYZED` entry does not).
- **Deletion overwrites, it does not merge.** The ledger rows of the deleted account's keys are replaced with the account's current state: the stored count per type becomes the current `used_count` (the row is deleted when the count is 0), a weekly count is stored with its window, and the key's repository set is deleted and re-inserted. The maximum rule (`greatest(...)`) stays for the **restore** and the identity-link **merge** only. Without this, "restore, delete an entry (a credit comes back), delete the account again" would bring the old higher count back with the repository gone. Pinned by `RestoredEntriesIntegrationTest`.
- **Restore (`analysis/AnalysisRestoreService`, called in the same transaction that creates the user or links the identity, right after the counts are raised):** the union over all the user's keys; for each URL the largest number of rows any **single** key holds (the same repository under the email key and the Google key is not doubled); minus the repositories the account already holds (never a duplicate); capped at `used REPOSITORY_ANALYSIS count - credits the account already has an analysis for`, newest first. Fewer links than credits: the remaining credits stay spent. More links than credits: only the newest are restored. Entries are created only through `AnalysisRegistrar.registerRestored`, which charges nothing (the restored count already includes the credit). Silent like the counts: registration stays the generic `202`, and no response, email or log reveals earlier data (a log line carries only a number).
- **A new status, `NOT_ANALYZED`** (12 characters, fits `varchar(20)`): `quota_charged = true`, `quota_refunded = false`, progress 0, no graph, metadata, index or conversation. It is not in `AnalysisRegistrar.IN_PROGRESS`, so duplicate detection, startup recovery (`AnalysisRecovery` excludes it) and the pipeline never touch it, and it does not block an account deletion. `Analysis.isInProgress()` (queued or running) is what "still running" means now; `isFinished()` is still COMPLETED/FAILED.
- **Owner's two choices.** *Delete* goes through the normal path (`AnalysisCleanup.delete` → `deleteAndCredit`): exactly one credit back for a FREE user, nothing for PREMIUM, never twice, no second refund path. *Analyse* is `POST /analyses/{id}/analyze` (see Analysis history): the same row moves to `QUEUED` without a charge. A delete racing an analyse cannot pull the row from under a run: `deleteAndCredit` deletes with a guard on the status and, when a run owns the row, throws `ANALYSIS_IN_PROGRESS` and rolls its refund back.
- **The status CHECK.** Hibernate creates `CHECK (status IN (...))` on `analyses.status` and `ddl-auto=update` never relaxes it. A development database created before this change really has `analyses_status_check` listing the seven old values (inspected in `archyra-postgres`), which would refuse the first restored row. `analysis/AnalysisSchemaUpgrade` (an `ApplicationRunner` in the style of `LinkedIdentitySchemaUpgrade`) drops every status check on `analyses` that does not list all current enum values and creates `analyses_status_check` from the enum, in one transaction; it does nothing when the constraint is already complete, so it is safe on every start, and a fresh database already has the right one. No other column or constraint enumerates analysis statuses.
- **Old ledger rows** (written before this change) have counts and no repositories: they restore counts only, as before.
- **Disclosure.** The delete-account dialog, the emailed confirmation and the deleted notice, and the README say: usage counts and the links of the repositories you had analysed are kept so they can be restored if you come back; no code, graph or conversation is kept. The restored entry says "Restored from your previous account. Analyse it to use the credit you already spent, or delete it to get the credit back."
- **Not done:** a brand-new analysis of a URL that has a `NOT_ANALYZED` entry is a new analysis and a new charge (the entry is not a duplicate of it); the user is at their limit and sees the entry in the list, where Analyse is free. Ledger rows are not removed when a user is restored, so unlinking and linking the same identity again after deleting entries brings the count back up to the remembered one (as it always did for counts).

### Decision: Ask AI backend (2026-11-19)

Full design and the decision table: `backend/spec/ask-ai-backend/spec.md`. As built:

- **AI stack.** Spring AI 2.0.2 (Boot 4.0), used only for `EmbeddingModel` and chat, through the explicit modules `spring-ai-transformers` and `spring-ai-google-genai` (no auto-configuration, so no default `ChatModel` exists for other code to pick up). Every OpenAI-compatible provider and Anthropic use a plain `RestClient`. Chat goes to the one provider the user chose, with the user's own key, built per request (see "Decision: Ask AI with the user's own key"); the only way to a model is `ProviderGateway`. Model ids, base URLs and limits are configuration (`archyra.ai.providers.*`), never Java; no key is. Embeddings run in the JVM (ONNX `all-MiniLM-L6-v2`, 384 dimensions): no key, no rate limit. Vectors live in our own `code_chunks` table (pgvector, cosine `<=>`, exact scan of one analysis, no vector index in V1), not in Spring AI's `PgVectorStore`.
- **Chunk text vs the deleted clone.** The pipeline deletes the clone in `finally`, and the IR had no source text, so chunk text is captured **while the clone exists**: the pipeline publishes `AnalysisGraphBuilt` (defined in `common/`, handled synchronously by `ai/`) after the graph is written and before `COMPLETED`. The IR, the graph and `GET /nodes/{nodeId}` gained `endLine`. One chunk per method or function (`line..endLine`) and one header chunk per type (up to its first member, at most 80 lines; a type without members gets its whole declaration), test code and external nodes excluded, capped at `chunk.max-per-analysis`, over-long text truncated with a marker. Capture can never fail an analysis: any error becomes a `FAILED` index with no chunks.
- **Index lifecycle.** `ai_index` per analysis (no row is `NOT_INDEXED`: analyses from before the feature are not indexed and are not backfilled, the user re-analyzes). Capture stores the chunks and an `INDEXING` row (`EMPTY` when only test code); after `COMPLETED` a one-worker executor embeds the chunks without a vector in batches, committing each; `READY` when all have one. A failed embedding is `FAILED` and retryable for free (`POST .../ai-index`); a failed capture is not (re-analyze). A startup step and a scheduled sweep drop the data of analyses that did not complete and resume `INDEXING` rows where they stopped; a full queue is the same case. The analysis never waits for any of this. Deleting or replacing an analysis removes its index, chunks, conversations and messages before the row goes.
- **Retrieval.** Hybrid and deterministic. Identifiers in the question are looked up in the graph (name, qualified name, file suffix), the question is embedded and the nearest chunks above `min-similarity` (0.23, calibrated below) are taken, the nodes the previous answer cited are sticky seeds, and the named nodes, the best `vector-seeds-expanded` vector hits and the sticky nodes are expanded one hop through `DEPENDS_ON`, `CALLS`, `EXTENDS`, `IMPLEMENTS` (both directions, at most `neighbors-per-node`) into **facts** such as `UserController DEPENDS_ON UserService`. Ranked: name matches, facts, vector hits, neighbours, sticky; fitted to the **user's provider's** token budget (Groq's is small because one request above its per-minute token limit can never succeed). A named node whose relationships were cut gets a fact saying so. This is what answers "what depends on X?" even when no vector is close.
- **Grounding.** The model sees numbered context items and never a node id. The server reads the `[n]` markers (not inside code), drops numbers that are not items, renumbers by first appearance, maps items to nodes and **re-verifies every source node in Neo4j** (a marker whose nodes vanished is dropped too). No citation means `sources: []`. Repository text is untrusted data inside `<repository_context>` tags; a closing tag inside a chunk is defused.
- **Quota semantics** (superseded 2026-12-07 by "Decision: Ask AI with the user's own key": nothing is charged, reserved or refunded any more). Retrieval runs first and costs nothing; the PENDING user message is still stored in one short transaction before the provider call (one question at a time per conversation, no unanswered question in the history) and removed again if the call fails. A cache hit stores both messages and calls no provider. A crash is repaired at startup. Everyone: 10 questions per minute (`RATE_LIMITED`). Deleting a conversation removes its messages.
- **Provider fallback and cool-down** (removed 2026-12-07: with the user's own key there is no chain, no failover and no shared cool-down; see "Decision: Ask AI with the user's own key"). One attempt is still capped at connect + read by the gateway itself, because the Gemini SDK's own timeout did not cut a slow call.
- **Privacy.** Questions and code excerpts go to the provider the user chose, under the user's own key and that provider's terms (some free tiers log prompts or use them for training; the provider list shows a note per provider); Archyra only clones public repositories. Nothing sent or received (question, code, answer, provider body) and no key is ever logged.

- **Overview questions, README chunks and refusing what is not about the repository** (spec `spec/ask-ai-overview-and-guidance`). Retrieval used to be built for specific questions, so "What is this project about?" named nothing, matched no particular chunk (the README was not indexed) and spent a question on a weak answer. Now:
    - **Intent** (`ai/retrieval/QuestionIntents`, no model): `OVERVIEW` or `SPECIFIC`, by whole-phrase patterns over the lower-cased question without punctuation ("what is / does this project, repo, repository, codebase, app, application (do, about, for)", "what is it about", "summarize / give me an overview of this project", "purpose of the project", "tech stack", "which languages / frameworks", "how is the project structured", "high-level architecture"). A phrase must be the whole question apart from a polite opening and a short closing, so "explain the project plan for Q4", "what is the repository pattern" and "what does the app module do" are `SPECIFIC`; a question that names code (CamelCase, dotted, snake_case, backticked, a path or file) is `SPECIFIC` even if it contains a phrase. 88 phrasings are pinned by `QuestionIntentsTest`.
    - **Project context pack** (`ProjectContext`, cached per analysis, dropped on delete): from public services only, a fact per item that cites the node it describes: the identity (name, URL, languages with file counts; cites `repository:<name>`, never dropped), detected technologies by category, counts (files, classes, methods), the up to 8 most depended-on classes and interfaces (in-degree over `DEPENDS_ON`, test and external nodes count for nothing; fixed Cypher in `RetrievalGraphService`) and the up to 12 modules with the most non-test files. Sources of an overview answer are therefore the repository node, module nodes and class nodes, each verified in Neo4j (`RetrievalGraphService.citableNodes` knows repository and module nodes too).
    - **README and manifests** are captured while the clone exists (`ProjectDocs`, in the synchronous `AnalysisGraphBuilt` handler, never throwing): the root README (`.md`, `.markdown`, `.rst`, `.txt` or none, case-insensitive, at most 40 KB, badges, images, HTML and blank runs removed, cut at `chunk.max-chars`) as a `README` chunk and the name, description and keywords of the root `pom.xml`, `package.json`, `pyproject.toml`, `Cargo.toml` and `go.mod` (at most 1,500 characters, regex or Jackson tree reader only, nothing executed) as a `MANIFEST` chunk, both of the repository node, lines `1..n`, embedded, counted in `chunk_count`, searchable like any chunk and **never a seed for graph expansion**. They come after the cap, and only when there is code: an analysis of only tests stays `EMPTY`. An index from before this has none of them; overview answers still work from the pack and re-analyzing adds the README. A startup step widens the `code_chunks.kind` CHECK of an existing database.
    - **For an overview** the pack and the README rank above everything, then at most 4 vector hits, fitted to the user's provider's budget: the README and manifest are truncated first (they get what is left after the facts), then the modules go (the last first), then the classes, then technologies and counts; **the identity fact is never dropped**.
    - **A preamble for every question**: one or two unnumbered, non-citable lines ("This repository is X: Java and Python, Spring Boot ...") so a specific answer knows the stack. It comes off the budget first and is short enough for the smallest one.
    - **Order of `ChatService.ask`: validate → key → cache → retrieve → store the PENDING question → prompt, call, ground → persist** (2026-12-07: there is no reservation any more, and the key check is new; see "Decision: Ask AI with the user's own key"). Retrieval is free and no transaction is open. A question with no usable context (no node named and no chunk at least `min-similarity` close; the pack counts for an overview; facts, neighbours and cited nodes do not count on their own) is refused with `422 QUESTION_NOT_ANSWERABLE`, never sent to a provider, not counted, nothing stored (not even the conversation it would have created); it still takes one token of the 10-per-minute rate limit, so refusals cannot hammer retrieval. Everything that reaches a provider costs one unit, even an answer that says "I can't tell", and keeps the refund-exactly-once rules. The answer cache key includes the question's intent and the index version.
    - **Calibration** (real all-MiniLM-L6-v2 vectors, the sample shop, `QuestionCalibrationIntegrationTest`, which fails if a threshold or the model moves): 17 on-topic questions and 12 off-topic ones ("what's the weather today", "write me a poem about autumn", "how do I center a div in CSS", ...). The best chunk similarity of every off-topic question is at most **0.164**; every on-topic question either names a node or has a best chunk of at least **0.292** (the vaguest: "What does the web layer of this shop do?"). One threshold separates them with room on both sides, so `min-similarity` is **0.23** (it was 0.25) and no second rule was needed. The numbers are for a small Java repository: a deployment with a different model must re-measure.

### Decision: Ask AI questions are a weekly allowance (2026-11-20)

> **Superseded on 2026-12-07** by "Decision: Ask AI with the user's own key": Ask AI has no allowance any more (each user pays their own provider), so the weekly window, its reset, `resetsAt`, the Ask AI `403` and the `AI_QUERY` row of `GET /usage` are gone, and `archyra.usage.reset-zone` / `USAGE_RESET_ZONE` and `AI_LIMIT` were removed. The columns are kept (no destructive migration): `user_usage.window_start`, `usage_ledger.window_start` and `chat_messages.quota_window_start`, `quota_charged`, `quota_refunded` stay readable and unused, and existing `AI_QUERY` rows in `user_usage` and `usage_ledger` stay as they are (never charged, listed, recorded or restored). The text below is the history.

Spec: `spec/weekly-ask-ai-limit/spec.md`. Only `AI_QUERY` changed; repository analyses stay a lifetime allowance.

- **Rule.** A FREE user gets `archyra.usage.free-tier.ai-query-limit` questions (env `AI_LIMIT`, default **15**; it was a lifetime 20) per week. The week is **Monday 00:00 (inclusive) to the next Monday 00:00 (exclusive) in `archyra.usage.reset-zone`** (env `USAGE_RESET_ZONE`, an IANA id, default `Asia/Kolkata`; an unknown zone fails startup). The window is computed with `ZonedDateTime` on local dates (`usage/UsageWindows`, an injected `Clock`), never by adding `7 * 24` hours, so a week with a daylight-saving change is 167 or 169 hours long and still starts at local midnight. PREMIUM is still counted and never blocked; the 10 per minute rate limit, free cache hits, reserve-before-call and refund-exactly-once are unchanged.
- **Mechanism: lazy, no scheduler.** `user_usage.window_start` (nullable `Instant`) is the start of the window `used_count` belongs to, and is used only by the types with `UsageType.weekly()` (null for lifetime types). `UsageService.lock` and `charge` first compare it with the current window start and, inside the same `SELECT ... FOR UPDATE` transaction, roll the row over (`used_count = 0`, `window_start = current`) if it is null or earlier; a new row is inserted already in the current window. `charge` returns the window the unit was charged in. `GET /usage` does the same arithmetic without writing (reading never creates rows or takes locks). `lock`, `charge` and `release` stay `MANDATORY`-transactional with their locking. Two concurrent charges at the rollover instant serialise on the row lock: the first resets and increments, the second sees the new window and increments (pinned by `WeeklyUsageIntegrationTest`).
- **Existing data.** Rows written before this change have `window_start = null`, so they count as an old window and roll over to 0 on first use: nobody inherits the old lifetime count. `ddl-auto=update` adds the nullable column without touching rows (the integration test runs Hibernate's own schema update over a table that lacks the column and checks the old row survives).
- **Refunds.** A reservation stores the window it was charged in (`chat_messages.quota_window_start`). `UsageService.release(user, type, chargedWindow)` returns the unit only while that window is still the current one, with a guarded `UPDATE ... WHERE window_start = :chargedWindow AND used_count > 0`; after a reset (or for a message charged before this change, window null) it is a no-op, so the count never goes negative and a new week is never credited. The exactly-once guard on `chat_messages.quota_refunded` is unchanged and still decides who may call `release`. The PENDING message is cleaned up either way. `release` does not roll rows over: a refund of an old window is decided from the reservation, one of the current window finds the row already in it.
- **Usage ledger.** `usage_ledger.window_start` stores the window a weekly count was consumed in (null for lifetime types). Restoring on registration or linking restores a weekly count only when its stored window is the current window; an older window, or an entry without one (written before this change), restores 0. A newer window replaces an older one in the ledger and an older one never lowers a newer one; lifetime types are unchanged (maximum). So exhausting the week, deleting the account and registering again in the same week is still at the limit, and after the next Monday it is at zero.
- **API.** `GET /usage` adds `resetsAt` (ISO-8601 instant of the next Monday 00:00 in the reset zone) to the `AI_QUERY` entry only (also for PREMIUM, where nothing is blocked); the lifetime entry has no `resetsAt` key. The `403 USAGE_LIMIT_EXCEEDED` of Ask AI carries `resetsAt` too; the analysis limit's body does not.
- **Frontend.** The browser turns `resetsAt` into "Out of credits. Upgrade to Premium or wait till 05:30." (a clock time in the reader's zone when under 24 hours away) or "... wait 3 days." (whole days, rounded up); see `frontend/CLAUDE.md`. It fetches `/usage` again when the moment passes (one timer and on focus, no polling) so the composer unlocks without a reload.

### Decision: Ask AI with the user's own key (2026-12-07)

Replaces "Decision: Ask AI provider chain" (2026-11-19: a server-side chain of free providers with failover, shared cool-downs and local limits) and supersedes "Decision: Ask AI questions are a weekly allowance". Specs with amendment notes: `spec/ask-ai-providers`, `spec/ask-ai-overview-and-guidance`, `spec/weekly-ask-ai-limit`, `spec/razorpay-premium`, `backend/spec/ask-ai-backend`, `frontend/spec/ask-ai-frontend`, `backend/spec/usage`.

- **Problem:** the server held LLM keys and spent them on everyone's questions, which needed a weekly allowance, a failover chain and shared cool-downs, and cannot run at no cost on a home server. Goal: the project runs for 0 rupees a month (embeddings are already local ONNX).
- **Chosen: bring your own key (BYOK).** A user pastes their own API key for one provider before they can ask; the server holds and spends no LLM key. Indexing, retrieval and embeddings are unchanged and need no key. **No failover**: a question goes to the user's chosen provider only (another provider would spend the user's money somewhere they did not choose), and no state is shared between users (one user's 429 or refused key never affects another).
- **Storage (`ai/key`, table `ai_user_keys`):** one row per user (`user_id` unique, a plain id like the other features), `provider`, `ciphertext`, `iv`, `key_version`, `last4`, `model` (nullable: the provider's default), `status` `VALID`/`INVALID`, `created_at`, `updated_at`, `last_checked_at`, `last_used_at`. **AES-256-GCM** (`ai/key/KeyCipher`) with a random 12-byte IV per record and the user id and provider id as additional authenticated data, so a ciphertext moved to another user's row or relabelled does not decrypt. The master secret is `AI_KEY_ENCRYPTION_SECRET` (`archyra.ai.keys.encryption-secret`, base64 of 32 random bytes); startup fails with a clear message when it is missing, not base64, not 32 bytes or obviously weak. **Rotation:** `key_version` names the secret that sealed a row; move the old secret to `archyra.ai.keys.retired-secrets.<version>`, set a new one and a higher `AI_KEY_ENCRYPTION_KEY_VERSION`, and each key is re-encrypted with the new secret the next time it is used (guarded on the old IV, so a concurrent replace wins).
- **The key never leaves.** No API returns it (only provider, `last4`, model, status and times); it is decrypted only inside the request that uses it, for its owner, into `ai/llm/ApiKey` (a value type whose `toString` and JSON are `[redacted]`, equality is identity, and only the adapters read it to set a header); it is never logged or put in an exception, error body, audit line, `toString` or the answer cache key (the cache key holds the provider id and model). Administrators cannot see keys. Deleting an account deletes the row (`AccountDeletionService`, in the deletion transaction).
- **Providers** (`archyra.ai.providers.<id>.*`, `ai/llm/ProviderCatalog`): every provider whose auth is one API key and whose base URL is fixed on the server: **Anthropic (Claude)** (new `anthropic` protocol adapter: `POST /v1/messages`, `x-api-key`, `anthropic-version: 2026-10-21`, the rules in `system`, `max_tokens`, text read from the `text` content blocks only, no sampling parameters; default `claude-haiku-5-5` with `output_config.effort=low`), **OpenAI** (the OpenAI-compatible adapter at `https://api.openai.com/v1`, `max_completion_tokens`, no temperature, `reasoning_effort=none`; default `gpt-6-luna`), **Gemini** (the existing SDK adapter, key in `x-goog-api-key`), **Groq**, **OpenRouter** (default model a `:free` one; a user who types a paid model pays for it), **Z AI**, **Cohere**, **NVIDIA NIM**, **LLM7**, **Kilo** and **Gonka**. Not offered: Cloudflare Workers AI (needs an account id in the URL) and OVHcloud (anonymous mode, no key). Per provider: protocol, display name, base URL, default model, `max-context-tokens`, optional `max-output-tokens`, `max-tokens-field`, `temperature`, `reasoning-effort`, `extra-body`, how a key is checked (`validation`: `models`, a free GET of `validation-path`; `completion`, a one-line completion for providers whose model list needs no key), `key-url` (https) and `free-tier-note`. **Base URLs come only from configuration, never from a user** (no SSRF surface). A user may override the model; it must match `[A-Za-z0-9][A-Za-z0-9._:/@+-]{0,99}`. Removed: every `archyra.ai.providers.*.api-key` and its environment variable, `order`, `max-attempts`, the cool-downs and the per-provider local limits (they were global).
- **Checking a key** (`PUT /ai/key`, `POST /ai/key/test`): trimmed, 8 to 512 printable characters, then one cheap real call with that key: the model list for OpenAI, Gemini, Anthropic and Groq, `/key` for OpenRouter, a one-line completion for Z AI, Cohere, NVIDIA NIM, LLM7, Kilo and Gonka. 401/403 (and Gemini's 400 "API key not valid") → `400 INVALID_API_KEY`; a model the provider refuses on a completion check → `400 INVALID_MODEL`; network, timeout, 5xx → `502 PROVIDER_UNREACHABLE`; nothing is saved in any of them. A 429 or an empty account still proves the key. No transaction is open during the call. A new key replaces the old one in place.
- **Abuse:** saving and testing are limited per user **and** per IP (5 a minute each, `app.security.rate-limit.ai-key-per-*`), so the server is no oracle for testing stolen keys, and no answer says whether a key "looks like" a provider's format. Every `/api/v1/ai/**` route needs a bearer token, and the key service re-checks in the database that the account is enabled and verified.
- **Order of a question** (`ChatService.ask`): validate (message, ownership, READY index, conversation, the 10-per-minute rate limit, one question at a time) → **key present** (`409 AI_KEY_REQUIRED` without one; `409 AI_KEY_REJECTED` while it is `INVALID`) → cache (a hit calls no provider, but a key is still required) → retrieve (no provider call) → `422 QUESTION_NOT_ANSWERABLE` if nothing relevant → store the PENDING question → call the user's provider with the user's key (one attempt, `min(timeout.total, connect + read)`) → ground → persist (and `last_used_at`).
- **Provider failures are the user's to see, never retried elsewhere:** 401/403 → the key is marked `INVALID` and `409 AI_KEY_REJECTED` ("Your API key was rejected. Update it in Settings."); 429 → `429 PROVIDER_RATE_LIMITED` with the provider's `Retry-After` when it sent one; 402, or a 429 whose error code says the account has no credit (`insufficient_quota`, `credit_balance_exhausted`, `enforced_spend_limit_reached`, ...) → `402 PROVIDER_QUOTA_EXHAUSTED`; timeout, 5xx, 529, an empty answer or an unknown model → `502 PROVIDER_UNAVAILABLE`. Only a refused key changes the stored status. The error code of a body is compared with a fixed list and dropped; no provider body reaches a log or a response.
- **Usage and limits:** Ask AI charges, reserves, refunds and checks nothing and has no weekly allowance on any plan; the 10-questions-a-minute rate limit stays for every plan. `GET /usage` lists only `REPOSITORY_ANALYSIS`; `GET /billing/plans` has no `aiQuestionsPerWeek`; the Ask AI `403 USAGE_LIMIT_EXCEEDED` is gone. **No destructive migration:** `UsageType.AI_QUERY` stays (retired: `metered() == false`), its `user_usage` and `usage_ledger` rows stay readable and unused (never charged, listed, recorded or restored), and the `window_start` and `chat_messages.quota_*` columns stay, written as null/false.
- **Admin:** `GET /api/v1/admin/ai/providers` lists the supported providers with how many users have a key for each and how many of those are `INVALID`; counts only, never key material.
- **Home server:** the only AI setting a deployment needs is `AI_KEY_ENCRYPTION_SECRET`; no LLM key is configured anywhere.
- **Not verified here:** real OpenAI and Anthropic calls need real keys; the wire formats were checked against their documentation and the WireMock fakes (`AiLiveSmokeTest`, opt-in with `ARCHYRA_AI_LIVE_PROVIDER` and `ARCHYRA_AI_LIVE_KEY`, runs one real key check and question).
- **Rejected:** keeping a server key as a fallback (spends our money and needs the allowance back); storing keys only in the browser (every question would carry the key, and the server still sees it); a per-provider failover with the user's keys (spends the user's money somewhere they did not choose); hashing instead of encrypting (the key must be usable).

### Decision: Premium through Razorpay (2026-11-20)

Spec: `spec/razorpay-premium/spec.md` (its decision table is binding). As built:

- **Prices and modes.** 700 INR a month, 7000 INR a year, inclusive of taxes (`archyra.billing.prices.*`, paise; the client never sends an amount). The user chooses a **one-time payment** (Razorpay Orders + Standard Checkout: one period, renewed by hand) or **auto-renew** (Razorpay Subscriptions on a Plan per period, `total_count` 120 monthly or 10 yearly). One create, one verify and one webhook route per mode; Checkout shows the methods enabled on the Razorpay account.
- **Razorpay client.** A plain `RestClient` with HTTP Basic behind `billing/RazorpayGateway`, not the `razorpay-java` SDK: the SDK hard-codes `https://api.razorpay.com` (tests could not point it at a WireMock fake) and brings OkHttp 3.10 and an HTTP logging interceptor into a Boot 4 application that has `RestClient`. Four calls (create order, create, cancel and fetch a subscription).
- **Source of truth.** The signed webhook. The checkout's verify call (order: `HMAC(key_secret, orderId|paymentId)`; subscription: `HMAC(key_secret, paymentId|subscriptionId)`, then the subscription is fetched and its first charge applied once Razorpay reports it active and charged) does the same idempotent work. `BillingService.applyPayment` is the single place that extends Premium: amount and currency must equal our `payments` row, the user row is locked, a guarded `UPDATE ... SET status = PAID WHERE status IN (CREATED, FAILED)` lets exactly one confirmation through (FAILED too, because Razorpay lets a customer retry an order), then `User.changePlan`. Webhook deliveries are deduplicated by `X-Razorpay-Event-Id` in the same transaction as their work.
- **Extension.** New end = `max(now, current end)` + one calendar month or year in `archyra.billing.zone` (`Asia/Kolkata`), with `ZonedDateTime` (31 January + 1 month = the last day of February). Entitlement is unchanged: `users.plan` and `plan_expires_at`, read by `User.effectivePlan`, so an expiry still needs no job.
- **One active subscription.** While a subscription will charge again (`AUTHENTICATED`, `ACTIVE` or `PENDING` and not cancelled), a new subscription or order is `409 SUBSCRIPTION_ACTIVE`. Cancelling is at the end of the cycle; Premium stays until `plan_expires_at`. A halted subscription counts as none. Starting a new subscription replaces the user's row; an abandoned `CREATED` one is cancelled at Razorpay.
- **The end of Premium** (`PremiumLifecycleJob`, every 15 minutes, injected clock). Three days before the end a reminder to users who will not auto-renew; at the end an "expired" email with the deletion date; **three days after the end** (`grace-days`) the 5 most recently used repositories (`keep-repositories`) stay and the rest, plus every FAILED analysis, are deleted (PostgreSQL, Neo4j, Ask AI index, chunks, conversations), without a refund, and the plan becomes FREE with no end. Five or fewer lose nothing. Running analyses are skipped. Every step is claimed through `billing_notices (user_id, kind, period_end)` before it acts, so two nodes or two runs act once; the deletion re-reads the end under the user's row lock, so a renewal that lands meanwhile stops it. Users whose subscription will charge again are skipped (their charge moves the end).
- **Chosen where the spec left room:** (1) the grace period runs from the expiry email when that email went out more than an hour after the end (the job was down, or an administrator set an end in the past), so nobody loses a repository without having been told the date; (2) a notice is claimed before it is sent, so a crash loses an email rather than sending two; (3) payments are kept when an account is deleted (ids and amounts only) and the subscription is cancelled at Razorpay at once (best effort; the sweep retries); (4) a payment by a user whose Premium has no end is recorded and changes nothing; (5) emails are plain text like every other email of the application (the spec mentioned Thymeleaf templates, which this codebase does not have).
- **Activity.** `analyses.last_activity_at` is written at most once per 10 minutes by `AnalysisActivity.touch`: on creation and completion, re-analysis (a new analysis), every open through `requireCompleted` (after the ownership check), and every answered or cached Ask AI question. A startup step fills old rows with `coalesce(updated_at, created_at)`. `AnalysisRetention` ranks by it (ties: newest created first) and is the one choice behind the warning, the emails and the deletion.
- **Not configured.** Without `RAZORPAY_KEY_ID`/`RAZORPAY_KEY_SECRET` the app starts; `GET /billing/plans` and `/billing/status` answer and everything else is `503 BILLING_UNAVAILABLE`. Refunds and chargebacks are recorded (`REFUNDED`) and never shorten Premium; an administrator uses `PUT /admin/users/{id}/plan`.
- **Frontend.** `/upgrade` (period and mode controls, the comparison from `GET /billing/plans` and `PLAN_ROWS`, Razorpay Checkout loaded lazily on that screen only: the one third-party script, see `frontend/DESIGN-NOTES.md`), the expiry banner on every page, a dialog once after each interactive sign-in, and Settings → Subscription with the exact end date and time. Time is worded by the same helper as the Ask AI reset (`lib/resetTime.ts`, `timeUntil`).
- **Rejected:** shortening Premium automatically on a refund (an administrator decides); deleting repositories at the moment of expiry (the grace period exists so a late renewal loses nothing); one endpoint per payment method; trusting the checkout's callback alone.

### Decision: Dark theme (2026-11-19)

Spec: `frontend/spec/ui/spec-dark-ui.md`. Frontend only: no endpoint, no column, no backend change.

- **Problem:** the UI was light only. A dark colourway was wanted without any risk to the light design, which the owner treats as final.
- **Chosen:** a second colourway of the same Coral design, selected with Light / Dark / System. `data-theme="light"|"dark"` on `<html>` is the only mechanism; the dark values are an override block, `:root[data-theme="dark"]`, in `frontend/src/styles/tokens.css` (the one file allowed to hold colours), and the light `:root` block is never edited for it. Dark redefines colours only (plus `color-scheme: dark` and both textures off); fonts, spacing, radii, motion, layout, copy, glyph shapes and dash patterns are shared.
- **Default and storage:** Light, so nobody sees a change unless they choose it. The choice is a harmless browser-only preference in `localStorage` (`archyra.theme`: `light`, `dark` or `system`, every access wrapped in try/catch). It is **not** tied to the account and the server never sees it, so it is not a user setting in the API. System follows `prefers-color-scheme` live.
- **No flash:** `public/theme-init.js`, a separate classic script in `<head>` before the bundle (external, not inline, so a future Content-Security-Policy can stay strict), sets `data-theme` from storage and `matchMedia` before first paint. It holds no colours; `lib/theme.ts` has the same three rules and a unit test runs the script against them.
- **Palette:** a warm neutral dark (hue 35 to 65, chroma at most 0.012; not blue-black, no pure black or white, no grid, dot or cross pattern: the Blueprint ban applies). Raised surfaces are lighter than the page. Coral stays the single accent. The primary action inverts (light board, dark type) so it stays the strongest element; the landing close band stays dark. Graph node and edge inks keep their hues, lightened to 4.5:1 (edge lines 3:1); glyphs, dashes and markers are untouched, so no type depends on colour. The landing screenshots are light product shots and are shown unchanged inside their sheet frame.
- **Rules that keep it honest:** a component never branches on the theme; a role needed in both colourways is a new semantic token defined in both blocks (light value equal to what the component read before). Guards: `check:tokens` fails when dark lacks a light colour token (or defines one light lacks); `check:contrast` checks 53 pairs in both themes (4.5:1 text, 3:1 lines and rings); `tokens.test.ts` compares every light token with a snapshot recorded before the work; `e2e visual` compares 42 full-page light screenshots with zero tolerance (the theme controls, absent from the baseline, and the live admin user list are removed from those shots); `e2e theme` covers the toggle, reload without flash, Settings, System and every screen in dark.
- **Where it shows:** a toggle button on the landing page, the auth pages and the app shell, and Settings → Appearance. Final palette and contrast figures: `frontend/DESIGN-NOTES.md` → Dark colourway.
- **Rejected:** deriving dark by inverting or filtering light (shadows, hues and the graph inks need their own values); a `prefers-color-scheme` media query as the only mechanism (it cannot offer an explicit choice); a per-component `[data-theme]` selector (each would be a second place to keep in step); an inline pre-paint script (blocks a strict CSP); storing the choice in the account (needs an endpoint and a request before first paint for no benefit); dark screenshots for the landing page (out of scope: capture them later with `scripts/capture`).
- **Consequences:** every new colour token must be written twice; the light baseline images are recorded per OS and account (see the header of `frontend/scripts/e2e/visual.spec.ts`).

### Decision: Public README, licence and screenshots (2026-11-20)

No endpoint, column or application code changed.

- **Licence: MIT.** `LICENSE` at the root, copyright 2026 abhirajsingh (the git author; change it to a full name if wanted). Without a licence others would have no right to reuse the code. The bundled fonts keep their own licence files under `frontend/src/styles/fonts/`.
- **A root `README.md`** is the repository's public page: what Archyra is, screenshots, built features, a separate "Roadmap (not built yet)" list, how it works (two Mermaid diagrams: the analysis pipeline and the Ask AI path, checked against "Code graph semantics" and "Ask AI backend" above), the tech stack with versions from `pom.xml` and `package.json`, quick start, the environment variable **names** (never values; `.env` files are not committed), structure, documentation, testing, contributing and licence. It states only what the repository contains: no CI, coverage or licence badge that does not exist, no `docker-compose` (there is none; the databases are started with the `docker run` commands of `backend/README.md`). It repeats facts that live elsewhere, so a change to a run command, a port, a version, a variable or a feature's status updates it in the same change.
- **Screenshots are captured, never drawn.** The README uses the PNGs in `frontend/src/assets/` (`assets:capture`, a real spring-petclinic analysis by a throwaway account). Four of them (`hero`, `graph-layered`, `workspace-preview`, and the tab bars of `files-table` and `relationships-browser`) had been recorded before the graph orientation change and while Ask AI was still "Coming soon", and were re-captured: foundations on top, Ask AI built. `workspace-preview` now opens the **class view** with `OwnerController` selected (the default Architecture view is the module graph, which does not contain a class). `analysis-progress` and `inspector-panel` are older captures that the README does not use.
- **Consequence for tests.** The images are imported only by the landing page, so the two light landing baselines (`landing-1440`, `landing-390`) were re-recorded on purpose (`visual -g "landing at" --update-snapshots`); no other baseline changed.
- **Node.js 22 or newer** is declared as `engines` in `frontend/package.json` (there is no root or backend `package.json`; the backend is Maven) and stated in the README.
- **Not done:** a social preview image (`social-preview.png`), a contributing guide, issue templates and CI workflows.

---

# UI

!Archyra UI Journey_ Code to Intelligence.png

---

# System Architecture

## Overall Architecture

```tsx
                                      ┌──────────────────┐
                                      │     Frontend     │
                                      │ React + TS + Vite│
                                      └────────┬─────────┘
                                               │
                                             REST
                                               │
                               ┌───────────────▼───────────────┐
                               │         API Gateway           │
                               │       Spring Boot API         │
                               └───────────────┬───────────────┘
                                               │
              ┌────────────────────────────────┼──────────────────────────┐
              │                                │                          │
              ▼                                ▼                          ▼
     ┌─────────────────┐             ┌─────────────────┐        ┌────────────────┐
     │ Repository      │             │ Analysis        │        │ User / Account │
     │ Service         │             │ Service         │        │ Service        │
     └────────┬────────┘             └────────┬────────┘        └───────┬────────┘
              │                               │                         │
              ▼                               ▼                         ▼
       GitHub / Git                 Code Intelligence Model       PostgreSQL
                                              │
                              ┌───────────────┴───────────────┐
                              ▼                               ▼
                           Neo4j                           pgvector
                         Code Graph                       AI Context
                              │                               │
                              └──────────────┬────────────────┘
                                             ▼
                                        AI Service
                                             │
                                             ▼
                                            LLM
```

## V0.1

### Architecture

```tsx
GitHub Repository
       │
       ▼
Repository Ingestion
       │
       ├── Clone / Download
       ├── File discovery
       ├── Language detection
       └── Project structure
       │
       ▼
Tree-sitter Parsing
       │
       ▼
AST Analysis
       │
       ▼
Symbol / Reference Analysis
       │
       ▼
Archyra Intermediate Representation
       │
       ├── Files
       ├── Classes
       ├── Interfaces
       ├── Methods
       ├── Functions
       ├── Imports
       ├── Calls
       ├── Inheritance
       └── Dependencies
       │
       ▼
Graph Builder
       │
       ▼
		 Neo4j
       │
       ▼
Architecture / Relationship API
       │
       ▼
	Frontend
```

### APIs

## 1. Analyze repository

### `POST /api/v1/analyses`

Starts an analysis.

### RequestBody

```
{
  "repositoryUrl": "https://github.com/user/project"
}
```

### Response

```
{
  "analysisId": "a8f31c",
  "status": "QUEUED"
}
```

I would **not** make this endpoint wait until the entire repository has been analyzed.

Repository analysis can become expensive.

---

## 2. Check analysis status

### `GET /api/v1/analyses/{analysisId}`

### PathVariable

```
analysisId
```

### Response

```
{
  "analysisId": "a8f31c",
  "status": "COMPLETED",
  "progress": 100
}
```

When the status is `FAILED`, the response also carries a `failureReason` (a user-safe message). The field is present only for `FAILED`; it is omitted for every other status.

```
{
  "analysisId": "a8f31c",
  "status": "FAILED",
  "progress": 25,
  "failureReason": "Repository is too large"
}
```

Possible statuses:

```
QUEUED
CLONING
PARSING
ANALYZING
BUILDING_GRAPH
COMPLETED
FAILED
NOT_ANALYZED
```

`NOT_ANALYZED` is not a stage of the pipeline: it is a **restored entry** (see "Decision: A returning user gets their repositories back as not-analysed entries"), the link of a repository whose credit an earlier, deleted account had spent. It is neither running nor finished: `progress` is 0, no graph, metadata, AI index or conversation exists, nothing runs, and it is never polled. Every result endpoint (`/repository`, `/files`, `/classes`, `/nodes`, `/graph`, `/ai-index`, `/chat`, `/conversations`) answers it with `409 ANALYSIS_NOT_COMPLETED` ("This repository has not been analysed yet…"), never a 500 or "still running". `POST /api/v1/analyses/{analysisId}/analyze` starts it; `DELETE` removes it.

---

# 3. Get repository information

### `GET /api/v1/analyses/{analysisId}/repository`

Returns things such as:

```
{
  "name": "payment-service",
  "languages": [
    "Java",
    "SQL"
  ],
  "files": 143,
  "classes": 87,
  "methods": 412,
  "technologies": [
    { "name": "Spring Boot", "category": "BACKEND_FRAMEWORK" },
    { "name": "Maven", "category": "BUILD_TOOL" },
    { "name": "PostgreSQL", "category": "DATABASE" }
  ]
}
```

Semantics (V0.1):

- Only a `COMPLETED` analysis has a repository: unknown or malformed ids return `404 ANALYSIS_NOT_FOUND`; an analysis that is still running or `FAILED` returns `409 ANALYSIS_NOT_COMPLETED`.
- `languages`: every language found, whether or not it has an extractor (SQL above has no code nodes), most files first. `files` is the number of files in those languages, from PostgreSQL (`analysis_metadata`).
- `name`, `classes` and `methods` come from the graph and count the repository's own code only (external nodes excluded). `classes` counts `Class` nodes (enums and records included, interfaces not). `methods` counts `Method` and `Function` nodes, because languages without classes have functions only.
- `technologies`: the frameworks, libraries and tools detected from manifests, files and imports (see Technologies), each `{ name, category }`. `category` is the `TechnologyCategory` name: `FRONTEND_FRAMEWORK`, `BACKEND_FRAMEWORK`, `MOBILE`, `DESKTOP`, `AI_ML`, `DATA`, `BLOCKCHAIN`, `DATABASE`, `INFRASTRUCTURE`, `CI_CD`, `BUILD_TOOL`, `TESTING`, `LIBRARY`. The order is stable: by category name, then technology name. The field is always present: an empty array when nothing was detected, never `null` or missing. The evidence file and the ecosystem are not returned. Detection is best effort, so a client must not present the list as complete; one that meets a category it does not know should treat it as `LIBRARY`.
- `languages` is names only. The per-language file counts and the `analysed` flag are stored in `analysis_metadata` but not returned yet, so clients cannot show a per-language breakdown. Exposing them here (extending this response) is the planned fix.

---

# 4. Get architecture graph

### `GET /api/v1/analyses/{analysisId}/graph`

This is the basic V0.1 graph.

### Query parameters

```
?nodeType=CLASS
&relationshipType=DEPENDS_ON
```

Both can be optional.

Example:

```
GET /api/v1/analyses/a8f31c/graph?nodeType=CLASS
```

### Response

```
{
  "nodes": [
    {
      "id": "class-123",
      "type": "CLASS",
      "name": "UserService",
      "file": "src/UserService.java",
      "test": false
    }
  ],
  "edges": [
    {
      "source": "class-123",
      "target": "class-456",
      "type": "DEPENDS_ON"
    }
  ]
}
```

Semantics (V0.1):

- Only a `COMPLETED` analysis has a graph: unknown or malformed ids return `404 ANALYSIS_NOT_FOUND`, an analysis that is running or `FAILED` returns `409 ANALYSIS_NOT_COMPLETED`, and a `nodeType` or `relationshipType` that is not an enum value returns `400 VALIDATION_ERROR` listing the allowed values (case-sensitive, upper case).
- The filters are independent. `nodeType` keeps only nodes of that type. `relationshipType` keeps only edges of that type and does not narrow the nodes. An edge is returned only if both of its ends are returned, so `?nodeType=CLASS` gives the classes and the relationships among them, and no edge points at a missing node. With neither filter the response is the whole graph.
- External nodes (types outside the repository) are never returned, and neither are edges that touch them.
- `file` is left out for nodes that have none (repository, module). Nodes and edges are sorted for a stable response.
- `test` is **always present** (never null or omitted): `true` for code declared in a test file and for a module whose files are all tests. It is computed **at read time from the stored `file` path** by `common/TestPathClassifier`, so it is right on every existing analysis without re-analysis, needs no `/graph` query parameter (the `GraphPremiumGate` is unaffected and every plan has it) and the frontend filters on it client-side. It applies to `Class`, `Interface`, `Method`, `Function` and `File` nodes (by their `file`); a `Module` is a test module only if it has at least one file and every file in it is a test file; the `Repository` is never a test. The same field is on `GET /nodes/{nodeId}`, on every item of `GET /files` and on `GET /files/{fileId}`.
- **What counts as a test** (path and file-name conventions only, first match wins; no annotation or framework detection):

  | # | Rule | Examples |
  | --- | --- | --- |
  | 1 | A `src/main/` directory pair is **never** a test (protects a package called `test` inside real code) | `src/main/java/com/x/test/Util.java` → false |
  | 2 | Test source sets: `src/test/`, `src/<name>Test/`, `src/<name>Tests/`, `src/testFixtures/` | `src/integrationTest/java/Flow.java` → true, `src/contest/App.java` → false |
  | 3 | A directory named `test`, `tests`, `__tests__`, `__test__` or `spec` at any depth (exact, lower case) | `app/__tests__/a.js` → true, `testing/a.py`, `docs/specs/a.md` → false |
  | 4 | A C# test project directory ending in `.Tests`, `.Test`, `.UnitTests` or `.IntegrationTests` | `Shop.Tests/OrderTests.cs` → true |
  | 5 | File names (case-sensitive): Java/Kotlin `*Test`, `*Tests`, `*IT`, `Test*`; Python `test_*.py`, `*_test.py`, `conftest.py`; Go `*_test.go`; JS/TS/Vue/Svelte `*.test.*` and `*.spec.*`; Ruby `*_spec.rb`, `*_test.rb`; C# `*Test.cs`, `*Tests.cs`; PHP `*Test.php`; Solidity `*.t.sol`, `*.test.sol`; Rust `*_test.rs` | `pkg/test_foo.py` → true |
  | 6 | Anything else | not a test |

  Limitation: Rust unit tests written inline with `#[cfg(test)]` are not detected. A null or blank path is not a test.
- Premium gate (V0.5): FREE may send no parameter, `nodeType`, `relationshipType` and `level=BEGINNER`; any other parameter or level is `403 PREMIUM_FEATURE`. The gate exists before the features do: `level` and the V2 parameters are accepted for PREMIUM but not implemented, so they return the same graph. Clients treat them as "coming soon" for every plan until they are built.


### `GET /api/v1/analyses/{analysisId}/nodes/{nodeId}`

Returns information about a class/file/function/etc.

```
{
  "id": "class:com.foo.UserService",
  "type": "CLASS",
  "name": "UserService",
  "qualifiedName": "com.foo.UserService",
  "file": "src/UserService.java",
  "line": 12,
  "endLine": 88,
  "kind": "CLASS",
  "parentId": "file:src/UserService.java",
  "test": false,
  "relationships": {
    "outgoing": { "CONTAINS": 4, "DEPENDS_ON": 2 },
    "incoming": { "DEPENDS_ON": 1 }
  }
}
```

Semantics (V0.1):

- `nodeId` is the id the graph exposes. Ids contain `/`, `#`, `(`, `)` and spaces, so a client percent-encodes the whole id (`file%3Asrc%2Fmain%2FApp.java`); the server accepts an encoded slash (`TomcatConfig`).
- Any node type works. Fields that do not apply are left out: `kind` is the declaration kind of a type (`CLASS`, `ENUM`, `RECORD`, `INTERFACE`, ...) and is absent for methods and functions here (the method lists of `GET /files/{fileId}` do carry it, e.g. `CONSTRUCTOR`), `language` replaces it for a file (display name, e.g. `Java`), `file` is absent for repository and module nodes, `parentId` is the containing node (absent for the repository). `qualifiedName` is present for every node type, including files, modules and the repository.
- `line` and `endLine` are the 1-based first and last line of a class, interface, method or function (`endLine` is inclusive and at least `line`). `endLine` is additive and absent for other node types and for analyses made before it was recorded. A type declared in several pieces (C# `partial`, Go receivers, Rust `impl`, Ruby reopened classes) carries the range of its first piece; each piece keeps its own range in the IR, and the methods of the other pieces carry their own file and lines.
- `test` is always present (see the rules under `GET /graph`); for a module it needs the paths of the module's files, read with the node.
- `relationships` counts relationships by type to and from other nodes of the repository. External nodes are not counted, and types with no relationship are absent. `/nodes/{nodeId}/relationships` (V2) will list them.
- An external node (outside the repository), an unknown id and an id that is not a node id all return `404 NODE_NOT_FOUND`. Unknown or malformed analysis ids return `404 ANALYSIS_NOT_FOUND`, an analysis that is not `COMPLETED` returns `409 ANALYSIS_NOT_COMPLETED`.

---

# 6. Get repository files

### `GET /api/v1/analyses/{analysisId}/files`

Query parameters:

```
?language=Java
&path=src/main
&test=false
&page=0
&size=50
```

All optional. Response:

```
{
  "items": [
    { "id": "file:src/main/App.java", "name": "App.java", "path": "src/main/App.java", "language": "Java", "test": false }
  ],
  "page": 0,
  "size": 50,
  "totalElements": 143,
  "totalPages": 3
}
```

Semantics (V0.1):

- The filters are independent and combine with AND; with neither, every file is listed. Files are sorted by path.
- `language` is a display name (`Java`, `C#`) or constant (`CSHARP`), in any case; an unknown value returns `400 VALIDATION_ERROR` listing the allowed ones.
- `path` matches the file with exactly that path and everything below it, on whole segments (`src/main` does not match `src/mainframe`), case-sensitive. Leading `./` or `/` and trailing `/` are ignored. At most 500 characters.
- `test` (`true` = only test files, `false` = only the others, absent = both; any case) combines with `language` and `path` with AND. Any other value returns `400 VALIDATION_ERROR` listing the allowed values. Every item carries a boolean `test` (rules under `GET /graph`).
- Lists paginate (`page` is zero-based, default size 50, at most 200; anything else is `400`). `totalElements` counts the files that match **all** the filters, over all pages. The `test` filter is applied **before** pagination: because the flag is computed from the path rather than stored, a request with `test` fetches the matching rows (id, name, path and language only, bounded by the ingestion file limits), classifies them in Java and pages the result, so `totalElements` and `totalPages` count the files that pass the filter. Without `test` the paging stays in the database query. `/files` has no premium gate.
- Only files that are part of the graph are listed, i.e. files of analysed languages. Languages that are only counted (SQL, shell, ...) have no files here, although they are in `languages` and `files` of `/repository`.
- Unknown or malformed analysis ids return `404 ANALYSIS_NOT_FOUND`, an analysis that is not `COMPLETED` returns `409 ANALYSIS_NOT_COMPLETED`.

---

# 7. Get a file

### `GET /api/v1/analyses/{analysisId}/files/{fileId}`

Returns metadata and extracted entities.

`fileId` is the file's node id from the `/files` listing (`file:src/main/App.java`), percent-encoded like a `nodeId`.

```
{
  "id": "file:src/main/App.java",
  "name": "App.java",
  "path": "src/main/App.java",
  "language": "Java",
  "test": false,
  "module": { "id": "module:com.example", "type": "MODULE", "name": "com.example", "external": false },
  "classes":    [ { "id": "class:com.example.App", "type": "CLASS", "name": "App", "kind": "CLASS", "line": 5, "parentId": "file:src/main/App.java" } ],
  "interfaces": [],
  "methods":    [ { "id": "method:com.example.App#run()", "type": "METHOD", "name": "run", "line": 8, "parentId": "class:com.example.App" } ],
  "functions":  [],
  "imports":    [ { "id": "external:class:java.util.List", "type": "CLASS", "name": "List", "qualifiedName": "java.util.List", "external": true } ],
  "references": [ { "id": "class:com.example.Order", "type": "CLASS", "name": "Order", "qualifiedName": "com.example.Order", "file": "src/main/Order.java", "external": false } ]
}
```

Semantics (V0.1):

- `test` says whether the file is test code (rules under `GET /graph`); the nested lists do not carry it.
- Everything comes from the graph: `classes`, `interfaces`, `methods` and `functions` are the declarations contained in the file (nested types and their methods included, sorted by line); `parentId` says what contains each.
- `imports` are the `IMPORTS` targets: other files of the repository (`type` `FILE`, with `file`) and external types or modules (`external: true`, `qualifiedName` such as `java.util.List`).
- `references` are the `REFERENCES` targets of the file's declarations (field types, signatures, `new`), excluding types declared in the same file. Targets may be external.
- Every list is present and empty when the file has nothing of that kind (a script has no classes). An id that is not a file of the analysis (unknown, a class id, an external node) returns `404 NODE_NOT_FOUND`.

---

# 8. Get a class

### `GET /api/v1/analyses/{analysisId}/classes/{classId}`

Could return:

```
{
  "id": "class-123",
  "name": "UserService",
  "file": "UserService.java",
  "methods": [...],
  "interfaces": [...],
  "dependencies": [...]
}
```

`classId` is the class's node id (`class:com.foo.UserService`), percent-encoded like a `nodeId`. Example response:

```
{
  "id": "class:com.foo.UserService",
  "name": "UserService",
  "qualifiedName": "com.foo.UserService",
  "kind": "CLASS",
  "file": "src/UserService.java",
  "line": 7,
  "parentId": "file:src/UserService.java",
  "superclasses": [],
  "methods":      [ { "id": "method:com.foo.UserService#find(String)", "type": "METHOD", "name": "find", "line": 9 } ],
  "interfaces":   [ { "id": "interface:com.foo.UserApi", "type": "INTERFACE", "name": "UserApi", "qualifiedName": "com.foo.UserApi", "file": "src/UserApi.java", "external": false } ],
  "dependencies": [ { "id": "interface:com.foo.UserRepository", "type": "INTERFACE", "name": "UserRepository", "qualifiedName": "com.foo.UserRepository", "file": "src/UserRepository.java", "external": false } ]
}
```

Semantics (V0.1):

- `/classes` serves `Class` nodes: classes, enums, records and structs, with `kind` telling which. Interfaces are not classes (an interface id returns `404 NODE_NOT_FOUND`); open them with `/nodes/{nodeId}`.
- `methods` are the methods declared directly in the class (not those of nested classes). `interfaces` are the `IMPLEMENTS` targets and `superclasses` the `EXTENDS` targets (a list, because some languages allow several); both may be external (`external: true`, e.g. `java.io.Serializable`). `dependencies` are the `DEPENDS_ON` targets, which are always classes and interfaces of the repository.
- `parentId` is the enclosing class of a nested class, otherwise the declaring file. Every list is present and empty when there is nothing to list.

---

### Database Architecture

### PostgreSQL

For analysis metadata:

```
analyses
repositories
analysis_metadata
```

### Neo4j

For the actual code graph:

```
(:Repository)
(:Module)
(:File)
(:Class)
(:Interface)
(:Method)
(:Function)
```

with relationships such as:

```
IMPORTS
CONTAINS
CALLS
DEPENDS_ON
EXTENDS
IMPLEMENTS
REFERENCES
```

This is the foundation you **do not want to rebuild later**.

## V0.5

### Architecture

```tsx
                         ┌──────────────┐
                         │   Frontend   │
                         └──────┬───────┘
                                │
                         ┌──────▼───────┐
                         │ Spring Boot  │
                         │ API + Auth   │
                         └──────┬───────┘
                                │
            ┌───────────────────┼───────────────────┐
            ▼                   ▼                   ▼
       User Service       Analysis Service      Admin Service
            │                   │                   │
            └───────────────────┼───────────────────┘
                                ▼
                           PostgreSQL
                                │
                                ▼
                              Neo4j
```

### APIs

## Authentication

```
POST /api/v1/auth/register
POST /api/v1/auth/login
POST /api/v1/auth/logout
```

### `GET /api/v1/auth/me`

Returns the currently authenticated user.

```
{
  "id": "u123",
  "name": "Abhi",
  "email": "..."
}
```

Google OAuth itself can have dedicated auth routes, but I'd let Spring Security handle most of that machinery rather than designing a huge custom authentication API.

#### Implemented in V0.5 (security)

Full spec: `backend/spec/security/spec.md`. How it works, as built:

- **Login methods:** email + password, Google and GitHub (Spring's own `/oauth2/authorization/{google|github}`).
- **Tokens:** a 15-minute access JWT (HS256, `sub` = user id, `roles` claim, never the plan) sent as `Authorization: Bearer ...`, plus an opaque refresh token in an `HttpOnly; SameSite=Strict; Path=/api/v1/auth` cookie, rotated on every use. Presenting an old refresh token revokes the whole login family. Only SHA-256 hashes of refresh, verification and reset tokens are stored.
- **Endpoints under `/api/v1/auth`:** `POST /register`, `/login`, `/refresh`, `/logout`, `/verify-email`, `/resend-verification`, `/forgot-password`, `/reset-password`; `GET /csrf`, `/me`. `/refresh` and `/logout` need the CSRF header (`X-XSRF-TOKEN`, from `GET /csrf`). Register, resend and forgot always answer 202 with the same body, so an email's registration status is never revealed.
- **Registering an address that already has an account** keeps the same `202` and body (a `409 EMAIL_ALREADY_REGISTERED` or an "already registered" message would let anyone test which emails have accounts, so it is deliberately not used). What the owner gets instead happens **asynchronously on the mail executor**, after the response: a *verified* account (password or social) receives an "account already exists" notice with links to `/login` and `/forgot-password` (no token; it names Google/GitHub when the account has no password), at most **one per address per hour** (`RegisterNoticeThrottle`, in memory, keyed by a hash of the address, on top of the per-IP limits); an *unverified* account is a retry of the signup: older verification links are voided and a fresh one is sent, while the stored name and password are **not** replaced (replacing them would let whoever re-registers the address put their own password on the account the real owner then verifies); a *disabled* account gets nothing. Each case writes a `REGISTER_EXISTING_ACCOUNT` audit line with the case and no address or token. The frontend's check-your-inbox screen is worded so it is true for new and existing addresses alike.
- **Social login** ends with a redirect to `{frontend-base-url}/auth/callback` (or `/login?error=<code>`); the SPA's session boot then calls `/auth/refresh` like after any login (the callback page itself never refreshes; see the session-boot decision below). No token ever appears in a URL. A handshake started from Settings is a *link*, not a login, and ends at `/settings` instead (see Linked sign-in methods).
- **Ownership:** an analysis belongs to the user who started it, and to nobody else (admins included). Anything not yours is a 404, so ids cannot be probed.
- **Premium:** enforced on the server from the database plan (never the token). On `GET .../graph`, FREE gets no parameters, `nodeType`, `relationshipType` and `level=BEGINNER`; everything else is `403 PREMIUM_FEATURE`.
- **Errors** keep the `{ code, message }` shape. The complete set the backend emits:
    - 400: `VALIDATION_ERROR` (lists allowed values for an enum parameter), `INVALID_REQUEST_BODY` (missing or malformed JSON), `INVALID_OR_EXPIRED_TOKEN` (verification or reset link)
    - 401: `AUTHENTICATION_REQUIRED` (with `WWW-Authenticate: Bearer`), `INVALID_CREDENTIALS`, `REFRESH_TOKEN_INVALID` (refresh failed; the cookie is cleared)
    - 403: `ACCESS_DENIED`, `CSRF_TOKEN_INVALID`, `EMAIL_NOT_VERIFIED`, `ACCOUNT_DISABLED`, `PREMIUM_FEATURE`, `USAGE_LIMIT_EXCEEDED`
    - 404: `ANALYSIS_NOT_FOUND`, `NODE_NOT_FOUND`, `USER_NOT_FOUND`, `IDENTITY_NOT_FOUND`
    - 409: `ANALYSIS_NOT_COMPLETED`, `ANALYSIS_IN_PROGRESS`, `CANNOT_DISABLE_SELF`, `LAST_ADMIN`, `PROVIDER_ALREADY_LINKED`, `LAST_LOGIN_METHOD`, `SUBSCRIPTION_ACTIVE`, `NO_ACTIVE_SUBSCRIPTION`
    - 400 (billing): `PAYMENT_VERIFICATION_FAILED`, `INVALID_PERIOD`
    - 429: `RATE_LIMITED` (with `Retry-After` in seconds); 503: `SERVICE_BUSY`, `BILLING_UNAVAILABLE`
- **Request and response bodies:** `POST /register` takes `{ name, email, password }`; `POST /login` takes `{ email, password }` and returns `{ accessToken, tokenType: "Bearer", expiresIn }` (seconds); `/refresh` returns the same. `POST /verify-email` takes `{ token }`; `/resend-verification` and `/forgot-password` take `{ email }`; `/reset-password` takes `{ token, newPassword }`. Register, verify, resend, forgot and reset answer `{ message }`. `GET /csrf` returns `{ headerName: "X-XSRF-TOKEN", token }`.
- **Passwords** are hashed with the delegating encoder (bcrypt), so they are limited to 8 to 72 **bytes** (not the 8 to 128 characters of the security spec; the validation message still says 128 characters). A password equal to the email or on a short common list is refused.
- **Deployment notes:** the SPA and the API must share a registrable domain (the refresh cookie is `SameSite=Strict`); behind a proxy use `server.forward-headers-strategy=native`.


- **Linking Google/GitHub from Settings** (`/users/me/linked-identities`, below) is a separate flow from login. The login resolver is unchanged (it still matches by `(provider, providerUserId)`, then by verified email); a link never looks an account up by email.

---

# User

### `GET /api/v1/users/me`

Get current user.

### `PATCH /api/v1/users/me`

### RequestBody

```
{
  "name": "Abhi"
}
```

> **Built in V0.5:** `GET` and `PATCH` (name only: 1 to 100 characters, no control characters) return the same profile as `GET /auth/me`. `plan` is the effective plan (an expired PREMIUM reads as FREE); `role` is what the frontend's admin gate reads:
>
> ```
> {
>   "id": "6f1c…",
>   "name": "Abhi",
>   "email": "…",
>   "role": "USER",
>   "plan": "FREE",
>   "emailVerified": true,
>   "linkedProviders": ["GITHUB"]
> }
> ```

### Linked sign-in methods (Settings)

> **Built:** `GET /api/v1/users/me/linked-identities`, `POST /api/v1/users/me/linked-identities/{provider}/link-intent` and `DELETE /api/v1/users/me/linked-identities/{provider}` (`{provider}` is `google` or `github`, lower case; anything else is `400 VALIDATION_ERROR`). All need a bearer token; `GET /users/me` and its `linkedProviders` are unchanged.
>
> ```
> GET  → { "hasPassword": true, "identities": [ { "provider": "google", "email": "…"|null, "login": null, "linkedAt": "2026-11-19T…Z" } ] }
> POST → { "authorizationUrl": "/oauth2/authorization/google?link_intent=<token>" }   (+ Set-Cookie: link_binding=…)
> DELETE → 204
> ```
>
> - **`hasPassword`** is `users.password_hash IS NOT NULL`. That is reliable: accounts created by a social login have a null hash (never a placeholder), and a social takeover of an unverified account clears it. Sign-in with an unusable dummy hash exists only inside `AppUserDetailsService`.
> - **Starting a link.** `link-intent` creates an `oauth_link_intents` row (`token_hash` unique, `binding_hash`, `user_id`, `provider`, `created_at`, `expires_at` 5 minutes, `consumed_at`): two random 256-bit secrets, only their SHA-256 hashes stored. The token goes in the URL; the binding secret goes in an `HttpOnly; SameSite=Strict; Path=/oauth2/authorization; Max-Age=300` cookie (`link_binding`, `Secure` unless `COOKIE_SECURE=false`). Already linked is `409 PROVIDER_ALREADY_LINKED`; limited per user by `app.security.rate-limit.link-intent-per-user-per-hour` (default 10, `429 RATE_LIMITED`). Expired and used rows are purged lazily and daily.
> - **Browser binding.** `LinkAuthorizationFilter` runs before Spring's authorization-redirect filter on `GET /oauth2/authorization/{provider}`. With `link_intent` it requires a valid, unexpired, unused intent **for that provider** and a matching binding cookie, then consumes the intent, copies `{userId, provider, expiresAt}` into a fresh handshake session and deletes the cookie. Otherwise it redirects to `{frontend-base-url}/settings?link_error=link_expired`. Without this, an attacker could send a victim a crafted `link_intent` URL that attaches the **victim's** Google/GitHub identity to the **attacker's** account. A request without `link_intent` clears any link context left in the session.
> - **Link mode.** The presence of that session context is the only thing that makes the callback a link. The user-info services then return a `LinkPrincipal` (provider id, email, GitHub login) and **never call the account resolver**, so nothing is created, matched by email or taken over; the provider's email need not be verified (it is display-only and never changes the account email). `OAuth2LinkHandler` resolves the user strictly from the session, issues no tokens or cookies, destroys the session, and redirects to `/settings?link=ok&provider=<p>` or `/settings?link_error=<code>`, where `<code>` is one of `oauth_cancelled`, `oauth_failed`, `oauth_account_disabled`, `identity_already_linked` (the identity belongs to another account; nothing changes and the owner is not named), `provider_already_linked` (this user already has a different identity of that provider), `link_expired` (also re-checked against the deadline stored in the session). Linking the same identity again is a success.
> - **Schema:** `linked_identities` gains nullable `provider_login` and a unique `(user_id, provider)`; `provider_email` becomes nullable (a startup step drops the old NOT NULL, because `ddl-auto=update` never relaxes a constraint). `created_at` was already there and is the "linked on" date.
> - **Unlink.** `404 IDENTITY_NOT_FOUND` if not linked; `409 LAST_LOGIN_METHOD` if it would leave the account with no password and no other identity. Link and unlink both take a pessimistic lock on the user row, so two concurrent unlinks cannot both pass that check.
> - **Notification emails.** A link and an unlink each send one notice (provider, time, a "wasn't you? reset your password" link to `/forgot-password`, no token) **after the transaction commits**; a mail failure is logged and never fails the operation.
> - **Set a password** for an OAuth-only user is not built; they use Forgot password, which works for an account without a password (`AccountEmailFlows.forgotPassword` only needs an enabled account, and the reset sets the first password).
> - Link and unlink never touch the refresh cookie or refresh-token families.

### Change password (Settings)

> **Built:** `POST /api/v1/users/me/password` (bearer token).
>
> ```
> POST { "currentPassword": "…", "newPassword": "…" }
> 200  → { "accessToken": "…", "tokenType": "Bearer", "expiresIn": 900 }   (+ Set-Cookie: refresh_token=…)
> ```
>
> - **The current password is required**, even with a valid access token, so a stolen token alone cannot take the account over. A wrong one is `400 INCORRECT_PASSWORD` and counts like a failed login: the same lockout (5 attempts, 15 minutes), so the form cannot be used to guess the password. While the account is locked the current password is not checked and the answer is the same `INCORRECT_PASSWORD`.
> - **The new password** follows `PasswordPolicy` (`400 VALIDATION_ERROR`) and must differ from the current one. Messages never echo either password.
> - **Sessions.** One transaction sets the new hash (and clears any lockout), revokes every refresh-token family of the user and starts a new one for the caller, whose cookie the response replaces. The browser that changed the password stays signed in; every other device has to sign in again once its access token (15 minutes, stateless) runs out.
> - **No password yet** (an account that only signs in with Google or GitHub): `409 NO_PASSWORD_SET`. Setting a *first* password needs proof of the inbox, so it stays on Forgot password. The Settings section shows that instead of the form when `linked-identities.hasPassword` is false.
> - **Notice email** (`EmailService.sendPasswordChangedNotice`: when, "wasn't you? reset your password" link to `/forgot-password`, no token) after the commit; a mail failure is logged and never fails the change. Audit: `PASSWORD_CHANGED`, `PASSWORD_CHANGE_REFUSED`, `ACCOUNT_LOCKED`.
> - No dedicated rate limit: the lockout bounds guessing. Code: `auth/PasswordController`, `auth/PasswordChangeService`.

### Delete account (Settings → Danger zone)

> **Built:** three bearer-authenticated routes (`auth/AccountDeletionController`). Success is `204` and clears the refresh cookie (every session of the user is gone, and the access token stops working at once). All three are rate limited per client IP with the existing buckets (`/delete` and `/delete-confirm` share the login bucket, `/delete-request` the sensitive-email one).
>
> ```
> POST /api/v1/users/me/delete          { "password": "…" }          → 204   (account with a password)
> POST /api/v1/users/me/delete-request                              → 202 { "message": … }   (account without a password: emails the link)
> POST /api/v1/users/me/delete-confirm  { "token": "…" }            → 204   (account without a password)
> ```
>
> - **Errors:** `401 INVALID_CREDENTIALS` (wrong password; counts towards the lockout, and while locked the password is not checked), `400 DELETE_METHOD_MISMATCH` (the wrong route for the account type), `400 INVALID_OR_EXPIRED_TOKEN` (unknown, expired, used, voided by a newer request, or someone else's token, which stays usable for its owner), `409 LAST_ADMIN` (the last enabled administrator), `409 ANALYSIS_IN_PROGRESS` (an analysis is still running), `401` for a repeated call after the account is gone, `403 ACCOUNT_DISABLED`.
> - **The link** goes to the account's verified address: `{frontend-base-url}/settings/delete-confirm?token=…`; a newer request voids the older link.
> - **What is deleted:** the user row, linked identities, refresh tokens, one-time tokens, OAuth link intents, `user_usage`, and every analysis with its Neo4j graph, metadata, AI index, chunks, conversations and messages. **What is kept:** the usage ledger (see "Decision: Deleting an account keeps a usage ledger"): keyed hashes, the used counts, and the canonical URL of each repository that still holds a credit (the link only: no graph, code, chunks, answers, conversations, email, user id or analysis id). If the person comes back, those repositories return as not-analysed entries. A "your account was deleted" email goes to the address held before the deletion (after commit; a mail failure never fails the deletion).
> - Audit: `ACCOUNT_DELETED` (user id, no email), `ACCOUNT_DELETE_REQUESTED`, `ACCOUNT_DELETE_REFUSED`, `ACCOUNT_LOCKED`.

---

# Analysis history

This is what I previously called repository management.

### `GET /api/v1/analyses`

Query parameters:

```
?page=0
&size=20
&status=COMPLETED
```

Returns the user's previous analyses.

### `DELETE /api/v1/analyses/{analysisId}`

Deletes an analysis.

### `POST /api/v1/analyses/{analysisId}/analyze`

Analyses a restored `NOT_ANALYZED` entry with the credit it already holds. Owner only (another user's id and an unknown id are the same `404 ANALYSIS_NOT_FOUND`). Returns `202 { "analysisId", "status": "QUEUED" }`; `analysisId` is the **same** row, not a new one.

- **Charges nothing:** the credit was spent by the deleted account and came back with the entry (`quota_charged` stays true), so the used count does not change and no headroom is needed (a user at the limit can analyse every entry). It still goes through the `CREATE_ANALYSIS` rate limiter and the executor queue handling.
- **Atomic:** one guarded `UPDATE ... SET status = QUEUED WHERE id = ? AND owner = ? AND status = NOT_ANALYZED`, under the user's usage-row lock (so it cannot interleave with a registration or an account deletion). Of two simultaneous calls exactly one starts a pipeline run; the other gets `409 ANALYSIS_NOT_RESTORABLE`, as does any analysis that is not `NOT_ANALYZED` (queued, running, completed or failed).
- **Queue full:** the entry is put back to `NOT_ANALYZED` (nothing refunded, nothing failed) and the answer is `503 SERVICE_BUSY`; the user keeps the entry. If the run later fails, the ordinary rule applies unchanged: the credit goes back once and the row ends `FAILED`.
- `POST .../reanalyze` of a `NOT_ANALYZED` entry is refused (`409 ANALYSIS_NOT_COMPLETED`): it would charge a second credit.

### `POST /api/v1/analyses/{analysisId}/reanalyze`

Starts another analysis of the repository.

Returns `202 { "analysisId", "status" }`, the same shape as `POST /api/v1/analyses`. `analysisId` is the id of the **new** analysis.

This is enough. You don't need a massive "repository management" subsystem.

> **Built in V0.5:** `GET /api/v1/analyses` (the caller's own, newest first, `page` and `size` (default 50); no `status` filter yet) and `DELETE /api/v1/analyses/{analysisId}` (204; 409 `ANALYSIS_IN_PROGRESS` while it runs). The list returns:
>
> ```
> {
>   "items": [
>     { "analysisId": "a8f31c…", "repositoryUrl": "https://github.com/user/project", "status": "COMPLETED", "progress": 100, "createdAt": "2026-11-18T07:36:26Z" }
>   ],
>   "page": 0, "size": 20, "totalElements": 1, "totalPages": 1
> }
> ```
>
> A restored entry appears in the list with `"status": "NOT_ANALYZED"` and `"progress": 0`. `DELETE /analyses/{id}` accepts it (it is not in progress) and, like any deletion, returns exactly one credit to a FREE user through the guarded refund; PREMIUM returns nothing (still counted).
>
> Items carry no repository name or languages; neither does `GET /analyses/{analysisId}`, which has no `repositoryUrl` either, so a client that opens an analysis directly finds its URL in the history list. 
>
> **Built in V0.5:** `POST /api/v1/analyses/{analysisId}/reanalyze`.
>
> - **Same path as a new analysis.** It reads the repository URL of the caller's own analysis (anything else is 404 `ANALYSIS_NOT_FOUND`) and goes through `AnalysisRegistrar`, so it uses the same per-user lock, rate limit (`RATE_LIMITED`), usage charge (403 `USAGE_LIMIT_EXCEEDED` for a free user at the limit, never for PREMIUM) and executor rejection handling (503 `SERVICE_BUSY`, the new analysis is marked `FAILED` and its unit returned) as `POST /analyses`. No plan gate: every plan can re-run.
> - **A new analysis, then a replacement.** The re-run is a new analysis with a new id (`analyses.replaces_analysis_id` points at the old one). When it reaches `COMPLETED`, the old analysis (graph, metadata and row) is deleted, for every plan, since an analysis costs no AI or other paid resource. Clients should switch to the new id. A failed or rejected re-run leaves the old analysis and its results untouched. If deleting the old one fails, it stays and the user can delete it. Deleting it returns its credit to a free user, like any deletion (see Usage), so a completed re-run costs a free user nothing in the end.
> - **Concurrency and duplicates.** If the repository is already being analysed by this user (the analysis itself or a newer one, in `QUEUED` through `BUILDING_GRAPH`), the running analysis is returned, free of charge and with no new pipeline. Parallel re-runs of one analysis therefore produce one new analysis, one charge and one pipeline. Re-running a `FAILED` analysis is a retry that replaces the failed record.

---

# Usage

### `GET /api/v1/usage`

Authenticated. The user is always the caller (taken from the security context): there is no `userId` parameter, and nothing in a request can change a counter. Reading never creates rows or takes locks; a user with no row sees `used: 0`. Returns one entry per counted usage type. Since "bring your own key" (2026-12-07) that is only `REPOSITORY_ANALYSIS`: Ask AI has no allowance, so there is no `AI_QUERY` entry and no `resetsAt`:

```
{
  "plan": "FREE",
  "usage": [
    { "usageType": "REPOSITORY_ANALYSIS", "used": 3, "limit": 5, "remaining": 2, "limitReached": false }
  ]
}
```

For a PREMIUM user `limit` and `remaining` are `null` (present, not omitted, not `-1`) and `limitReached` is `false`; `used` is still the true count:

```
{ "usageType": "REPOSITORY_ANALYSIS", "used": 12, "limit": null, "remaining": null, "limitReached": false }
```

`remaining = max(limit - used, 0)` and `limitReached = used >= limit` for FREE. `plan` is the effective plan (an expired PREMIUM shows `FREE`).

> **Built in V0.5** (`usage/` package):
>
> - **Lifetime allowance (analyses).** (2026-12-07: the weekly Ask AI allowance described in this list was removed by "Decision: Ask AI with the user's own key"; Ask AI is not counted.) A free user gets `archyra.usage.free-tier.repository-analysis-limit` analyses (default 5) in total, not per month, and nothing resets. The counter is `used_count` in `user_usage`, one row per user and usage type, created on first use. The limits come from configuration only (`archyra.usage.free-tier.*`; a missing or negative value fails startup). `AI_QUERY` counts Ask AI questions (see Ask AI) and is **weekly**: `AI_LIMIT` (default 15) per week, starting again every Monday 00:00 in `USAGE_RESET_ZONE` (see "Decision: Ask AI questions are a weekly allowance"); a unit is reserved before the model is called and returned once if the answer fails (only inside the week it was charged in); cached answers are free.
> - **When a unit is consumed.** `AnalysisService.createAnalysis` calls `AnalysisRegistrar.registerOrReuse`, one short transaction that commits before the background pipeline starts. Every analysis creation goes through it (`reanalyze` uses the same registrar).
> - **Locking.** The transaction first creates the user's counter row if needed (`INSERT ... ON CONFLICT DO NOTHING`, so concurrent first requests cannot violate the unique constraint) and then locks it with `SELECT ... FOR UPDATE` (waiting at most 5 s, then `503 SERVICE_BUSY`). That serializes all analysis creation of one user, and only that user, and makes the duplicate check, the limit check, the increment and the insert race-free. Premium users take the same lock so that their counter stays exact. A guarded `UPDATE ... WHERE used_count < :limit` would solve the limit race but not the duplicate-request race, which needs the same serialization anyway.
> - **Duplicates.** Under that lock, a request for a repository URL (compared exactly as validated) that the same user already has in `QUEUED`, `CLONING`, `PARSING`, `ANALYZING` or `BUILDING_GRAPH` returns that analysis (same `202 { analysisId, status }` shape), starts no pipeline and charges nothing. This check runs before the limit check, so a user at 5/5 who resubmits a running URL gets it back instead of a 403. A `COMPLETED` or `FAILED` analysis is not a duplicate: running it again is a new charge.
> - **Limit.** A FREE user with `used_count >= limit` gets `403 USAGE_LIMIT_EXCEEDED` (`{ "code", "message" }`, the message names the configured limit) and no analysis row is created. 403 matches `PREMIUM_FEATURE`: a lifetime limit is not a "retry later" situation, which is what the `429` of `RATE_LIMITED` means.
> - **Premium.** A PREMIUM user (from `User.effectivePlan`, read from the database, never the token) is never blocked, and the counter is still kept. Premium feature gating (`PREMIUM_FEATURE`) is unchanged.
> - **Downgrade (intentional).** `used_count` is everything the user ever consumed. A former premium user with 12 analyses who is back on FREE is already over the limit: `used: 12, limit: 5, remaining: 0, limitReached: true`, and blocked until the limit is raised. For Ask AI the same holds within the current week (a former premium user who asked 20 questions this week is over the limit until Monday 00:00 in the reset zone, then at 0).
> - **Deleting gives the credit back (FREE users).** When an analysis is deleted (`DELETE /analyses/{id}`, or replaced by a completed re-run), a user who is held to the free limit (FREE, or an expired PREMIUM) gets its credit back: `used` goes from 4 to 3 and they can analyze another repository. It is the same guarded refund as above, in the same transaction as the row delete, so it returns at most one credit per analysis: an analysis that did not consume one (a `FAILED` one, whose credit already came back, one from before usage tracking, or one that was never charged) returns nothing, and neither does deleting it again. A PREMIUM user's delete returns nothing, so their recorded count stays true if they later downgrade. The counter therefore equals the number of kept, charged analyses of a free user. Re-running at the limit is still refused, because the new analysis is charged before the old one is replaced.
> - **Deleting the account keeps the consumption.** `usage_ledger` remembers the per-type `used_count` under keyed hashes of the email and linked identities, and a user created later (registration, a first social sign-in, or an identity linked to an existing account) gets at least those counts back, plus the repositories those credits were spent on as `NOT_ANALYZED` entries (analysing one uses its credit and charges nothing; deleting one returns it to a FREE user). A returning user is FREE. See "Decision: Deleting an account keeps a usage ledger", "Decision: A returning user gets their repositories back as not-analysed entries" and User → Delete account.
> - **Refunds.** A unit goes back exactly once when the pipeline ends an analysis as `FAILED` (every failure path), when the executor rejects the submission (`503 SERVICE_BUSY`; the row stays as `FAILED`), and, at startup, for analyses interrupted by a restart or failed with a refund that did not go through. `FAILED` and the refund are written in one transaction, so a client that sees `FAILED` already has its unit back. `analyses.quota_charged` and `quota_refunded` make it idempotent: `UPDATE analyses SET quota_refunded = true WHERE id = ? AND quota_charged AND NOT quota_refunded` lets only the first caller go on to the guarded `used_count - 1` (`used_count > 0`, plus a `used_count >= 0` check constraint). A `COMPLETED` analysis is never refunded by the pipeline. Analyses from before this feature have `quota_charged = false`, so they can never trigger a refund, and users start at `used = 0` (no backfill).

---

# Billing

Premium through Razorpay (see "Decision: Premium through Razorpay"). Every route needs a bearer token and acts on the caller, except the webhook. Times are ISO-8601 instants; amounts are paise.

| Method and path | Purpose |
| --- | --- |
| `GET /api/v1/billing/plans` | `{ enabled, keyId (null while off), currency, prices: [{ period, amountPaise, display, autoRenewAvailable }], free: { repositoryAnalyses }, premium: { ... null = unlimited }, aiQuestionsPerMinute, keepRepositories, graceDays, reminderDays }` (Ask AI has no allowance on any plan: users bring their own key; `aiQuestionsPerMinute` is the rate limit every plan has) |
| `GET /api/v1/billing/status` | `{ plan, effectivePlan, planExpiresAt, state, autoRenew: { active, period, cancelAtCycleEnd, nextChargeAt }, grace: { endsAt, repositoriesAtRisk } \| null }`. `state`: `NONE` (never had Premium), `ACTIVE`, `EXPIRING` (ends within `reminderDays` and will not renew), `GRACE` (ended, repositories not deleted yet), `LAPSED` (had Premium, the grace period is over). `grace` only for EXPIRING and GRACE |
| `GET /api/v1/billing/retention` | `{ keep, kept: [...], atRisk: [...] }`, items `{ analysisId, repositoryUrl, lastActivityAt, status }`: the same choice the deletion makes |
| `GET /api/v1/billing/payments?page&size` | The caller's payments, newest first (`size` 1 to 100): `{ items: [{ id, mode, period, amountPaise, currency, status, createdAt, paidAt, extendedTo }], page, size, totalElements, totalPages }` |
| `POST /api/v1/billing/orders` | `{ "period": "MONTHLY" \| "YEARLY" }` → `{ orderId, amount, currency, keyId, paymentId }`. The amount is the configured price |
| `POST /api/v1/billing/orders/verify` | `{ razorpayOrderId, razorpayPaymentId, razorpaySignature }` → the new status. Wrong signature, unknown or someone else's order: `400 PAYMENT_VERIFICATION_FAILED` (each call counts towards a rate limit) |
| `POST /api/v1/billing/subscriptions` | `{ "period" }` → `{ subscriptionId, keyId, period, amount, currency }`. `409 SUBSCRIPTION_ACTIVE` while one will charge again |
| `POST /api/v1/billing/subscriptions/verify` | `{ razorpaySubscriptionId, razorpayPaymentId, razorpaySignature }` → the status; the first charge is applied here or by the webhook, once |
| `POST /api/v1/billing/subscriptions/cancel` | At the end of the cycle → the status. `409 NO_ACTIVE_SUBSCRIPTION` when none |
| `POST /api/v1/billing/webhook` | Public (no token, CSRF-exempt). Signature over the raw body first (`X-Razorpay-Signature`), at most 64 KiB, deduplicated by `X-Razorpay-Event-Id`; `200` at once, a bare `400` for anything refused, unknown events acknowledged. Handles `payment.captured`, `order.paid`, `payment.failed`, `subscription.authenticated`, `.activated`, `.charged`, `.pending`, `.halted`, `.cancelled`, `.completed`, `refund.processed` |

Errors: `503 BILLING_UNAVAILABLE` (Razorpay not configured or unreachable; nothing charged), `400 PAYMENT_VERIFICATION_FAILED`, `409 SUBSCRIPTION_ACTIVE`, `409 NO_ACTIVE_SUBSCRIPTION`, `400 INVALID_PERIOD`; `429 RATE_LIMITED` (order and subscription creation and verify per user, the webhook per IP).

Tables: `payments` (`id` = the Razorpay receipt, `user_id`, `mode`, `period`, `amount_paise`, `currency`, `status` CREATED/PAID/FAILED/REFUNDED, unique `razorpay_order_id` and `razorpay_payment_id`, `razorpay_subscription_id`, `paid_at`, `extended_from`, `extended_to`, `created_at`), `subscriptions` (one per user: `razorpay_subscription_id` unique, `razorpay_plan_id`, `period`, `status`, `cancel_at_cycle_end`, `current_end`), `webhook_events` (`event_id`, `type`, `received_at`, `processed_at`), `billing_notices` (unique `user_id, kind, period_end`; kind REMINDER, EXPIRED, DELETED), and `analyses.last_activity_at`.

---

# Admin APIs

These should be protected by an `ADMIN` role.

### `GET /api/v1/admin/users`

Query parameters:

```
?page=0
&size=50
```

> **Built in V0.5:** pages of `{ items, page, size, totalElements, totalPages }` (newest accounts first, `size` 1 to 200). Each item, also returned by `GET /admin/users/{userId}` and the status `PATCH`:
>
> ```
> {
>   "id": "6f1c…", "name": "…", "email": "…", "role": "USER", "plan": "FREE", "planExpiresAt": null,
>   "emailVerified": true, "enabled": true, "locked": false,
>   "createdAt": "2026-11-17T10:00:00Z", "lastLoginAt": "2026-11-18T07:00:00Z", "linkedProviders": []
> }
> ```
>
> `planExpiresAt` and `lastLoginAt` are `null` when unset. An unknown user id is `404 USER_NOT_FOUND`.

### `GET /api/v1/admin/stats`

Returns things like:

```
{
  "totalUsers": 1240,
  "activeUsers": 438,
  "premiumUsers": 82,
  "totalAnalyses": 3612
}
```

> **Built in V0.5:** each value is a database `count` query. `activeUsers` is enabled accounts that signed in during the last 30 days (`lastLoginAt`), `premiumUsers` counts PREMIUM plans that have not expired (same rule as `User.effectivePlan`), and `totalAnalyses` counts every analysis whatever its status. ADMIN only.

### `GET /api/v1/admin/ai/providers`

ADMIN only (the route rule, re-checked in the database like the other admin routes). The providers users may bring a key for, with counts only (since "bring your own key"; it showed the server's provider chain before 2026-12-07):

```
[ { "id": "anthropic", "displayName": "Anthropic (Claude)", "defaultModel": "claude-haiku-5-5", "usersWithKey": 12, "invalidKeys": 1 },
  { "id": "gemini", "displayName": "Gemini", "defaultModel": "gemini-3.6-flash", "usersWithKey": 40, "invalidKeys": 3 } ]
```

`usersWithKey` counts the users with a key for that provider, `invalidKeys` those whose key the provider refused the last time. Never a key, a key fragment, a `last4` or a ciphertext.

### `GET /api/v1/admin/users/{userId}`

### `PUT /api/v1/admin/users/{userId}/plan`

> **Built (billing):** `{ "plan": "FREE" | "PREMIUM", "expiresAt": "<instant>" | null }`, ADMIN only (re-checked in the database), audited as `PLAN_CHANGED` with the administrator as actor; returns the admin user item. PREMIUM may end at a future instant or never (null); FREE takes no end; an end in the past is `400 VALIDATION_ERROR`. The user row is locked, so it serialises with a payment being applied. The tool for refunds, chargebacks (Razorpay refunds never shorten Premium by themselves) and manual grants.

### `PATCH /api/v1/admin/users/{userId}/status`

RequestBody:

```
{
  "enabled": false
}
```

> **Built in V0.5:** `GET /admin/users`, `GET /admin/users/{userId}` and this `PATCH`. Disabling ends all of the user's sessions, and an admin cannot disable themselves or the last enabled admin (409 `CANNOT_DISABLE_SELF` / `LAST_ADMIN`). `GET /admin/stats` is built (below); `GET /usage` is built (see Usage). Also built: `GET` and `PATCH /api/v1/users/me` (name only).

---

## V1

### Architecture

```tsx
                         User Question
                              │
                              ▼
                         Spring Boot
                              │
                              ▼
                         AI Service
                         /         \
                        /           \
                       ▼             ▼
                  Neo4j Graph     pgvector
                       │             │
                       └──────┬──────┘
                              ▼
                         Context Builder
                              │
                              ▼
                             LLM
                              │
                              ▼
                          AI Answer
```

### APIs

## Ask AI

All routes need a bearer token. An analysis is visible only to its owner (404 for anything else, admins included) and conversations belong to the user who created them (`404 CONVERSATION_NOT_FOUND`, admins included). Lists paginate with zero-based `page` and `size` (default 50, at most 200; out of range is `400 VALIDATION_ERROR`). Errors are `{ code, message }`; messages never echo user input or a provider's response.

### `GET /api/v1/analyses/{analysisId}/ai-index`

Whether Ask AI can answer about this analysis. `409 ANALYSIS_NOT_COMPLETED` while it runs.

```
{ "status": "READY", "chunkCount": 412, "embeddedCount": 412, "embeddingModel": "all-MiniLM-L6-v2",
  "retryable": false, "reason": null, "indexedAt": "2026-11-19T10:00:00Z" }
```

`status` is `NOT_INDEXED` (analysed before Ask AI existed: show "Re-analyze to enable Ask AI"), `INDEXING`, `READY`, `FAILED` or `EMPTY` (only test code). `retryable` is true only for `FAILED` with chunks. `reason` is a safe message for `FAILED` and `EMPTY`, or a note on a `READY` index that covers only part of a large repository.

### `POST /api/v1/analyses/{analysisId}/ai-index`

Retries a `FAILED` index for free. `202` with the same body when it starts, `200` unchanged for `INDEXING`, `READY` and `EMPTY`, `409 AI_REANALYZE_REQUIRED` for `NOT_INDEXED` and for a `FAILED` index with no chunks (a chunk-capture failure needs a new analysis).

### `POST /api/v1/analyses/{analysisId}/chat`

```
{ "message": "How does authentication work in this repository?", "conversationId": "...optional..." }
```

`message` is 1 to 2000 characters after trimming. Without `conversationId` a conversation is created, titled from the first 60 characters of the question (cut at a word).

```
{
  "conversationId": "7c0e...", "messageId": "b19a...",
  "answer": "Login goes through [1], which delegates to [2]...",
  "sources": [
    { "ref": 1, "type": "CLASS", "id": "class:com.foo.SecurityConfig", "name": "SecurityConfig",
      "file": "src/main/java/com/foo/SecurityConfig.java", "line": 12, "endLine": 88, "excerpt": "...first lines of the chunk..." },
    { "ref": 2, "type": "METHOD", "id": "method:com.foo.AuthService#login(String)", "name": "login",
      "file": "...", "line": 41, "endLine": 77, "excerpt": null }
  ],
  "cached": false, "provider": "gemini", "providerName": "Gemini"
}
```

`answer` is Markdown (never HTML). `ref` matches the `[n]` markers in `answer`, already renumbered by first appearance; `excerpt` is the first lines of the chunk the model saw, or `null` for a node known only from a graph fact; a graph fact cites both its nodes (one source per node, under the ref that first cited it). `type` is any node type: an overview answer cites the `REPOSITORY` node (its excerpt is the README text) and `MODULE` nodes. Every source id is a node of this analysis, verified in Neo4j before the response is sent; a citation the model invented is dropped, and an answer with no citations has `sources: []`. `provider` is the id of the provider that answered (free-form: the chain is configuration, never switch on it) and `providerName` its display name, for people. `cached: true` means the same question in the same situation (the same provider and model included) was answered before: no provider was called and `provider` is the one that answered then. `provider` and `providerName` are the user's provider (its display name from the server's configuration).

Errors: `400 VALIDATION_ERROR` (blank or too long message, malformed `conversationId`), `404 ANALYSIS_NOT_FOUND`, `404 CONVERSATION_NOT_FOUND` (not yours, another analysis, deleted), `409 ANALYSIS_NOT_COMPLETED`, `409 AI_NOT_READY` (read `GET ai-index` for the state), `409 CONVERSATION_FULL` (100 messages), `409 CONVERSATION_BUSY` (a question of this conversation is still being answered), `409 TOO_MANY_CONVERSATIONS` (50 per analysis), `422 QUESTION_NOT_ANSWERABLE` (nothing in this repository relates to the question: never sent to a provider, not counted, nothing stored, but it still takes one token of the rate limit; the body is fixed text that never echoes the question), `429 RATE_LIMITED` (10 questions a minute per user, every plan, with `Retry-After`), `409 AI_KEY_REQUIRED` (the user has no provider key: nothing is sent), `409 AI_KEY_REJECTED` (the user's provider refused the key, now or earlier: it is `INVALID` until replaced), `429 PROVIDER_RATE_LIMITED` (the user's provider rate-limited the key; its `Retry-After` when it sent one), `402 PROVIDER_QUOTA_EXHAUSTED` (the provider account behind the key has no credit or quota), `502 PROVIDER_UNAVAILABLE` (timeout, 5xx, an empty answer or a model the provider does not know), `503 SERVICE_BUSY`. Nothing is ever charged (users pay their own provider), no failure is retried on another provider, and the frontend keeps the user's text on every failure. (Until 2026-12-07 there were also `403 USAGE_LIMIT_EXCEEDED` with `resetsAt` and `503 AI_UNAVAILABLE`.)

---

# AI provider key ("bring your own key")

All routes need a bearer token and act on the caller only (no user id in any path); the key service re-checks in the database that the account is enabled (`403 ACCOUNT_DISABLED`) and verified (`403 EMAIL_NOT_VERIFIED`). No response ever contains a key. See "Decision: Ask AI with the user's own key".

| Method and path | Purpose |
| --- | --- |
| `GET /api/v1/ai/providers` | The providers a user may choose: `[{ id, displayName, keyUrl, defaultModel, freeTierNote }]`, by display name. `keyUrl` is https (where to create a key); `freeTierNote` is one sentence or `null`. The frontend shows only these: no provider name or link is in its code |
| `GET /api/v1/ai/key` | `{ configured, provider, displayName, last4, model, status, lastCheckedAt, lastUsedAt }`; without a key `configured: false` and the rest `null`. `status` is `VALID` or `INVALID`; `model` is `null` for the provider's default |
| `PUT /api/v1/ai/key` | `{ provider, apiKey, model? }`: trimmed, 8 to 512 printable characters, `model` matching `[A-Za-z0-9][A-Za-z0-9._:/@+-]{0,99}`, then checked with one real call to that provider before anything is stored; replaces any key; returns the same body as `GET`. `400 VALIDATION_ERROR` (input), `400 INVALID_API_KEY` (the provider refused the key), `400 INVALID_MODEL` (the provider refused the typed model), `502 PROVIDER_UNREACHABLE` (no answer): nothing is saved in any of them |
| `POST /api/v1/ai/key/test` | Checks the stored key again and records `VALID`/`INVALID` and `lastCheckedAt`; `409 AI_KEY_REQUIRED` without a key, `502 PROVIDER_UNREACHABLE` changes nothing |
| `DELETE /api/v1/ai/key` | `204`, also when there was none. Ask AI is locked again |

`PUT` and `POST /test` are limited to 5 a minute per user **and** 5 a minute per IP (`429 RATE_LIMITED`), because each calls a provider with a key.

---

# Conversation history

### `GET /api/v1/analyses/{analysisId}/conversations`

A page of `{ "id", "title", "createdAt", "updatedAt", "messageCount" }`, newest activity first. `messageCount` counts answered questions and their answers.

### `POST /api/v1/analyses/{analysisId}/conversations`

Empty body. `201 { "id", "title": "New conversation", "createdAt", "updatedAt", "messageCount": 0 }`. Needs a `COMPLETED` analysis; `409 TOO_MANY_CONVERSATIONS` at the limit. The title is set automatically on the first question; there is no rename in V1.

### `DELETE /api/v1/conversations/{conversationId}`

`204`; another user's or an unknown id is `404 CONVERSATION_NOT_FOUND`; a conversation with a question being answered is `409 CONVERSATION_BUSY`. Deleting never gives questions back: the question stays counted for the week it was asked in.

### `GET /api/v1/conversations/{conversationId}/messages`

A page, oldest first, of `{ "id", "role": "USER|ASSISTANT", "content", "sources", "provider", "providerName", "cached", "createdAt" }`; `sources`, `provider` and `providerName` exist only on assistant messages, and a question that is still being answered is never listed.

---

# Architecture explanation

### `GET /api/v1/analyses/{analysisId}/architecture`

Returns the AI-generated interpretation of the architecture.

For example:

```
{
  "architecture": "Layered Architecture",
  "confidence": 0.91,
  "description": "...",
  "layers": [...]
}
```

The confidence/evidence concept is important because Archyra shouldn't pretend that architecture detection is mathematically certain.

---

# AI file/class explanation

### `POST /api/v1/analyses/{analysisId}/explain`

### RequestBody

```
{
  "nodeId": "class-123",
  "level": "INTERMEDIATE"
}
```

This also gives you a foundation for V3.

### Frontend

```tsx
Dashboard
   │
   └── Repository
          │
          ├── Overview
          ├── Architecture
          ├── Files
          ├── Relationships
          └── Ask AI
```

> **Built in V0.5 (ahead of V1):** this structure exists in `frontend/` against the real API: dashboard (submit, history, usage), the polling progress view, the five repository tabs (Ask AI, which was a "coming soon" page then and is now the working chat described below), settings, and the admin area (`/admin/stats`, `/admin/users`, `/admin/users/{userId}`, shown only when `/users/me` says `ADMIN`). The Vite dev server proxies `/api`, `/oauth2` and `/login/oauth2` (keeping the browser's `Host`, adding `X-Forwarded-*`), so in development Google and GitHub redirect to `http://localhost:5173/login/oauth2/code/{google,github}` (verified from the real authorization redirect; `OAuth2RedirectUriHttpTest` and an e2e test guard it). Those URIs must be what the providers have registered: a **Google** web client can list several authorized redirect URIs (add the `:5173` one next to any `:8080` one), but a **GitHub OAuth App holds exactly one** callback URL, so it can serve the proxy flow *or* direct `:8080` use, not both (use a second OAuth App and separate `GITHUB_CLIENT_ID`/`GITHUB_CLIENT_SECRET` in `backend/.env` if both origins are ever needed). Always browse via `http://localhost:5173`, never `127.0.0.1`. A `redirect_uri_mismatch` is a provider-console setting, not a code defect. The session boot (csrf → refresh → `/users/me`, one single flight per page load with a 10 s timeout and a retry screen) is the only code that hydrates a session, including after a Google/GitHub redirect. Settings has a *Sign-in methods* section to link and unlink Google and GitHub, a *Password* section to change the password, and a *Danger zone* to delete the account (a confirm dialog that says what is deleted and that usage is not reset, gated by typing `DELETE` and the password; an account without a password gets an emailed link that opens `/settings/delete-confirm`; success ends the session and shows an "Account deleted" notice on the landing page). The Architecture tab opens on **modules joined by `DEPENDS_ON`** when a URL has no `nodes`/`edges` parameter and the repository has at least two working modules joined by an edge (otherwise on classes and interfaces, as before; the Overview preview follows the same rule) and has a **name filter** (`?q=`, a case-insensitive substring of node names applied on top of the node types and the scope, plus two checkboxes, **Include dependents** and **Include dependencies**, each on by default and written `?dependents=0` / `?dependencies=0` only when off, that also show the nodes that directly depend on a match and the nodes a match directly depends on: one hop each, in the "X depends on Y" direction (the edge's `source` depends on its `target`), through the selected edge types only, still limited to the selected node types and the scope, with the two groups marked by a dashed or a dotted card and an arrow badge as well as in words; `frontend/CLAUDE.md` → "The initial graph and the name filter"). The **Ask AI tab is built** against the real backend (index panels, conversations in `?c=`, grounded answers with expandable sources, the user's own provider key (a setup card, the key in use with Change and Remove, and Settings → AI provider key), failure handling by error code, and a safe in-house Markdown renderer with no HTML injection; a *What to ask* guide with good and bad question types and examples built from the repository's own class and module names, shown in an empty conversation and as a collapsible panel otherwise, an honest note that questions go to the user's own provider, and a not-sent notice with the text kept for a refused question). The UI has two colourways, **Light** (the default, unchanged) and **Dark**, chosen with Light / Dark / System from a header button and Settings → Appearance; the choice is browser-only (see "Decision: Dark theme"). Details: `frontend/CLAUDE.md`.

## V2

### Architecture

```tsx
                         Neo4j
                           │
                           ▼
                    Graph Query Engine
                           │
                    ┌──────┴──────┐
                    ▼             ▼
              Class Graph     Method Graph
                    │             │
                    └──────┬──────┘
                           ▼
                       REST API
                           │
                           ▼
                      React Flow
```

```tsx
Frontend
   │
   │ "Expand UserService"
   ▼
Backend
   │
   ▼
Neo4j traversal
   │
   ▼
Relevant subgraph
   │
   ▼
Frontend
```

### APIs

## Get interactive graph

### `GET /api/v1/analyses/{analysisId}/graph`

This endpoint already exists from V0.1.

**Don't create another endpoint just because V2 arrived.**

Instead, extend it.

For example:

```
GET /api/v1/analyses/{id}/graph
    ?rootNodeId=class-123
    &depth=2
    &relationshipTypes=CALLS,DEPENDS_ON
```

Now the graph can be dynamically generated.

---

# Get relationships of a node

### `GET /api/v1/analyses/{analysisId}/nodes/{nodeId}/relationships`

Query parameters:

```
?direction=OUTGOING
&type=CALLS
&depth=1
```

This is extremely useful for V2.

---

# Expand node

You could even have:

### `GET /api/v1/analyses/{analysisId}/nodes/{nodeId}/expand`

Query parameters:

```
?depth=1
&relationshipTypes=CALLS,DEPENDS_ON
```

Response:

```
{
  "centerNode": {...},
  "nodes": [...],
  "edges": [...]
}
```

---

# Class methods

### `GET /api/v1/analyses/{analysisId}/classes/{classId}/methods`

Returns the methods belonging to a class.

---

# Method dependencies

### `GET /api/v1/analyses/{analysisId}/methods/{methodId}/dependencies`

Query parameters:

```
?direction=BOTH
&depth=2
```

This powers your idea of:

> Click class → see methods → click method → see its dependencies/calls.
>

---

# Graph filters

### `GET /api/v1/analyses/{analysisId}/graph`

Potential query parameters:

```
rootNodeId
depth
nodeTypes
relationshipTypes
direction
maxNodes
```

For example:

```
?rootNodeId=class-123
&depth=2
&nodeTypes=CLASS,METHOD
&relationshipTypes=CALLS,DEPENDS_ON
&direction=BOTH
```

That one endpoint could power a **lot** of V2.

## V3

### Architecture

```tsx
                     Code Intelligence Model
                              │
                              ▼
                       Graph Abstraction
                              │
                 ┌────────────┼────────────┐
                 ▼            ▼            ▼
             Beginner     Intermediate    Expert
                 │            │            │
                 └────────────┼────────────┘
                              ▼
                        Graph Response
```

### APIs

## Get expertise-aware graph

### `GET /api/v1/analyses/{analysisId}/graph`

Again, we extend the existing endpoint.

Query:

```
?level=BEGINNER
```

or:

```
?level=INTERMEDIATE
```

or:

```
?level=EXPERT
```

---

# Beginner

```
GET /api/v1/analyses/123/graph?level=BEGINNER
```

Could return:

```
Frontend
   ↓
API
   ↓
Business Logic
   ↓
Database
```

But it should still be based on the actual repository.

---

# Intermediate

```
GET /api/v1/analyses/123/graph?level=INTERMEDIATE
```

Now show actual architectural components and important relationships.

---

# Expert

```
GET /api/v1/analyses/123/graph?level=EXPERT
```

Potentially expose:

- classes
- interfaces
- methods
- calls
- dependencies
- inheritance
- implementations
- external services
- database interactions

---

# Premium enforcement

This is important.

**Don't trust the frontend to enforce this.**

Bad:

```
Frontend:
if premium:
    show expert graph
```

Anyone can modify that.

Instead:

```
GET /graph?level=EXPERT
             │
             ▼
       Spring Security
             │
             ▼
     Subscription Service
             │
       ┌─────┴─────┐
       │           │
      FREE       PREMIUM
       │           │
       X           ▼
    403 Forbidden   Graph
```

For example:

```
GET /api/v1/analyses/123/graph?level=EXPERT
```

Free user:

```
403 Forbidden
```

with something like:

```
{
  "code": "PREMIUM_FEATURE",
  "message": "Expert graph requires Archyra Premium."
}
```

---

# V3 AI + expertise

You can extend the existing AI endpoint too:

### `POST /api/v1/analyses/{analysisId}/chat`

```
{
  "message": "Explain the authentication flow",
  "expertiseLevel": "BEGINNER"
}
```

Then:

```
BEGINNER
→ conceptual explanation

INTERMEDIATE
→ architecture + important classes

EXPERT
→ detailed implementation + relationships
```

So your graph and AI use the **same expertise concept**.

That's much more elegant than building two separate systems.

---

# 

## Final API Structure

By V3, your API could look roughly like this:

```
/api/v1

├── /auth
│
├── /users
│   ├── /me/linked-identities (GET, POST /{provider}/link-intent, DELETE /{provider})
│   ├── /me/password (POST)
│   └── /me/delete, /me/delete-request, /me/delete-confirm (POST)
│
├── /analyses
│   ├── POST /
│   ├── GET /
│   ├── GET /{analysisId}
│   ├── DELETE /{analysisId}
│   ├── POST /{analysisId}/reanalyze
│   ├── POST /{analysisId}/analyze      (a restored NOT_ANALYZED entry, with its saved credit)
│   │
│   ├── GET /{analysisId}/repository
│   ├── GET /{analysisId}/files
│   ├── GET /{analysisId}/files/{fileId}
│   │
│   ├── GET /{analysisId}/classes/{classId}
│   ├── GET /{analysisId}/classes/{classId}/methods
│   │
│   ├── GET /{analysisId}/graph
│   ├── GET /{analysisId}/nodes/{nodeId}
│   ├── GET /{analysisId}/nodes/{nodeId}/relationships
│   ├── GET /{analysisId}/nodes/{nodeId}/expand
│   │
│   ├── GET /{analysisId}/methods/{methodId}/dependencies
│   │
│   ├── GET /{analysisId}/architecture
│   │
│   ├── GET /{analysisId}/ai-index
│   ├── POST /{analysisId}/ai-index
│   ├── POST /{analysisId}/chat
│   ├── GET /{analysisId}/conversations
│   ├── POST /{analysisId}/conversations
│   └── POST /{analysisId}/explain
│
├── /conversations
│   ├── DELETE /{conversationId}
│   └── GET /{conversationId}/messages
│
├── /usage
│
├── /ai                                  (the caller's own provider key)
│   ├── GET /providers
│   ├── GET /key, PUT /key, DELETE /key
│   └── POST /key/test
│
├── /billing
│   ├── GET /plans, GET /status, GET /retention, GET /payments
│   ├── POST /orders, POST /orders/verify
│   ├── POST /subscriptions, POST /subscriptions/verify, POST /subscriptions/cancel
│   └── POST /webhook                    (public: Razorpay, signature-checked)
│
└── /admin
    ├── /users
    ├── /users/{userId}
    ├── /users/{userId}/plan (PUT)
    ├── /ai/providers                    (key counts per provider, never key material)
    └── /stats
```
