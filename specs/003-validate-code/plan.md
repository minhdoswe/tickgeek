# Implementation Plan: Email Code Sign-In: Validate the Code

**Branch**: `feat/validate-code` | **Date**: 2026-11-28 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `/specs/003-validate-code/spec.md`, plus the design choices
the user made on 2026-11-28

## Summary

The email form checks the email in the browser, sends 001's code request and waits for it. When
the request is accepted, it saves the normalized email to `sessionStorage` and goes to
`/sign-in/code`; when it is refused, it shows the refusal and stays. The code screen sends no
request and lets the user type the code into six boxes.

`POST /api/auth/code-verifications` takes the email's 001 advisory lock, then checks the code
against its live code (HMAC, constant-time). A wrong try is counted, and the 5th one invalidates
the code. A correct code becomes `USED`. Then:

- **Known email**: a 10-minute HS256 access JWT and a 7-day opaque refresh token, stored as
  SHA-256, one row per sign-in (`SIGNED_IN`).
- **Unknown email**: an earlier `ACTIVE` pending registration is marked `REPLACED`, and a new one
  is inserted with a 30-minute opaque token, stored as SHA-256 (`REGISTRATION_REQUIRED`).

The Next.js server action puts the tokens in httpOnly cookies and the page stays on the code
screen. Details: [research.md](research.md).

**Schema change**: new migration V6 with three new tables: `users`, `pending_registrations` and
`refresh_tokens`. No existing table changes.

## Technical Context

**Language/Version**: Java 25 (LTS); TypeScript on Node.js 26 LTS

**Primary Dependencies**: Spring Boot 4.1.1 (Web MVC, Data JPA, Security, Validation, Flyway),
`spring-security-oauth2-jose` (`NimbusJwtEncoder`), which the existing resource-server starter
brings in, so no new dependency. Next.js 16.4.6 and React 19.3, with no new package.

**Storage**: PostgreSQL. Existing `verification_codes` is read and updated; new `users`,
`pending_registrations` and `refresh_tokens` (V6).

**Testing**: JUnit 5, Mockito, Spring Boot Test, Testcontainers (PostgreSQL), `MutableClock`;
JaCoCo 80% line coverage on `mvn verify`. Frontend: `npm run lint`, `npm run build` and the
manual scenarios in quickstart (no frontend test runner exists).

**Target Platform**: Linux server (backend) and a web browser (frontend)

**Project Type**: Web application (backend + frontend)

**Performance Goals**: The code screen appears within 1 s of pressing Continue (SC-001). A check
is one locked transaction with a few indexed reads and writes.

**Constraints**:
- Refusals take the same path for known and unknown emails (SC-005).
- Exactly 5 wrong tries per code, even with parallel submits (SC-002).
- No token is stored in plain form. No token or code is logged.
- No token reaches browser JavaScript.

**Scale/Scope**: The same scale as 001 (at most 1,000 codes per hour). One endpoint, one new
screen, three new tables.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

Constitution v2.2.0, Principles I to V and the Technology Stack.

