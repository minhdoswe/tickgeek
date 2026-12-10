# Sign-in internals

The technical rules behind `openspec/specs/sign-in-register/spec.md`, which holds the business
rules. Endpoints, frontend routes and cookies are in [api/auth.md](api/auth.md). The IDs in
brackets point to the frozen Spec Kit specs in `specs/`, which code comments also cite. An
OpenSpec change that alters one of these rules updates this file before it is archived.

## Code requests

- A code is 6 digits, stored only as a keyed hash together with its email, request source, request
  time and status (001 FR-003).
- The code and its email job are saved together. The job is then announced by its id only; the
  announcement carries no email address or code.
- The limits are configurable, counted over a 1-hour window: resend cooldown 60 seconds, 5 per
  email, 20 per source, 1,000 system-wide (001 FR-008, 001 FR-020).
- The cooldown refusal sends `Retry-After`; the other refusals don't, so they reveal neither the
  limit nor when it resets (001 FR-020).
- A burst of parallel requests can pass the per-source and system-wide caps slightly. The cooldown
  and the per-email cap are exact (001 FR-020).
- Requests for one email take a lock. One that can't get it within 2 seconds gets the generic
  "Too many requests" answer.
- Registered and unregistered emails take the same path, so response times don't differ
  consistently between them (001 FR-004, 001 SC-005).

## Code email delivery

- Delivery starts as soon as the code request is saved. While Brevo works, 95% of code emails are
  accepted within 5 seconds of the request (002 FR-001, 002 SC-001).
- Brevo is the only provider, with one call per attempt. A refusal, an error or no answer within a
  configurable time limit is a failed attempt, and so is trouble on Brevo's side: credentials,
  quota or rate limits, an outage (002 FR-002, 002 FR-003).
- A failed attempt is retried after 5 × 2ⁿ seconds (5, 10, 20, then 40), up to 4 retries: 5
  attempts and 5 provider calls within about 75 seconds. The base wait and the retry count are
  configurable (002 FR-004, 002 SC-004).
- When Brevo accepts, the code becomes live with its expiry set to the moment of acceptance plus
  the code lifetime (10 minutes), the job is recorded as sent with the time, and the provider is
  logged, not stored (002 FR-006, 002 research R7). No code is live unless its email was accepted
  (002 SC-003).
- After the last failed attempt the code is invalidated and the job is recorded as failed with the
  last error (002 FR-007). A rejected recipient address is retried like any other failure
  (002 research R6, which replaces 002 FR-007a and 002 SC-006).
- When a code is replaced while its email waits for a retry, its job makes no further provider call
  and is recorded as cancelled the next time it runs; until then it keeps its code and recipient
  (002 FR-007b, 002 SC-007, 002 research R5). An attempt already talking to Brevo may still deliver the old
  code.
- A finished job (sent, failed or cancelled) keeps no code or recipient address, and recorded
  errors and logs never contain the code (002 FR-008, 002 SC-005).
- Jobs survive restarts: `OutboxSweeper` reruns due jobs from the database on a timer, and a claim
  with a lease (`FOR UPDATE SKIP LOCKED`) stops an attempt from running twice when several copies
  of the backend run (002 FR-009). A finished job that is announced again sends nothing
  (002 FR-010). If Brevo accepted an email but the backend stopped before recording it, the email
  may be sent twice.
- In the `local` profile, `LoggingEmailSender` writes each code email, code included, to the
  application log instead of calling Brevo (002 FR-012).

## Code check

- The server refuses a code that isn't exactly 6 digits with "Enter the full 6-digit code."
  (003 FR-004).
- The check compares against the normalized email's one live code. A code that isn't live yet,
  because its email wasn't accepted, is refused like a wrong one and counts as a try
  (003 FR-005).
- The try limit (5 by default) is configurable (003 FR-006).
- When the same correct code is submitted twice at the same moment, one submit succeeds and the
  other is refused (003 FR-007).
- Whether a correct code signs in or starts a sign-up depends on whether an account exists at the
  moment of the check.
- Refusals take the same path for known and unknown emails, so response time doesn't tell them
  apart (003 SC-005).

## Tokens and sessions

- Signing in returns an access token and a refresh token. The account isn't created or changed
  (003 FR-008).
- The access token is a JWT (HS256, issuer `tickgeek`) checked without a server lookup, valid for 10
  minutes by default. A token past its expiry plus Spring's default clock skew is refused
  (003 FR-008a).
- Each sign-in records a new refresh token that starts a chain for that device, and the account's
  other refresh tokens stay valid. Refresh tokens last 7 days by default, can be revoked, and are
  stored only as a SHA-256 hash (003 FR-008b).
- Renewal: when the access token is missing, expired or refused and the refresh token is valid, the
  frontend's proxy gets a new access token and a new refresh token. The old refresh token is marked
  replaced, and the new one lasts 7 days from the renewal. When renewal is refused, the browser
  drops its sign-in cookies (004 FR-012).
- A refresh token replaced less than 30 seconds ago (configurable) is still accepted, so tabs that
  renew together stay signed in. A replaced token used after that is treated as stolen: its whole
  chain is revoked and the request refused (004 FR-012a, 004 SC-009).
- Sign-out revokes the device's whole chain and deletes the sign-in cookies. If the server can't
  be reached, the cookies are deleted anyway and the refresh token stays valid on the server until
  it expires (004 FR-013, 004 SC-008).
- A valid access token whose account no longer exists gets 401 `ACCOUNT_NOT_FOUND`. The frontend
  treats it like any 401, and renewal then fails, because the account's refresh tokens were
  deleted with it.
- When the backend refuses the access token during a page render, the page redirects once through
  `/auth/renew`, which drops `tg_access` so the proxy renews. A second hit within 10 seconds signs
  the browser out instead, so there is never a redirect loop.

## Registration

- A correct code for an unknown email records a pending registration and returns a registration
  token with its expiry. No account is created (003 FR-009, 003 SC-004).
- Each email has at most one active pending registration, and a new one replaces the earlier
  (003 FR-010). Registration tokens expire after 30 minutes by default and are stored only in a
  form that can't be turned back into the token (003 FR-011).
- The name step looks the token up on the server (`registration-lookups`) and sends the browser to
  `/sign-in` when the lookup is refused (004 FR-003).
- The server enforces the name rules and the blocked list. The frontend checks only for an empty or
  too-long name first, with the same messages. The length limit is configurable (004 FR-004,
  004 FR-008).
- The blocked list is the `blocked_name_words` table: one lowercase word per row, with no space,
  hyphen, apostrophe or period (004 FR-006).
- Creating the account, marking the registration used and issuing the sign-in tokens happen in one
  step (004 FR-009). Two simultaneous submits of one token create one account; the other gets
  `REGISTRATION_EXPIRED` (004 FR-010).
- After the account is created, the browser drops the registration cookie and keeps only the
  sign-in cookies (004 FR-014).
