# Auth API

The current contract for email-code sign-in: backend endpoints, frontend routes and cookies. The
business rules are in `openspec/specs/sign-in-register/spec.md` and the technical rules in
[auth-internals.md](../auth-internals.md). An OpenSpec change that alters an endpoint, a route or
a cookie updates this file before it is archived.

## Calling the backend

JSON in and out. Only the Next.js server calls these endpoints (`tickgeek_frontend/lib/api/`). It
sends exactly one client IP, taken from the hosting proxy's header, as `X-Tickgeek-Client-Ip`,
together with `X-Tickgeek-Frontend-Secret`. The backend uses that IP only when the secret matches;
any other caller is identified by its own address.

## Access rules

| Endpoint | Access |
|---|---|
| `POST /api/auth/code-requests` | Anonymous |
| `POST /api/auth/code-verifications` | Anonymous |
| `POST /api/auth/registration-lookups` | Anonymous; the registration token in the body is the proof |
| `POST /api/auth/registrations` | Anonymous; the registration token in the body is the proof |
| `POST /api/auth/token-refreshes` | Anonymous; the refresh token in the body is the proof |
| `POST /api/auth/sign-outs` | Anonymous; the refresh token in the body is the proof |
| `GET /api/health` | Anonymous |
| `GET /api/users/me` | Bearer access token |
| Every other path or method | Denied: 401 without a valid access token, 403 with one |

A missing, expired, wrongly signed or wrong-issuer access token gets Spring's 401 with no JSON
body. The frontend reacts to the status, not the body.

## Errors

```json
{
  "error": "VALIDATION_FAILED",
  "message": "Please check the highlighted fields.",
  "fields": { "email": ["Enter a valid email address, like name@example.com."] }
}
```

`fields` appears only for field validation errors. Messages are user-facing English and never
reveal whether an account exists.

| error | Status | Message |
|---|---|---|
| `VALIDATION_FAILED` | 400 | "Please check the highlighted fields.", with `fields`; or a body that isn't valid JSON, without `fields` |
| `TOO_MANY_REQUESTS` | 429 | See each endpoint |
| `INVALID_CODE` | 400 | "That code is incorrect or has expired." |
| `CODE_ATTEMPTS_EXCEEDED` | 400 | "Too many incorrect tries. Request a new code." |
| `REGISTRATION_EXPIRED` | 400 | "Your sign-up has expired. Sign in again." |
| `REFRESH_REJECTED` | 401 | "Your session has ended. Sign in again." |
| `ACCOUNT_NOT_FOUND` | 401 | "Your session has ended. Sign in again." |

Emails in every request body are trimmed and lowercased, then checked: not blank, a valid email,
at most 254 characters. The messages under `fields.email` are "Enter your email address.", "Enter
a valid email address, like name@example.com." and "Email addresses can have at most 254
characters."

## POST /api/auth/code-requests

Request a sign-in code for an email.

```json
{ "email": "Ana@Example.com " }
```

**202 Accepted**, the same for every email:

```json
{
  "email": "ana@example.com",
  "codeValidMinutes": 10,
  "resendAvailableAt": "2026-11-11T10:01:00Z"
}
```

`resendAvailableAt` is the request time plus the resend cooldown. There is no expiry: the 10
minutes start only when the email is accepted for delivery.

**429** `TOO_MANY_REQUESTS`:
- Resend cooldown: "Please wait 45 seconds before requesting another code." with
  `Retry-After: 45`.
- Any other limit: "Too many requests. Please try again later." with no `Retry-After`, so the
  answer doesn't reveal which limit was hit or when it resets.
- The same generic answer when another request for the same email still holds that email's lock
  after 2 seconds.

**400** `VALIDATION_FAILED`: a bad email, with one message under `fields.email`.

## POST /api/auth/code-verifications

Check a code.

```json
{ "email": "Ana@Example.com ", "code": "123456" }
```

`code` is required and must be exactly 6 digits (`^[0-9]{6}$`).

**200 OK**, the email has an account (`SIGNED_IN`):

```json
{
  "outcome": "SIGNED_IN",
  "accessToken": "<JWT>",
  "accessTokenExpiresAt": "2026-11-28T10:10:00Z",
  "refreshToken": "<43-char base64url>",
  "refreshTokenExpiresAt": "2026-12-05T10:00:00Z"
}
```

**200 OK**, the email has no account (`REGISTRATION_REQUIRED`):

```json
{
  "outcome": "REGISTRATION_REQUIRED",
  "email": "bo@example.com",
  "registrationToken": "<43-char base64url>",
  "registrationExpiresAt": "2026-11-28T10:30:00Z"
}
```

**400** `INVALID_CODE`: no live code for the email, or the code is wrong (fewer than 5 wrong tries
so far), expired, used, replaced or not yet live. The same body for known and unknown emails.

**400** `CODE_ATTEMPTS_EXCEEDED`: this wrong try was the 5th. The code is now invalidated, and any
further submit gets `INVALID_CODE`.

