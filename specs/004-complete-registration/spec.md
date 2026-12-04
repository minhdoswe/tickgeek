# Feature Specification: Email Code Sign-In: Finish Registration and Land on the Main Page

**Feature Branch**: `004-complete-registration`

**Created**: 2026-11-30

**Status**: Draft

**Input**: User description: "004 Now I want to fully finish the register login flow after user
validated the code. And they are already have accounts the system would redirect them to main
page. If user don't have account, the system would redirect them to enter name page. And after
they enter name, valid name, I would have some blacklist on name list. They would be redirected
to main page and start to use that normally."

This spec continues from [003-validate-code](../003-validate-code/spec.md). In 003, a correct
code either signs a known user in (access and refresh tokens) or gives a new email a registration
token, and the frontend stays on the code screen. This feature decides where the user goes
next. A known user goes to the main page. A new user goes to a name step, where a valid name
that is not blocked creates the account, signs the user in and takes them to the main page.
The user then stays signed in until the refresh token runs out or they sign out.
This replaces 003 FR-012 ("stay on the code screen").

## Clarifications

### Session 2026-11-30

- Q: How does the blocked list match a name? → A: By whole word, ignoring letter case. "admin"
  blocks "Admin" and "Admin Bo" but not "Badminton".
- Q: Does the user stay signed in after the 10-minute access token runs out? → A: Yes. The
  frontend renews it silently with the refresh token, so the user stays signed in up to 7 days.
  This feature also adds "Sign out".
- Q: What does the name step ask for? → A: First name and last name, both required, matching
  the account record from 003.
- Q: Where does the blocked list live? → A: In the database, so the team can change it without
  a redeploy. No admin screen is in scope.
- Q: If an account for the email already exists when the name is submitted, what happens? → A:
  The user is signed into the existing account and the typed name is ignored. The token still
  proves they own the email.
- Q: Should the blocked-list check ignore accents? → A: No. Only letter case is ignored, so
  "Ádmin" does not match "admin".
- Q: Which words does the blocked list start with? → A: None. The list ships empty and the owner
  adds the words in the database. (Changed during planning on 2026-11-30; the first answer was
  reserved words plus common English profanities.)
- Q: If "Sign out" can't reach the server, does the browser still sign out? → A: Yes. The
  browser always drops its tokens; revoking the refresh token on the server is best effort.
- Q: Are runs of spaces inside a name shrunk to one? → A: Yes. Spaces at the two ends are
  removed and each run of inner spaces becomes one space, before the name is checked and stored.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Known user lands on the main page (Priority: P1)

A user who already has an account enters the correct code. TickGeek signs them in as in 003 and
takes them straight to the main page, which greets them by name.

**Why this priority**: Returning organizers are most of the sign-ins, and today they are left on
the code screen with nowhere to go.

**Independent Test**: With an account for `ana@example.com` (first name "Ana") and a live code,
submit the correct code; confirm the browser ends on the main page, which shows "Ana".

**Acceptance Scenarios**:

1. **Given** an account exists for `ana@example.com` and its code is live, **When** the correct
   code is submitted, **Then** the user is taken to the main page, which shows their first name.
2. **Given** a signed-in user, **When** they open the sign-in screen or the code screen,
   **Then** they are taken to the main page.
3. **Given** a visitor who is not signed in, **When** they open the main page, **Then** they are
   taken to the sign-in screen.

---

### User Story 2 - New user is sent to the name step (Priority: P1)

A user with no account enters the correct code. TickGeek records the pending registration as in
003 and takes them to the name step. The name step shows the verified email and asks for a
first name and a last name.

**Why this priority**: A new organizer can't get past email verification without it.

**Independent Test**: With no account for `bo@example.com` and a live code, submit the correct
code; confirm the browser ends on the name step, which shows `bo@example.com` and two empty name
boxes.

**Acceptance Scenarios**:

1. **Given** no account exists for `bo@example.com` and its code is live, **When** the correct
   code is submitted, **Then** the user is taken to the name step, which shows
   "Create your account for bo@example.com", a first-name box, a last-name box and a "Create
   account" button.
2. **Given** a visitor without a valid registration token, **When** they open the name step,
   **Then** they are taken to the sign-in screen.
