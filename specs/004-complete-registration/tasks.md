---

description: "Task list for Finish Registration and Land on the Main Page"
---

# Tasks: Finish Registration and Land on the Main Page

**Input**: Design documents from `/specs/004-complete-registration/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/auth-api.md](contracts/auth-api.md),
[quickstart.md](quickstart.md)

**Tests**: Required for the backend. Constitution Principle V asks for service unit tests, at
least one integration test per endpoint and 80% line coverage on new code; research.md R17 lists
the cases. Follow the existing test style: a Javadoc on each test saying what it proves and its
cases, and `// Given / When / Then` comments. The frontend has no test runner; it is checked
with `npm run lint`, `npm run build` and the manual scenarios in quickstart.md.

**Follows from the design, not a new choice**: `GET /api/users/me` for a token whose user no
longer exists answers 401 `ACCOUNT_NOT_FOUND` ("Your session has ended. Sign in again."). The
frontend treats it like any 401 (research R13), and renewal then fails because the account's
refresh tokens were deleted with it (`ON DELETE CASCADE`).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: Can run in parallel (different files, no dependency on an incomplete task)
- **[Story]**: User story from spec.md (US1–US5)

## Path Conventions

- `BE/` = `tickgeek_backend/src/main/java/minhdoswe/tickgeek/`
- `BR/` = `tickgeek_backend/src/main/resources/`
- `BT/` = `tickgeek_backend/src/test/java/minhdoswe/tickgeek/`
- `FE/` = `tickgeek_frontend/`

Before any frontend task, read the relevant guide in `FE/node_modules/next/dist/docs/`
(`FE/AGENTS.md`). In particular: `01-app/01-getting-started/16-proxy.md`,
`01-app/03-api-reference/03-file-conventions/proxy.md`,
`01-app/03-api-reference/04-functions/cookies.md`, `01-app/01-getting-started/08-caching.md`
(`<Suspense>` around components that read cookies, because `cacheComponents: true`) and the
route handler docs.

---

## Phase 1: Setup

- [X] T001 Configuration (research R15):
  - `BE/config/TokenProperties.java`: add `Duration refreshReuseGrace` between
    `registrationTtl` and `jwtSecret`. In the compact constructor, after the secret check,
    refuse startup unless the grace is positive and shorter than `accessTtl`, with the message
    `tickgeek.auth.tokens.refresh-reuse-grace must be positive and shorter than access-ttl`.
  - Add `BE/config/RegistrationProperties.java`: a record
    `@ConfigurationProperties("tickgeek.auth.registration")` with `int nameMaxLength`; refuse
    startup unless it is at least 1 (`tickgeek.auth.registration.name-max-length must be at
    least 1`). `@ConfigurationPropertiesScan` in `TickgeekApplication` picks it up, and
    `EagerPropertiesConfig` creates it at startup.
  - `BR/application.yaml` and `BR/application-local.yaml`: under `tickgeek.auth.tokens` add
    `refresh-reuse-grace: 30s`; under `tickgeek.auth` add
    ```yaml
    registration:
      name-max-length: 50
    ```
- [X] T002 [P] Configuration tests:
  - `BT/config/TokenPropertiesTest.java`: update to the 5-argument constructor; add cases: grace
    0 or negative → startup error naming `refresh-reuse-grace`; grace equal to `accessTtl` →
    error; 30 s with a 10 min access TTL → accepted.
  - Add `BT/config/RegistrationPropertiesTest.java`: 0 → error naming `name-max-length`; 1 and
    50 → accepted.
  - `BT/support/TestProperties.java`: pass `Duration.ofSeconds(30)` as the grace in `tokens()`;
    add `registration()` returning `new RegistrationProperties(50)`.
- [X] T003 [P] Field errors on `ApiException` (research R11):
  - `BE/common/ApiException.java`: add a second protected constructor taking
    `Map<String, List<String>> fields`, and `public Map<String, List<String>> fields()` (null when
    none). The existing constructor passes null.
  - `BE/common/GlobalExceptionHandler.java`: `handleApi` builds
    `new ErrorResponse(exception.error(), exception.getMessage(), exception.fields())`. Make
    `VALIDATION_FAILED` and `VALIDATION_MESSAGE` `public static final`, so the name refusal (T040)
    reuses them.

---

## Phase 2: Foundational

**⚠️ No user story can start until this phase is done.**

- [X] T004 Migration `BR/db/migration/V7__create_blocked_name_words.sql` (data-model.md). Load the
  `supabase-postgres-best-practices` skill first. Header comment pointing to
  `specs/004-complete-registration/data-model.md`, in the V6 style.
  - `word TEXT PRIMARY KEY`; `created_at TIMESTAMPTZ NOT NULL DEFAULT now()`;
  - `CONSTRAINT blocked_name_words_word_check CHECK (word = lower(word) AND word <> '' AND word
    !~ '[ .''’-]')`: "lower-case, not empty, no space, hyphen, apostrophe (`'` or `’`) or period";
  - no rows inserted (the owner adds the words, research R10).
