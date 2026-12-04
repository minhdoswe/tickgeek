# Research: Finish Registration and Land on the Main Page

Design decisions for [spec.md](spec.md). Entries marked **(user)** were chosen by the user on
2026-11-30 (plan questions Q1–Q10). "Checked" means read in code or docs in this repo;
"inferred" means not verified yet, with what would confirm it.

## R1. Where the access token is renewed (user: Q1 A)

- **Decision**: Two places, one rule ("access token missing or refused → renew with the refresh
  token; renewal refused → drop the cookies and go to `/sign-in`"):
  - **`proxy.ts`** renews before a page renders. If `tg_access` is gone and `tg_refresh` is
    present, it calls `POST /api/auth/token-refreshes`, sets the new cookies on the response, and
    passes them to the page through `NextResponse.next({ request: { headers } })`, so the page
    renders with the new access token.
  - **A Server Action wrapper** (`withSession`) renews when a backend call inside an action gets
    401, saves the cookies and retries once. If renewal is refused, it deletes the sign-in
    cookies and redirects to `/sign-in`. No action in this feature needs it yet; it is built
    now by the user's choice (plan OQ1, Complexity Tracking).
- **Why not renew inside the page**: a page render can read cookies but can't set them, because
  Next.js streams the page and the headers are already sent. Checked in
  `node_modules/next/dist/docs/01-app/03-api-reference/04-functions/cookies.md` ("HTTP does not
  allow setting cookies after streaming starts"). A renewal there would replace the refresh
  token on the backend while the browser kept the old one, and the theft alarm (R4) would then
  sign the user out.
- **Checked**: Next.js 16 renamed Middleware to Proxy, runs it on Node.js, and lets it read
  request cookies and set response cookies (`01-getting-started/16-proxy.md`,
  `03-file-conventions/proxy.md`).
- **Client IP in the proxy (implementation)**: instead of relying on `headers()` from
  `next/headers` inside the proxy (not verified), the proxy reads the IP from its own
  `request.headers` with `clientIpFrom` and passes it to `apiFetch` as `clientIp`.
- **Alternatives**: client pages that load data through Server Actions (React style); a
  wrapper only (loses the new cookies in page renders).

## R2. Refresh token rotation with sliding expiry (user: Q2 C)

- **Decision**: `POST /api/auth/token-refreshes { refreshToken }` returns a new access token
  **and** a new refresh token. The old refresh token gets `replaced_at = now`. The new one
  expires at `now + refresh-ttl` (7 days), so an active user is never signed out (spec SC-007).
- The new token belongs to the same **chain** as the old one (`chain_id`, R5). A chain is one
  sign-in on one device. Every sign-in (003 code check, or account creation) starts a new chain.
- **Alternatives**: no rotation (a stolen token works 7 days); rotation with a fixed end 7 days
  after sign-in.

## R3. Checking a refresh token

All inside one transaction. The token row is read with `SELECT … FOR UPDATE`, so two renewals of
the same token run one after the other and `replaced_at` is written once.

| Row state (checked in this order) | Result |
|---|---|
| no row for the hash | 401 `REFRESH_REJECTED` |
| `revoked_at` set | 401 `REFRESH_REJECTED` |
| `replaced_at` set, less than `refresh-reuse-grace` (30 s) ago | accepted: new token in the same chain; the old row is left as is (R4) |
| `replaced_at` set, grace passed | theft alarm: revoke every live token of the chain, 401 `REFRESH_REJECTED` (R4) |
| `expires_at <= now` | 401 `REFRESH_REJECTED` |
| otherwise | accepted: old row `replaced_at = now`, new row in the same chain |

The revoke in the theft-alarm row must commit even though the request fails, so the service is
`@Transactional(noRollbackFor = RefreshRejectedException.class)`, as 003 R4 does for wrong tries.

## R4. Two tabs and the theft alarm (user: Q3 B)

- **Decision**: A replaced token is accepted again for 30 s (`tickgeek.auth.tokens.refresh-reuse-grace`).
  Each acceptance creates its own new token in the same chain, so both tabs get a valid token
  and whichever `Set-Cookie` the browser stores last wins. After 30 s, a replaced token is
  treated as stolen and the whole chain is revoked; that device must sign in again.
- **Why the chain**: an attacker who stole R1 and a user who still holds R2 are on the same chain.
  Revoking the chain stops both, and the user notices because they are sent to sign in.
- **Alternatives**: grace without the alarm; no grace (a second tab signs the user out).

## R5. Refresh token columns (user: Q4 A)

- **Decision**: Migration V8 adds two columns to `refresh_tokens` (see
  [data-model.md](data-model.md)):
  - `chain_id uuid NOT NULL DEFAULT gen_random_uuid()`: existing rows each get their own chain;
    rows inserted by the previous backend during a deploy get one from the default.
  - `replaced_at timestamptz NULL`: set by rotation. `revoked_at` stays for sign-out and the
    theft alarm, so the two are never confused.
- Plus an index on `chain_id` for "revoke the chain".
- `gen_random_uuid()` is built into PostgreSQL 13+; compose and Testcontainers use
  `postgres:17-alpine` (checked).
- This is a schema change to an existing table. It only adds columns, so the previous backend
  keeps working during a deploy.

## R6. Who the user is: `GET /api/users/me` (user: Q5 A)

- **Decision**: The first protected endpoint. It returns `{ id, email, firstName, lastName }`
  for the `sub` of a valid access token.
- The backend gets a `JwtDecoder`: `NimbusJwtDecoder.withSecretKey(...)` with HS256 and the same
  key as `JwtConfig`, plus an issuer check (`iss = "tickgeek"`). `SecurityConfig` adds
  `oauth2ResourceServer(jwt)` and `GET /api/users/me` → authenticated. Everything else stays as
  it is (public POSTs listed in the contract, the rest denied).
- **Checked**: `NimbusJwtDecoder.SecretKeyJwtDecoderBuilder` and `JwtIssuerValidator` are in the
  cached `spring-security-oauth2-jose-7.1.1` javadoc jar. The decoder's
  timestamp check uses the app's `Clock` bean (`JwtTimestampValidator.setClock`, checked in the
  javadoc), the same clock that issues tokens; the issuer check is `JwtIssuerValidator`. Spring's
  default clock skew is used; the javadoc doesn't state its value (60 s from memory, not checked).
  `UserMeEndpointIT` shows a token 2 minutes past `exp` is refused.
- A missing, expired or badly signed token gets Spring's 401 (no JSON body). The frontend reacts
  to the status, not the body.
- No name in the token: 003 OQ5 stays as it is.

## R7. The name page checks the registration token first (user: Q6 A)

- **Decision**: `POST /api/auth/registration-lookups { registrationToken }` returns
  `{ email, registrationExpiresAt }` while the token's row is `ACTIVE` and not expired;
  otherwise 400 `REGISTRATION_EXPIRED`. The name page calls it during render and redirects to
  `/sign-in` on refusal (FR-003).
- It reads only; it doesn't take the email lock. A token replaced between the lookup and the
  submit is caught by the submit (R8).

## R8. Creating the account (user: Q7 A)

`POST /api/auth/registrations { registrationToken, firstName, lastName }`, in one transaction:

1. Hash the token and read only the row's email (no entity loaded yet). No row → 400
   `REGISTRATION_EXPIRED`.
2. Take the per-email advisory lock that code requests and code checks use (`EmailLock`, 003 R2).
   A new code check for the same email now waits for this transaction, and the other way round.
3. Load the pending registration again under the lock. Not `ACTIVE` or expired → 400
   `REGISTRATION_EXPIRED`.
4. An account already exists for the email → mark the token `USED` and sign into that account.
   The typed name is not checked or stored (FR-010a).
5. Check both names (R9). Any problem → 400 `VALIDATION_FAILED` with `fields`; nothing is written,
   so the token stays `ACTIVE` (FR-007).
6. Insert the account, mark the token `USED` (`used_at = now`) and sign in with `SignInIssuer`
   (new chain). The response has the same JSON shape as 003's `SIGNED_IN`.

Two submits of one token: the second waits at step 2 and then fails step 3 (`USED`). The
`users_email_key` unique constraint is a backstop if the lock is ever bypassed.

## R9. Name rules

One server-side class (`NameRules`) is the source of truth (Principle III). Per name:

1. Unicode NFC normalization, so "é" typed as one or two code points is stored the same way.
2. Every run of whitespace becomes one space; spaces at both ends are removed.
3. Checks, first failure wins, one message per box:

| Check | First name message | Last name message |
|---|---|---|
| empty | "Enter your first name." | "Enter your last name." |
| more than `name-max-length` (50) characters as people see them (grapheme clusters, `BreakIterator.getCharacterInstance`) | "Use 50 characters or fewer." | same |
| a character that isn't a letter (`\p{L}`, plus combining marks `\p{M}`), space, hyphen (`-`), apostrophe (`'` or `’` U+2019) or period, **or** no letter at all (e.g. "...") | "Use letters, spaces, hyphens, apostrophes and periods only." | same |
| a word is on the blocked list (R10) | "Choose a different first name." | "Choose a different last name." |

Both boxes are checked, so both can show a message at once. The "50" in the message comes from
the configured limit. Both apostrophes are stored as typed (plan OQ2), and a name needs at least
one letter (plan OQ3).

The frontend checks only "empty" and the length (with `Intl.Segmenter`, so the count matches),
with the same messages (FR-008). The messages are written in both places, as 003 does for the
code message; the server stays the source of truth.

## R10. Blocked words

- **Storage (user: Q10 f)**: a new table `blocked_name_words (word text PRIMARY KEY, created_at)`,
  with a CHECK that the word is lower-case, non-empty and has no separator characters. The team
  adds and removes rows by hand (no admin screen, spec Assumptions).
- **Matching**: the cleaned name is split on spaces, hyphens, both apostrophes (`'` and `’`) and periods. Each word
  is lower-cased with `Locale.ROOT`, and one query asks whether any is in the table:
  `SELECT EXISTS (SELECT 1 FROM blocked_name_words WHERE word = ANY(?))`. Whole words only,
  case-insensitive, accents count (spec FR-005, Clarifications).
- **No cache**: a change applies to the next submit (FR-006). One indexed query per name is cheap.
- **Lower-casing**: Java's `Locale.ROOT` and PostgreSQL's `lower()` agree for ASCII words. For unusual letters they can differ; the CHECK keeps stored words in PostgreSQL's
  lower-case form. Inferred, low impact.
- **No seed (user)**: V7 creates the table empty; the owner adds the words after release.
  Tests insert the words they need.

## R11. Errors

| Endpoint | Status | `error` | Message |
|---|---|---|---|
| registration lookup or submit | 400 | `REGISTRATION_EXPIRED` | "Your sign-up has expired. Sign in again." |
| registration submit, bad or blocked name | 400 | `VALIDATION_FAILED` | "Please check the highlighted fields.", with `fields.firstName` and/or `fields.lastName` |
| token refresh refused | 401 | `REFRESH_REJECTED` | "Your session has ended. Sign in again." |
| `GET /api/users/me` without a valid token | 401 | (Spring default, no body) | — |
| `GET /api/users/me`, valid token but the account no longer exists | 401 | `ACCOUNT_NOT_FOUND` | "Your session has ended. Sign in again." |

`ApiException` gets optional `fields`, so the name refusal can use the existing
`GlobalExceptionHandler` and error body. `VALIDATION_FAILED` keeps its existing message constant.

## R12. Sign-out (user: Q9 A)

- **Decision**: `POST /api/auth/sign-outs { refreshToken }` revokes every live token in that
  token's chain and always answers 204, also for an unknown or already revoked token, so retrying
  is harmless.
- The "Sign out" button is a plain HTML form that posts to the route handler `POST /auth/sign-out`.
  It calls the endpoint, ignores any failure (spec: the browser still signs out), deletes
  `tg_access`, `tg_refresh` and `tg_registration`, and answers 303 to `/sign-in`. Being a plain
  form, it makes the browser load `/sign-in` as a full page, which drops every page Next.js keeps
  hidden (R18).
- Other devices have their own chains and stay signed in.

## R13. A token the backend refuses during a page render (user: Q8 A)

The case: `tg_access` is still in the browser but the backend says 401 (clock drift beyond
Spring's 60 s allowance, or a changed JWT secret). The page can't renew itself (R1), and a plain
redirect to `/sign-in` would bounce back to `/` because the proxy still sees `tg_access`.

- **Decision**: the page redirects to a route handler, `GET /auth/renew?next=/`. The handler
  deletes `tg_access` and redirects to `next`. The proxy then finds no access cookie and renews,
  or sends the user to `/sign-in` if renewal is refused. Renewal itself stays in one place, the
  proxy.
- **Loop guard**: the handler also sets a short marker cookie (`tg_renewing`, 10 s). If it is hit
  again while the marker is there, the renewal didn't help, so it deletes all sign-in cookies
  and redirects to `/sign-in`.
- `next` must be a path starting with a single `/` (not `//`), so the handler can't be used as an
  open redirect.
- 003's cookie settings stay as they are (Max-Age from the response's expiry time).

## R14. Frontend routes and the proxy

| Route | Proxy rule |
|---|---|
| `/` (main page) | after renewal: no `tg_access` → redirect `/sign-in` |
| `/sign-in`, `/sign-in/code` | after renewal: `tg_access` present → redirect `/` |
| `/sign-in/name` | `tg_access` present → redirect `/`; no `tg_registration` → redirect `/sign-in` |
| `/auth/renew`, `/_next/*`, static files | proxy doesn't run (matcher) |

- **Renewal in the proxy**: only when `tg_access` is missing and `tg_refresh` is present.
  Accepted → set both cookies on the response and on the forwarded request. 401 → delete the
  sign-in cookies. Network error or 5xx → leave the cookies alone and treat this one request as
  signed out, so a backend that is waking up doesn't sign anyone out.
- **Prefetch**: the proxy also runs for prefetch requests (Next.js docs). A prefetch can trigger
  a renewal; the grace window (R4) makes a parallel real request safe.
- **Pages**: with `cacheComponents: true`, a component that reads cookies must sit inside
  `<Suspense>` (checked: `01-getting-started/08-caching.md`). The main page and the name page put
  their data-loading component inside `<Suspense>` with a short fallback.
- **After a correct code**: `verifyCodeAction` sets the cookies as in 003 and returns where to
  go: `/` for `SIGNED_IN`, `/sign-in/name` for `REGISTRATION_REQUIRED`. `CodeForm` clears the
  sign-in `sessionStorage` entry and calls `router.replace(next)`. The 003 notices
  ("You're signed in.", "Email verified.") are removed (they replace 003 FR-012).
- **Create account**: `createAccountAction` reads `tg_registration`, calls the backend, sets the
  sign-in cookies, deletes `tg_registration` (the 003 `setOutcomeCookies` already does both) and
  redirects to `/`.
- `app/page.tsx` stops redirecting everyone to `/sign-in`; the proxy decides.

## R15. Configuration

| Key | Default |
|---|---|
| `tickgeek.auth.tokens.refresh-reuse-grace` | 30s |
| `tickgeek.auth.registration.name-max-length` | 50 |

The 003 keys are unchanged. `refresh-reuse-grace` must be shorter than `access-ttl`; a startup
check enforces it.

## R16. Migrations

- `V7__create_blocked_name_words.sql`: new table and CHECK, no rows.
- `V8__add_refresh_token_chains.sql`: `chain_id`, `replaced_at`, index.

Both only add things, so the previous backend keeps working during a deploy.

## R17. Testing

- **Unit** (Mockito, `MutableClock`): `NameRules` (each message, NFC, whitespace, grapheme
  length, non-Latin letters, word splitting), `RegistrationService` (each step of R8, including
  FR-010a and "refused name keeps the token"), `TokenRefreshService` (each row of R3),
  `SignOutService`, `SignInIssuer` (new chain vs same chain), `TokenProperties` (grace < access
  TTL).
- **Integration** (Testcontainers):
  - `RegistrationLookupEndpointIT`: active, used, replaced, expired.
  - `RegistrationEndpointIT`: success, blocked and invalid names (token still usable), account
    already exists, expired.
  - `RegistrationConcurrencyIT`: two submits at once create one account.
  - `TokenRefreshEndpointIT`: rotation, sliding expiry, grace reuse, reuse after grace revokes the
    chain, revoked, expired.
  - `TokenRefreshConcurrencyIT`: two renewals of one token both succeed.
  - `SignOutEndpointIT`: chain revoked, other chains untouched, unknown token → 204.
  - `UserMeEndpointIT`: valid, expired, wrong signature, wrong issuer, missing.
  - `MigrationChecksIT`: V8 gives existing rows a chain; the V7 CHECK refuses an
    upper-case word.
  - `SecurityMatchersIT`: the new public POSTs and the protected GET.
- **Frontend**: `npm run lint`, `npm run build` and the manual scenarios in
  [quickstart.md](quickstart.md). The project has no frontend test runner (as in 003).

## R18. Hidden pages keep their state (found after implementation)

With `cacheComponents: true`, Next.js keeps a page you navigate away from mounted but hidden
(React `<Activity>`), with its state, and runs its effects again when it comes back
(`node_modules/next/dist/docs/01-app/03-api-reference/05-config/01-next-config-js/cacheComponents.md`).
Two bugs came from that, both reproduced in headless Chromium:

- After a sign-in and a sign-out, the code screen came back with its old "go to `/`" result, sent
  the user to `/`, and the proxy sent them back to `/sign-in`.
- After "Use a different email", the code screen still showed and checked the first email (since
  003).

Fix: `components/auth/FreshOnVisit.tsx` keys the sign-in screens on `useRouter().bfcacheId`, which
changes on push and replace navigations and stays the same on back/forward, so each visit starts
fresh. Sign-out is a full page load (R12).
