# registration Specification

## Purpose
How a verified email with no account becomes an account: the registration permit from the code
check, the name step, the name rules and blocked list, and account creation.

## Requirements

### Requirement: A correct code for a new email grants a registration permit
When the code is correct and no account exists for the email, the system SHALL record a pending
registration, return a registration token with its expiry time and MUST NOT create an account. The
frontend SHALL then take the user to the name step.

Source: 003 FR-009, 003 US4, 003 SC-004, 004 FR-002, 004 US2 (003 FR-012 replaced by 004 FR-002)

#### Scenario: New email
- **GIVEN** no account exists for "bo@example.com" and its code is live
- **WHEN** the correct code is submitted
- **THEN** a registration token is returned with its expiry, one pending registration exists for "bo@example.com", no account is created, and the user is taken to the name step

#### Scenario: One valid permit and no account
- **WHEN** a correct code is checked for an unknown email
- **THEN** exactly one valid pending registration exists for it and no account has been created

### Requirement: One valid registration per email
Each email SHALL have at most one valid pending registration, and a new one MUST make earlier ones
stop working. A registration token SHALL expire after a configurable time (default 30 minutes) and
MUST be stored only in a form that can't be turned back into the token.

Source: 003 FR-010, 003 FR-011, 003 US4, 004 Edge Cases

#### Scenario: Newer code verified
- **GIVEN** a pending registration exists for "bo@example.com"
- **WHEN** the user verifies a new code for the same email
- **THEN** the earlier registration token stops working and only the new one is valid

#### Scenario: Older tab submits
- **GIVEN** a newer code was verified for the same email in another tab
- **WHEN** the older tab submits a name
- **THEN** it gets "Your sign-up has expired. Sign in again."

### Requirement: The name step
The name step SHALL show "Create your account for {email}", a first-name box, a last-name box and a
"Create account" button. It SHALL be reachable only with a valid, unexpired registration token;
otherwise the user is taken to the sign-in screen.

Source: 004 FR-003, 004 US2, 004 Edge Cases

#### Scenario: Name step content
- **GIVEN** a valid registration token for "bo@example.com"
- **WHEN** the user opens the name step
- **THEN** it shows "Create your account for bo@example.com", two empty name boxes and a "Create account" button

#### Scenario: No valid token
- **WHEN** a visitor without a valid registration token opens the name step
- **THEN** they are taken to the sign-in screen

#### Scenario: Slow server
- **GIVEN** the server is slow to answer
- **WHEN** the user presses "Create account"
- **THEN** the button shows a loading state and can't be pressed twice, and no other notice is shown