- [X] T005 Migration `BR/db/migration/V8__add_refresh_token_chains.sql` (research R5,
  data-model.md). Only adds things; the previous backend must keep working.
  - `ALTER TABLE refresh_tokens ADD COLUMN chain_id UUID NOT NULL DEFAULT gen_random_uuid()`;
  - `ADD COLUMN replaced_at TIMESTAMPTZ` (NULL);
  - `CREATE INDEX refresh_tokens_chain_id_idx ON refresh_tokens (chain_id)`.
  - In `BT/support/AbstractIntegrationTest.resetState()`, add `blocked_name_words` to the
    `TRUNCATE`.
- [X] T006 Refresh token chains in the entity and the issuer (research R2, R5). Depends on T005.
  - `BE/module/auth/signin/RefreshToken.java`: map `chain_id` (`UUID chainId`, not null) and
    `replaced_at` (`Instant replacedAt`). Change the factory to
    `issued(UUID userId, UUID chainId, String tokenHash, Instant now, Instant expiresAt)`. Add
    `markReplaced(Instant now)`, `boolean isReplacedWithin(Duration grace, Instant now)`
    (`replacedAt != null && now.isBefore(replacedAt.plus(grace))`),
    `boolean isExpiredAt(Instant now)` (`!expiresAt.isAfter(now)`), and getters for the new
    fields. Update the "Set by a later sign-out or refresh feature" comment on `revokedAt` to
    say sign-out and the theft alarm set it.
  - `BE/module/auth/signin/SignInIssuer.java`: add
    `issueInChain(UUID userId, UUID chainId, Instant now)` (the current body, with the chain);
    `issue(User user, Instant now)` calls it with `UUID.randomUUID()` (a new chain per sign-in).
  - `BT/module/auth/signin/SignInIssuerTest.java`: update; add cases: two `issue` calls get
    different chains; `issueInChain` keeps the given chain; the new row expires at
    `now + refreshTtl`.
- [X] T007 [P] Frontend API types and client (contracts/auth-api.md):
  - `FE/lib/api/types.ts`: add `RegistrationLookupResponse = { email: string;
    registrationExpiresAt: string }` and `MeResponse = { id: string; email: string; firstName:
    string; lastName: string }`; extend `ApiErrorCode` with `"REGISTRATION_EXPIRED" |
    "REFRESH_REJECTED" | "ACCOUNT_NOT_FOUND"`.
  - `FE/lib/api/client.ts`: add `accessToken?: string` to `ApiRequest`; when set, send
    `Authorization: Bearer <token>`. Nothing else changes.
- [X] T008 [P] Cookie helpers in `FE/lib/auth/authCookies.ts` (research R12, R14):
  - export the existing `cookieOptions(expiresAt)` so the proxy and the renew route use the same
    settings;
  - add `clearSessionCookies()`, which deletes `tg_access`, `tg_refresh` and `tg_registration`
    with `cookies()`.

**Checkpoint**: migrations run, every sign-in starts a chain, and the frontend can send a bearer
token.

---

## Phase 3: User Story 1 - Known user lands on the main page (Priority: P1) 🎯 MVP

**Goal**: A correct code for a known account leads to `/`, which greets the user by first name.
Signed-out visitors can't see `/`; signed-in users skip the sign-in screens.

**Independent Test**: With an account for `ana@example.com` (first name "Ana") and a live code,
submit the correct code; the browser ends on `/` showing "Ana" (quickstart "Route guards").

### Tests for User Story 1

- [X] T009 [P] [US1] `BT/integration/UserMeEndpointIT.java`: insert an account, sign a JWT with
  `AccessTokenIssuer` (or call the code check), then `GET /api/users/me`:
  - valid token → 200 with `id`, `email`, `firstName`, `lastName`;
  - no header, a token signed with another 32-byte secret, a token with `iss` other than
    `tickgeek`, and a token whose `exp` is more than 60 s before the `MutableClock`'s now → 401;
  - a valid token whose user was deleted → 401 `ACCOUNT_NOT_FOUND`.
  If Spring's timestamp check uses the system clock rather than `MutableClock`, build the expired
  token with an issue time in the past instead, and say so in the test's Javadoc.
- [X] T010 [P] [US1] `BT/module/auth/user/UserServiceTest.java`: existing user → `MeResponse`
  with the account's fields; unknown id → `AccountNotFoundException`.
- [X] T011 [P] [US1] `BT/integration/SecurityMatchersIT.java`: add `GET /api/users/me` without a
  token → 401 (not 403), and `POST /api/users/me` → 403 (still denied). Update the class Javadoc
  to cite `specs/004-complete-registration/research.md R6`.

### Implementation for User Story 1

