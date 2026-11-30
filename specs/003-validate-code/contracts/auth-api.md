# Auth API Contract: Validate the Code

Adds one endpoint to the 001 contract ([001 auth-api.md](../../001-request-code/contracts/auth-api.md)).
Same base path `/api/auth`, same headers from the Next.js server, and the same error body.

## Access rules

| Endpoint | Access |
|---|---|
| `POST /api/auth/code-requests` | Anonymous (001) |
| `POST /api/auth/code-verifications` | Anonymous (new) |
| Every other path or method | Denied: 403 |

## New error codes

| error | Status | Message |
|---|---|---|
| `INVALID_CODE` | 400 | "That code is incorrect or has expired." |
| `CODE_ATTEMPTS_EXCEEDED` | 400 | "Too many incorrect tries. Request a new code." |

Both are 400 (plan.md OQ3). `VALIDATION_FAILED` and `TOO_MANY_REQUESTS` keep their 001
meaning.

---

## POST /api/auth/code-verifications

Check a code (FR-005 to FR-011).

```json
{ "email": "Ana@Example.com ", "code": "123456" }
```

- `email`: trimmed and lowercased, then checked with the same rules as in 001.
- `code`: required, exactly 6 digits (`^[0-9]{6}$`).

**200 OK**, known account (`outcome: SIGNED_IN`):

```json
{
  "outcome": "SIGNED_IN",
  "accessToken": "<JWT>",
  "accessTokenExpiresAt": "2026-11-28T10:10:00Z",
  "refreshToken": "<43-char base64url>",
  "refreshTokenExpiresAt": "2026-12-05T10:00:00Z"
}
```

**200 OK**, no account (`outcome: REGISTRATION_REQUIRED`):

```json
{
  "outcome": "REGISTRATION_REQUIRED",
  "email": "bo@example.com",
  "registrationToken": "<43-char base64url>",
  "registrationExpiresAt": "2026-11-28T10:30:00Z"
}
```

**400** `INVALID_CODE`: no live code for the email; the code is wrong (fewer than 5 wrong tries
so far); expired, used, replaced, or not yet live. The same body for known and unknown emails.

**400** `CODE_ATTEMPTS_EXCEEDED`: this wrong try was the 5th. The code is now invalidated, and
any further submit gets `INVALID_CODE`.

**400** `VALIDATION_FAILED`, with `fields`:
- `fields.email`: the 001 messages.
- `fields.code`: "Enter the full 6-digit code."

**429** `TOO_MANY_REQUESTS`: "Too many requests. Please try again later." when another request
for the same email still holds the email's lock after 2 seconds (research R2).

---

## Frontend routes (UI contract)

| Route | Shows | Notes |
|---|---|---|
| `/sign-in` | Email form | Checks the email in the browser, then sends the code request and waits, with Continue showing "Sending…". Accepted → saves the normalized email to `sessionStorage` and goes to `/sign-in/code`. Refused → stays and shows the 001 refusal (research R10) |
| `/sign-in/code` | Code screen | Sends no request. Shows "We sent a code to {email}." with a link back to `/sign-in`, six digit boxes and a "Verify" button. Without a stored email → redirects to `/sign-in` |

After a successful check the page stays on `/sign-in/code` and shows "You're signed in." or
"Email verified.".

## Cookies (set by the Next.js server action)

| Cookie | Holds | Set on | Max-Age |
|---|---|---|---|
| `tg_access` | access token | `SIGNED_IN` | until `accessTokenExpiresAt` |
| `tg_refresh` | refresh token | `SIGNED_IN` | until `refreshTokenExpiresAt` |
| `tg_registration` | registration token | `REGISTRATION_REQUIRED` | until `registrationExpiresAt` |

All three are `HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`. Setting one outcome's cookies
deletes the other outcome's (research R11).
