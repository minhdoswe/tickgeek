# Implementation Plan: Finish Registration and Land on the Main Page

**Branch**: `004-complete-registration` | **Date**: 2026-11-30 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/004-complete-registration/spec.md`, plus the design
choices the user made on 2026-11-30 (Q1–Q10)

## Summary

After a correct code, the code screen sends a known user to `/` and a new user to
`/sign-in/name`. The name page asks the backend whether the registration token is still valid
and shows the email. On submit, `POST /api/auth/registrations` takes the email's advisory lock,
cleans and checks both names against the rules and the `blocked_name_words` table, creates the
account, marks the token `USED` and signs the user in. If an account already exists, it signs
into that one and ignores the name.

The main page loads the user from `GET /api/users/me`, the first endpoint protected by the access
JWT. Next.js `proxy.ts` keeps the user signed in. When `tg_access` is gone, it calls
`POST /api/auth/token-refreshes`, which rotates the refresh token (7 days from now, same device
chain, 30 s grace for parallel tabs, theft alarm after that) and sets the new cookies before the
page renders. "Sign out" revokes the device's chain and clears the cookies. Details:
[research.md](research.md).

**Schema change**: two new migrations. V7 creates an empty `blocked_name_words` table. V8 adds
`chain_id` and `replaced_at` to the existing `refresh_tokens` table (additive, safe during a
deploy).

## Technical Context

**Language/Version**: Java 25 (LTS); TypeScript on Node.js 26 LTS

**Primary Dependencies**: Spring Boot 4.1.1 (Web MVC, Data JPA, Security with the OAuth2
resource server, Validation, Flyway). `NimbusJwtDecoder` comes from the existing
`spring-security-oauth2-jose`, so there is no new dependency. Next.js 16.4.6 (`proxy.ts`, route
handlers, server actions) and React 19.3, with no new package.

**Storage**: PostgreSQL 17. New `blocked_name_words`; `refresh_tokens` gains two columns; `users`
and `pending_registrations` are written for the first time.

**Testing**: JUnit 5, Mockito, Spring Boot Test, Testcontainers, `MutableClock`; JaCoCo 80% line
coverage on `mvn verify`. Frontend: `npm run lint`, `npm run build` and the manual scenarios in
[quickstart.md](quickstart.md).

**Target Platform**: Linux server (backend) and a web browser (frontend)

**Project Type**: Web application (backend + frontend)

**Performance Goals**: A returning user reaches `/` within 2 s of "Verify" (SC-001). Renewal adds
one backend call in the proxy about every 10 minutes per user.

**Constraints**:
- No token reaches browser JavaScript (httpOnly cookies, as in 003).
- No token stored in plain form; no token or name logged.
- One account per email, even under double submits (SC-004).
- A refused name leaves the registration token usable (SC-005).
- Two tabs renewing at once both stay signed in (spec edge case).

**Scale/Scope**: The same scale as 001. Five new endpoints, two new pages, one proxy, one route
handler, two migrations.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Constitution v2.2.0, Principles I to V and the Technology Stack.

| Principle | Gate | Status |
|---|---|---|
| I. Clean Code | Methods ≤ 30 lines, no magic values, no dead code | PASS by design, with one justified deviation: the Server Action wrapper ships without a caller (OQ1, Complexity Tracking). Grace, name length and messages come from configuration or named constants. Each row of the R3 table is a small method |
| II. SOLID | Controller HTTP only, logic in services, data access in repositories, constructor injection, no type switches | PASS. `AuthController` and `UserController` only map. `RegistrationService`, `TokenRefreshService` and `SignOutService` hold the logic; `NameRules` checks names; repositories hold the queries. The refresh checks are ordered guard methods, not a switch on a type |
| III. DRY | One source of truth per rule | PASS. Name rules live in `NameRules`; the frontend repeats only the empty and length messages (FR-008), as 003 does for the code message. Renewal happens only in the proxy; `/auth/renew` only removes `tg_access` and lets the proxy renew. Account creation and sign-in reuse `SignInIssuer` and `setOutcomeCookies` |
| IV. Frontend Standards | No `any`, Server Components by default, one component per file ≤ 200 lines, API calls only in `lib/api/` | PASS by design. Pages, `Greeting`, `NameStep` and `SignOutForm` are Server Components; only `NameForm` and the existing `CodeForm` are client components. New calls live in `lib/api/auth.ts` and `lib/api/users.ts` |
| V. Testing Discipline | Unit tests for services, ≥ 1 integration test per endpoint, ≥ 80% coverage | PASS by design (research R17) |
| Technology Stack | No new language, framework or datastore | PASS |

Re-check after Phase 1: unchanged.

## Decisions made by the user (2026-11-30)

| Q | Topic | Decision | Research |
|---|---|---|---|
| 1 | Where renewal happens | `proxy.ts` for page loads, a Server Action wrapper for actions | R1 |
| 2 | Refresh token on renewal | Replaced every time; 7 days from the last renewal | R2 |
| 3 | Parallel tabs | 30 s grace plus theft alarm (reuse after grace revokes the device's chain) | R3, R4 |
| 4 | Storage | Add `replaced_at` and `chain_id` to `refresh_tokens` | R5 |
| 5 | First name on the main page | `GET /api/users/me` with the access JWT | R6 |
| 6 | Name page validity | Backend lookup of the registration token | R7 |
| 7 | One account per email | Reuse the per-email advisory lock | R8 |
| 8 | Backend refuses a token during a page render | Route `/auth/renew` drops `tg_access` and the proxy renews; no early cookie expiry | R13 |
| 9 | Sign-out | Revoke every token of the device's chain | R12 |
| 10 | Small defaults | `/` and `/sign-in/name`; `REGISTRATION_EXPIRED`, `VALIDATION_FAILED` with fields, 401 `REFRESH_REJECTED`; NFC and grapheme length; `blocked_name_words`, no cache | R9–R11, R14 |

## Changes to recorded decisions

- **003 FR-012 and R11**: the page stayed on the code screen with a notice. It now goes to `/` or
  `/sign-in/name`, and the notices are removed (spec FR-001, FR-002).
- **003 data-model, `refresh_tokens`**: `expires_at` was "sign-in + 7 days" and `revoked_at` was
  "set by a later feature". Now each rotation issues a new row with its own 7 days, and two
  columns are added (V8).
- **003 R6**: "no `JwtDecoder` is configured". The backend now verifies access tokens.
- **003 contract, access rules**: "every other path denied". `GET /api/users/me` is now
  authenticated, and four anonymous POSTs are added.
- **003 data-model, `users`**: "this feature only reads users". Rows are now created here.
- **`app/page.tsx`**: it redirected everyone to `/sign-in`. It is now the main page, and the proxy
  decides who may see it.
- **Spec**: FR-012, FR-012a, FR-013, SC-007 to SC-009 and the Assumptions were updated to the Q2,
  Q3 and Q9 answers.

## Open questions

All answered by the user on 2026-11-30.

- **OQ1: the Server Action wrapper has no caller yet.** → B: build it now, unused. No action in
  this feature calls the backend with the access token (create account uses the registration
  token, sign-out the refresh token). This breaks Constitution I; see Complexity Tracking.
- **OQ2: the typographic apostrophe.** → A: `’` (U+2019) is accepted like `'`, stored as typed,
  and is a word separator for the blocked list (research R9, R10; spec FR-004, FR-005).