- [X] T012 [US1] Access token verification (research R6):
  - `BE/config/JwtConfig.java`: add a `JwtDecoder` bean:
    `NimbusJwtDecoder.withSecretKey(signingKey(secret)).macAlgorithm(MacAlgorithm.HS256).build()`,
    then `setJwtValidator(JwtValidators.createDefaultWithIssuer(AccessTokenIssuer.ISSUER))`. Check
    both in the `spring-security-oauth2-jose-7.1.1` javadoc before use.
  - `BE/config/SecurityConfig.java`: add `.oauth2ResourceServer(server ->
    server.jwt(Customizer.withDefaults()))` and
    `.requestMatchers(HttpMethod.GET, "/api/users/me").authenticated()` before
    `anyRequest().denyAll()`.
- [X] T013 [US1] `GET /api/users/me`. Depends on T012.
  - Add `BE/module/auth/user/MeResponse.java`: record `(UUID id, String email, String firstName,
    String lastName)`.
  - Add `BE/module/auth/user/AccountNotFoundException.java`: `ApiException`, 401,
    `ACCOUNT_NOT_FOUND`, "Your session has ended. Sign in again.".
  - Add `BE/module/auth/user/UserService.java`: `@Transactional(readOnly = true) MeResponse
    me(UUID userId)`.
  - Add `BE/module/auth/user/UserController.java`: `@GetMapping("/api/users/me")`, takes
    `@AuthenticationPrincipal Jwt jwt`, calls `users.me(UUID.fromString(jwt.getSubject()))`.
- [X] T014 [P] [US1] `FE/lib/api/users.ts`: `getMe(accessToken: string): Promise<MeResponse>`
  via `apiFetch("/users/me", { accessToken })`.
- [X] T015 [US1] Route rules in `FE/proxy.ts` (research R14), without renewal yet (T056 adds
  it):
  - `export const config = { matcher: ["/((?!_next/static|_next/image|favicon.ico|auth/renew).*)"] }`;
  - read cookies with `request.cookies`;
  - `/`: no `tg_access` → `NextResponse.redirect(new URL("/sign-in", request.url))`;
  - `/sign-in` and `/sign-in/code`: `tg_access` present → redirect to `/`;
  - otherwise `NextResponse.next()`.
  Keep the file small: put the path rules in a helper in the same folder if it passes 60 lines.
- [X] T016 [US1] Renew route `FE/app/auth/renew/route.ts` (research R13): `GET` handler.
  - Read `next` from the query; accept it only if it starts with `/` and not `//`, else use `/`.
  - If the `tg_renewing` cookie is present: `clearSessionCookies()`, delete `tg_renewing`,
    redirect to `/sign-in`.
  - Otherwise: delete `tg_access`, set `tg_renewing` (`HttpOnly`, `Secure`, `SameSite=Lax`,
    `Path=/`, `Max-Age=10`), redirect to `next`. Name the 10 seconds as a constant.
- [X] T017 [US1] Main page. Depends on T014, T016.
  - Add `FE/components/home/Greeting.tsx` (Server Component): read `tg_access` with `cookies()`;
    missing → `redirect("/sign-in")`; call `getMe`; an `ApiError` with status 401 →
    `redirect("/auth/renew?next=/")`; other errors are rethrown. Render
    `<h1>Hi {firstName}</h1>`.
  - Replace `FE/app/page.tsx`: drop the redirect; render `<main>`, the `TickGeek` wordmark (as in
    `FE/app/sign-in/layout.tsx`) and `<Suspense fallback={<p className="muted">Loading…</p>}>
    <Greeting /></Suspense>`.
- [X] T018 [US1] After a correct code for a known account (FR-001):
  - `FE/action/formState.ts`: add `next?: string` to `FormState`.
  - `FE/action/authAction.ts`: `verifyCodeAction` sets the cookies as now and returns
    `{ next: "/" }` for `SIGNED_IN`. Remove `SIGNED_IN_NOTICE`. Leave the
    `REGISTRATION_REQUIRED` branch returning its notice until T028.
  - `FE/components/auth/CodeForm.tsx`: when `state.next` is set, call `clearSignInSession()`
    and `router.replace(state.next)` (`useRouter` from `next/navigation`). Remove the notice
    paragraph only when T028 removes the last notice.

**Checkpoint**: a known user lands on `/` with their name; `/` is closed to signed-out visitors.

---

## Phase 4: User Story 2 - New user is sent to the name step (Priority: P1)

**Goal**: A correct code for a new email leads to `/sign-in/name`, which shows the verified email
and two name boxes, and only opens with a usable registration token.

**Independent Test**: With no account for `bo@example.com`, submit the correct code; the browser
ends on `/sign-in/name` showing "Create your account for bo@example.com".

### Tests for User Story 2

- [X] T019 [P] [US2] `BT/integration/RegistrationLookupEndpointIT.java`: get a registration
  token through the code check, then `POST /api/auth/registration-lookups`:
  - active → 200 with the normalized `email` and `registrationExpiresAt`;
  - after a second correct code for the same email (old token `REPLACED`), after the
    `MutableClock` passes `expires_at`, an unknown token, and a `USED` row (set with SQL) → 400
    `REGISTRATION_EXPIRED` with "Your sign-up has expired. Sign in again.";
  - missing or blank `registrationToken` → 400 `VALIDATION_FAILED` with
    `fields.registrationToken`.
