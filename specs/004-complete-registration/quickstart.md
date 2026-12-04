# Quickstart: Finish Registration and Land on the Main Page

How to prove the feature works end to end. Endpoints, routes and cookies are in
[contracts/auth-api.md](contracts/auth-api.md); tables and states are in
[data-model.md](data-model.md).

## Prerequisites

The same as [003 quickstart](../003-validate-code/quickstart.md). No new environment variables.

## 1. Automated checks

```bash
cd tickgeek_backend
./mvnw verify          # unit + integration tests, fails if line coverage < 80%

cd ../tickgeek_frontend
npm run lint && npm run build
```

Expected: everything passes, including the cases in [research.md](research.md) R17.

## 2. Run locally

```bash
docker compose up --build
docker compose logs -f backend     # the code email, with the code, is logged here
```

To watch the tables:

```bash
docker compose exec postgres psql -U tickgeek -d tickgeek
```

To test renewal without waiting 10 minutes, give the backend a short access token. Add
`TICKGEEK_AUTH_TOKENS_ACCESSTTL: 1m` under `backend.environment` in a local, uncommitted
`compose.override.yaml` (environment variables win over `application-local.yaml`). The 30 s grace
must stay shorter than this.

## 3. Manual scenarios

### New user (User Stories 2–3)

1. Open <http://localhost:3000/>. Expected: redirected to `/sign-in`.
2. Sign in with `bo@example.com` and enter the logged code. Expected: `/sign-in/name` shows
   "Create your account for bo@example.com".
3. Submit "  Bo  " / "Nguyen". Expected: `/` shows "Hi Bo".
   `SELECT first_name, last_name FROM users WHERE email = 'bo@example.com'` gives `Bo`, `Nguyen`;
   the pending registration is `USED`.
4. Sign out, sign in again with `bo@example.com`. Expected: straight to `/`, no name step.

### Refused names (User Story 4)

The blocked list ships empty, so add a word first:

```sql
INSERT INTO blocked_name_words (word) VALUES ('admin');
```

On the name step:

| First name | Last name | Expected under the box |
|---|---|---|
| (empty) | Nguyen | first: "Enter your first name." |
| Admin Bo | Nguyen | first: "Choose a different first name." |
| Bo-ADMIN | Nguyen | first: "Choose a different first name." |
| Badminton | Nguyen | accepted |
| Ádmin | Nguyen | accepted |
| B0b | Nguyen | first: "Use letters, spaces, hyphens, apostrophes and periods only." |
| 51 × "a" | Nguyen | first: "Use 50 characters or fewer." |
| Mary   Ann | Nguyen | accepted, stored as "Mary Ann" |

After any refusal, a valid name still creates the account (the token wasn't used up).

### Blocked list change without redeploy (US4 scenario 7)

```sql
INSERT INTO blocked_name_words (word) VALUES ('zork');
```

Submit "Zork" as a first name. Expected: refused, with no restart.

### Expired or replaced sign-up (US2 scenario 3, edge cases)

- Open the name step in two tabs, create the account in tab 1, submit in tab 2. Expected: tab 2
  shows "Your sign-up has expired. Sign in again."
- With a valid registration cookie, insert an account for the same email, then submit a name.
  Expected: signed into that account, `/` shows the existing first name (FR-010a).

### Staying signed in (User Story 5)

With the 1-minute access token:

1. Sign in, wait over a minute, reload `/`. Expected: still "Hi Bo"; in `refresh_tokens`, the old
   row has `replaced_at` set and a new row with the same `chain_id` exists.
2. Open `/` in two tabs, wait over a minute, reload both at once. Expected: both stay signed in.
3. Theft alarm: copy the `tg_refresh` cookie value from devtools, wait for one renewal, wait 30 s
   more, then call:
   ```bash
   curl -s -X POST http://localhost:8080/api/auth/token-refreshes \
     -H "Content-Type: application/json" \
     -d '{"refreshToken":"<old value>"}'
   ```
   Expected: 401 `REFRESH_REJECTED`, every row of that chain now has `revoked_at`, and the next
   reload of `/` after the access token expires goes to `/sign-in`.

### Sign out (US5 scenarios 3–4)

1. Sign in on two browsers (for example Chrome and Firefox). Press "Sign out" in one. Expected:
   `/sign-in`; that chain's rows have `revoked_at`; the other browser stays signed in.
2. Stop the backend, press "Sign out". Expected: still `/sign-in`, and `/` now redirects there.

### Route guards (FR-003, FR-011)

| Situation | Open | Expected |
|---|---|---|
| Signed in | `/sign-in`, `/sign-in/code`, `/sign-in/name` | redirected to `/` |
| Not signed in, no registration cookie | `/sign-in/name` | redirected to `/sign-in` |
| Not signed in | `/` | redirected to `/sign-in` |

### Token refused during a page render (research R13)

Change `TICKGEEK_JWT_SECRET` and restart only the backend, then reload `/`. Expected: one quick
redirect through `/auth/renew`, then either "Hi Bo" (renewal issued a token with the new secret)
or `/sign-in`, never a redirect loop.
