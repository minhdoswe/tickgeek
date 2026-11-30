# Feature Specification: Email Code Sign-In: Validate the Code

**Feature Branch**: `003-validate-code`

**Created**: 2026-11-28

**Status**: Draft

**Input**: User description: "make the 003 : validate code. after user click sent code, they
system would redirect their to validate code screen, having : 6 digit input ( it does not wait
for the code to be sent to be redirect), it just redirect immediately. 6 square, 6 digit. if they
do not fill enough 6 square, the system will tell to fully enter 6 digit code. after they click
validate, the system would process that request. if they are already register, the system return
jwt and create user. if they are not register yet, the system return the registration token and
insert a row in pending resigtration table. that is, the frontend still end at validate code, do
not redirect yet, i would implement it latter"

This spec picks up where [001-request-code](../001-request-code/spec.md) and
[002-sending-code](../002-sending-code/spec.md) stop: a code exists for an email and its email
is on the way. This feature adds the screen where the user types the code, and the check that
decides whether the code signs the user in or starts a registration. What happens after the
check (moving to a dashboard, the name step for new users) is a later feature.

## Clarifications

### Session 2026-11-28

- Q: Should the redirect wait for the code request's answer? → A: No. The user goes to the code
  screen as soon as they continue, before the code request has answered. A refusal of the code
  request is shown on the code screen. *(Replaced on 2026-11-30, see below.)*
- Q: What does "create user" mean for a known user? → A: It was a typo. A known user gets an
  access token and a refresh token; nothing is created at sign-in.
- Q: How long is a registration token valid by default? → A: 30 minutes, configurable.
- Q: Should the code screen offer "Send a new code"? → A: No. This feature covers only
  validating the code; resending is out of scope.
- Q: How do the access and refresh tokens work? → A: The access token is stateless and valid for
  10 minutes. The refresh token is stored as a SHA-256 hash, can be revoked and is valid for 7
  days (set in `application.yml`). Each sign-in adds its own refresh token (per device); other
  devices stay signed in.

### Session 2026-11-30

- Q: Should the redirect wait for the code request's answer? → A: Yes. The sign-in screen sends
  the code request and waits. It goes to the code screen only when the request is accepted; a
  refusal is shown on the sign-in screen. The code screen sends no request.
- Q: What does the user see while a request runs slowly? → A: Only a loading state on the
  button. The "waking up the server" notice is removed from the sign-in and code screens.
- Q: What does the code screen say about the sent code? → A: "We sent a code to <email>.",
  without the code's lifetime.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Go to the code screen once the code request is accepted (Priority: P1)

After the user enters their email and continues, TickGeek sends the code request and keeps the
user on the sign-in screen, with a loading state on the Continue button, until the request
answers. If the request is accepted, TickGeek takes the user to the code screen, which names the
email and shows six single-digit boxes and a "Verify" button. If it is refused, the user stays on
the sign-in screen and sees why. The email does not have to be delivered before the redirect.

**Why this priority**: The user needs somewhere to type the code; every other story starts here.

**Independent Test**: Slow down the code request for `ana@example.com`; confirm the Continue
button shows a loading state and the sign-in screen stays until the request answers, then the
code screen appears, names `ana@example.com` and shows six empty boxes.

**Acceptance Scenarios**:

1. **Given** the sign-in screen, **When** the user enters `ana@example.com` and continues,
   **Then** the Continue button shows a loading state and cannot be pressed again until the
   code request answers. No other message is shown while it waits.
2. **Given** the code request for `ana@example.com` is accepted, **When** the answer arrives,
   **Then** the user is taken to the code screen, which shows "We sent a code to
   ana@example.com." and a link back to the sign-in screen.
3. **Given** the code request is refused (cooldown, limits or a bad email from 001), **When** the
   answer arrives, **Then** the user stays on the sign-in screen and sees the refusal message
   from 001; no redirect happens.
4. **Given** the sign-in screen, **When** the email box is empty or plainly not an email, **Then**
   the user stays on the sign-in screen and sees the existing message from 001; no redirect
   happens.
5. **Given** someone opens the code screen directly without having asked for a code in this
   browser, **When** the screen loads, **Then** they are sent back to the sign-in screen.

---

### User Story 2 - Enter the 6-digit code (Priority: P1)

The user types the code into six boxes, one digit per box. Typing a digit moves to the next box,
deleting moves back, and pasting a 6-digit code fills all six. If the user presses "Verify"
before all six boxes hold a digit, the screen tells them to enter the full code and sends
nothing.

**Why this priority**: Every user who signs in types or pastes the code here, so the input
has to be quick and forgiving.

**Independent Test**: On the code screen, fill only four boxes and press "Verify"; confirm the
message "Enter the full 6-digit code." appears and no check is made. Paste `123456`; confirm all
six boxes fill.

**Acceptance Scenarios**:

1. **Given** the code screen with 4 of 6 boxes filled, **When** the user presses "Verify",
   **Then** they see "Enter the full 6-digit code." and no check is sent.