- [X] T020 [P] [US2] Lookup cases, written into `BT/module/auth/registration/RegistrationServiceTest.java` with T031 (one test class per service) (Mockito):
  active and unexpired → response; not found, `REPLACED`, `USED`, expired → exception.
- [X] T021 [P] [US2] `BT/integration/SecurityMatchersIT.java`: `POST
  /api/auth/registration-lookups` without a token reaches the endpoint (400
  `REGISTRATION_EXPIRED`, not 403).

### Implementation for User Story 2

- [X] T022 [P] [US2] `BE/module/auth/registration/PendingRegistration.java`: add
  `boolean isUsableAt(Instant now)` ("`ACTIVE` and `expires_at > now`") and
  `markUsed(Instant now)` (status `USED`, `usedAt = now`). Remove the "Written by the later name
  step" comments here and in `PendingRegistrationStatus.java`.
- [X] T023 [P] [US2] `BE/module/auth/registration/PendingRegistrationRepository.java`: add
  `Optional<PendingRegistration> findByTokenHash(String tokenHash)` and
  `@Query("SELECT r.email FROM PendingRegistration r WHERE r.tokenHash = :tokenHash")
  Optional<String> findEmailByTokenHash(String tokenHash)`.
- [X] T024 [P] [US2] Add `BE/module/auth/registration/RegistrationExpiredException.java`:
  `ApiException`, 400, `REGISTRATION_EXPIRED`, "Your sign-up has expired. Sign in again.".
- [X] T025 [US2] Lookup service and endpoint (research R7). Depends on T022–T024.
  - Add DTOs in `BE/module/auth/dto/`: `RegistrationLookupBody(@NotBlank String
    registrationToken)` and `RegistrationLookupResponse(String email, Instant
    registrationExpiresAt)`.
  - Add `BE/module/auth/registration/RegistrationService.java` with
    `@Transactional(readOnly = true) RegistrationLookupResponse lookup(String token)`: hash with
    `TokenHasher`, `findByTokenHash`, keep it only if `isUsableAt(clock.instant())`, else throw
    `RegistrationExpiredException`.
  - `BE/module/auth/AuthController.java`: `@PostMapping("/registration-lookups")`.
  - `BE/config/SecurityConfig.java`: add `/api/auth/registration-lookups` to
    `PUBLIC_ENDPOINTS`.
- [X] T026 [P] [US2] `FE/lib/api/auth.ts`: `lookupRegistration(registrationToken: string):
  Promise<RegistrationLookupResponse>`.
- [X] T027 [US2] Name page shell. Depends on T026.
  - Add `FE/app/sign-in/name/page.tsx`: `<Suspense fallback={<p className="muted">Loading…</p>}>
    <NameStep /></Suspense>` (the sign-in layout already adds `<main>` and the wordmark).
  - Add `FE/components/auth/NameStep.tsx` (Server Component): read `tg_registration`; missing →
    `redirect("/sign-in")`; call `lookupRegistration`; an `ApiError` with code
    `REGISTRATION_EXPIRED` → `redirect("/sign-in")`. Render
    `<h1>Create your account for {email}</h1>` and `<NameForm />`. `NameForm` comes from T036,
    so implement T027 and T036 together; no placeholder component.
  - `FE/proxy.ts`: `/sign-in/name` with `tg_access` → redirect `/`; without `tg_registration`
    → redirect `/sign-in`.
- [X] T028 [US2] After a correct code for a new email (FR-002): `FE/action/authAction.ts` returns
  `{ next: "/sign-in/name" }` for `REGISTRATION_REQUIRED` and drops `EMAIL_VERIFIED_NOTICE`;
  `FE/components/auth/CodeForm.tsx` drops the notice paragraph (both notices are gone, research
  R14).

**Checkpoint**: a new user reaches the name page; it refuses to open without a usable token.

---

## Phase 5: User Story 3 - A valid name creates the account and signs the user in (Priority: P1)

**Goal**: Submitting a first and last name creates the account, uses up the token, signs the user
in and lands them on `/`. One account per email, even under double submits.

**Independent Test**: From the name page for `bo@example.com`, submit "Bo" / "Nguyen"; one account
exists, the token is `USED`, and `/` shows "Bo".

### Tests for User Story 3

- [X] T029 [P] [US3] `BT/integration/RegistrationEndpointIT.java` (`POST
  /api/auth/registrations`):
  - "  Bo  " / " Nguyen " → 200 with `$.outcome == "SIGNED_IN"`, an access token, a refresh
    token; `users` has `Bo`, `Nguyen` for `bo@example.com`; the pending registration is `USED`
    with `used_at`; one `refresh_tokens` row;
  - "Mary   Ann" → stored as "Mary Ann";
  - the same token again → 400 `REGISTRATION_EXPIRED`;
  - replaced, expired and unknown tokens → 400 `REGISTRATION_EXPIRED`;
  - an account inserted for the email before submit → 200 signed into it; its names unchanged;
    no second account; the token `USED` (FR-010a), also with an empty first name;
  - missing `registrationToken` → 400 `VALIDATION_FAILED`.
