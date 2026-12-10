# Design

## Context

See proposal.md for why. What the code already has:

- `POST /api/auth/code-requests` answers 202 with `resendAvailableAt` (request time plus the 60 s
  cooldown, in backend time). A cooldown refusal is a 429 with `Retry-After`; every other limit is
  a 429 without it (`docs/api/auth.md`).
- `lib/api/client.ts` already parses `Retry-After` into `ApiError.retryAfterSeconds`, but
  `toFormState` in `action/formState.ts` drops it.
- `requestCodeAction` (server action) is used by `EmailForm`. It returns only `email` and `notice`,
  so `resendAvailableAt` is lost.
- The email reaches the code screen through sessionStorage (`lib/auth/signInSession.ts`), as
  `{ email }`. `CodeScreen` reads it once and sends the user to `/sign-in` when it is missing.
- `CodeForm` remounts its digit boxes through `key={state.refusals}` after each refused check.
- The frontend has no test runner. Earlier features checked it with `npm run lint`,
  `npm run build` and manual scenarios (`specs/003-validate-code/research.md`).

## Goals / Non-Goals

**Goals:**

- One server action for every code request, from the email form or the code screen.
- The server decides when a resend is allowed. The countdown is a guide on the device clock.
- Resend state that survives a reload without any request on load.

**Non-Goals:**

- Any backend, API or database change.
- Real-browser tests. A later change can add Playwright for those.
- Telling the user when an hourly limit resets. The backend keeps that private on purpose.

## Decisions

### 1. The browser counts down to the server's time on its own clock

`requestCodeAction` passes the backend's answer through:

| Backend answer | Action returns | Browser sets `resendAt` to |
|---|---|---|
| 202 | `email`, `notice`, `resendAvailableAt` | `Date.parse(resendAvailableAt)` |
| 429 with `Retry-After` (cooldown) | the error and `retryAfterSeconds` | `Date.now() + retryAfterSeconds * 1000` |
| 429 without `Retry-After` | the error and `resendBlocked: true` | unchanged; resend is turned off |
| anything else | the error | unchanged; resend stays available |

A device clock that differs from the backend's makes the countdown end early or late. An early
press gets a cooldown 429 with the real wait, and the countdown restarts from it. The server is the
only judge, so the frontend does no clock correction.

Alternative: have the server action turn `resendAvailableAt` into seconds left, so the countdown
length doesn't depend on the device clock. Rejected as extra code to fix a mismatch the server
already corrects on the next press.

`FormState` gets an optional `retryAfterSeconds`, filled by `toFormState` from `ApiError`, so the
`Retry-After` value has one path from the HTTP answer to every form.

### 2. The sign-in session carries the resend state

`SignInSession` becomes `{ email, resendAt?, resendBlocked? }`, where `resendAt` is a device-clock
time in milliseconds.

- `EmailForm` saves a new session after an accepted request: email, `resendAt` from
  `resendAvailableAt`, and no `resendBlocked`. That replacement is what clears a turned-off resend.
- The code screen updates the session after each resend answer.
- A session stored before this change has no `resendAt`, so resend is available at once. Pressing it
  during the real cooldown gets a 429 that starts the countdown.

Alternative: keep the state in component memory only. Rejected, because the first countdown has to
travel from the email form to the code screen anyway, and the user chose to keep a turned-off
resend off across reloads.

### 3. Component layout

- `CodeScreen` owns the session state. It renders `CodeForm` and a new `ResendCode` component.
- `CodeForm` gets `key={codeGeneration}`. A resend that is accepted increments the generation, so
  the form remounts with empty boxes and no error, as it already does after a refused check.
- `ResendCode` shows the countdown or the button, calls `requestCodeAction`, and reports the result
  to `CodeScreen`, which updates the session and the generation.
- Both `CodeForm` and `ResendCode` tell `CodeScreen` when their request starts and ends.
  `CodeScreen` disables the other one meanwhile (spec: one code-screen request at a time).
- The countdown is a small hook (`useResendCountdown(resendAt)`) that ticks once a second and works
  out the seconds left from `Date.now()` on each tick, so a throttled background tab does not drift.

Each file stays under 200 lines with one component, and the network call stays in `lib/api/`
through the existing action.

### 4. What the user sees

| State | Resend area |
|---|---|
| Counting down | Disabled button "Resend code in 42s" |
| Ready | Button "Resend code" |
| In flight | Disabled button "Sending…" |
| Accepted | "We sent a new code to {email}." and a new countdown |
| Cooldown 429 | Countdown from `Retry-After`; the "Please wait N seconds" message is not shown, since the countdown says the same |
| Other 429 | "Too many requests. Please try again later." and no button |
| Any other failure | "Something went wrong. Please try again." and the button stays ready |

The button label changes every second, so it is not a live region. Only the "We sent a new code"
notice and the error are announced (`role="status"` and `role="alert"`).

The exact wording goes in the `/sign-in/code` row of `docs/api/auth.md`.

### 5. Frontend tests with Vitest and React Testing Library

This change adds the frontend's first test runner. It reverses the "no frontend test runner, check
by hand" choice recorded in `specs/003-validate-code/research.md` and repeated in 004.

- Tests run in jsdom. `vitest.config.mts` maps the `@/` alias the same way `tsconfig.json` does.
- Component tests fake the backend by replacing `sendCodeRequest`, and the action test replaces
  `lib/api/auth`, so every kind of answer (202, cooldown 429, other 429, failure) can be produced
  without a running stack.
- Fake timers and `vi.setSystemTime` drive the countdown and a device clock that is ahead.
- A reload is a remount with the same sessionStorage.
- Coverage comes from `@vitest/coverage-v8`. The config lists the files this change adds or changes
  and holds each to 80% of lines; later changes add their own files to that list.
- `@types/node` moves from 20 to 26, matching the Node 26 runtime, because Vitest needs 22 or later.

Alternatives: Playwright, which runs real Chrome and Firefox but needs the whole stack running and
can't fake the backend, because the backend calls come from the Next.js server. Jest, which needs
more setup for ESM and TypeScript than Vitest.

## Risks / Trade-offs

- [The device clock differs from the backend's] → The countdown ends early, and the press gets the
  server's wait; or it ends late, and the button stays locked longer. Accepted.
- [A lock clash looks like a limit] → Code requests and checks share a per-email lock, and a wait
  over 2 s gets the generic 429 (`EmailLock`). The frontend can't tell it from an hourly limit, so a
  rare clash between two tabs turns resend off for nothing. Accepted; the way out is the email
  form.
- [A turned-off resend stays off after a per-source or system-wide spike has passed] → The user can
  still go back through "Use a different email". An accepted request there clears it.
- [Duplicating the tab copies sessionStorage] → The new tab starts with the same countdown or the
  same turned-off state, which matches what the server would say.
- [jsdom is not a real browser] → Two tabs and a reload are simulated through sessionStorage and a
  remount, and real browser quirks go untested. A later change can add Playwright. The backend side
  is already covered by `ResendFlowIT`.

## Migration Plan

Frontend-only deploy. Sessions stored by the old frontend still load (see decision 2). Rolling back
means redeploying the previous frontend; it ignores the extra session fields.
