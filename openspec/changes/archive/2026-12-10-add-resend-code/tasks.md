# Tasks

Groups 1 to 3 were written before the frontend had a test runner and checked with `npm run lint`
and `npm run build` (both in `tickgeek_frontend/`). Group 4 adds Vitest and covers their behaviour
with automated tests instead of a hand test (design.md decision 5). No backend work: `ResendFlowIT`
already covers the endpoint's resend rules.

## 1. Carry the wait from the backend answer to the action result

- [x] 1.1 Add optional `retryAfterSeconds` to `FormState` and fill it in `toFormState` from
  `ApiError.retryAfterSeconds` (`action/formState.ts`). Verify: lint and build pass, and the email
  form still shows "Please wait N seconds before requesting another code." when asked twice within
  60 s.
- [x] 1.2 Make `requestCodeAction` (`action/authAction.ts`) return `resendAvailableAt` on a 202 and
  `resendBlocked: true` on a 429 without `retryAfterSeconds`, as in design.md decision 1. Add the
  two fields to `CodeRequestState`. Verify: lint and build pass, and the email form behaves as
  before for an accepted request, a cooldown refusal and a bad email.

## 2. Keep the resend state in the sign-in session

- [x] 2.1 Extend `SignInSession` in `lib/auth/signInSession.ts` with optional `resendAt` (device
  milliseconds) and `resendBlocked`, and let the type guard accept a session without them. Verify:
  with `{"email":"ana@example.com"}` stored by hand under `tickgeek.signIn`, `/sign-in/code` still
  opens and shows the email.
- [x] 2.2 Have `EmailForm` save `resendAt = Date.parse(resendAvailableAt)` with the email after an
  accepted request, and no `resendBlocked`. Verify: after continuing with an email, devtools show a
  `resendAt` in the future and no `resendBlocked`.

## 3. Resend on the code screen

- [x] 3.1 Add the `useResendCountdown(resendAt)` hook: seconds left, worked out from `Date.now()` on
  each one-second tick, never below 0, interval cleared on unmount. Verify: lint and build pass, and
  in 3.2's check the countdown reaches 0 and the button turns into "Resend code".
- [x] 3.2 Add `components/auth/ResendCode.tsx` with the states in design.md decision 4: counting
  down, ready, in flight, turned off with the generic too-many-requests message, and ready with the
  something-went-wrong message after any other failure. It calls `requestCodeAction` and
  reports the result and its in-flight state through props. The "We sent a new code" notice uses
  `role="status"` and the error `role="alert"`; the countdown label is not a live region. Verify:
  on `/sign-in/code` the button reads "Resend code in Ns" and turns into "Resend code" when the
  count ends.
- [x] 3.3 Wire it into `CodeScreen`: keep the session in state, write each resend answer back to
  sessionStorage (`resendAt` from `resendAvailableAt` on a 202, `Date.now() + retryAfterSeconds *
  1000` on a cooldown 429, `resendBlocked` on any other 429), give `CodeForm` `key={codeGeneration}` and increment it on an accepted resend, and
  disable Verify and Resend while either request is in flight. Have `CodeForm` report its in-flight
  state. Verify: an accepted resend empties the boxes and removes an error, and with the backend
  slowed (a breakpoint in `AuthController`) pressing Verify disables Resend until it answers, and the
  other way round.
- [x] 3.4 Update the `/sign-in/code` row under "Frontend routes" in `docs/api/auth.md` with the
  resend action, its labels and messages from design.md decision 4, and the rule that only a user
  action sends a request. Verify: the row matches what the screen shows in 3.2 and 3.3.

## 4. Check the whole flow

- [x] 4.1 Run `npm run lint` and `npm run build` in `tickgeek_frontend/`, and confirm every new or
  changed function is 30 lines or fewer, each component file is 200 lines or fewer, and there is no
  `any`. Verify: both commands pass.
- [x] 4.2 Add `vitest`, `@vitest/coverage-v8`, `jsdom`, `@testing-library/react` (with its peer
  `@testing-library/dom`) and `@vitejs/plugin-react` as dev dependencies, raise `@types/node` to 26
  to match the Node 26 runtime (Vitest needs 22 or later), a `vitest.config.mts` with jsdom and the
  `@/` alias,
  and `test` and `test:coverage` scripts, and note `npm test` in `tickgeek_frontend/README.md`.
  Verify: `npm test` runs the tests from 4.3 to 4.5.
- [x] 4.3 Unit tests: `requestCodeAction` with `lib/api/auth` faked (202, cooldown 429, other 429,
  500); `resendSession` for every kind of answer and a bad date; the `signInSession` type guard (an
  old session still loads, wrong types are refused). Verify: `npm test` passes.
- [x] 4.4 Tests for `useResendCountdown` with fake timers: counts down, stops at 0, and is ready at
  once when the device clock is past `resendAt`. Verify: `npm test` passes.
- [x] 4.5 Component tests for `CodeScreen` with `sendCodeRequest` faked, one per delta-spec
  scenario: nothing sent on load; countdown, then "Resend code"; accepted resend empties the boxes,
  shows the new-code notice and starts a new countdown; cooldown refusal counts down with no
  message; another limit shows its message, hides the button and stays off after a remount; a
  failure shows the generic message and keeps the button; Verify and resend disable each other
  while one is in flight. Verify: `npm test` passes.
- [x] 4.6 Check coverage. Verify: `npm run test:coverage` shows at least 80% line coverage on the
  files this change adds or changes.
- [x] 4.7 Add a `npm run test:coverage` step after lint in the frontend job of
  `.github/workflows/ci.yml`. Verify: the step is in the job and the command passes locally.

## Workflow follow-up

- Sync the delta into `openspec/specs/sign-in-register/spec.md` and archive the change once it is
  merged.