- [X] T030 [P] [US3] `BT/integration/RegistrationConcurrencyIT.java`: two submits of one token at
  once (two threads, a latch, as `CodeVerificationConcurrencyIT`) → exactly one 200 and one 400
  `REGISTRATION_EXPIRED`; one account.
- [X] T031 [P] [US3] `BT/module/auth/registration/RegistrationServiceTest.java` (Mockito): each
  step of research R8: no row → expired; row not usable after the lock → expired; account exists
  → `markUsed` and `SignInIssuer.issue` with that account, names not checked; new account →
  `NameRules.check`, `users.save`, `markUsed`, `issue`; the email lock is taken before the second
  read (verify the call order with `InOrder`).
- [X] T032 [P] [US3] `BT/integration/SecurityMatchersIT.java`: `POST /api/auth/registrations`
  without a token reaches the endpoint (400 `REGISTRATION_EXPIRED`, not 403).

### Implementation for User Story 3

- [X] T033 [P] [US3] `BE/module/auth/user/User.java`: add
  `static User create(String email, String firstName, String lastName)`; update the class
  Javadoc ("created by the registration step").
- [X] T034 [US3] Name cleaning in `BE/module/auth/registration/name/` (research R9 steps 1–2):
  - `CleanName.java`: record `(String value)` with `static CleanName of(String raw)`: null →
    `""`; `Normalizer.normalize(raw, NFC)`; every run of whitespace
    (`Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS)`) → one space; `strip()`.
    Add `List<String> words()`: split on `[ .'’-]+`, drop empty parts, lower-case each with
    `Locale.ROOT`.
  - `NameRules.java` (`@Component`): `CheckedNames check(String firstName, String lastName)`
    returning a record `CheckedNames(String firstName, String lastName)` of the cleaned values.
    For now it only cleans; T040 adds the checks.
- [X] T035 [US3] Account creation (research R8). Depends on T033, T034.
  - Add `BE/module/auth/dto/RegistrationBody.java`: `(@NotBlank String registrationToken, String
    firstName, String lastName)`. The names carry no annotations; `NameRules` owns their messages.
  - `RegistrationService.complete(String token, String firstName, String lastName)`,
    `@Transactional`, returning `CodeVerificationResponse.SignedIn`:
    1. `findEmailByTokenHash(hash)` or throw `RegistrationExpiredException`;
    2. `emailLock.lockOrRefuse(email)`;
    3. `findByTokenHash(hash)`, keep only if `isUsableAt(now)`, else throw;
    4. `users.findByEmail(email)` present → `registration.markUsed(now)` and
       `signIns.issue(user, now)`;
    5. else `nameRules.check(firstName, lastName)`, `users.save(User.create(...))`,
       `registration.markUsed(now)`, `signIns.issue(saved, now)`.
    Keep each method ≤ 30 lines (split steps 4–5 into private methods).
  - `BE/module/auth/AuthController.java`: `@PostMapping("/registrations")` with return type
    `CodeVerificationResponse`, so Jackson writes `outcome` (the IT asserts it).
  - `BE/config/SecurityConfig.java`: add `/api/auth/registrations` to `PUBLIC_ENDPOINTS`.
- [X] T036 [US3] Create-account UI:
  - `FE/lib/api/auth.ts`: `register(registrationToken, firstName, lastName):
    Promise<SignedInResponse>`.
  - Add `FE/action/registrationAction.ts` (`"use server"`): `createAccountAction(_state,
    formData)`: read `tg_registration`; missing → return the `REGISTRATION_EXPIRED` error state;
    call `register`; `setOutcomeCookies(result)` (sets the session cookies and deletes
    `tg_registration`); then `redirect("/")` **outside** the `try`, because `redirect` throws.
    Errors → `toFormState(error)`.
  - Add `FE/components/auth/NameForm.tsx` (client): first-name box (`name="firstName"`,
    `autoComplete="given-name"`), last-name box (`name="lastName"`, `autoComplete="family-name"`),
    `FieldError` under each, "Create account" / "Creating…" button disabled while pending. The
    typed values must survive a refused submit: dispatch by hand with `startTransition` as
    `EmailForm.tsx` does, or keep the values in state. On `REGISTRATION_EXPIRED`, show the
    message and a `Link` to `/sign-in`.

**Checkpoint**: a new user creates an account and lands on `/`; double submits create one account.

---

## Phase 6: User Story 4 - Invalid or blocked names are refused (Priority: P1)

**Goal**: Bad or blocked names are refused under the right box; the token stays usable.

**Independent Test**: Insert `admin` into `blocked_name_words`; "Admin Bo" / "Nguyen" is refused
with "Choose a different first name."; "Badminton" / "Nguyen" is then accepted.

