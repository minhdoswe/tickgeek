---

description: "Task list for Email Code Sign-In: Validate the Code"
---

# Tasks: Email Code Sign-In: Validate the Code

**Input**: Design documents from `/specs/003-validate-code/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/auth-api.md](contracts/auth-api.md),
[quickstart.md](quickstart.md)

**Tests**: Required for the backend. Constitution Principle V requires service unit tests, at
least one integration test per endpoint and 80% line coverage on new code. research.md R15 lists
the cases. The frontend has no test runner; it is checked with `npm run lint`, `npm run build`
and the manual scenarios in quickstart.md (R15).

**Decisions made during /speckit-tasks (user, 2026-11-28)**. These add files that plan.md does
not list:

- **Shared email lock**: a new `EmailLock` component turns a lock timeout into the generic
  `TOO_MANY_REQUESTS`. Both `CodeRequestService` (001) and `CodeVerificationService` use it, so
  the rule lives in one place (T005).
- **Email rules as constants**: the three email messages and the 254 limit move from 001's
  `CodeRequestBody` into `EmailRules`, which both request bodies use (T006).
- **Boxes stay visible on a refused code request**: the code screen keeps the six boxes and
  "Verify" next to the refusal and the link back, because an earlier code may still be live
  (for example after a cooldown refusal) (T016).

**Not covered by the spec**: the email screen no longer calls the backend, so its "Waking up the
server" notice no longer shows while the code is requested. The spec asks for the notice only
while the check runs (T018). No task adds it to the code request.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: User story from spec.md (US1–US5)

## Path Conventions

- `BE/` = `tickgeek_backend/src/main/java/minhdoswe/tickgeek/`
- `BR/` = `tickgeek_backend/src/main/resources/`
- `BT/` = `tickgeek_backend/src/test/java/minhdoswe/tickgeek/`
- `FE/` = `tickgeek_frontend/`

Before any frontend task, read the relevant guide in `FE/node_modules/next/dist/docs/`
(`FE/AGENTS.md`): this Next.js version differs from older ones. Check `cookies()`, server
actions and `useRouter` there.

---

## Phase 1: Setup

- [ ] T001 Configuration (research R5, R13):
  - In `BE/config/AuthProperties.java`:
    - add a component `Verification verification` (after `limits`), with
      `public record Verification(int maxWrongTries)`;
    - in the compact constructor, after the existing secret check, refuse startup unless
      `1 <= verification.maxWrongTries() <= 5`, with the message
      `tickgeek.auth.verification.max-wrong-tries must be between 1 and 5`. Name the 5
      `MAX_WRONG_TRIES_CEILING` and give it a one-line comment saying it matches the V1 CHECK
      `attempt_count BETWEEN 0 AND 5`.
  - Add `BE/config/TokenProperties.java`, a record
    `@ConfigurationProperties("tickgeek.auth.tokens")` with `Duration accessTtl`,
    `Duration refreshTtl`, `Duration registrationTtl` and `String jwtSecret`. Its compact
    constructor calls `AuthProperties.requireStrongSecret("tickgeek.auth.tokens.jwt-secret",
    jwtSecret)` (≥ 32 bytes).
  - In `BR/application.yaml` and `BR/application-local.yaml`, under `tickgeek.auth`, add:
    ```yaml
    verification:
      max-wrong-tries: 5
    tokens:
      access-ttl: 10m
      refresh-ttl: 7d
      registration-ttl: 30m
      jwt-secret: ${TICKGEEK_JWT_SECRET}
    ```
  - `compose.yaml`: add `TICKGEEK_JWT_SECRET: dev-only-jwt-secret-at-least-32-bytes!` to the
    `backend` environment.
  - `tickgeek_backend/.env.example`: add `TICKGEEK_JWT_SECRET=` with a comment in the style of
    `TICKGEEK_AUTH_CODE_SECRET` ("signs access tokens; at least 32 bytes; generate with
    `openssl rand -base64 48`"). README.md already lists it.
- [ ] T002 [P] Configuration tests:
  - In `BT/config/AuthPropertiesTest.java`, update the helper to the new 4-argument constructor
    and add cases: `maxWrongTries` 0 and 6 → startup error naming `max-wrong-tries`; 1 and 5 are
    accepted.
  - Add `BT/config/TokenPropertiesTest.java`: a 31-byte or missing `jwtSecret` → startup error
    naming `jwt-secret`.
  - In `BT/support/TestProperties.java`, pass `new AuthProperties.Verification(5)` in `auth()`
    and add `tokens()`, returning `new TokenProperties(Duration.ofMinutes(10),
    Duration.ofDays(7), Duration.ofMinutes(30), AbstractIntegrationTest.JWT_SECRET)`.
  - In `BT/support/AbstractIntegrationTest.java`, add
    `public static final String JWT_SECRET = "test-jwt-secret-at-least-32-bytes-long"` and
    register it as `tickgeek.auth.tokens.jwt-secret` in `secrets(...)`.

---

## Phase 2: Foundational

**⚠️ No user story can start until this phase is done.**

- [ ] T003 Migration `BR/db/migration/V6__create_users_and_tokens.sql` (research R14,
  data-model.md). Load the `supabase-postgres-best-practices` skill first. Do not change any
  existing table. Use the V1 style: `BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`,
  `TEXT`, `TIMESTAMPTZ`, named constraints, and a header comment that points to data-model.md.
  - `users`:
    - `id uuid` PK ("UUIDv7 generated by Hibernate on persist");
    - `email text` "NOT NULL, normalized, UNIQUE";
    - `first_name text NOT NULL`, `last_name text NOT NULL`;
    - `created_at timestamptz NOT NULL DEFAULT now()`.
  - `pending_registrations`:
    - `id bigint identity` PK;
    - `email text` "NOT NULL, normalized";
    - `token_hash text` "NOT NULL, UNIQUE";
    - `status text` "NOT NULL, CHECK in (`ACTIVE`, `USED`, `REPLACED`)";
    - `created_at timestamptz NOT NULL`, `expires_at timestamptz NOT NULL`, `used_at
      timestamptz NULL`;
    - indexes: UNIQUE `(token_hash)`, and partial UNIQUE `(email) WHERE status = 'ACTIVE'`.
  - `refresh_tokens`:
    - `id bigint identity` PK;
    - `user_id uuid` "NOT NULL, FK → users.id ON DELETE CASCADE";
    - `token_hash text` "NOT NULL, UNIQUE";
    - `created_at timestamptz NOT NULL`, `expires_at timestamptz NOT NULL`, `revoked_at
      timestamptz NULL`;
    - indexes: UNIQUE `(token_hash)`, and `(user_id)`.
  - In `BT/support/AbstractIntegrationTest.resetState()`, add `users`, `pending_registrations`
    and `refresh_tokens` to the `TRUNCATE`.
- [ ] T004 [P] Rename the email lock (plan.md OQ4):
  - rename `BE/module/auth/code/CodeRequestLockRepository.java` to `CodeLockRepository.java`;
  - change the `CannotAcquireLockException` message to "Timed out waiting for the email lock";
  - update the references in `BT/integration/CodeRequestConcurrencyIT.java`. No other behaviour
    changes.
- [ ] T005 Shared `EmailLock` (user decision above). Depends on T004.
  - Add `BE/module/auth/code/EmailLock.java`, a `@Component` with
    `void lockOrRefuse(String email)`: it calls `CodeLockRepository.acquire(email)` and turns a
    `CannotAcquireLockException` into `TooManyRequestsException.generic()`. Add a short Javadoc
    saying it is shared by code requests and code checks (research R2).
  - In `BE/module/auth/code/CodeRequestService.java`, inject `EmailLock` instead of the lock
    repository, call `emailLock.lockOrRefuse(normalizedEmail)`, and delete the private
    `lockEmail` method.
  - Add `BT/module/auth/code/EmailLockTest.java` (mock `CodeLockRepository`): a normal call
    acquires the lock once; a `CannotAcquireLockException` becomes a `TooManyRequestsException`
    with `TooManyRequestsException.GENERIC_MESSAGE` and no `Retry-After`.
  - In `BT/module/auth/code/CodeRequestServiceTest.java`, mock `EmailLock` instead of the
    repository. Move `lockTimeoutIsRefusedWithTheGenericMessage` into `EmailLockTest`. Keep a
    case in the service test showing that nothing after the lock runs when `lockOrRefuse`
    throws.
- [ ] T006 [P] `EmailRules` (user decision above):
  - Add `BE/module/auth/dto/EmailRules.java`, a `final` class with a private constructor and
    these compile-time constants:
    - `MAX_LENGTH = 254`;
    - `MISSING_MESSAGE = "Enter your email address."`;
    - `INVALID_MESSAGE = "Enter a valid email address, like name@example.com."`;
    - `TOO_LONG_MESSAGE = "Email addresses can have at most " + MAX_LENGTH + " characters."`.
  - Change `BE/module/auth/dto/CodeRequestBody.java` to use these constants. The messages must
    stay word for word the same: `CodeRequestEndpointIT` must still pass unchanged.
- [ ] T007 [P] Opaque tokens (research R7):
  - Add `BE/module/auth/token/OpaqueTokenGenerator.java`, a `@Component` with `String next()`:
    32 bytes from one `SecureRandom`, base64url without padding (43 characters).
  - Add `BE/module/auth/token/TokenHasher.java`, a `@Component` with `String hash(String
    token)`: SHA-256 as lowercase hex (64 characters).
  - Tests in `BT/module/auth/token/OpaqueTokenGeneratorTest.java` (length 43, only
    `[A-Za-z0-9_-]`, two calls differ) and `BT/module/auth/token/TokenHasherTest.java` (a known
    SHA-256 test vector; 64 hex characters; the same input gives the same hash).
- [ ] T008 [P] Access tokens (research R6; plan.md OQ5):
  - Add `BE/config/JwtConfig.java`, a `@Configuration` with a `JwtEncoder` bean built by
    `NimbusJwtEncoder.withSecretKey(new SecretKeySpec(secret bytes UTF-8, "HmacSHA256"))` from
    `TokenProperties.jwtSecret()`. Check the builder's methods in the
    `spring-security-oauth2-jose` sources: research R6 checked only that `withSecretKey` and
    `MacAlgorithm` exist.
  - Add `BE/module/auth/token/AccessTokenIssuer.java`, a `@Component` with
    `Jwt issue(UUID userId, Instant now)`:
    - claims `iss = "tickgeek"`, `sub = userId.toString()`, `iat = now`,
      `exp = now + tokenProperties.accessTtl()`, and nothing else (no email, name or roles);
    - always pass an explicit header, `JwsHeader.with(MacAlgorithm.HS256)`, in
      `JwtEncoderParameters` (I believe the encoder otherwise assumes RS256, but I have not
      checked this);
    - name the issuer `"tickgeek"` as a constant.
  - Add `BT/module/auth/token/AccessTokenIssuerTest.java`, using a real encoder and the
    `TestProperties.tokens()` secret. Decode with
    `NimbusJwtDecoder.withSecretKey(...).build()`, with the decoder's time check set to the test
    instant, and assert:
    - the header `alg` is `HS256`;
    - exactly the claims `iss`, `sub`, `iat`, `exp`, where `exp − iat` is 10 minutes;
    - a token signed with a different 32-byte secret is rejected.
- [ ] T009 [P] Check API types (contracts/auth-api.md):
  - Add `BE/module/auth/code/CodeRejectedException.java`, an `ApiException` with status 400 and
    two factories, using public constants for the codes and messages:
    - `invalidCode()`: `INVALID_CODE`, "That code is incorrect or has expired.";
    - `attemptsExceeded()`: `CODE_ATTEMPTS_EXCEEDED`, "Too many incorrect tries. Request a new
      code.".
  - Add `BE/module/auth/dto/CodeVerificationBody.java`, a record:
    - `email` carries the `EmailRules` annotations, exactly as in `CodeRequestBody`, and is
      normalized in the compact constructor (`EmailAddress.normalize`);
    - `code` carries `@NotNull` and `@Pattern(regexp = "^[0-9]{6}$")`, both with the message
      "Enter the full 6-digit code." (a constant).
  - Add `BE/module/auth/dto/CodeVerificationResponse.java`, a `sealed interface` that permits
    two records:
    - `SignedIn(String accessToken, Instant accessTokenExpiresAt, String refreshToken, Instant
      refreshTokenExpiresAt)`;
    - `RegistrationRequired(String email, String registrationToken, Instant
      registrationExpiresAt)`.
  - The JSON must carry `"outcome": "SIGNED_IN"` or `"outcome": "REGISTRATION_REQUIRED"`. Use
    `@JsonTypeInfo(use = NAME, include = PROPERTY, property = "outcome")` on the interface and
    `@JsonSubTypes` with those names. The integration tests (T014, T021) check the field. If this
    Jackson version does not write it for a returned record, say so and propose the alternative
    before changing approach.
- [ ] T010 [P] Access rules (research R16):
  - Add `"/api/auth/code-verifications"` to `SecurityConfig.PUBLIC_ENDPOINTS` in
    `BE/config/SecurityConfig.java`.
  - In `BT/integration/SecurityMatchersIT.java`:
    - add `codeVerificationNeedsNoToken`: a POST with no Authorization header and the body
      `{"email":"ana@x.com","code":"000000"}` → 400 `INVALID_CODE`, not 403;
    - remove the `code-verifications` line from `everythingElseIsDenied`, and add
      `GET /api/auth/code-verifications` → 403;
    - update the class Javadoc.
  - This test depends on the endpoint from T013, so run it at the US3 checkpoint.
- [ ] T011 [P] Frontend verify call and cookies (research R11; contracts/auth-api.md):
  - In `FE/lib/api/types.ts`:
    - add `"INVALID_CODE" | "CODE_ATTEMPTS_EXCEEDED"` to `ApiErrorCode`;
    - add `CodeVerificationResponse`, a union on `outcome` of `{ outcome: "SIGNED_IN";
      accessToken; accessTokenExpiresAt; refreshToken; refreshTokenExpiresAt }` and
      `{ outcome: "REGISTRATION_REQUIRED"; email; registrationToken; registrationExpiresAt }`
      (all strings).
  - In `FE/lib/api/auth.ts`, add `verifyCode(email: string, code: string)`, a POST to
    `/auth/code-verifications`.
  - Add `FE/lib/auth/authCookies.ts` (server only) with cookie-name constants `tg_access`,
    `tg_refresh` and `tg_registration`, and `setOutcomeCookies(response:
    CodeVerificationResponse)`:
    - `SIGNED_IN` sets `tg_access` and `tg_refresh` and deletes `tg_registration`;
    - `REGISTRATION_REQUIRED` sets `tg_registration` and deletes `tg_access` and `tg_refresh`;
    - every cookie gets `httpOnly: true, secure: true, sameSite: "lax", path: "/"` and a
      `maxAge` in whole seconds from now until the matching `…ExpiresAt` (never below 0). No
      lifetime is hard-coded (Principle III).
  - In `FE/action/authAction.ts`, add
    `verifyCodeAction(_state: FormState, formData: FormData): Promise<FormState>`:
    - call `verifyCode(formText(formData, "email"), formText(formData, "code"))`, then
      `setOutcomeCookies`;
    - return `{ notice: "You're signed in." }` for `SIGNED_IN` and `{ notice: "Email
      verified." }` for `REGISTRATION_REQUIRED`;
    - on an error, return `toFormState(error)`;
    - never return a token to the page.

**Checkpoint**: `./mvnw verify` passes (with V6 applied and the renamed lock), and so do
`npm run lint` and `npm run build`.

---

## Phase 3: User Story 1 - Go to the code screen right after asking for a code (Priority: P1) 🎯 MVP

**Goal**: Continue goes straight to `/sign-in/code`. That screen sends the 001 code request and
shows its answer.

**Independent Test**: quickstart scenarios 1, 9, 10 and 11. Add a delay to the backend (or
throttle the network in DevTools): the code screen appears before the code request answers,
names the email, and then shows the sent message.

- [ ] T012 [P] [US1] `FE/lib/auth/signInSession.ts` (research R10). Not a component.
  - Type `SignInSession = { email: string; requested?: boolean }`, stored as JSON under the key
    `"tickgeek.signIn"` in `sessionStorage`.
  - Functions:
    - `readSignInSession(): SignInSession | undefined` returns `undefined` when nothing is
      stored, the JSON is bad, or `email` is not a string;
    - `saveSignInSession(session)`;
    - `clearSignInSession()`.
  - Wrap every storage access in `try/catch`. When storage is unavailable, act as if nothing is
    stored.
- [ ] T013 [US1] Code request moves to the code screen (research R10):
  - In `FE/action/authAction.ts`, change the signature to
    `requestCodeAction(email: string): Promise<FormState & { email?: string }>`. On success,
    return the 001 notice exactly as today ("We sent a 6-digit code to {email}. It is valid for
    {codeValidMinutes} minutes.") plus the normalized `email` from the response. On an error,
    return `toFormState(error)`.
  - In `FE/components/auth/EmailForm.tsx`:
    - remove `useActionState`, the server action, the pending/slow state and the notice;
    - on submit, always `preventDefault()` and run the existing `emailProblem` check. If it
      fails, show the message as today. If it passes, call
      `saveSignInSession({ email: <trimmed value> })` (this clears any `requested` flag) and
      then `router.push("/sign-in/code")`;
    - keep the button text "Continue";
    - `FieldError` is no longer needed in this file.
- [ ] T014 [US1] Code screen (FR-001, FR-001a, FR-002; contracts "Frontend routes"):
  - Add `FE/app/sign-in/code/page.tsx`, a Server Component with an `<h1>` (for example "Enter
    your code") that renders `<CodeScreen />`.
  - Add `FE/components/auth/CodeScreen.tsx` (`"use client"`, ≤ 200 lines):
    - read the session only inside `useEffect`, never during render, so server and client HTML
      match. Render nothing until it has been read.
    - Nothing stored → `router.replace("/sign-in")` (US1 scenario 5).
    - Stored, without `requested` → first save `{ ...session, requested: true }`, then call
      `requestCodeAction(email)`. When it answers:
      - accepted: show the notice in a `role="status"` paragraph, and store and show the
        normalized email;
      - refused: show the message, which is `fields.email` joined for `VALIDATION_FAILED` and
        `error.message` otherwise, and a `next/link` "Back to sign-in" to `/sign-in`.
    - Stored with `requested` (a reload) → send no request and show only the email (quickstart
      scenario 11).
    - React Strict Mode runs the effect twice in development. Setting `requested` before the
      call stops the second run from sending again. Do **not** drop the first call's result in
      the effect cleanup, or the answer never shows.
    - Show "Code sent to {email}" (or similar) from the first render after reading, using the
      typed email until the answer arrives.
    - Always render `<CodeForm email={email} />` under the notice or refusal, also after a
      refusal (user decision above). `CodeForm` comes from T016. Until then, leave the slot
      empty.

**Checkpoint**: Continue lands on `/sign-in/code` at once, and the sent message or refusal
appears. The six boxes appear once US2 is done.

---

## Phase 4: User Story 2 - Enter the 6-digit code (Priority: P1)

**Goal**: Six forgiving boxes. An incomplete code never reaches the backend.

**Independent Test**: quickstart scenarios 2 and 3. Fill 4 boxes and press Verify: the screen
shows "Enter the full 6-digit code.", and no request appears in the backend log. Paste `123456`:
all six boxes fill and the focus is on box 6.

- [ ] T015 [P] [US2] `FE/components/auth/CodeInput.tsx` (`"use client"`, research R12):
  - It owns `digits: string[6]` and renders six `<input inputMode="numeric" maxLength={1}>`
    with `aria-label="Digit n of 6"`. Box 1 has `autoComplete="one-time-code"` and `autoFocus`.
  - It also renders `<input type="hidden" name="code" value={digits.join("")} />`.
  - Typing a non-digit leaves the box as it was. A digit fills the box and moves focus to the
    next box.
  - Backspace in an empty box moves focus to the previous box.
  - Paste into any box: take the first 6 digits of the pasted text, fill from box 1 and focus
    the last box filled. Call `preventDefault()` on the paste event.
  - Calls `onChange?.()` on every change, so the form can clear its message.
- [ ] T016 [US2] `FE/components/auth/CodeForm.tsx` (`"use client"`, FR-004). Depends on T011
  and T015.
  - `useActionState(verifyCodeAction, {})`. The `<form>` holds
    `<input type="hidden" name="email" value={email} />`, `<CodeInput />` and a submit button,
    "Verify" (or "Verifying…" while pending), disabled while pending.
  - `onSubmit`: if the `code` value from `FormData` has fewer than 6 digits, call
    `preventDefault()` and show "Enter the full 6-digit code." (a constant). No request is sent
    (SC-003).
  - Show the action's `notice` in a `role="status"` paragraph. When a notice arrives, call
    `clearSignInSession()` (research R11). The page does not navigate (FR-012).
  - Show `<FieldError fields={state.fields} name="code" />` for the backend format check.
  - Render it from `CodeScreen` (the slot from T014).

**Checkpoint**: US1 and US2 work in the browser. With a real code, Verify calls the backend once
US3 is done.

---

## Phase 5: User Story 3 - Known user: the code signs them in (Priority: P1)

**Goal**: The correct code for an email that has an account returns `SIGNED_IN` with an access
JWT and a refresh token, adds one `refresh_tokens` row, and marks the code `USED`.

**Independent Test**: quickstart scenarios 4 and 5. Insert a `users` row, request a code, submit
it, and check: 200 `SIGNED_IN`, one new `refresh_tokens` row whose `token_hash` equals
`TokenHasher.hash(refreshToken)`, the code is `USED` with `used_at` set, and the `users` row is
unchanged.

### Tests for User Story 3

- [ ] T017 [P] [US3] `BT/module/auth/signin/SignInIssuerTest.java` (mocks, fixed clock,
  `TestProperties.tokens()`):
  - `issue(user, now)` calls `AccessTokenIssuer.issue(user.getId(), now)`;
  - it saves one `RefreshToken` with the right `userId`, `tokenHash = hasher.hash(raw)` (never
    the raw token), `createdAt = now` and `expiresAt = now + 7 d`;
  - it returns a `SignedIn` carrying the raw refresh token and both expiry times.
- [ ] T018 [P] [US3] `BT/module/auth/code/CodeVerificationServiceTest.java`, first cases (mocks,
  `MutableClock`, `TestProperties.auth()`):
  - In order: `emailLock.lockOrRefuse(normalized)`, then `findLiveByEmail`, then the user lookup.
  - The email is normalized before use (`" Ana@Example.com "` → `ana@example.com`).
  - `ACTIVE`, not expired, matching hash, user present → the code is `USED` with
    `usedAt = now`, and `SignInIssuer.issue` is called.
  - No live code → `CodeRejectedException` `INVALID_CODE`. `CodeHasher.hash` is still called
    once, and the user is not looked up (R3, SC-005).
  - `lockOrRefuse` throws `TooManyRequestsException` → nothing after it runs.
- [ ] T019 [P] [US3] `BT/integration/AbstractCodeVerificationIT.java` (helpers) and
  `BT/integration/CodeVerificationEndpointIT.java`, known-user cases (research R15):
  - Helpers:
    - `insertUser(email)`: a `users` row with a fixed UUIDv7, first name and last name;
    - `liveCode(email)`: call `requestCode(email)`, wait with Awaitility until the code is
      `ACTIVE`, then read the plain code from the `RecordingEmailSender.calls()` payload with
      the JSON key `code`;
    - `verify(email, code)`: `postJson("/api/auth/code-verifications", …)`.
  - Cases:
    - correct code with an account → 200, `$.outcome = SIGNED_IN`, `accessToken` present,
      `accessTokenExpiresAt = now + 10 min`, a 43-character `refreshToken`,
      `refreshTokenExpiresAt = now + 7 d`;
    - one `refresh_tokens` row whose `token_hash` is the SHA-256 hex of the returned token and
      not the token itself;
    - the code is `USED` with `used_at` set;
    - the `users` row is unchanged (`email`, names, `created_at`);
    - two sign-ins of one user → two `refresh_tokens` rows, and the first is unchanged
      (FR-008b);
    - submitting the same code again → 400 `INVALID_CODE` (US3 scenario 2);
    - validation → 400 `VALIDATION_FAILED` with `fields.code` "Enter the full 6-digit code."
      for `"12345"`, `"12a456"` and a missing code, and with `fields.email` carrying the 001
      messages for an empty or bad email.

### Implementation for User Story 3

- [ ] T020 [P] [US3] Accounts and refresh tokens (data-model.md):
  - Add `BE/module/auth/user/User.java`, an `@Entity @Table(name = "users")` with:
    - `@Id @UuidGenerator(style = VERSION_7) UUID id`, as in `Outbox`;
    - `email`, `firstName`, `lastName` and `createdAt` (`insertable = false, updatable =
      false`, because the database sets it);
    - a `protected` no-argument constructor and getters only. Nothing in this feature creates
      or changes a user.
  - Add `BE/module/auth/user/UserRepository.java`:
    `JpaRepository<User, UUID>` with `Optional<User> findByEmail(String email)`.
  - Add `BE/module/auth/signin/RefreshToken.java`, an `@Entity @Table(name = "refresh_tokens")`:
    - `@Id @GeneratedValue(strategy = IDENTITY) Long id`;
    - `UUID userId` (column `user_id`), `tokenHash`, `createdAt`, `expiresAt`, and a nullable
      `revokedAt` that this feature never writes;
    - a factory `issued(UUID userId, String tokenHash, Instant now, Instant expiresAt)`.
  - Add `BE/module/auth/signin/RefreshTokenRepository.java`:
    `JpaRepository<RefreshToken, Long>`.
  - `ddl-auto: validate` must pass against V6.
- [ ] T021 [US3] `BE/module/auth/signin/SignInIssuer.java`, a `@Component` with
  `@Transactional(propagation = MANDATORY)` and
  `CodeVerificationResponse.SignedIn issue(User user, Instant now)` (research R9):
  - access JWT from `AccessTokenIssuer`;
  - raw refresh token from `OpaqueTokenGenerator`;
  - save `RefreshToken.issued(user.getId(), tokenHasher.hash(raw), now, now + refreshTtl)`;
  - return the token values and expiry times.
  - Never log a token. Depends on T007, T008, T020.
- [ ] T022 [US3] The check, the correct-code path (research R2, R3, R9):
  - In `BE/module/auth/code/VerificationCodeRepository.java`, add
    `Optional<VerificationCode> findLiveByEmail(String email)` as JPQL:
    `where c.email = :email and c.status in (PENDING, ACTIVE)` (at most one, 001 R4).
  - In `BE/module/auth/code/VerificationCode.java`, add `void markUsed(Instant now)`: status
    `USED`, `usedAt = now`.
  - Add `BE/module/auth/code/CodeVerificationService.java`, a `@Service` with
    `@Transactional(noRollbackFor = CodeRejectedException.class)` (R4) and
    `CodeVerificationResponse verify(String email, String code)`. In order:
    1. normalize the email;
    2. `emailLock.lockOrRefuse(email)`;
    3. `now = clock.instant()`;
    4. `findLiveByEmail`;
    5. `submitted = codeHasher.hash(email, code)`, computed every time, even with no live code;
    6. accept only an `ACTIVE` code whose stored hash equals `submitted`, compared with
       `MessageDigest.isEqual` on the UTF-8 bytes. Anything else throws
       `CodeRejectedException.invalidCode()`; US5 refines this;
    7. `markUsed(now)`;
    8. `users.findByEmail(email).map(user -> signInIssuer.issue(user, now))`. Until T026 (US4),
       end the chain with `.orElseThrow()`; T026 replaces that with `.orElseGet(...)`.
  - Keep each method ≤ 30 lines and put each step in a small private method (Principle I).
    Never log the code or a token.
- [ ] T023 [US3] Endpoint in `BE/module/auth/AuthController.java`:
  `@PostMapping("/code-verifications")` with the default 200,
  `CodeVerificationResponse verifyCode(@Valid @RequestBody CodeVerificationBody body)` →
  `verifications.verify(body.email(), body.code())`. The controller only maps (Principle II).

**Checkpoint**: T017–T019 and T010's `SecurityMatchersIT` pass. In the browser, a known account
sees "You're signed in.", and `tg_access` and `tg_refresh` are HttpOnly cookies (quickstart 4).

---

## Phase 6: User Story 4 - New user: the code grants a registration permit (Priority: P1)

**Goal**: The correct code for an email with no account returns `REGISTRATION_REQUIRED`, leaves
exactly one `ACTIVE` pending registration, and creates no account.

**Independent Test**: quickstart scenarios 6 and 7.

### Tests for User Story 4

- [ ] T024 [P] [US4] `BT/module/auth/registration/RegistrationStarterTest.java` (mocks, fixed
  clock, `TestProperties.tokens()`):
  - `replaceActive(email)` is called before `save`;
  - the saved row is `ACTIVE`, with `tokenHash = hasher.hash(raw)`, `createdAt = now` and
    `expiresAt = now + 30 min`;
  - it returns a `RegistrationRequired` with the email, the raw token and the expiry.
  - In `BT/module/auth/code/CodeVerificationServiceTest.java`, add: user absent →
    `RegistrationStarter.start(email, now)` is called and `SignInIssuer` is not.
- [ ] T025 [P] [US4] In `BT/integration/CodeVerificationEndpointIT.java`, add:
  - correct code, no account → 200, `$.outcome = REGISTRATION_REQUIRED`, `$.email`, a
    43-character `registrationToken`, `registrationExpiresAt = now + 30 min`;
  - one `ACTIVE` `pending_registrations` row whose `token_hash` is the SHA-256 hex of the token;
  - no `users` row and no `refresh_tokens` row;
  - a second code verified for the same email → the first row is `REPLACED`, the new row is
    `ACTIVE`, and exactly one `ACTIVE` row remains (FR-010). Move the clock past the 60 s
    cooldown before requesting the second code.

### Implementation for User Story 4

- [ ] T026 [US4] Pending registrations (data-model.md, research R8):
  - Add `BE/module/auth/registration/PendingRegistrationStatus.java`, an enum with `ACTIVE`,
    `USED` and `REPLACED`.
  - Add `BE/module/auth/registration/PendingRegistration.java`, an
    `@Entity @Table(name = "pending_registrations")`:
    - an `IDENTITY` id;
    - `email`, `tokenHash`, `status` (`EnumType.STRING`, plain `text` like `verification_codes`,
      not a Postgres enum), `createdAt`, `expiresAt`, and a nullable `usedAt` that this feature
      never writes;
    - a factory `active(String email, String tokenHash, Instant now, Instant expiresAt)`.
  - Add `BE/module/auth/registration/PendingRegistrationRepository.java`:
    - `JpaRepository<PendingRegistration, Long>`;
    - `@Modifying(flushAutomatically = true)`, native
      `UPDATE pending_registrations SET status = 'REPLACED' WHERE email = :email AND status =
      'ACTIVE'`, as `int replaceActive(String email)`.
  - Add `BE/module/auth/registration/RegistrationStarter.java`, a `@Component` with
    `@Transactional(propagation = MANDATORY)` and
    `CodeVerificationResponse.RegistrationRequired start(String email, Instant now)`:
    `replaceActive`, then save a new `ACTIVE` row with the hashed token and
    `expiresAt = now + registrationTtl`. Never log the token.
  - In `BE/module/auth/code/CodeVerificationService.java`, replace `.orElseThrow()` with
    `.orElseGet(() -> registrationStarter.start(email, now))`. That is the only branch, with no
    type switch (Principle II).

**Checkpoint**: a new email sees "Email verified." and gets a `tg_registration` cookie, and the
access and refresh cookies are deleted (quickstart 6).

---

## Phase 7: User Story 5 - Wrong, expired or exhausted codes (Priority: P1)

**Goal**: The full research R3 table. Wrong tries are counted under the email lock, the 5th one
invalidates the code, and every refusal looks the same for known and unknown emails.

**Independent Test**: quickstart scenario 8, and the R3 table cases below.

### Tests for User Story 5

- [ ] T027 [P] [US5] In `BT/module/auth/code/CodeVerificationServiceTest.java`, add one test
  per R3 row:
  - `ACTIVE`, `expiresAt <= now` (test exactly `now` and later), any hash → `INVALID_CODE`;
    `attemptCount` unchanged and the code not used;
  - `PENDING` with a matching hash → a wrong try (`attemptCount` +1), `INVALID_CODE`;
  - `ACTIVE`, not expired, wrong hash → +1, `INVALID_CODE`;
  - the 5th wrong try (`attemptCount` 4 → 5) → status `INVALIDATED`, `CODE_ATTEMPTS_EXCEEDED`;
  - `max-wrong-tries` = 3 → `INVALIDATED` on the 3rd wrong try (the configured value is used,
    FR-006);
  - none of the refusals looks up a user (SC-005).
  - Add `BT/module/auth/code/VerificationCodeTest.java`, covering:
    - `isExpiredAt` for `null`, before, equal to and after `expiresAt`;
    - `recordWrongTry(max)` increments, and returns true and sets `INVALIDATED` only when the
      count reaches `max`;
    - `markUsed`.
- [ ] T028 [P] [US5] In `BT/integration/CodeVerificationEndpointIT.java`, add:
  - a wrong code → 400 `INVALID_CODE`, "That code is incorrect or has expired.", and
    `attempt_count = 1`;
  - 5 wrong codes → the first 4 `INVALID_CODE`, the 5th `CODE_ATTEMPTS_EXCEEDED` ("Too many
    incorrect tries. Request a new code."), status `INVALIDATED`; then the correct code →
    `INVALID_CODE`;
  - an expired code (clock + 10 min) → `INVALID_CODE`, and `attempt_count` is unchanged;
  - a replaced code (move the clock past the cooldown, request a new code, submit the old one)
    → `INVALID_CODE`;
  - a not-yet-live code (`RecordingEmailSender.alwaysFail()`, code still `PENDING`) →
    `INVALID_CODE`, `attempt_count = 1`;
  - the same wrong code for a known and an unknown email → identical status and body (SC-005).
- [ ] T029 [P] [US5] Add `BT/integration/CodeVerificationConcurrencyIT.java` (the
  `runInParallel` pattern from `CodeRequestConcurrencyIT`):
  - 2 parallel correct submits for one live code → one 200 and one 400 `INVALID_CODE`; one
    `refresh_tokens` row (or one pending registration); the code is `USED`;
  - 8 parallel wrong submits → `attempt_count = 5`, status `INVALIDATED`, exactly one
    `CODE_ATTEMPTS_EXCEEDED`, and the rest `INVALID_CODE` (SC-002).

### Implementation for User Story 5

- [ ] T030 [US5] Wrong tries and expiry (research R3, R4, R5):
  - In `BE/module/auth/code/VerificationCode.java`, add:
    - `boolean isExpiredAt(Instant now)`: `expiresAt != null && !now.isBefore(expiresAt)`;
    - `boolean recordWrongTry(int maxWrongTries)`: `attemptCount++`, and when it reaches the
      maximum, status `INVALIDATED` and return true.
  - In `BE/module/auth/code/CodeVerificationService.java`, replace step 6 with the R3 table:
    - none → `invalidCode()`, nothing written;
    - `ACTIVE` and `isExpiredAt(now)` → `invalidCode()`, nothing written;
    - `PENDING`, or `ACTIVE` with a different hash → `recordWrongTry(properties.verification()
      .maxWrongTries())`, then `attemptsExceeded()` if it returned true, else `invalidCode()`;
    - `ACTIVE`, not expired, matching hash → continue.
  - The writes commit through `noRollbackFor` (R4) and JPA dirty checking. Add no
    `REQUIRES_NEW` transaction.
- [ ] T031 [US5] In `FE/components/auth/CodeForm.tsx`, show refusals (FR-013, US5 scenario 1):
  - show `state.error.message` when there are no `fields`;
  - after every refusal (each new `state` with an `error`), clear the boxes and focus box 1. Do
    this by changing the `key` of `<CodeInput />`, which remounts it with `autoFocus` on box 1;
  - the message stays until the user types again.

**Checkpoint**: all five stories work. Quickstart scenarios 1–11 pass.

---

## Phase 8: Polish & Cross-Cutting

- [ ] T032 [P] Check every new and changed file:
  - backend against constitution I and II: methods ≤ 30 lines, ≤ 3 parameters, no magic values,
    constructor injection, no type switches;
  - frontend against IV: no `any`, one component per file, ≤ 200 lines, API calls only in
    `lib/api/`, `"use client"` only where needed;
  - no log line, exception message or response anywhere can contain a code or a token
    (plan.md constraints);
  - keep Javadoc short (CLAUDE.md).
- [ ] T033 [P] Docs:
  - in `specs/001-request-code/contracts/auth-api.md`, mark the "/sign-in shows the sent
    message" and "No cookies are set" lines as superseded by 003, with a link (plan.md "Changes
    to recorded decisions");
  - in `specs/001-request-code/data-model.md`, change "`USED` … not written by any code yet" to
    "written by 003".
- [ ] T034 Run `cd tickgeek_backend && ./mvnw verify` (tests plus the 80% coverage gate) and
  `cd tickgeek_frontend && npm run lint && npm run build`. Then run the manual scenarios in
  [quickstart.md](quickstart.md) in Chrome and Firefox. That also settles the research R11
  question of whether `secure` cookies work on `http://localhost`.

---

## Dependencies & Execution Order

- Setup (T001–T002) → Foundational (T003–T011) → US1 → US2 → US3 → US4 → US5 → Polish.
- T005 depends on T004. T010's test needs T023. T003 must exist before any integration test
  runs, because `resetState` truncates the new tables.
- The frontend (US1, US2) and the backend (US3–US5) can be built in parallel after Phase 2. The
  browser checks for US3–US5 need both.
- US3, US4 and US5 each edit `CodeVerificationService.java` and its test. Do them in order.
- T016 and T031 both edit `CodeForm.tsx`. T014 renders T016's component.
- Within each backend story, write the tests first and see them fail.

## Parallel Examples

- Setup: T001 ∥ T002.
- Foundational:
  - T003 ∥ T004 ∥ T006 ∥ T007 ∥ T008 ∥ T009 ∥ T010 ∥ T011;
  - then T005.
- US1: T012, then T013 → T014.
- US2: T015, then T016.
- US3:
  - tests T017 ∥ T018 ∥ T019;
  - then T020;
  - then T021 → T022 → T023.
- US4: T024 ∥ T025, then T026.
- US5: T027 ∥ T028 ∥ T029, then T030; T031 at any time after T016.
- Polish: T032 ∥ T033, then T034.

## Implementation Strategy

1. **MVP = US1 + US2 + US3** (T001–T023): the user reaches the code screen, types the code, and
   a known account is signed in. Because US5 isn't done yet, wrong codes are refused but not
   counted. Don't deploy at this point.
2. Add US4 (new emails get a registration permit).
3. Add US5 (try limit, expiry, PENDING codes). This is the first point where the branch is safe
   to deploy.
4. Polish and run the full verify.