2. **Given** an empty code screen, **When** the user pastes `123456` into any box, **Then** each
   box holds one digit in order and focus is on the last box.
3. **Given** a box, **When** the user types a letter or symbol, **Then** the box stays as it was.
4. **Given** a box with a digit, **When** the user types another digit, **Then** focus moves to
   the next box; **when** the user deletes in an empty box, **then** focus moves to the previous
   box.

---

### User Story 3 - Known user: the code signs them in (Priority: P1)

A user who already has a TickGeek account enters the correct code. The code is used up and the
system gives back an access token and a refresh token for that account. Nothing is created or
changed on the account. The frontend stays on the code screen and shows that the user is signed
in; moving to another page comes in a later feature.

**Why this priority**: Signing in returning organizers is the main reason the code exists.

**Independent Test**: With an account for `ana@example.com` and a live code, submit the correct
code; confirm an access token and a refresh token for that account are returned, the code is
marked used, the account is unchanged, and the screen shows a signed-in message without leaving
the page.

**Acceptance Scenarios**:

1. **Given** an account exists for `ana@example.com` and its code is live, **When** the correct
   code is submitted, **Then** an access token and a refresh token for that account are returned,
   the code becomes used, and the screen shows "You're signed in." without navigating away.
2. **Given** a code was already used, **When** it is submitted again, **Then** it is refused with
   the "incorrect or expired" message (User Story 5).

---

### User Story 4 - New user: the code grants a registration permit (Priority: P1)

A user with no account enters the correct code. The code is used up, the system records a
pending registration for that email and gives back a registration token. No account is created
yet. The frontend stays on the code screen and shows that the email is verified; the name step
that uses the token comes in a later feature.

**Why this priority**: New organizers can't join without it, and it proves they own the email
before any account exists.

**Independent Test**: With no account for `bo@example.com` and a live code, submit the correct
code; confirm a registration token is returned, one pending registration exists for
`bo@example.com`, no account exists, and the screen shows a verified message.

**Acceptance Scenarios**:

1. **Given** no account exists for `bo@example.com` and its code is live, **When** the correct
   code is submitted, **Then** a registration token is returned with its expiry time, one
   pending registration is recorded for `bo@example.com`, no account is created, and the screen
   shows "Email verified." without navigating away.
2. **Given** a pending registration already exists for `bo@example.com`, **When** the user
   verifies a new code for the same email, **Then** the earlier registration token stops
   working and only the new one is valid.

---

### User Story 5 - Wrong, expired or exhausted codes (Priority: P1)

A wrong code is refused with a message that lets the user try again. After 5 wrong tries the
code stops working and the user must request a new one. An expired or used code is refused the
same way as a wrong one, so the message doesn't reveal why the code failed.

**Why this priority**: A 6-digit code has only a million possible values. Without a try limit,
someone could keep guessing until they sign in as another user.

**Independent Test**: Submit 5 wrong codes for a live code, then the correct one; confirm the
first 4 say the code is incorrect, the 5th says to request a new code, and the correct code is
refused afterwards.

**Acceptance Scenarios**:

1. **Given** a live code, **When** a wrong code is submitted, **Then** the user sees "That code
   is incorrect or has expired." and the boxes are cleared for another try.
2. **Given** 4 wrong tries on a live code, **When** a 5th wrong code is submitted, **Then** the
   code stops working and the user sees "Too many incorrect tries. Request a new code."
3. **Given** a code past its 10-minute lifetime, **When** it is submitted, **Then** it is
   refused with "That code is incorrect or has expired."
4. **Given** a code was replaced by a newer request, **When** the old code is submitted,
   **Then** it is refused with "That code is incorrect or has expired."

---

### Edge Cases

- **Code submitted before its email was accepted by the provider**: the code is not live yet
  (002 SC-003); it is refused as incorrect and counts as a wrong try.
- **Two correct submits of the same code at once** (double click, two tabs): only one succeeds;
  the other is refused as incorrect or expired.
- **Email entered with different case or spaces** on the earlier step: the check uses the
  normalized email from 001.
- **Account created by someone else between code request and check**: the outcome follows
  whether an account exists at the moment of the check.
- **Server slow to answer** (for example while it wakes up): the sign-in and code screens show
  only the loading state on their button, which cannot be pressed twice. No other notice is
  shown, however long the request takes.
- **Code request refused by the cooldown while an earlier code is still live**: the user stays
  on the sign-in screen. Once the wait is over, a new request replaces the earlier code (001).
- **Refusals before a correct code**: wrong, expired, used, replaced and not-yet-live codes give
  the same message for known and unknown emails, so they reveal nothing about whether an
  account exists (001 FR-004).

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: When the user continues with an email that passes the sign-in screen's own check,
  the sign-in screen MUST send the code request and wait for its answer, with the Continue
  button in a loading state that cannot be pressed again. It MUST NOT wait for the code email to
  be delivered.