### Tests for User Story 4

- [X] T037 [P] [US4] `BT/module/auth/registration/name/NameRulesTest.java` (blocked-word
  repository mocked):
  - cleaning: NFC (`"é"` → `"é"`), whitespace runs, ends trimmed;
  - empty or only spaces → "Enter your first name." / "Enter your last name.";
  - 50 graphemes accepted, 51 → "Use 50 characters or fewer."; a name of 50 letters with
    combining accents counts 50;
  - "B0b", "Bo!", "..." and "-" → "Use letters, spaces, hyphens, apostrophes and periods only.";
  - "O'Brien", "O’Brien", "Jean-Luc", "J. R.", "Đặng", "José", "李" → accepted;
  - a blocked word → "Choose a different first name." / "Choose a different last name.";
  - both boxes wrong → both messages; the first failing check wins per box;
  - words passed to the repository: "Bo-Admin" → `["bo", "admin"]`, "O’Admin" → `["o",
    "admin"]`.
- [X] T038 [P] [US4] `BT/integration/RegistrationEndpointIT.java`, add: with `admin` inserted,
  "ADMIN", "Admin Bo", "Bo-Admin" → 400 `VALIDATION_FAILED`, `fields.firstName ==
  ["Choose a different first name."]`; "Badminton" and "Ádmin" → 200; a refused name leaves the
  token `ACTIVE` and a valid retry succeeds (SC-005); a word inserted during the test applies to
  the next submit (FR-006).
- [X] T039 [P] [US4] `BT/integration/MigrationChecksIT.java`, first case: inserting
  `'Admin'` or `'bo-x'` into `blocked_name_words` fails the CHECK.

### Implementation for User Story 4

- [X] T040 [US4] Name checks (research R9, R10, R11). Depends on T034, T003.
  - Add `BE/module/auth/registration/name/BlockedWordRepository.java` (`@Repository`,
    `NamedParameterJdbcTemplate`): `boolean anyBlocked(List<String> words)`: empty list → false;
    else `SELECT EXISTS (SELECT 1 FROM blocked_name_words WHERE word IN (:words))`.
  - Add `BE/module/auth/registration/name/NameRejectedException.java`: `ApiException` with
    400, `GlobalExceptionHandler.VALIDATION_FAILED`, `GlobalExceptionHandler.VALIDATION_MESSAGE`
    and the `fields` map.
  - `NameRules.check`: for each box, the first failing check in the research R9 order: empty;
    more than `RegistrationProperties.nameMaxLength()` graphemes (count with
    `BreakIterator.getCharacterInstance(Locale.ROOT)`); not matching
    `^[\p{L}\p{M} .'’-]+$` or containing no `\p{L}`; `blockedWords.anyBlocked(clean.words())`.
    Collect messages under `firstName` and `lastName`; throw `NameRejectedException` if any.
    Use a small enum for the two boxes holding their JSON field name and their "Enter your … "
    and "Choose a different …" messages. The length message is built from the configured limit.
- [X] T041 [US4] Frontend early check:
  - Add `FE/lib/auth/nameRules.ts`: the same empty and length messages and a
    `nameProblem(value: string, box: "first" | "last", maxLength: number)` that trims, shrinks
    whitespace, and counts graphemes with `Intl.Segmenter`. Name the 50 as a constant with a
    comment pointing to `tickgeek.auth.registration.name-max-length`.
  - `FE/components/auth/NameForm.tsx`: run it on submit; show the problems under the boxes and
    send nothing if any; clear a box's message when it changes. Server field errors show as
    before.

**Checkpoint**: every name rule and the blocked list work, and the token survives a refusal.

---

## Phase 7: User Story 5 - Stay signed in, and sign out (Priority: P2)

**Goal**: The proxy renews tokens silently with rotation (sliding 7 days, 30 s grace, theft
alarm). "Sign out" revokes the device's chain.

**Independent Test**: With a 1-minute access token, reload `/` after a minute: still signed in,
and `refresh_tokens` shows the old row replaced and a new one in the same chain. "Sign out" →
`/sign-in`, chain revoked (quickstart "Staying signed in", "Sign out").

### Tests for User Story 5

- [X] T042 [P] [US5] `BT/module/auth/signin/TokenRefreshServiceTest.java` (Mockito,
  `MutableClock`): each row of the research R3 table, in order: unknown; revoked; replaced
  10 s ago → new token in the same chain, old row untouched; replaced 31 s ago → `revokeChain`
  called and rejected; expired; live → `markReplaced(now)` and a new token expiring at
  `now + refreshTtl`.
- [X] T043 [P] [US5] `BT/module/auth/signin/SignOutServiceTest.java`: known token →
  `revokeChain(chainId, now)`; unknown → nothing, no exception.