| Principle | Gate | Status |
|---|---|---|
| I. Clean Code | Methods ≤ 30 lines, no magic values, no dead code | PASS by design. TTLs, the try limit and the secret come from configuration. Messages and error codes are named constants. Each R3 table row maps to a small method |
| II. SOLID | Controller is HTTP only, logic in services, data access in repositories, constructor injection, small interfaces, no type switches | PASS. The controller only maps. `CodeVerificationService` checks; `SignInIssuer` and `RegistrationStarter` handle the two outcomes; the repositories hold the queries. The outcome branch is `Optional.map/orElseGet`. The response is a sealed interface with two records |
| III. DRY | One source of truth per rule | PASS. Lifetimes live only in backend configuration (the cookies use the response's expiry times); one `TokenHasher`; the email lock and `EmailAddress.normalize` are reused from 001 |
| IV. Frontend Standards | No `any`, Server Components by default, one component per file ≤ 200 lines, API calls only in `lib/api/` | PASS by design. `/sign-in/code/page.tsx` is a Server Component; `CodeScreen`, `CodeForm` and `CodeInput` are client components because they need state, effects and event handlers. `verifyCode` lives in `lib/api/auth.ts` |
| V. Testing Discipline | Unit tests for services, ≥ 1 integration test per endpoint, ≥ 80% new-code coverage | PASS by design (R15). Frontend components have no automated tests; the constitution does not require them |
| Technology Stack | No new language, framework or datastore | PASS. Only Spring Security's existing JOSE module and PostgreSQL |

Re-check after Phase 1: unchanged.

## Decisions made by the user (2026-11-28)

| Topic | Decision | Research |
|---|---|---|
| JWT signing | HS256, `TICKGEEK_JWT_SECRET` | R6 |
| User id | UUID v7 | data-model |
| Sign-in handoff | Wait for the code request, then `sessionStorage` | R10 |
| Response shape | 200 + `outcome` | R1 |
| Concurrency | Reuse 001's per-email advisory lock | R2 |
| Tokens on the frontend | httpOnly cookies set now. This changed a spec assumption, which was updated | R11 |
| Token format | Opaque random, SHA-256 stored | R7 |
| Old pending registrations | Keep, mark `REPLACED` | R8 |

## Changes to recorded decisions

- **001 UI contract**: "/sign-in … On success shows 'We sent a 6-digit code…' on the same page"
  and "No cookies are set". Now an accepted request takes the user to `/sign-in/code`, which
  shows "We sent a code to …", and cookies are set after a correct code (spec Clarifications,
  R10, R11).
- **003 R10 and spec, 2026-11-28 version**: the user went to the code screen at once, and the
  code screen sent the code request on mount and showed its answer. Since 2026-11-30 the email
  form waits for the request and the code screen sends nothing. The "waking up the server"
  notice is gone from both screens (spec Clarifications, FR-001 to FR-001c, R10).
- **001 data model**: "`USED` … not written by any code yet". It now is (data-model.md).

## Resolved questions (user, 2026-11-28)

- **OQ1: Name columns on `users`.** `users` gets `first_name` and `last_name` now, NOT NULL,
  because an account exists only once the name step is done (data-model.md). Tests insert names
  with their accounts.
- **OQ2: The try limit beyond 5.** A startup check keeps `max-wrong-tries` within 1 to 5, so V1's
  `attempt_count` CHECK still holds. No change to the existing table (R5).
- **OQ3: Error statuses.** 400 for both `INVALID_CODE` and `CODE_ATTEMPTS_EXCEEDED` (contract).
- **OQ4: The lock class name.** `CodeRequestLockRepository` is renamed to `CodeLockRepository`,
  because code checks use it too. 001's `CodeRequestService` and its tests are updated to the
  new name (R2).
- **OQ5: Access token claims.** Only `iss`, `sub` (user id), `iat` and `exp` (R6).

## Project Structure

### Documentation (this feature)

```text
specs/003-validate-code/
├── spec.md              # What is built
├── plan.md              # This file
├── research.md          # Design decisions R1–R16
├── data-model.md        # New tables, state changes, configuration
├── quickstart.md        # How to validate end to end
├── contracts/
│   └── auth-api.md      # POST /api/auth/code-verifications, routes, cookies
├── tasks.md             # Created by /speckit-tasks
└── checklists/
    └── requirements.md  # Spec quality checklist
```

### Source Code (repository root)

```text
compose.yaml                                    # + TICKGEEK_JWT_SECRET (dev-only) for backend
tickgeek_backend/
├── src/main/resources/
│   ├── application.yaml                        # + tickgeek.auth.verification.*, tickgeek.auth.tokens.* (R13)
│   ├── application-local.yaml                  # same keys
│   └── db/migration/V6__create_users_and_tokens.sql   # NEW (R14)
├── src/main/java/minhdoswe/tickgeek/
│   ├── config/
│   │   ├── AuthProperties.java                 # + verification.maxWrongTries (1–5)
│   │   ├── TokenProperties.java                # NEW: TTLs + jwt-secret (≥ 32 bytes)
│   │   ├── JwtConfig.java                      # NEW: NimbusJwtEncoder.withSecretKey bean (R6)
│   │   └── SecurityConfig.java                 # + /api/auth/code-verifications public (R16)
│   └── module/auth/
│       ├── AuthController.java                 # + POST /code-verifications
│       ├── dto/
│       │   ├── CodeVerificationBody.java       # NEW: email, code (^[0-9]{6}$)
│       │   └── CodeVerificationResponse.java   # NEW: sealed; SignedIn, RegistrationRequired
│       ├── code/
│       │   ├── CodeLockRepository.java         # RENAMED from CodeRequestLockRepository (OQ4)
│       │   ├── CodeRequestService.java         # uses the renamed lock only
│       │   ├── VerificationCode.java           # + recordWrongTry(max), markUsed(now), isExpiredAt(now)
│       │   ├── VerificationCodeRepository.java # + findLiveByEmail
│       │   ├── CodeVerificationService.java    # NEW: lock → check → outcome (R3, R4)
│       │   └── CodeRejectedException.java      # NEW: INVALID_CODE, CODE_ATTEMPTS_EXCEEDED
│       ├── token/
│       │   ├── OpaqueTokenGenerator.java       # NEW: 32 random bytes, base64url (R7)
│       │   ├── TokenHasher.java                # NEW: SHA-256 hex (R7)
│       │   └── AccessTokenIssuer.java          # NEW: JWT claims (R6)
│       ├── user/
│       │   ├── User.java                       # NEW entity (read only here)
│       │   └── UserRepository.java             # NEW: findByEmail
│       ├── signin/
│       │   ├── RefreshToken.java               # NEW entity
│       │   ├── RefreshTokenRepository.java     # NEW
│       │   └── SignInIssuer.java               # NEW: access JWT + refresh row (R9)
│       └── registration/
│           ├── PendingRegistration.java        # NEW entity
│           ├── PendingRegistrationRepository.java # NEW: replaceActive(email)
│           └── RegistrationStarter.java        # NEW (R8, R9)
└── src/test/java/minhdoswe/tickgeek/
    ├── module/auth/...                         # unit tests (R15)
    ├── integration/CodeVerificationEndpointIT.java     # NEW
    ├── integration/CodeVerificationConcurrencyIT.java  # NEW
    ├── integration/SecurityMatchersIT.java     # + code-verifications case
    └── support/TestProperties.java             # + tokens(), verification limit

tickgeek_frontend/
├── app/sign-in/code/page.tsx                   # NEW: Server Component shell
├── components/auth/
│   ├── EmailForm.tsx                           # wait for code request, then sessionStorage + router.push (R10)
│   ├── CodeScreen.tsx                          # NEW (client): stored email, no request
│   ├── CodeForm.tsx                            # NEW (client): verify action, messages, no wake-up notice
│   └── CodeInput.tsx                           # NEW (client): six boxes (R12)
├── lib/auth/signInSession.ts                   # NEW: sessionStorage read/write with try/catch
├── action/authAction.ts                        # requestCodeAction(email); + verifyCodeAction (cookies, R11)
├── lib/api/auth.ts                             # + verifyCode
└── lib/api/types.ts                            # + CodeVerificationResponse union, new error codes
```

**Structure Decision**: The existing web application layout: `tickgeek_backend/` (Spring Boot,
by module under `module/auth/`) and `tickgeek_frontend/` (Next.js App Router). New backend code
sits beside 001's in `module/auth/`, in sub-packages by role.

## Complexity Tracking

No constitution violations to justify.
