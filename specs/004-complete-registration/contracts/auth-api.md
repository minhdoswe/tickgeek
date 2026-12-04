# Auth API Contract: Finish Registration

Adds five endpoints to the 001 and 003 contracts
([001](../../001-request-code/contracts/auth-api.md), [003](../../003-validate-code/contracts/auth-api.md)).
Same headers from the Next.js server and the same error body.

## Access rules

| Endpoint | Access |
|---|---|
| `POST /api/auth/code-requests` | Anonymous (001) |
| `POST /api/auth/code-verifications` | Anonymous (003) |
| `POST /api/auth/registration-lookups` | Anonymous; the registration token in the body is the proof (new) |
| `POST /api/auth/registrations` | Anonymous; same (new) |
| `POST /api/auth/token-refreshes` | Anonymous; the refresh token in the body is the proof (new) |
| `POST /api/auth/sign-outs` | Anonymous; same (new) |
| `GET /api/users/me` | Bearer access token (new; the first protected endpoint) |
| Every other path or method | Denied: 403 |

## New error codes

| error | Status | Message |
|---|---|---|
| `REGISTRATION_EXPIRED` | 400 | "Your sign-up has expired. Sign in again." |
| `REFRESH_REJECTED` | 401 | "Your session has ended. Sign in again." |
| `ACCOUNT_NOT_FOUND` | 401 | "Your session has ended. Sign in again." (`GET /api/users/me` with a valid token whose account no longer exists) |

`VALIDATION_FAILED` keeps its meaning and is also used for refused names, with `fields`.

---

## POST /api/auth/registration-lookups

Is this registration token still usable, and for which email? (FR-003)

```json
{ "registrationToken": "<43-char base64url>" }
```

**200 OK**

```json
{ "email": "bo@example.com", "registrationExpiresAt": "2026-11-30T10:30:00Z" }
```

**400** `REGISTRATION_EXPIRED`: no such token, or it is used, replaced or expired.
**400** `VALIDATION_FAILED`: `registrationToken` missing or blank.

---

## POST /api/auth/registrations

Create the account and sign in (FR-004 to FR-010a).

```json
{ "registrationToken": "<43-char base64url>", "firstName": "  Bo ", "lastName": "Nguyen" }
```

**200 OK**: the same body as 003's `SIGNED_IN`:

```json
{
  "outcome": "SIGNED_IN",
  "accessToken": "<JWT>",
  "accessTokenExpiresAt": "2026-11-30T10:10:00Z",
  "refreshToken": "<43-char base64url>",
  "refreshTokenExpiresAt": "2026-12-07T10:00:00Z"
}
```

Also 200 when an account already exists for the token's email: the user is signed into it and
the names are ignored (FR-010a).

**400** `REGISTRATION_EXPIRED`: the token is unknown, used, replaced or expired, also when a
second submit of the same token lost the race.

**400** `VALIDATION_FAILED`, `message` "Please check the highlighted fields.", with one message
per refused box:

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

Messages per box (research R9): "Enter your first name." / "Enter your last name.", "Use 50
characters or fewer.", "Use letters, spaces, hyphens, apostrophes and periods only.", "Choose a
different first name." / "Choose a different last name.". The token stays usable.

**429** `TOO_MANY_REQUESTS`: the email's lock is still held after 2 s (003 R2).

---

## POST /api/auth/token-refreshes

Renew the access token; the refresh token is replaced (FR-012, FR-012a).

```json
{ "refreshToken": "<43-char base64url>" }
```

**200 OK**: the same body as `SIGNED_IN` above. `refreshToken` is new, and
`refreshTokenExpiresAt` is 7 days from now.

**401** `REFRESH_REJECTED`: unknown, revoked or expired token, or a replaced token reused after
the 30 s grace. In the last case every token of that chain is revoked too.

---

## POST /api/auth/sign-outs

Revoke every token of this device's sign-in (FR-013).

```json
{ "refreshToken": "<43-char base64url>" }
```

**204 No Content**: always, including an unknown or already revoked token.

---

## GET /api/users/me

The signed-in account (FR-011). Header: `Authorization: Bearer <access JWT>`.

**200 OK**

```json
{
  "id": "0193f0b2-0000-7000-8000-000000000001",
  "email": "bo@example.com",
  "firstName": "Bo",
  "lastName": "Nguyen"
}
```

**401**: missing, expired (beyond Spring's clock-skew allowance), wrongly signed or wrong issuer.
Spring's default response, without the JSON error body.

**401** `ACCOUNT_NOT_FOUND`: the token is valid but its account no longer exists.

---

## Frontend routes (UI contract)

| Route | Shows | Access (enforced by `proxy.ts`) |
|---|---|---|
| `/` | "Hi {firstName}" and a "Sign out" button (a plain form posting to `/auth/sign-out`) | Signed in, else → `/sign-in` |
| `/sign-in` | Email form (001, 003) | Signed in → `/` |
| `/sign-in/code` | Code screen (003). After a correct code → `/` or `/sign-in/name` | Signed in → `/` |
| `/sign-in/name` | "Create your account for {email}", first and last name boxes, "Create account" | Signed in → `/`; no registration cookie or lookup refused → `/sign-in` |
| `/auth/sign-out` | Route handler, no page: `POST` from the sign-out form; revokes the device's chain, deletes the sign-in cookies, 303 to `/sign-in` (a full page load) | Not matched by the proxy |
| `/auth/renew?next=/` | Route handler, no page: drops `tg_access` and returns to `next`, or signs out on a second hit within 10 s | Not matched by the proxy |

"Signed in" means `tg_access` is present after the proxy's renewal attempt (research R14).

## Cookies

The three 003 cookies keep their settings (`HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`,
Max-Age from the response's expiry times).

| Cookie | Set by | Deleted by |
|---|---|---|
| `tg_access`, `tg_refresh` | code check (`SIGNED_IN`), account creation, proxy renewal | sign-out, refused renewal, `/auth/renew` (only `tg_access`, first hit) |
| `tg_registration` | code check (`REGISTRATION_REQUIRED`) | account creation, any sign-in, sign-out |
| `tg_renewing` (new) | `/auth/renew`, Max-Age 10 s | expiry |