- [X] T044 [P] [US5] `BT/integration/TokenRefreshEndpointIT.java` (`POST
  /api/auth/token-refreshes`), with a refresh token from the code check:
  - live → 200 `$.outcome == "SIGNED_IN"`, a different refresh token, `refreshTokenExpiresAt`
    7 days after the `MutableClock`'s now; the old row has `replaced_at`; both rows share
    `chain_id`;
  - the old token 10 s later → 200 (grace); 31 s later → 401 `REFRESH_REJECTED` and every row of
    the chain has `revoked_at`, including the newest;
  - a revoked token, an expired one (clock moved 7 days), an unknown one → 401;
  - a token from another sign-in is untouched by the alarm.
- [X] T045 [P] [US5] `BT/integration/TokenRefreshConcurrencyIT.java`: two renewals of the same
  token at once → both 200, two new rows in the chain, the old row replaced once.
- [X] T046 [P] [US5] `BT/integration/SignOutEndpointIT.java` (`POST /api/auth/sign-outs`): after
  one rotation, sign out with the newest token → 204; every row of that chain has `revoked_at`;
  another sign-in's chain is untouched; an unknown or already revoked token → 204.
- [X] T047 [P] [US5] `BT/integration/MigrationChecksIT.java`, second case: a row
  inserted without `chain_id` (as the previous backend would) gets one; two such rows get
  different chains.
- [X] T048 [P] [US5] `BT/integration/SecurityMatchersIT.java`: `POST /api/auth/token-refreshes`
  and `POST /api/auth/sign-outs` without a token reach their endpoints (401 `REFRESH_REJECTED`
  and 204, not 403).

### Implementation for User Story 5

- [X] T049 [P] [US5] `BE/module/auth/signin/RefreshTokenRepository.java`: add
  `@Lock(LockModeType.PESSIMISTIC_WRITE) Optional<RefreshToken> findLockedByTokenHash(String
  tokenHash)`, `Optional<RefreshToken> findByTokenHash(String tokenHash)`, and
  `@Modifying(flushAutomatically = true) @Query("UPDATE RefreshToken t SET t.revokedAt = :now
  WHERE t.chainId = :chainId AND t.revokedAt IS NULL") int revokeChain(UUID chainId, Instant
  now)`.
- [X] T050 [P] [US5] Add `BE/module/auth/signin/RefreshRejectedException.java`: `ApiException`,
  401, `REFRESH_REJECTED`, "Your session has ended. Sign in again.".
- [X] T051 [US5] Add `BE/module/auth/signin/TokenRefreshService.java` (research R3, R4). Depends
  on T006, T049, T050.
  - `@Transactional(noRollbackFor = RefreshRejectedException.class) SignedIn refresh(String
    token)`: hash with `TokenHasher`; `findLockedByTokenHash` or reject; then the R3 rows in
    order, one small private method each: revoked → reject; replaced within
    `refreshReuseGrace` → `signIns.issueInChain(userId, chainId, now)`; replaced after it →
    `revokeChain` then reject; expired → reject; otherwise `markReplaced(now)` then
    `issueInChain`.
  - Javadoc: one line on why the alarm's revoke commits although the request fails.
- [X] T052 [US5] Add `BE/module/auth/signin/SignOutService.java`: `@Transactional void
  signOut(String token)`: `findByTokenHash(hash).ifPresent(t -> refreshTokens.revokeChain(
  t.getChainId(), clock.instant()))`.
- [X] T053 [US5] Endpoints. Depends on T051, T052.
  - Add DTOs `BE/module/auth/dto/RefreshBody.java` and `SignOutBody.java`, each
    `(@NotBlank String refreshToken)`.
  - `BE/module/auth/AuthController.java`: `@PostMapping("/token-refreshes")` returning
    `CodeVerificationResponse`; `@PostMapping("/sign-outs")` with
    `@ResponseStatus(HttpStatus.NO_CONTENT)`.
  - `BE/config/SecurityConfig.java`: add both paths to `PUBLIC_ENDPOINTS`.
- [X] T054 [P] [US5] `FE/lib/api/auth.ts`: `refreshTokens(refreshToken): Promise<SignedInResponse>`
  and `signOut(refreshToken): Promise<void>`.
- [X] T055 [US5] Add `FE/lib/auth/session.ts`: `renewSession(refreshToken: string): Promise<
  { kind: "renewed"; tokens: SignedInResponse } | { kind: "refused" } | { kind: "unavailable" }>`.
  An `ApiError` with status 401 → `refused`; any other error → `unavailable`. Plus
  `applySessionCookies(request: NextRequest, response: NextResponse, tokens)`: set `tg_access`
  and `tg_refresh` on `response.cookies` with `cookieOptions` and on `request.cookies`, and
  delete `tg_registration` on both.
- [X] T056 [US5] Renewal in `FE/proxy.ts` (research R1, R14). Depends on T055.
  - Before the route rules: if `tg_access` is missing and `tg_refresh` is present, call
    `renewSession`.
    - `renewed` → build the response with `NextResponse.next({ request: { headers:
      request.headers } })` after updating `request.cookies`, then `applySessionCookies`; for a
      redirect decided by the route rules, set the cookies on that redirect response instead.
    - `refused` → delete `tg_access` and `tg_refresh` on the response; the user counts as
      signed out.
    - `unavailable` → change nothing; the user counts as signed out for this request only.
  - Verify that `apiFetch` works in the proxy (it reads `headers()` from `next/headers` for the
    client IP; research R1 marks this unverified). If it doesn't, add an optional
    `clientIp` to `ApiRequest` and pass `request.headers` from the proxy. Record the result in
    research R1.
