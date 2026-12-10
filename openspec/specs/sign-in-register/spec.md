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
request a code only when the user asks for one through the resend action, never on load or reload.
The input SHALL take digits only and accept a pasted code, and fewer than six digits SHALL NOT be
checked.

#### Scenario: Incomplete code
- **WHEN** the user submits fewer than six digits
- **THEN** they see the incomplete-code message and nothing is checked

#### Scenario: Reload sends nothing
- **WHEN** the user reloads the code screen
- **THEN** no code is requested

### Requirement: Resending the code
The code screen SHALL let the user request a new code for the same email without going back. An
accepted resend SHALL empty the code boxes, remove any error shown, and say that a new code was sent
to the address. It follows the same limits and privacy rules as the first request.

#### Scenario: Resend accepted
- **GIVEN** the user is on the code screen for "ana@example.com" and the resend action is available
- **WHEN** they use it and the request is accepted
- **THEN** the boxes are empty, the new-code message names "ana@example.com", and only the new code
  works

#### Scenario: After too many tries
- **GIVEN** the user has seen the too-many-tries message
- **WHEN** they resend and the request is accepted
- **THEN** the message is gone and the new code can be checked

### Requirement: Resend countdown
After an accepted request, the resend action SHALL count down, on the device clock, to the time the
server gave, then become available. The countdown is a guide and may be off; the server decides
whether a resend is allowed.

#### Scenario: Arriving from the email form
- **WHEN** the code screen opens after an accepted request
- **THEN** the resend action counts down and becomes available when the countdown ends

### Requirement: Resend refused for cooldown
A resend refused by the cooldown SHALL restart the countdown from the wait the server reports.

#### Scenario: Countdown ended too early
- **GIVEN** the device clock is ahead of the server
- **WHEN** the countdown ends and the user resends
- **THEN** the resend action counts down from the wait the server reports

#### Scenario: Another tab asked first
- **GIVEN** a code was requested for the email in another tab a few seconds ago
- **WHEN** the user resends from this tab
- **THEN** the resend action counts down from the wait the server reports

### Requirement: Resend refused by another limit
A resend refused by any other limit SHALL show the generic too-many-requests message and turn the
resend action off. Checking a code SHALL still work. The action SHALL stay off until the tab is
closed or an accepted request is made from the email form.

#### Scenario: Hourly limit reached
- **GIVEN** the email already had 5 accepted requests this hour
- **WHEN** the user resends
- **THEN** they see the generic too-many-requests message, the resend action is off, and they can
  still check the latest code

#### Scenario: Back through the email form
- **GIVEN** the resend action is off
- **WHEN** the user goes back, requests a code from the email form and it is accepted
- **THEN** the code screen opens with the countdown running and resend not turned off

### Requirement: Resend failed without a limit answer
A resend that fails for any other reason, such as no answer or a server error, SHALL show the
generic something-went-wrong message and leave the resend action available.

#### Scenario: Network down
- **GIVEN** the server can't be reached
- **WHEN** the user resends
- **THEN** they see the generic something-went-wrong message and can resend again at once

### Requirement: Resend state survives a reload
A reload of the code screen SHALL keep the time left on the countdown and keep a turned-off resend
action off.

#### Scenario: Reload during the countdown
- **GIVEN** the countdown is running
- **WHEN** the user reloads the code screen
- **THEN** the countdown carries on instead of starting over

#### Scenario: Reload while turned off
- **GIVEN** the resend action was turned off by a limit
- **WHEN** the user reloads the code screen
- **THEN** it is still off

### Requirement: One code-screen request at a time
While a code check or a resend is in flight, both the Verify and the resend actions SHALL be
disabled, with no other notice.

#### Scenario: Resend while checking
- **GIVEN** a code check is in flight
- **WHEN** the user tries to resend
- **THEN** nothing is sent until the check has answered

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

