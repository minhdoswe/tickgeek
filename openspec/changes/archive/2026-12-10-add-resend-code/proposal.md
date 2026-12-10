# Proposal

## Why

The code screen has no way to ask for another code. A user whose email is late, whose code expired,
or who sees "Too many incorrect tries. Request a new code." has to go back to the sign-in screen and
type their email again. The backend already accepts a repeat request for the same email and enforces
the cooldown and hourly limits, so the gap is on the frontend only.

## What Changes

- The code screen gets a resend action. It shows a live countdown ("Resend code in 42s") to the time
  the server gave, then becomes usable. The countdown runs on the device clock and can be off; an
  early press gets the server's wait.
- A successful resend clears the code boxes and any error, says a new code was sent to the address,
  and starts a new countdown.
- A cooldown refusal restarts the countdown from the wait the server reports.
- Any other limit refusal shows the generic "Too many requests" message and turns resend off until
  a code request from the email form is accepted or the tab is closed.
- Any other failure shows the generic "Something went wrong" message and leaves resend usable.
- The countdown and the turned-off state survive a reload of the code screen.
- While a resend or a code check is in flight, both the Verify and Resend buttons are disabled.
- The code screen still never requests a code on load or reload; only a user action sends one.
- No change to the backend API, its limits, or the database.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `sign-in-register`: "The code screen" changes from "never request a code itself" to "requests a
  code only when the user asks for one". New requirements cover resending from the code screen, the
  countdown, and what each refusal does to the resend action.

## Impact

- Frontend: the code screen and code form components, the code-request server action, the error
  mapping that turns an API error into form state (it currently drops `Retry-After`), and the
  sign-in session kept in sessionStorage.
- Docs: the `/sign-in/code` row under "Frontend routes" in `docs/api/auth.md`.
- Backend: none. `POST /api/auth/code-requests` already returns `resendAvailableAt` and sends
  `Retry-After` on a cooldown refusal.
- Earlier scope note: `specs/003-validate-code/spec.md` left resend out of that feature. This change
  takes it on.
- Frontend tests: adds Vitest and React Testing Library as dev dependencies and a test step to the
  frontend CI job. This reverses the "no frontend test runner" choice from 003 and 004.