- [X] T057 [US5] Sign out:
  - `FE/action/authAction.ts`: `signOutAction()`: read `tg_refresh`; if present, `await
    signOut(...)` inside `try`/`catch` that ignores every error (spec: the browser signs out
    anyway); `clearSessionCookies()`; `redirect("/sign-in")`.
  - Add `FE/components/home/SignOutForm.tsx` (Server Component): `<form
    action={signOutAction}><button type="submit">Sign out</button></form>`.
  - `FE/app/page.tsx`: render `<SignOutForm />` below the greeting, inside the `<Suspense>`.
- [X] T058 [US5] Server Action wrapper `FE/lib/auth/withSession.ts` (research R1; plan OQ1 B,
  Complexity Tracking). `withSession<T>(call: (accessToken: string) => Promise<T>): Promise<T>`
  for Server Actions and Route Handlers only:
  - read `tg_access`; if missing, renew first;
  - run `call`; on an `ApiError` with status 401, renew and run it once more;
  - renew = `renewSession(tg_refresh)`: `renewed` → set both cookies with `cookies().set` and
    `cookieOptions`; `refused` → `clearSessionCookies()` and `redirect("/sign-in")`;
    `unavailable` → rethrow the original error.
  - JSDoc: what it is for, that it must not be called from a page render (cookies can't be set
    there), and that no caller exists yet by decision (plan OQ1).

**Checkpoint**: sessions survive the access token's expiry, two tabs stay signed in, the theft
alarm and sign-out revoke the chain.

---

## Phase 8: Polish & Cross-Cutting

- [X] T059 [P] Docs: `FE/README.md` or the root `README.md` (wherever 003 documented the
  routes): add `/`, `/sign-in/name`, `/auth/renew` and the proxy; mention that
  `blocked_name_words` ships empty and how to add a word (data-model.md example).
- [X] T060 [P] Update `specs/004-complete-registration/research.md` R1 and R6 with what T009 and
  T056 found (the clock-skew default and `headers()` in the proxy), turning "inferred" into
  "checked" or correcting the text.
- [X] T061 Run `./mvnw verify` in `tickgeek_backend` (tests plus the 80% coverage gate) and
  `npm run lint && npm run build` in `tickgeek_frontend`; fix what fails.
- [ ] T062 Walk through every scenario in `specs/004-complete-registration/quickstart.md` with
  `docker compose up --build` and the 1-minute access token override; note any scenario that
  doesn't behave as written.
- [ ] T063 PR description: note the constitution deviation (`withSession.ts` has no caller, plan
  Complexity Tracking) and the two migrations, as the constitution's workflow asks.

---

## Dependencies & Execution Order

- **Setup (T001–T003)** → **Foundational (T004–T008)** → user stories.
- **US1** (T009–T018): needs Foundational. MVP.
- **US2** (T019–T028): needs Foundational. T028 edits the same files as T018, so do it after
  T018. T027 needs `NameForm` (T036) to render anything useful; do T027 and T036 together.
- **US3** (T029–T036): needs US2's lookup pieces (T022–T024, T026, T027).
- **US4** (T037–T041): needs US3 (`NameRules`, `NameForm`).
- **US5** (T042–T058): needs Foundational (T006). T056 edits `FE/proxy.ts` after T015 and T027;
  T057 edits `FE/app/page.tsx` after T017. Otherwise independent of US2–US4.
- **Polish** (T059–T063): after the stories you ship.

Within a story: tests first (they must fail), then entities, services, endpoints, UI.

## Parallel Examples

```text
# Setup
T002 (config tests) ‖ T003 (ApiException fields)

# Foundational, after T004/T005
T007 (FE types/client) ‖ T008 (FE cookie helpers) ‖ T006 (refresh token chains)

# US1 tests
T009 (UserMeEndpointIT) ‖ T010 (UserServiceTest) ‖ T011 (SecurityMatchersIT)

# US2 implementation
T022 (PendingRegistration) ‖ T023 (repository) ‖ T024 (exception) ‖ T026 (FE lookup call)

# US5 backend
T049 (repository) ‖ T050 (exception) ‖ T054 (FE API calls)
```

## Implementation Strategy

1. **MVP**: Setup, Foundational, US1. Returning users land on `/` with their name. New users
   still stop at the code screen, as in 003.
2. **New users**: US2, then US3. Sign-up works end to end.
3. **Name safety**: US4. Rules and blocked list.
4. **Sessions**: US5. Without it, users are sent to sign in when the 10-minute access token
   expires, so ship it with or right after US3.
5. Polish, then the PR.