3. **Given** a user on the name step whose registration token has expired, **When** they submit
   a name, **Then** no account is created and they see "Your sign-up has expired. Sign in
   again." with a link to the sign-in screen.

---

### User Story 3 - A valid name creates the account and signs the user in (Priority: P1)

On the name step, the user enters a first and last name that pass the name rules and are not on
the blocked list. TickGeek creates the account for the verified email, uses up the registration
token, signs the user in and takes them to the main page.

**Why this priority**: This is the step that turns a verified email into an account.

**Independent Test**: From the name step for `bo@example.com`, submit "Bo" / "Nguyen"; confirm
one account exists for `bo@example.com` with that name, the registration token no longer works,
and the browser ends on the main page showing "Bo".

**Acceptance Scenarios**:

1. **Given** the name step with a valid registration token, **When** the user submits "Bo" and
   "Nguyen", **Then** an account is created for `bo@example.com` with first name "Bo" and last
   name "Nguyen", the user is signed in, and they are taken to the main page.
2. **Given** an account was just created with a registration token, **When** that token is
   submitted again, **Then** no second account is created and the user sees the expired
   message from User Story 2.
3. **Given** the user submits "  Bo  " / " Nguyen ", **When** the account is created, **Then**
   the stored names are "Bo" and "Nguyen" (spaces at the ends removed). "Mary   Ann" is
   stored as "Mary Ann".
4. **Given** the user has just created their account, **When** they sign in later with an email
   code, **Then** they go straight to the main page (User Story 1) and never see the name step
   again.

---

### User Story 4 - Invalid or blocked names are refused (Priority: P1)

If a name breaks the name rules or contains a blocked word, the account is not created. The user
stays on the name step, sees which box is wrong and why, and can try again with the token still
valid.

**Why this priority**: The owner wants offensive or reserved names kept out from the first
account onward.

**Independent Test**: Add "admin" to the blocked list. On the name step, submit "Admin Bo" /
"Nguyen"; confirm no account exists and the first-name box shows "Choose a different first
name." Then submit "Badminton" / "Nguyen" and confirm the account is created.

**Acceptance Scenarios**:

1. **Given** the name step, **When** the first-name box is empty (or only spaces), **Then** the
   user sees "Enter your first name." under it and no account is created. The last-name box
   works the same way, with "Enter your last name."
2. **Given** the name step, **When** a name is longer than 50 characters, **Then** the user sees
   "Use 50 characters or fewer." under that box.
3. **Given** the name step, **When** a name contains a digit or a symbol other than a space,
   hyphen, apostrophe or period (for example "B0b" or "Bo!"), **Then** the user sees "Use
   letters, spaces, hyphens, apostrophes and periods only." under that box.
4. **Given** "admin" is on the blocked list, **When** the user submits "ADMIN", "Admin Bo" or
   "Bo-Admin" as a first name, **Then** the user sees "Choose a different first name." and no
   account is created. The message does not say which word matched. A blocked last name gets
   "Choose a different last name."
5. **Given** "admin" is on the blocked list, **When** the user submits "Badminton" or "Ádmin",
   **Then** the name is accepted: in "Badminton" "admin" is only part of a word, and accents
   count as different letters.
6. **Given** a refused name, **When** the user corrects it and submits again before the token
   expires, **Then** the account is created normally.
7. **Given** the team adds a word to the blocked list, **When** a user next submits a name
   containing that word, **Then** it is refused, with no redeploy in between.

---

### User Story 5 - Stay signed in, and sign out (Priority: P2)

A signed-in user keeps using TickGeek after the 10-minute access token runs out. The frontend
renews it in the background with the refresh token, and the user notices nothing. A "Sign out"
action on the main page ends the session on that device.

**Why this priority**: Without it, every user is pushed back to the sign-in screen 10 minutes
after signing in. It comes after the P1 stories because those must work first.

**Independent Test**: Sign in, wait past the access token's lifetime (or shorten it in test
settings), reload the main page; confirm it still shows the user's name without asking for a
code. Press "Sign out"; confirm the sign-in screen appears and the main page now redirects to it.

**Acceptance Scenarios**:

1. **Given** a signed-in user whose access token has expired and whose refresh token is valid,
   **When** they open or reload the main page, **Then** the page shows normally and the user is
   not asked to sign in.
2. **Given** a user whose refresh token has expired or been revoked, **When** they open the main
   page, **Then** they are taken to the sign-in screen.
3. **Given** a signed-in user on the main page, **When** they press "Sign out", **Then** that
   device's refresh token stops working, the browser no longer holds any sign-in tokens, and
   the user is taken to the sign-in screen.
4. **Given** a user signed in on two devices, **When** they sign out on one, **Then** the other
   stays signed in (003 FR-008b).

---

### Edge Cases

- **Registration token expires while the user is typing**: the submit is refused with the
  expired message and the user signs in again to get a new code.
- **Two submits of the name step at once** (double click, two tabs): only one account is
  created; the other submit gets the expired message.
- **Newer code verified for the same email in another tab**: per 003 FR-010 the older
  registration token stops working; submitting from the older tab gets the expired message.
- **An account for the email appears between code check and name submit** (for example the
  same person finished sign-up in another browser): no second account is created and the
  existing account's name is not changed. If the registration token is still valid, the user is
  signed into the existing account and taken to the main page; the typed name is ignored.
- **Accented or non-Latin names** ("Đặng", "José", "李"): accepted. Any letter in any language
  counts as a letter.
- **Word boundaries for the blocked list**: words are separated by spaces, hyphens, apostrophes
  and periods, so "Bo-Admin" and "O'Admin" contain the word "admin".
- **Blocked list changes after an account exists**: existing accounts keep their names; the list
  applies only when a name is submitted.
- **Two tabs renew the access token at the same moment**: both send the same refresh token; the
  grace time (FR-012a) lets both succeed, so the user stays signed in in both tabs.
- **Sign out while the server is unreachable**: the browser still drops its tokens and shows the
  sign-in screen. The refresh token then stays valid on the server until it expires.
- **Server slow to answer**: as in 003, the "Create account" button shows a loading state and
  can't be pressed twice; no other notice is shown.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: After a correct code for a known account (003 FR-008), the frontend MUST take the
  user to the main page.
- **FR-002**: After a correct code for an email with no account (003 FR-009), the frontend MUST
  take the user to the name step.
- **FR-003**: The name step MUST show the verified email, a first-name box, a last-name box and
  a "Create account" button. It MUST be reachable only with a valid, unexpired registration
  token; otherwise the user MUST be taken to the sign-in screen.
- **FR-004**: Before creating an account, the system MUST trim spaces from both ends of each
  name, shrink each run of inner spaces to one space, and then check it: not empty, at most 50
  characters, and made only of letters (any language), spaces, hyphens, apostrophes and
  periods, with at least one letter. Both the straight (') and the typographic (’) apostrophe
  count as apostrophes and are stored as typed. Both first and last name are required. The
  length limit MUST be configurable. The
  cleaned-up name is what gets checked against the blocked list and stored.
- **FR-005**: The system MUST refuse a name if any of its words equals an entry on the blocked
  list, ignoring letter case only. Accents count, so "Ádmin" does not equal "admin". Words are
  separated by spaces, hyphens, apostrophes (either kind) and periods.
  An entry that appears only inside a longer word MUST NOT cause a refusal.
- **FR-006**: The blocked list MUST be stored in the database, so the team can add or remove
  entries without a redeploy, and a change MUST apply to the next name submitted. It MUST apply
  to both first and last name. Each entry is a single word.
- **FR-007**: A refused name MUST NOT create an account or use up the registration token. The
  refusal MUST be shown under the box it concerns, and a blocked name MUST NOT reveal which
  blocked word it matched.
- **FR-008**: The name rules and the blocked list MUST be enforced by the server. The frontend
  MAY check the simple rules (empty, length) early, but MUST use the same messages.
- **FR-009**: When both names pass, the system MUST, in one step: create the account with the
  verified email and the trimmed names, mark the registration token used, and sign the user in
  the same way as 003 FR-008 to FR-008b (an access token and a new refresh token).
- **FR-010**: A registration token MUST create at most one account, even when submitted twice at
  the same moment. A used, replaced or expired token MUST be refused with "Your sign-up has
  expired. Sign in again."
- **FR-010a**: If the token is valid but an account already exists for its email, the system
  MUST mark the token used, sign the user into the existing account (as in FR-009) and take
  them to the main page, whatever name was typed. It MUST NOT create an account or change the
  existing account's name.
- **FR-011**: The main page MUST be shown only to signed-in users and MUST show the user's first
  name and a "Sign out" action. Visitors who are not signed in MUST be taken to the sign-in
  screen. Signed-in users who open the sign-in screen, the code screen or the name step MUST be
  taken to the main page.
- **FR-012**: When the access token has expired or is refused and the refresh token is valid,
  the system MUST give the user a new access token and a new refresh token without any action
  from them. The new refresh token MUST be valid for the configured refresh lifetime (default 7
  days) from the moment of renewal, and the old one MUST stop working. When renewal is refused,
  the browser MUST drop its sign-in tokens and the user MUST be taken to the sign-in screen.
- **FR-012a**: A refresh token replaced less than a configurable grace time ago (default 30
  seconds) MUST still be accepted, so two tabs renewing at once both stay signed in. A replaced
  token used after the grace time MUST be treated as stolen: every refresh token of that
  device's sign-in MUST be revoked and the request refused.
- **FR-013**: "Sign out" MUST revoke every refresh token of the current device's sign-in (other
  devices stay signed in), remove all sign-in tokens from the browser and take the user to the
  sign-in screen. If the revoke fails
  because the server can't be reached, the browser MUST still remove its tokens and show the
  sign-in screen.
