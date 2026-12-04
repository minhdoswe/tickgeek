# Data Model: Finish Registration and Land on the Main Page

Two new migrations (research R16). Both only add things, so the previous backend keeps working
during a deploy. All timestamps are `TIMESTAMPTZ`; emails are stored normalized, as in 001.

## blocked_name_words (new, V7)

| Column | Type | Rules |
|---|---|---|
| word | text | PK. CHECK: `word = lower(word)`, not empty, no space, hyphen, apostrophe (`'` or `’`) or period |
| created_at | timestamptz | NOT NULL DEFAULT now() |

The primary key makes each word unique and serves the `word = ANY(?)` lookup (research R10).
The team adds and removes rows by hand; a change applies to the next name submitted.

The migration inserts no words; the owner adds them after release, for example:

```sql
INSERT INTO blocked_name_words (word) VALUES ('admin') ON CONFLICT DO NOTHING;
```

Matching is by whole word, so a word that is also a real name or surname blocks that name too.

## refresh_tokens (changed, V8)

New columns on the 003 table:

| Column | Type | Rules |
|---|---|---|
| chain_id | uuid | NOT NULL DEFAULT `gen_random_uuid()`. All tokens from one sign-in on one device share it |
| replaced_at | timestamptz | NULL. Set when rotation replaces the token |

New index: `refresh_tokens_chain_id_idx (chain_id)`, used to revoke a chain.

Existing rows get their own `chain_id` from the default. The previous backend doesn't know the
column, so its inserts during a deploy also get one from the default. The new backend always
sets `chain_id` itself: a new UUID on sign-in, the old token's chain on rotation.

`expires_at` now means "7 days after this token was issued", not "7 days after sign-in",
because each rotation issues a new token (research R2).

### States of one token

```text
            issue (sign-in or rotation)
                    │
                    ▼
                  LIVE ──── rotation ────▶ REPLACED (replaced_at)
                    │                         │  reused < 30 s: accepted, a sibling is issued
                    │                         │  reused ≥ 30 s: theft alarm ─┐
                    │                         ▼                              │
                    └── sign-out / alarm ──▶ REVOKED (revoked_at) ◀──────────┘
                    (expires_at passes: refused, the row stays)
```

`REPLACED` and `REVOKED` aren't stored as a status column; they follow from `replaced_at` and
`revoked_at`. Sign-out and the theft alarm revoke every token in the chain with
`revoked_at IS NULL`.

## users (exists, 003)

No schema change. This feature creates rows for the first time:

| Column | Written as |
|---|---|
| id | UUIDv7 from Hibernate (as in 003) |
| email | the pending registration's normalized email |
| first_name, last_name | the cleaned names (research R9): NFC, whitespace runs shrunk to one space, ends trimmed |
| created_at | database default |

`users_email_key` (UNIQUE email) backs up the email lock (research R8).

## pending_registrations (exists, 003)

No schema change. This feature writes the `USED` state:

```text
ACTIVE ──account created, or account already exists (FR-010a)──▶ USED (used_at = now)
```

A refused name writes nothing, so the row stays `ACTIVE` (FR-007). A token is accepted only while
its row is `ACTIVE` and `expires_at > now`; anything else is `REGISTRATION_EXPIRED`.

## Not stored

- **Access token**: stateless JWT, as in 003. It is now also verified by the backend (research R6).
- **Browser cookies**: `tg_access`, `tg_refresh` and `tg_registration` as in 003, plus
  `tg_renewing`, a 10-second loop-guard marker set by `/auth/renew` (research R13).

## Configuration

| Key | Default | Rule |
|---|---|---|
| `tickgeek.auth.tokens.refresh-reuse-grace` | 30s | shorter than `access-ttl` (startup check) |
| `tickgeek.auth.registration.name-max-length` | 50 | at least 1 |