### Requirement: Name rules
Before creating an account, the system SHALL trim spaces from both ends of each name and shrink each
inner run of spaces to one. Both names are required, at most 50 characters (configurable), and made
only of letters in any language, spaces, hyphens, apostrophes (' or ’, stored as typed) and
periods, with at least one letter. The cleaned name is what gets checked and stored.

Source: 004 FR-004, 004 US3, 004 US4, 004 Edge Cases

#### Scenario: Spaces cleaned up
- **WHEN** the user submits "  Bo  " and " Nguyen "
- **THEN** the stored names are "Bo" and "Nguyen", and "Mary   Ann" would be stored as "Mary Ann"

#### Scenario: Empty name
- **WHEN** the first-name box is empty or holds only spaces
- **THEN** the user sees "Enter your first name." under it and no account is created, and an empty last name gets "Enter your last name."

#### Scenario: Name too long
- **WHEN** a name is longer than 50 characters
- **THEN** the user sees "Use 50 characters or fewer." under that box

#### Scenario: Digits and symbols
- **WHEN** a name contains a digit or a symbol other than a space, hyphen, apostrophe or period, such as "B0b" or "Bo!"
- **THEN** the user sees "Use letters, spaces, hyphens, apostrophes and periods only." under that box

#### Scenario: Names in any language
- **WHEN** the user submits "Đặng", "José", "李", "O'Brien" or "O’Brien"
- **THEN** the name is accepted

### Requirement: Blocked words
The system SHALL refuse a name if any of its words equals an entry on the blocked list, ignoring
letter case only; accents count. Words are separated by spaces, hyphens, apostrophes (either kind)
and periods, and an entry found only inside a longer word MUST NOT cause a refusal. The refusal
MUST NOT reveal which word matched.

Source: 004 FR-005, 004 US4, 004 SC-003, 004 Edge Cases

#### Scenario: Blocked first name
- **GIVEN** "admin" is on the blocked list
- **WHEN** the user submits "ADMIN", "Admin Bo" or "Bo-Admin" as a first name
- **THEN** they see "Choose a different first name." and no account is created

#### Scenario: Blocked last name
- **GIVEN** "admin" is on the blocked list
- **WHEN** the user submits "Admin" as a last name
- **THEN** they see "Choose a different last name."

#### Scenario: Inside a longer word, or accented
- **GIVEN** "admin" is on the blocked list
- **WHEN** the user submits "Badminton" or "Ádmin"
- **THEN** the name is accepted

#### Scenario: Every blocked name is caught
- **WHEN** names containing a blocked word are submitted in any letter case
- **THEN** 100% of them are refused, and names that contain the word only inside a longer word are accepted

### Requirement: The blocked list lives in the database
The blocked list SHALL be stored in the database, so the team can add or remove entries without a
redeploy, and a change MUST apply to the next name submitted. It applies to both first and last
name, each entry is one lowercase word, and the list ships empty.

Source: 004 FR-006, 004 US4, 004 Edge Cases

#### Scenario: Word added while running
- **GIVEN** the team adds "zork" to the blocked list
- **WHEN** a user next submits "Zork" as a name
- **THEN** it is refused, with no redeploy in between

#### Scenario: Existing accounts keep their names
- **GIVEN** an account named "Zork" existed before "zork" was added
- **WHEN** the list changes
- **THEN** the account keeps its name, because the list applies only when a name is submitted

### Requirement: A refused name keeps the token usable
A refused name MUST NOT create an account or use up the registration token, and the refusal SHALL
appear under the box it concerns. The server SHALL enforce the name rules and the blocked list; the
frontend MAY check the empty and length rules first, using the same messages.

Source: 004 FR-007, 004 FR-008, 004 US4, 004 SC-005

#### Scenario: Correct and submit again
- **GIVEN** a refused name
- **WHEN** the user corrects it and submits again before the token expires
- **THEN** the account is created normally

#### Scenario: A refusal never uses up the token
- **WHEN** a name is refused
- **THEN** the user can correct it and succeed without signing in again while the token is valid

### Requirement: A valid name creates the account and signs in
When both names pass, the system SHALL in one step create the account with the verified email and
the cleaned names, mark the registration token used, and sign the user in with an access token and
a new refresh token. The browser then drops the registration token, keeps only the sign-in tokens
and goes to the main page.

Source: 004 FR-009, 004 FR-014, 004 US3, 004 SC-002

#### Scenario: Account created
- **GIVEN** the name step with a valid registration token for "bo@example.com"
- **WHEN** the user submits "Bo" and "Nguyen"
- **THEN** an account is created with first name "Bo" and last name "Nguyen", and the user is signed in and taken to the main page

#### Scenario: Next sign-in
- **GIVEN** the user has just created their account
- **WHEN** they sign in later with an email code
- **THEN** they go straight to the main page and never see the name step again

#### Scenario: Quick sign-up
- **WHEN** a new user goes from the correct code to the main page, typing their name on the way
- **THEN** it takes under 1 minute

### Requirement: One account per registration token
A registration token SHALL create at most one account, even when submitted twice at once, and no
email SHALL have more than one account. A used, replaced or expired token MUST be refused with "Your
sign-up has expired. Sign in again." If the token is valid but an account already exists for its
email, the user SHALL be signed into it, the token marked used and the typed name ignored.

Source: 004 FR-010, 004 FR-010a, 004 US2, 004 US3, 004 SC-004, 004 Edge Cases

#### Scenario: Token submitted again
- **GIVEN** an account was just created with a registration token
- **WHEN** that token is submitted again
- **THEN** no second account is created and the user sees "Your sign-up has expired. Sign in again."

#### Scenario: Double submit
- **WHEN** the name step is submitted twice at the same moment
- **THEN** one account is created and the other submit gets the expired message

#### Scenario: Token expired while typing
- **GIVEN** the registration token expired while the user was typing
- **WHEN** they submit a name
- **THEN** no account is created and they see "Your sign-up has expired. Sign in again." with a link to the sign-in screen

#### Scenario: Account appeared in the meantime
- **GIVEN** a valid registration token, and an account for its email was created in another browser
- **WHEN** the user submits a name
- **THEN** they are signed into the existing account and taken to the main page, and its name is not changed

#### Scenario: No account without a verified email
- **WHEN** accounts are created, including under double submits
- **THEN** none exists without a verified email and no email has more than one
