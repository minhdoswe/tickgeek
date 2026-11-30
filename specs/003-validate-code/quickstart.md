# Quickstart: Validate the Code

How to prove the code check works end to end. The endpoint and the screens are in
[contracts/auth-api.md](contracts/auth-api.md); tables and state changes are in
[data-model.md](data-model.md).

## Prerequisites

The same as [001 quickstart](../001-request-code/quickstart.md), plus `TICKGEEK_JWT_SECRET`
(at least 32 bytes) for the backend. `compose.yaml` sets a dev-only value.

## 1. Automated checks

```bash
cd tickgeek_backend
./mvnw verify          # unit + integration tests, fails if line coverage < 80%

cd ../tickgeek_frontend
npm run lint && npm run build
```

Expected: everything passes, including the cases in [research.md](research.md) R15.

## 2. Run locally

```bash
docker compose up --build
docker compose logs -f backend     # the code email, with the code, is logged here
```

Open <http://localhost:3000/sign-in>.

## 3. Manual scenarios

To test a known account, insert one first:

```sql
INSERT INTO users (id, email, first_name, last_name)
VALUES ('0193f0b2-0000-7000-8000-000000000001', 'ana@example.com', 'Ana', 'Nguyen');
```

| # | Steps | Expected |
|---|---|---|
| 1 | Enter `ana@example.com`, press Continue (throttle the network in DevTools to see the wait) | Continue reads "Sending…" and cannot be pressed again, with no other message; after the request answers, `/sign-in/code` appears with "We sent a code to ana@example.com." |
| 2 | Fill 4 boxes, press Verify | "Enter the full 6-digit code."; no request in the backend log |
| 3 | Paste the 6-digit code from the log into box 1 | All six boxes fill |
| 4 | Press Verify (known account) | "You're signed in."; `tg_access` and `tg_refresh` cookies are set and marked HttpOnly (DevTools → Application); one new `refresh_tokens` row whose `token_hash` is not the cookie value; the code is `USED` |
| 5 | Sign in again from another browser | A second `refresh_tokens` row; the first is unchanged |
| 6 | Repeat 1 to 4 with `bo@example.com` (no account) | "Email verified."; a `tg_registration` cookie; one `ACTIVE` row in `pending_registrations`; no `users` row |
| 7 | Get and verify a second code for `bo@example.com` | The first `pending_registrations` row is `REPLACED`, the new one `ACTIVE` |
| 8 | Enter a wrong code 5 times | Tries 1 to 4: "That code is incorrect or has expired."; try 5: "Too many incorrect tries. Request a new code."; the code is `INVALIDATED`, and the right code is now refused |
| 9 | Request a code twice within 60 s | The second Continue stays on `/sign-in` and shows "Please wait N seconds…" |
| 10 | Open `/sign-in/code` in a new tab | Redirected to `/sign-in` |
| 11 | Reload `/sign-in/code` after scenario 1 | No second code request (no new code in the log) |
