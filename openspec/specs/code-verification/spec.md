# code-verification Specification

## Purpose
The code screen and the check of a submitted code: entering the six digits, refusing wrong,
expired, used or replaced codes, the try limit, and what a correct code leads to.

## Requirements

### Requirement: The code screen
The code screen SHALL show "We sent a code to {email}." with a link back to the sign-in screen,
six boxes that each take one digit, and a "Verify" button. It MUST NOT send a code request,
including on reload. Opened without a code request from this browser, it SHALL send the visitor to
the sign-in screen.

Source: 003 FR-001b, 003 FR-002, 003 US1

#### Scenario: Screen content
- **GIVEN** the code request for "ana@example.com" was accepted
- **WHEN** the code screen opens
- **THEN** it shows "We sent a code to ana@example.com.", a link back to the sign-in screen, six empty boxes and a "Verify" button

#### Scenario: Reload
- **WHEN** the user reloads the code screen
- **THEN** no code request is sent

#### Scenario: Opened directly
- **GIVEN** no code was requested in this browser
- **WHEN** someone opens the code screen
- **THEN** they are sent to the sign-in screen

### Requirement: Typing and pasting the code
Each box SHALL accept only a digit. Typing a digit SHALL move focus to the next box, deleting in an
empty box SHALL move it back, and pasting a 6-digit code SHALL fill all six boxes.

Source: 003 FR-003, 003 US2, 003 SC-006

#### Scenario: Paste
- **GIVEN** an empty code screen
- **WHEN** the user pastes "123456" into any box
- **THEN** each box holds one digit in order and focus is on the last box

#### Scenario: Letters and symbols
- **WHEN** the user types a letter or symbol into a box
- **THEN** the box stays as it was

#### Scenario: Focus moves forward
- **WHEN** the user types a digit into a box
- **THEN** focus moves to the next box

#### Scenario: Focus moves back
- **WHEN** the user deletes in an empty box
- **THEN** focus moves to the previous box

#### Scenario: First press works
- **WHEN** users paste or type the correct code
- **THEN** 95% of them get their result on the first "Verify" press

### Requirement: An incomplete code is not sent
If fewer than six digits are entered when "Verify" is pressed, the screen SHALL show "Enter the full
6-digit code." and MUST NOT send a check. The server SHALL refuse a code that isn't exactly six
digits with the same message.

Source: 003 FR-004, 003 US2, 003 SC-003

#### Scenario: Four boxes filled
- **GIVEN** the code screen with 4 of 6 boxes filled
- **WHEN** the user presses "Verify"
- **THEN** they see "Enter the full 6-digit code." and no check is sent

#### Scenario: Every incomplete submit is stopped
- **WHEN** users press "Verify" with fewer than six digits
- **THEN** 100% of those submits are stopped on the screen

### Requirement: Only the email's one live code works
The system SHALL check a submitted code against the normalized email's one live code. A code that
is wrong, expired, used, replaced or not yet live MUST be refused with "That code is incorrect or
has expired.", the same for known and unknown emails.

Source: 003 FR-005, 003 FR-013, 003 US3, 003 US5, 003 SC-005, 003 Edge Cases

#### Scenario: Wrong code
- **GIVEN** a live code
- **WHEN** a wrong code is submitted
- **THEN** the user sees "That code is incorrect or has expired." and the boxes are cleared for another try

#### Scenario: Expired code
- **GIVEN** a code past its 10-minute lifetime
- **WHEN** it is submitted
- **THEN** it is refused with "That code is incorrect or has expired."

#### Scenario: Replaced code
- **GIVEN** a code was replaced by a newer request
- **WHEN** the old code is submitted
- **THEN** it is refused with "That code is incorrect or has expired."

#### Scenario: Code not live yet
- **GIVEN** a code whose email the provider hasn't accepted yet
- **WHEN** it is submitted with the right digits
- **THEN** it is refused as incorrect and counts as a wrong try

#### Scenario: Known and unknown emails look alike
- **WHEN** a wrong code is submitted for a known email and for an unknown one
- **THEN** both get the same status and message, and the refusals can't be told apart by message, outcome or response time

### Requirement: Five wrong tries end the code
Each wrong code SHALL count as a try against the live code. On the 5th wrong try the code MUST
stop working and the user MUST see "Too many incorrect tries. Request a new code." The limit is
configurable.

Source: 003 FR-006, 003 US5, 003 SC-002

#### Scenario: Fifth wrong try
- **GIVEN** 4 wrong tries on a live code
- **WHEN** a 5th wrong code is submitted
- **THEN** the code stops working and the user sees "Too many incorrect tries. Request a new code."

#### Scenario: Correct code after the limit
- **GIVEN** a code stopped working after 5 wrong tries
- **WHEN** the correct code is submitted
- **THEN** it is refused with "That code is incorrect or has expired."

### Requirement: A correct code works once
A correct code SHALL be marked used and MUST NOT work again, even when it is submitted twice at the
same moment.

Source: 003 FR-007, 003 US3, 003 SC-002, 003 Edge Cases

#### Scenario: Used code submitted again
- **GIVEN** a code was already used
- **WHEN** it is submitted again
- **THEN** it is refused with "That code is incorrect or has expired."

#### Scenario: Two submits at once
- **WHEN** the same correct code is submitted twice at the same moment, from a double click or two tabs
- **THEN** only one succeeds and the other is refused as incorrect or expired

#### Scenario: Never accepted late or twice
- **WHEN** a code has had 5 wrong tries, passed its 10-minute lifetime or been used
- **THEN** it is never accepted again

### Requirement: A correct code signs in or starts a registration
A correct code SHALL lead to one of two outcomes, decided by whether an account exists for the
email at the moment of the check: a known account is signed in (see session), and an email with no
account gets a registration permit (see registration).

Source: 003 FR-008, 003 FR-009, 003 Edge Cases

#### Scenario: Account created between request and check
- **GIVEN** someone created an account for the email after the code was requested
- **WHEN** the correct code is checked
- **THEN** the outcome is a sign-in, because an account exists at the moment of the check

### Requirement: Loading state during the check
While a code check is running, the code screen SHALL show only the loading state on its "Verify"
button, which can't be pressed again, and no other notice.

Source: 003 FR-001c, 003 Edge Cases

#### Scenario: Slow check
- **GIVEN** the server is slow to answer
- **WHEN** the user presses "Verify"
- **THEN** only the button's loading state is shown until the answer arrives