- **OQ3: names made only of punctuation.** → A: a name must contain at least one letter;
  otherwise "Use letters, spaces, hyphens, apostrophes and periods only." (research R9; spec
  FR-004).
- **OQ4: the seed word list.** → No seed; the owner adds the words after release.

## Project Structure

### Documentation (this feature)

```text
specs/004-complete-registration/
├── spec.md              # What is built
├── plan.md              # This file
├── research.md          # Design decisions R1–R17
├── data-model.md        # New table, new columns, states
├── quickstart.md        # How to validate end to end
├── contracts/
│   └── auth-api.md      # Five endpoints, routes, cookies
├── tasks.md             # Created by /speckit-tasks
└── checklists/
    └── requirements.md  # Spec quality checklist
```

### Source Code (repository root)

```text
tickgeek_backend/
├── src/main/resources/
│   ├── application.yaml                        # + tokens.refresh-reuse-grace, registration.name-max-length (R15)
│   ├── application-local.yaml                  # same keys
│   └── db/migration/
│       ├── V7__create_blocked_name_words.sql   # NEW: table and CHECK, no rows (data-model)
│       └── V8__add_refresh_token_chains.sql    # NEW: chain_id, replaced_at, index (R5)
├── src/main/java/minhdoswe/tickgeek/
│   ├── common/
│   │   ├── ApiException.java                   # + optional fields
│   │   └── GlobalExceptionHandler.java         # passes fields into ErrorResponse
│   ├── config/
│   │   ├── TokenProperties.java                # + refreshReuseGrace (< accessTtl)
│   │   ├── RegistrationProperties.java         # NEW: nameMaxLength
│   │   ├── JwtConfig.java                      # + JwtDecoder bean (HS256, issuer check) (R6)
│   │   └── SecurityConfig.java                 # + oauth2ResourceServer(jwt), new public POSTs, GET /api/users/me
│   └── module/auth/
│       ├── AuthController.java                 # + registration-lookups, registrations, token-refreshes, sign-outs
│       ├── dto/                                # NEW bodies and responses for the endpoints above
│       ├── user/
│       │   ├── User.java                       # + create(email, firstName, lastName)
│       │   ├── UserController.java             # NEW: GET /api/users/me
│       │   └── MeResponse.java                 # NEW
│       ├── registration/
│       │   ├── PendingRegistration.java        # + markUsed(now), isUsableAt(now)
│       │   ├── PendingRegistrationRepository.java # + findByTokenHash, findEmailByTokenHash
│       │   ├── RegistrationService.java        # NEW: lookup, complete (R7, R8)
│       │   ├── RegistrationExpiredException.java  # NEW
│       │   └── name/
│       │       ├── NameRules.java              # NEW: clean + check one name (R9)
│       │       ├── CleanName.java              # NEW: value object for a cleaned name
│       │       ├── BlockedWordRepository.java  # NEW: anyBlocked(words) (R10)
│       │       └── NameRejectedException.java  # NEW: VALIDATION_FAILED with fields
│       └── signin/
│           ├── RefreshToken.java               # + chainId, replacedAt, markReplaced, revoke
│           ├── RefreshTokenRepository.java     # + findByTokenHashForUpdate, revokeChain
│           ├── SignInIssuer.java               # + new chain on sign-in, same chain on rotation
│           ├── TokenRefreshService.java        # NEW: R3 table
│           ├── SignOutService.java             # NEW: revoke chain (R12)
│           └── RefreshRejectedException.java   # NEW: 401 REFRESH_REJECTED
└── src/test/java/minhdoswe/tickgeek/
    ├── module/auth/...                         # unit tests (R17)
    ├── integration/                            # the ITs listed in R17
    └── support/TestProperties.java             # + grace, name length

tickgeek_frontend/
├── proxy.ts                                    # NEW: renewal + route rules (R14)
├── app/
│   ├── page.tsx                                # main page shell with <Suspense> (was a redirect)
│   ├── sign-in/name/page.tsx                   # NEW: name page shell with <Suspense>
│   └── auth/renew/route.ts                     # NEW: drop tg_access, loop guard (R13)
├── components/
│   ├── home/
│   │   ├── Greeting.tsx                        # NEW (server): getMe → "Hi {firstName}"; 401 → /auth/renew
│   │   └── SignOutForm.tsx                     # NEW (server): <form action={signOutAction}>
│   └── auth/
│       ├── CodeForm.tsx                        # after success: clear sessionStorage, router.replace(next)
│       ├── NameStep.tsx                        # NEW (server): lookup → NameForm or redirect /sign-in
│       └── NameForm.tsx                        # NEW (client): two boxes, early empty/length check, field errors
├── action/
│   ├── authAction.ts                           # verifyCodeAction returns next route; + signOutAction
│   └── registrationAction.ts                   # NEW: createAccountAction
├── lib/
│   ├── api/
│   │   ├── client.ts                           # + optional bearer access token
│   │   ├── auth.ts                             # + lookupRegistration, register, refreshTokens, signOut
│   │   ├── users.ts                            # NEW: getMe
│   │   └── types.ts                            # + new responses and error codes
│   └── auth/
│       ├── authCookies.ts                      # + clearSessionCookies, cookie helpers for the proxy
│       ├── session.ts                          # NEW: renewSession(refreshToken) used by the proxy
│       └── nameRules.ts                        # NEW: frontend copy of the empty and length messages
```

**Structure Decision**: The existing web application layout: `tickgeek_backend/` (Spring Boot,
by module under `module/auth/`) and `tickgeek_frontend/` (Next.js App Router). Name checking is a
sub-package of `registration/`, because only registration uses it.

## Complexity Tracking

| Violation | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Principle I, dead code: `lib/auth/withSession.ts` ships with no caller | The user chose to build the action-side renewal now (plan Q1 A, OQ1 B), so the next feature that calls the backend with the access token from a Server Action can use it at once | Adding it with its first caller was rejected by the user. To keep it from rotting, its JSDoc names its purpose and the first caller must use it; the PR notes the deviation as the constitution requires |
