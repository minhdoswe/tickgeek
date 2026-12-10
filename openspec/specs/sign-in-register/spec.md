# sign-in-register Specification

## Purpose
How people sign in to TickGeek, or create an account, with only an email address and a 6-digit code
sent to it, and how long a sign-in lasts. Message wording is in docs/api/auth.md and technical rules
are in docs/auth-internals.md. All text is in English.

## Requirements

### Requirement: One email form
The sign-in screen SHALL ask only for an email address, for new and returning users alike. The email
SHALL be trimmed and lowercased, and refused, with no code sent, when it is empty, not valid or over
254 characters.

#### Scenario: Case and spaces ignored
- **WHEN** the user enters " Ana@Example.com "
- **THEN** the code goes to "ana@example.com"

### Requirement: The code email
A valid email SHALL receive a 6-digit code, valid for 10 minutes from when the email is sent. If the
email can't be sent, the code SHALL stop working, and the user can request a new one.

#### Scenario: Code requested
- **WHEN** the user continues with "ana@example.com"
- **THEN** that address gets a 6-digit code that works for 10 minutes after the email was sent

### Requirement: Only the latest code works
A new code SHALL make every earlier code for that email stop working.

#### Scenario: Two requests
- **WHEN** code B is requested after code A for the same email
- **THEN** code B works and code A doesn't

### Requirement: Request limits
A code request SHALL be refused within 60 seconds of the email's last one, and each email SHALL get
at most 5 per hour, with further limits per network source and system-wide. Every accepted request
counts. Only the cooldown refusal says how long to wait; the others share one generic message that
never says which limit was hit.

#### Scenario: Too soon
- **WHEN** an email asks again 15 seconds after its last request
- **THEN** it gets the cooldown message, saying to wait 45 seconds

### Requirement: Account existence stays private
Screens, messages, outcomes and limits SHALL be the same whether or not the email has an account.
Messages SHALL say what to do next without revealing it.

#### Scenario: Registered and unregistered emails
- **WHEN** codes are requested and checked for a registered and an unregistered email
- **THEN** both see exactly the same

### Requirement: Sending the request
An accepted code request SHALL open the code screen without waiting for the email; a refused one
SHALL keep the user on the sign-in screen with the reason. On every sign-in form the submit button
SHALL stay disabled while its request is in flight, with no other notice, however long that takes.

#### Scenario: Accepted
- **WHEN** the code request is accepted
- **THEN** the code screen opens, whether or not the email has arrived

### Requirement: The code screen
The code screen SHALL confirm where the code was sent, offer a way back to change the address, and
never request a code itself, not even on reload. The input SHALL take digits only and accept a pasted
code, and fewer than six digits SHALL NOT be checked.

#### Scenario: Incomplete code
- **WHEN** the user submits fewer than six digits
- **THEN** they see the incomplete-code message and nothing is checked

### Requirement: Checking the code
A code SHALL work once, within its 10 minutes, and only while it is the latest. Any other code
(wrong, expired, used or replaced) SHALL get the same refusal, without saying which. After 5 wrong
tries the code SHALL stop working.

#### Scenario: Stale code
- **WHEN** a wrong, expired, used or replaced code is entered
- **THEN** the user sees the incorrect-code message and can try again

#### Scenario: Fifth wrong try
- **WHEN** a 5th wrong code is entered for the same code
- **THEN** the user sees the too-many-tries message, and even the correct code is refused afterwards

### Requirement: Where a correct code leads
A correct code SHALL sign in a user who has an account and open the main page, or open the name step
for an email without one. It SHALL NOT create an account by itself.

#### Scenario: Returning user
- **WHEN** the correct code is entered for an email with an account
- **THEN** the main page opens, signed in

#### Scenario: New user
- **WHEN** the correct code is entered for an email without an account
- **THEN** the name step opens, and no account exists yet

### Requirement: The name step
The name step SHALL show the verified email and ask for a first and a last name. Valid names SHALL
create the account, sign the user in and open the main page; later sign-ins skip this step.

#### Scenario: Account created
- **WHEN** the user submits "Bo" and "Nguyen" on the name step for "bo@example.com"
- **THEN** the account is created and the main page greets Bo

### Requirement: Name rules
Both names SHALL be required. Spaces at the ends SHALL be removed and inner runs of spaces shrunk to
one. A name SHALL have at most 50 characters, only letters in any language, spaces, hyphens,
apostrophes (' or ’) and periods, and at least one letter. A refusal SHALL show under its box.

#### Scenario: Spaces cleaned up
- **WHEN** the user submits "  Mary   Ann  " as a first name
- **THEN** it is saved as "Mary Ann"

### Requirement: Blocked words
A name SHALL be refused if any of its words (split at spaces, hyphens, apostrophes and periods) is on
the blocked list, ignoring letter case but not accents, without saying which word. The team SHALL be
able to edit the list without a release; changes apply to the next name, not to existing accounts.
The list starts empty.

#### Scenario: Whole words only
- **GIVEN** "admin" is on the blocked list
- **WHEN** the user submits "Bo-Admin", "Badminton" and "Ádmin"
- **THEN** "Bo-Admin" gets the blocked-name message, while "Badminton" and "Ádmin" are accepted

### Requirement: The sign-up window
A sign-up SHALL be finished within 30 minutes of the correct code, and only from the most recent
verified code for that email; otherwise the user sees the sign-up-expired message. A refused name
SHALL NOT end the sign-up.

#### Scenario: Too late
- **WHEN** the user submits a name more than 30 minutes after the correct code
- **THEN** no account is created and they see the sign-up-expired message

### Requirement: One account per email
An email SHALL never get a second account, even with double submits or two tabs; the losing submit
sees the sign-up-expired message. If an account for the email already exists at submit time, the
user SHALL be signed into it and the typed name ignored.

#### Scenario: Submitted twice
- **WHEN** the name step is submitted twice at once
- **THEN** one account is created, and the other submit sees the sign-up-expired message

#### Scenario: Account appeared in the meantime
- **GIVEN** the same person finished sign-up for the email in another browser
- **WHEN** they submit a name on the name step
- **THEN** they are signed into the existing account, whose name doesn't change

### Requirement: Who can open which page
Only signed-in users SHALL see the main page, which greets them by first name and offers sign-out.
Others SHALL be sent to the sign-in screen, as SHALL anyone opening the code screen without a code
request or the name step without an unfinished sign-up. Signed-in users SHALL be sent from the
sign-in, code and name screens to the main page.

#### Scenario: Not signed in
- **WHEN** a visitor who isn't signed in opens the main page
- **THEN** they are sent to the sign-in screen

#### Scenario: Already signed in
- **WHEN** a signed-in user opens the sign-in, code or name screen
- **THEN** they are sent to the main page

### Requirement: Staying signed in and signing out
A sign-in SHALL last 7 days from last use, per device and across tabs. Signing out SHALL end the
session on that device only, even when the server can't be reached.

#### Scenario: Away for more than 7 days
- **WHEN** a user opens the main page after more than 7 days without using that device
- **THEN** they are sent to the sign-in screen

#### Scenario: Sign out on one device
- **GIVEN** a user is signed in on a laptop and a phone
- **WHEN** they sign out on the laptop while the server can't be reached
- **THEN** the laptop is signed out and the phone stays signed in