**400** `VALIDATION_FAILED`, with `fields.email` (the messages above) or `fields.code` ("Enter the
full 6-digit code.").

**429** `TOO_MANY_REQUESTS`: "Too many requests. Please try again later." when another request for
the same email still holds the email's lock after 2 seconds.

## POST /api/auth/registration-lookups

Is this registration token still usable, and for which email?

```json
{ "registrationToken": "<43-char base64url>" }
```

**200 OK**

```json
{ "email": "bo@example.com", "registrationExpiresAt": "2026-11-30T10:30:00Z" }
```

**400** `REGISTRATION_EXPIRED`: no such token, or it is used, replaced or expired.

**400** `VALIDATION_FAILED`: `registrationToken` missing or blank.

## POST /api/auth/registrations

Create the account and sign in.

```json
{ "registrationToken": "<43-char base64url>", "firstName": "  Bo ", "lastName": "Nguyen" }
```

**200 OK**: the same body as `SIGNED_IN` above. Also 200 when an account already exists for the
token's email: the user is signed into it and the names are ignored.

**400** `REGISTRATION_EXPIRED`: the token is unknown, used, replaced or expired, including when a
second submit of the same token lost the race.

**400** `VALIDATION_FAILED`, with one message per refused box. The token stays usable.

```json
{
  "error": "VALIDATION_FAILED",
  "message": "Please check the highlighted fields.",
  "fields": {
    "firstName": ["Choose a different first name."],
    "lastName": ["Enter your last name."]
  }
}
```

The messages per box: "Enter your first name." or "Enter your last name.", "Use 50 characters or
fewer.", "Use letters, spaces, hyphens, apostrophes and periods only.", and "Choose a different
first name." or "Choose a different last name.".

**429** `TOO_MANY_REQUESTS`: the email's lock is still held after 2 seconds.

## POST /api/auth/token-refreshes

Renew the access token. The refresh token is replaced.

```json
{ "refreshToken": "<43-char base64url>" }
```

**200 OK**: the same body as `SIGNED_IN` above. `refreshToken` is new, and
`refreshTokenExpiresAt` is 7 days from now.

**401** `REFRESH_REJECTED`: unknown, revoked or expired token, or a replaced token used after the
30-second grace. In that last case every token of the chain is revoked too.

## POST /api/auth/sign-outs

Revoke every refresh token of this device's sign-in.

```json
{ "refreshToken": "<43-char base64url>" }
```

**204 No Content**: always, including for an unknown or already revoked token.

## GET /api/users/me

The signed-in account. Header: `Authorization: Bearer <access JWT>`.

**200 OK**

```json
{
  "id": "0193f0b2-0000-7000-8000-000000000001",
  "email": "bo@example.com",
  "firstName": "Bo",
  "lastName": "Nguyen"
}
```

**401**: the token is missing, expired beyond Spring's clock-skew allowance, wrongly signed or from
another issuer. Spring's default answer, without a JSON body.

**401** `ACCOUNT_NOT_FOUND`: the token is valid but its account no longer exists.

## Frontend routes

| Route | Shows | Access (enforced by `proxy.ts`) |
|---|---|---|
| `/` | "Hi {firstName}" and a "Sign out" button, a plain form posting to `/auth/sign-out` | Signed in, else to `/sign-in` |
| `/sign-in` | Email form. It checks the email in the browser, then sends the code request and waits, with Continue showing "Sending…". Accepted: saves the normalized email and `resendAvailableAt` to `sessionStorage`, which clears a blocked resend, and goes to `/sign-in/code`. Refused: stays and shows the refusal | Signed in to `/` |
| `/sign-in/code` | Code screen. Requests a code only when the user presses resend, never on load or reload. Shows "We sent a code to {email}." with a link back to `/sign-in`, six digit boxes, "Verify" and a resend button. The button reads "Resend code in {n}s" until `resendAvailableAt` on the device clock, then "Resend code", and "Sending…" while its request runs; Verify and resend are both disabled while either request runs. Accepted: "We sent a new code to {email}.", empty boxes and a new countdown. Cooldown refusal: a countdown from `Retry-After`, with no message. Any other 429: the backend's message and no button, kept across reloads until the email form gets an accepted request. Any other failure: "Something went wrong. Please try again." and the button stays. With no stored email it goes to `/sign-in`. After a correct code: `/` or `/sign-in/name` | Signed in to `/` |
| `/sign-in/name` | "Create your account for {email}", first and last name boxes, "Create account" | Signed in to `/`; no registration cookie or a refused lookup to `/sign-in` |
| `/auth/sign-out` | Route handler, no page. `POST` from the sign-out form: revokes the device's chain, deletes the sign-in cookies and answers 303 to `/sign-in` | Not matched by the proxy |
| `/auth/renew?next=/` | Route handler, no page. Drops `tg_access` and returns to `next`, or signs out on a second hit within 10 seconds | Not matched by the proxy |

"Signed in" means `tg_access` is present after the proxy's renewal attempt.

## Cookies

| Cookie | Holds | Set by | Deleted by | Max-Age |
|---|---|---|---|---|
| `tg_access` | access token | code check (`SIGNED_IN`), account creation, proxy renewal | sign-out, refused renewal, `/auth/renew` (first hit) | until `accessTokenExpiresAt` |
| `tg_refresh` | refresh token | code check (`SIGNED_IN`), account creation, proxy renewal | sign-out, refused renewal | until `refreshTokenExpiresAt` |
| `tg_registration` | registration token | code check (`REGISTRATION_REQUIRED`) | account creation, any sign-in, sign-out | until `registrationExpiresAt` |
| `tg_renewing` | a marker | `/auth/renew` | expiry, or the second hit | 10 seconds |

All four are `HttpOnly`, `Secure`, `SameSite=Lax` and `Path=/`. Setting one outcome's cookies
deletes the other outcome's.