- **FR-001a**: When the code request is accepted, the frontend MUST take the user to the code
  screen. When it is refused, the frontend MUST keep the user on the sign-in screen and show
  001's refusal message.
- **FR-001b**: The code screen MUST NOT send a code request, including on reload.
- **FR-001c**: While a code request or a code check is running, the screen MUST show only the
  loading state on its button and no other notice.
- **FR-002**: The code screen MUST show the email the code was sent to, six boxes that each take
  one digit, and a "Verify" button.
- **FR-003**: The boxes MUST accept only digits, move focus forward after a digit and back on
  delete in an empty box, and fill all six boxes when a 6-digit code is pasted.
- **FR-004**: If fewer than six digits are entered when "Verify" is pressed, the screen MUST
  show "Enter the full 6-digit code." and MUST NOT send a check.
- **FR-005**: The system MUST check a submitted code against the email's one live code. A code
  that is wrong, expired, used, replaced or not yet live MUST be refused with the same message.
- **FR-006**: Each wrong code MUST count as a try against the live code. On the 5th wrong try
  the code MUST stop working and the user MUST be told to request a new code. The limit MUST be
  configurable.
- **FR-007**: A correct code MUST be marked used and MUST NOT work again, even when the same
  code is submitted twice at the same moment.
- **FR-008**: When the code is correct and an account exists for the email, the system MUST
  return an access token and a refresh token for that account and MUST NOT create or change
  the account.
- **FR-008a**: The access token MUST be checkable without a server-side lookup and MUST expire
  after a configurable time (default 10 minutes).
- **FR-008b**: Each successful sign-in MUST record a new refresh token for that account, leaving
  the account's other refresh tokens valid. A refresh token MUST expire after a configurable time
  (default 7 days), MUST be revocable on its own, and MUST be stored only as a one-way hash.
- **FR-009**: When the code is correct and no account exists for the email, the system MUST
  record a pending registration for the email, return a registration token with its expiry
  time, and MUST NOT create an account.
- **FR-010**: Each email MUST have at most one valid pending registration. A new one MUST make
  earlier ones for that email stop working.
- **FR-011**: A registration token MUST expire after a configurable time (default 30 minutes)
  and MUST be stored only in a form that cannot be turned back into the token.
- **FR-012**: After a successful check, the frontend MUST stay on the code screen and show
  "You're signed in." (known account) or "Email verified." (new email). It MUST NOT navigate
  elsewhere in this feature.
- **FR-013**: Refusal messages MUST say what to do next and MUST be the same for known and
  unknown emails (001 FR-004, FR-015). Screens and messages MUST be in English (001 FR-024).

### Key Entities

- **Verification code** (exists in 001): this feature reads it, counts wrong tries on it, and
  moves it to used or invalidated.
- **Account** (new): a TickGeek organizer, identified by a normalized email. This feature only
  looks accounts up; it does not create them.
- **Pending registration** (new): permission for one verified email to create an account.
  Attributes: email, registration token (stored only in irreversible form), created time, expiry,
  whether it was used or replaced.
- **Access token** (not stored): stateless proof that a known account signed in, valid for 10
  minutes, returned to the frontend.
- **Refresh token** (new, stored): one per sign-in (device), used later to get a new access
  token. Attributes: account, token hash, created time, expiry (7 days), revoked time.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: The code screen appears within 1 second of the code request being accepted,
  whether or not the email has been delivered.
- **SC-002**: No code is ever accepted after 5 wrong tries, after its 10-minute lifetime, or a
  second time.
- **SC-003**: An incomplete code never reaches the check: 100% of submits with fewer than six
  digits are stopped on the screen.
- **SC-004**: No account is created by this feature; every correct code for an unknown email
  leaves exactly one valid pending registration.
- **SC-005**: Refusals for known and unknown emails cannot be told apart by message, outcome or
  response time.
- **SC-006**: 95% of users who paste or type the correct code get their result on the first
  "Verify" press.

## Assumptions

- The user asked for the access token to be a JWT. Token formats and the signing method are
  settled in the plan.
- Token lifetimes are configured in `application.yml` alongside the existing `tickgeek.auth`
  settings.
- After a correct code the frontend keeps the returned tokens in cookies that page scripts
  cannot read (decided during planning, 2026-11-28). Using them (the name step, landing on a
  dashboard, signing out, refreshing the access token) is out of scope; a later feature adds
  that.
- The sent message from 001 ("We sent a 6-digit code to …") moves from the sign-in screen to
  the code screen.
- Out of scope: a "resend code" or "change email" action on the code screen. This feature covers
  only validating the code. The user can go back to the sign-in screen to ask again under 001's
  limits.
- The try limit (5) matches the existing per-code try counter in 001's data model.
- No accounts exist until the registration feature is built, so the known-user path is tested
  with accounts set up by the tests.
- Depends on 001 (code and its normalized email) and 002 (a code becomes live only when its email
  was accepted).
