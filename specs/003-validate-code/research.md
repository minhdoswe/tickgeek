# Research: Email Code Sign-In: Validate the Code

Design decisions for [spec.md](spec.md). Entries marked **(user)** were chosen by the user on
2026-11-28.

## R1. Endpoint and response shape (user)

- **Decision**: `POST /api/auth/code-verifications` with `{ email, code }`. Success is always
  `200` with an `outcome` field: `SIGNED_IN` (access and refresh token with their expiry times)
  or `REGISTRATION_REQUIRED` (registration token and its expiry). See
  [contracts/auth-api.md](contracts/auth-api.md).
- **Rationale**: One union type on the frontend, and the body names the outcome, so the client
  doesn't have to infer it from the status code.
- **Alternatives**: 200 for signed in and 202 for registration (202 normally means "still
  processing", and the client has to branch on the status).

## R2. One check at a time per email (user)

- **Decision**: The check transaction starts with the advisory lock 001 already uses,
  `acquire(email)` (`pg_advisory_xact_lock(EMAIL_LOCKS, hash)`). The class is renamed from
  `CodeRequestLockRepository` to `CodeLockRepository` (user), because code checks use it too. Checks,
  code requests and pending-registration replacement for one email then run one at a time. If
  the lock is still held after 2 s (`lock_timeout`), the check is refused with the generic
  `TOO_MANY_REQUESTS`, as in 001 R5.
- **Rationale**: One mechanism for every write about one email (DRY). It makes "5 wrong tries"
  and "only one correct submit wins" exact, keeps the partial unique index on pending
  registrations from racing, and works when no code row exists.
- **Alternatives**: `SELECT … FOR UPDATE` on the live code row (no row to lock when there is no
  code, and a second step would be needed for registrations); conditional UPDATEs only
  (lock-free, but the rule is split over several guarded statements).

## R3. Checking a code

Order inside the locked transaction:

1. Normalize the email (`EmailAddress.normalize`).
2. Load the email's live code: `status IN ('PENDING', 'ACTIVE')` (at most one, 001 R4).
3. Compute `CodeHasher.hash(email, code)` every time, even when no code exists, and compare with
   `MessageDigest.isEqual`, so no path is noticeably faster.
4. The outcome:

| Live code | Hash matches | Result |
|---|---|---|
| none | — | `INVALID_CODE`; nothing written |
| `ACTIVE`, `expires_at <= now` | any | `INVALID_CODE`; nothing written |
| `PENDING` (email not yet accepted) | any | wrong try (spec edge case: not live yet) |
| `ACTIVE`, not expired | no | wrong try |
| `ACTIVE`, not expired | yes | code → `USED`, `used_at = now`; continue with R9 |

A wrong try adds 1 to `attempt_count`. When it reaches `max-wrong-tries` (5), the code becomes
`INVALIDATED` and the answer is `CODE_ATTEMPTS_EXCEEDED`; otherwise `INVALID_CODE`.

The account lookup happens only after a correct code, so every refusal takes the same path for
known and unknown emails (FR-013, SC-005).

## R4. Keeping the wrong-try count when the check is refused

- **Decision**: Refusals are `ApiException` subclasses (`CodeRejectedException`), and the service
  method is `@Transactional(noRollbackFor = CodeRejectedException.class)`, so the
  `attempt_count` and `INVALIDATED` writes commit even though the request ends in an error.
- **Rationale**: Uses the existing `GlobalExceptionHandler` mapping without a second result type.
- **Alternatives**: Return a result object and map it in the controller (more types for the same
  behaviour); count tries in a separate `REQUIRES_NEW` transaction (would run outside the email
  lock).

## R5. The wrong-try limit and the database CHECK (user)

The V1 CHECK allows `attempt_count` from 0 to 5. FR-006 says the limit is configurable.

- **Decision**: `tickgeek.auth.verification.max-wrong-tries: 5`, checked at startup to be 1 to 5,
  with no schema change. A value above 5 stops startup instead of failing at the 6th wrong try.
- **Trade-off**: "5" is now held in two places (the V1 CHECK and the startup check). Raising the
  limit later needs a migration as well as a config change.
- **Alternative**: A migration that relaxes the CHECK, so the config is the only source.

## R6. Access token (user: HS256)

- **Decision**: A JWT signed with HS256 using `TICKGEEK_JWT_SECRET` (at least 32 bytes, checked
  at startup like `code-secret`). Built with `NimbusJwtEncoder.withSecretKey(SecretKey)` from
  `spring-security-oauth2-jose`, which `spring-boot-starter-security-oauth2-resource-server`
  already brings in, so there is no new dependency.
- **Claims**: `iss = "tickgeek"`, `sub` = user id (UUID), `iat`, `exp = iat + access-ttl`
  (10 min). No email, name or roles in the token (user).
- **Checked**: `NimbusJwtEncoder.withSecretKey` and `MacAlgorithm` are in the cached
  `spring-security-oauth2-jose-7.1.1` sources. **Inferred, not checked**: that Spring Boot
  4.1.1 resolves this 7.1.1 jar; `./mvnw dependency:tree` would confirm it.
- No endpoint needs a token yet, so no `JwtDecoder` is configured in this feature.
- **Alternatives**: RS256 key pair (only useful when another service must verify without
  issuing).

## R7. Refresh and registration tokens (user)

- **Decision**: Both are opaque: 32 bytes from `SecureRandom`, base64url without padding (43
  characters). The database stores only `SHA-256(token)` as hex. A refresh token lasts 7 days,
  a registration token 30 minutes.
- **Rationale**: The database row is the only source of truth (expiry, revoked or replaced). The
  token is 256 random bits, so a plain fast hash is enough; it is not a password.
- **Alternatives**: Signed JWTs as well (two sources of truth); storing the token itself
  (anyone who can read the table can use the tokens).
- One `TokenHasher` (SHA-256 hex) and one `OpaqueTokenGenerator` serve both kinds of token.

## R8. Pending registrations: keep rows, mark REPLACED (user)

- **Decision**: Every correct code for an unknown email inserts a new row. Inside the email lock,
  any earlier `ACTIVE` row for that email is first set to `REPLACED`. A partial unique index
  allows one `ACTIVE` row per email.
- A registration token is valid while its row is `ACTIVE` and `expires_at > now`. Expired rows
  stay `ACTIVE` until replaced or used; nothing reads them in this feature.
- `USED` is in the CHECK for the later name step; nothing writes it yet.
- **Alternatives**: One row per email, overwritten by an upsert (no history).

## R9. After a correct code

```text
users.findByEmail(email)
  ├─ present → issue access JWT + insert refresh_tokens row → SIGNED_IN
  └─ absent  → replace ACTIVE pending registration, insert new → REGISTRATION_REQUIRED
```

- `SignInIssuer` and `RegistrationStarter` are separate services. The branch is a single
  `Optional.map(...).orElseGet(...)`, not a type switch (Principle II).
- No account is created or changed (FR-008, FR-009).
- Each sign-in inserts its own `refresh_tokens` row; other rows of the user are untouched
  (per device, FR-008b).
- All writes (code used, refresh token or registration) commit together with the code check.

## R10. Frontend handoff: wait for the code request, then sessionStorage (user)

- **Decision**: `EmailForm` keeps its browser-side email check. When the email passes, it calls
  `requestCodeAction(email)` through `useActionState` and waits for the answer. Meanwhile
  Continue is disabled and reads "Sending…", and no other message is shown, however long the
  request takes (FR-001c).
  - Accepted → it stores `{ email }` under `tickgeek.signIn` in `sessionStorage`, using the
    normalized email from the response, then calls `router.push("/sign-in/code")`.
  - Refused → it stays on `/sign-in` and shows 001's refusal message under the email box.
- `/sign-in/code` (`CodeScreen`, client) sends no request (FR-001b). On mount it reads the stored
  email:
  - Nothing stored → `router.replace("/sign-in")` (US1 scenario 5).
  - Stored → it shows "We sent a code to {email}.", a link back to `/sign-in` and the code form.
    A reload shows the same screen.
- The `requested` flag is removed. The code screen never sends a request, so neither a reload
  nor React Strict Mode's second effect run has anything to repeat.
- Every `sessionStorage` access is wrapped in `try/catch`. If storage is unavailable, the code
  screen acts as if nothing is stored and sends the user back to `/sign-in`. The code email has
  already gone out by then.
- The "Waking up the server" notice is removed from both screens. `EmailForm` and `CodeForm`
  show only their loading button.
- **Alternatives**:
  - Redirect at once and let the code screen send the request on mount (the 2026-11-28
    decision). The code screen appeared sooner, but it owned the sending and needed the
    `requested` flag to skip a second request on reload.
  - Redirect at once, with the email form starting the request and handing the pending promise
    to the code screen in memory. The answer then had to cross from one screen to the other.
  - Query string (email in history, logs and Referer).
  - Cookie set by `requestCodeAction`. It was first rejected because it waited for a round trip.
    The form now waits anyway, so that reason no longer holds; `sessionStorage` stays because
    only the browser reads the value.

## R11. Tokens on the frontend: httpOnly cookies (user)

- **Decision**: `verifyCodeAction` (server action) calls `lib/api/auth.verifyCode`, then sets
  cookies with `cookies().set(...)` and returns only a notice to the page:

| Outcome | Cookie | Max-Age from |
|---|---|---|
| `SIGNED_IN` | `tg_access` | `accessTokenExpiresAt` |
| `SIGNED_IN` | `tg_refresh` | `refreshTokenExpiresAt` |
| `REGISTRATION_REQUIRED` | `tg_registration` | `registrationExpiresAt` |

- All three are `httpOnly`, `secure`, `sameSite: "lax"`, `path: "/"`. Max-Age comes from the
  response, so the lifetimes are configured only in the backend (Principle III).
- `SIGNED_IN` deletes any `tg_registration` cookie, and `REGISTRATION_REQUIRED` deletes the
  other two, so a browser never holds both kinds.
- **Inferred, not checked**: browsers accept `secure` cookies on `http://localhost`, because they
  treat localhost as a secure context. Trying the local sign-in once in Chrome and Firefox would
  confirm it.
- After success, the sign-in `sessionStorage` entry is removed. The page stays on `/sign-in/code`
  (FR-012).

## R12. The six-box code input

- `CodeInput` (client) renders six `<input inputMode="numeric" maxLength={1}>` with
  `aria-label="Digit n of 6"`. The first box has `autoComplete="one-time-code"`.
- A typed non-digit is ignored. A digit moves focus forward. Backspace in an empty box moves
  focus back. Pasting into any box takes the first 6 digits of the pasted text, fills from box 1
  and focuses the last filled box.
- `CodeForm` joins the digits. Fewer than 6 shows "Enter the full 6-digit code." and sends
  nothing (FR-004). After a refusal it clears the boxes and focuses box 1.
- The backend checks the code format as well (`^[0-9]{6}$`), so a direct API call gets the same
  message under `fields.code`.

## R13. Configuration

New keys in `application.yaml` (and `application-local.yaml`):

| Key | Default |
|---|---|
| `tickgeek.auth.verification.max-wrong-tries` | 5 (1 to 5, R5) |
| `tickgeek.auth.tokens.access-ttl` | 10m |
| `tickgeek.auth.tokens.refresh-ttl` | 7d |
| `tickgeek.auth.tokens.registration-ttl` | 30m |
| `tickgeek.auth.tokens.jwt-secret` | `${TICKGEEK_JWT_SECRET}`, no default, ≥ 32 bytes |

They bind to a new `TokenProperties` record (`tickgeek.auth.tokens`), plus a
`verification.maxWrongTries` field on `AuthProperties`. `compose.yaml` gets a dev-only
`TICKGEEK_JWT_SECRET` for the backend; the README already lists it.

## R14. Migration

`V6__create_users_and_tokens.sql` creates `users`, `pending_registrations` and `refresh_tokens`
(see [data-model.md](data-model.md)). It touches no existing table.

## R15. Testing

- **Unit** (Mockito, `MutableClock`): `CodeVerificationService` (each row of the R3 table, the
  5th wrong try, PENDING code), `SignInIssuer` (claims, expiry, refresh row), `RegistrationStarter`
  (replaces ACTIVE, expiry), `TokenHasher`, `OpaqueTokenGenerator`, `TokenProperties` startup
  checks.
- **Integration** (Testcontainers, `AbstractIntegrationTest`): `CodeVerificationEndpointIT`
  covers known user → 200 SIGNED_IN plus a refresh row with a hashed token, unknown user → 200
  REGISTRATION_REQUIRED plus one ACTIVE pending registration, wrong/expired/used/replaced → 400,
  5th wrong try → 400 `CODE_ATTEMPTS_EXCEEDED`, and validation → 400 `VALIDATION_FAILED`.
  `CodeVerificationConcurrencyIT` covers two correct submits at once (one wins) and parallel
  wrong tries (exactly 5 counted). `SecurityMatchersIT` gets a case for the new public endpoint.
- Accounts are inserted by the tests, because nothing creates them yet.
- **Frontend**: the project has no frontend test runner, and the constitution only asks for
  service and endpoint tests. The code screen is checked by hand ([quickstart.md](quickstart.md))
  plus `npm run lint` and `npm run build`.

## R16. Access rules

`/api/auth/code-verifications` is added to `SecurityConfig.PUBLIC_ENDPOINTS` (POST, anonymous).
Everything else stays denied. AGENTS.md asks for every route to go through the auth middleware:
the route still passes through the security filter chain, but it is anonymous by design,
because the caller has no token yet.