- **FR-014**: After the account is created, the registration token MUST be removed from the
  browser, and the browser MUST hold only the signed-in tokens (as 003 does for a known user).
- **FR-015**: Screens and messages MUST be in English (001 FR-024).

### Key Entities

- **Account** (exists in 003, created here for the first time): a TickGeek organizer with a
  normalized email, first name, last name and created time. One account per email.
- **Pending registration** (exists in 003): this feature checks it and moves it to used.
- **Blocked word** (new, stored): one word that may not appear as a word in a first or last
  name. Compared without regard to letter case (accents count); each word is listed once.
- **Refresh token** (exists in 003): one more is issued when the account is created. Each
  renewal replaces it with a new one. All refresh tokens that come from one sign-in belong to
  that device's sign-in; signing out or a detected reuse revokes them together.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: A returning user reaches the main page within 2 seconds of pressing "Verify" with
  the correct code.
- **SC-002**: A new user can go from the correct code to the main page in under 1 minute,
  including typing their name.
- **SC-003**: 100% of submitted names containing a blocked word are refused, whatever their
  letter case, and names that contain a blocked word only inside a longer word are accepted.
- **SC-004**: No account is ever created without a verified email, and no email ever has more
  than one account, including under double submits.
- **SC-005**: A refused name never uses up the registration token: the user can correct it and
  succeed without signing in again while the token is valid.
- **SC-006**: Visitors who are not signed in never see the main page.
- **SC-007**: A user who used TickGeek on a device within the last 7 days and did not sign out
  is never asked to sign in again on that device.
- **SC-008**: After "Sign out", every refresh token of that device's sign-in is refused 100% of
  the time.
- **SC-009**: A refresh token reused after its grace time is refused 100% of the time, and the
  device's other refresh tokens stop working with it.

## Assumptions

- The main page is a minimal signed-in home that greets the user by first name and offers
  "Sign out". The ticket features that will live there come in later features.
- There is no admin screen for the blocked list in this feature. The team changes it directly
  in the database. The list ships empty; the owner adds the words after release. Until then no
  name is refused for being blocked.
- The name limit of 50 characters per box is a default and is configurable.
- Editing the name after the account exists is out of scope.
- "Sign out everywhere" is out of scope; sign-out affects only the current device.
- Renewal replaces the refresh token, and its 7 days count from the last renewal (decided in
  the plan, 2026-11-30). An active user is therefore never signed out; there is no maximum
  session length in this feature.
- The registration token lifetime (30 minutes), access token lifetime (10 minutes) and refresh
  token lifetime (7 days) come from 003 and are unchanged.
- Depends on 003: the code check, the registration token, the pending registration and the
  sign-in tokens.
