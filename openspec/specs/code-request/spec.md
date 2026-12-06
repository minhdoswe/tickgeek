# code-request Specification

## Purpose
How a visitor asks for a sign-in code: one email form for new and returning users, email checks,
the limits on code requests, and the step from the sign-in screen to the code screen.

## Requirements

### Requirement: One email form for sign-in and registration
The sign-in screen SHALL ask only for an email address, and the same form SHALL serve new and
returning users. The user never chooses between "register" and "log in".

Source: 001 FR-001

#### Scenario: Same form for everyone
- **WHEN** a visitor opens the sign-in screen
- **THEN** they see one email box and a "Continue" button, with no separate register or log-in form

### Requirement: Emails are checked and normalized
The system SHALL trim spaces from both ends of the email and lowercase it, then refuse it if it
is empty, not a valid address or longer than 254 characters. A refused email MUST NOT create a
code.

Source: 001 FR-002, 001 US1, 001 Edge Cases

#### Scenario: Case and spaces are ignored
- **WHEN** the user enters " Ana@Example.com " and continues
- **THEN** the code is created for "ana@example.com"

#### Scenario: Empty email
- **WHEN** the user continues with an empty email box
- **THEN** they see "Enter your email address." and no code is created

#### Scenario: Malformed email
- **WHEN** the user continues with something that is not an email address
- **THEN** they see "Enter a valid email address." from the browser's check, or the server's "Enter a valid email address, like name@example.com.", and no code is created

#### Scenario: Email too long
- **WHEN** the user continues with an address longer than 254 characters
- **THEN** the address is refused with "Email addresses can have at most 254 characters." and no code is created

### Requirement: A valid email gets a 6-digit code
After the user continues with a valid email, the system SHALL create a 6-digit numeric code for
that address and queue the email that carries it. The code becomes usable only once its email is
accepted (see code-email).

Source: 001 FR-003, 001 US1

#### Scenario: Code requested
- **WHEN** the user continues with "ana@example.com"
- **THEN** one pending code and one queued email job exist for "ana@example.com"

### Requirement: Account existence is never revealed
The code request SHALL behave the same whether or not an account exists for the email: same
screens, wording, outcome status and limits, and no consistent difference in response time. Error
messages MUST say what went wrong and what to do next without revealing whether an account exists.

Source: 001 FR-004, 001 FR-015, 001 SC-005, 001 Edge Cases

#### Scenario: Someone enters another person's email
- **WHEN** a visitor requests a code for an email they don't own
- **THEN** the answer is the same as for any other email and says nothing about whether it is registered

#### Scenario: Registered and unregistered emails look alike
- **WHEN** an observer compares code requests for registered and unregistered emails
- **THEN** screens, wording, outcome status, limits and response time don't show which emails are registered

### Requirement: A new code replaces the earlier ones
Requesting a new code SHALL invalidate every earlier unused code for that email, so only the most
recent code can work.

Source: 001 FR-006, 001 US1, 001 Edge Cases

#### Scenario: Second request for the same email
- **GIVEN** a code was requested for "ana@example.com"
- **WHEN** a new code is requested for the same email after the cooldown
- **THEN** the earlier code stops working and only the new one can become live

#### Scenario: Two tabs request codes
- **WHEN** two browser tabs request codes for the same email
- **THEN** only the most recent code can work

### Requirement: Per-email cooldown and hourly cap
The system SHALL refuse a code request made within the resend cooldown (default 60 seconds) of
the email's last accepted request, and SHALL accept at most 5 requests per email per hour. Every
accepted request counts, including one whose email later failed. Both limits are configurable.

Source: 001 FR-008, 001 US2, 001 SC-006

#### Scenario: Asking again too soon
- **GIVEN** a code was requested for an email 15 seconds ago
- **WHEN** the same email asks again
- **THEN** the request is refused with "Please wait 45 seconds before requesting another code." and a Retry-After of 45 seconds

#### Scenario: Hourly cap reached
- **GIVEN** 5 codes were requested for one email in the last hour
- **WHEN** a 6th is requested
- **THEN** it is refused with "Too many requests. Please try again later." and no wait time

#### Scenario: Never more than 5 an hour
- **WHEN** code requests for one email keep arriving within an hour
- **THEN** no more than 5 of them are accepted

### Requirement: Per-source and system-wide caps
Besides the per-email limits, the system SHALL cap code requests per source network address
across all emails (default 20 an hour) and system-wide (default 1,000 an hour). These refusals
MUST use the generic "Too many requests. Please try again later." and MUST NOT say which limit was
hit. The thresholds are configurable.

Source: 001 FR-020, 001 US2, 001 Edge Cases

#### Scenario: One source asks for many emails
- **GIVEN** one source has made 20 code requests in the last hour
- **WHEN** it requests a code for a new email
- **THEN** it is refused with "Too many requests. Please try again later."

#### Scenario: System-wide spike
- **GIVEN** 1,000 code requests were accepted system-wide in the last hour
- **WHEN** another request arrives
- **THEN** it is refused with the same generic message

#### Scenario: Parallel burst near a cap
- **WHEN** a burst of parallel requests arrives as a source or the whole system reaches its cap
- **THEN** a few extra requests may be accepted, while the cooldown and the per-email cap stay exact

### Requirement: The sign-in screen waits for the code request
When the user continues with an email that passes the screen's own check, the sign-in screen SHALL
send the code request and wait for the answer, with the Continue button in a loading state that
can't be pressed again. It MUST NOT wait for the email to be delivered, and MUST show no other
notice while waiting.

Source: 003 FR-001, 003 FR-001c, 003 US1, 003 Edge Cases

#### Scenario: Waiting for the answer
- **WHEN** the user enters "ana@example.com" and continues
- **THEN** the Continue button shows "Sending…" and can't be pressed again until the code request answers, and no other message is shown

#### Scenario: Slow server
- **GIVEN** the server is slow to answer, for example while it wakes up
- **WHEN** the user continues
- **THEN** only the loading state on the button is shown, however long the request takes

### Requirement: An accepted request opens the code screen
When the code request is accepted, the frontend SHALL take the user to the code screen. When it is
refused, the user SHALL stay on the sign-in screen and see the refusal message.

Source: 003 FR-001a, 003 US1, 003 SC-001, 003 Edge Cases

#### Scenario: Accepted
- **WHEN** the code request for "ana@example.com" is accepted
- **THEN** the user is taken to the code screen

#### Scenario: The code screen appears quickly
- **WHEN** a code request is accepted
- **THEN** the code screen appears within 1 second, whether or not the email has been delivered

#### Scenario: Refused
- **WHEN** the code request is refused by the cooldown, a limit or a bad email
- **THEN** the user stays on the sign-in screen, sees the refusal message and is not redirected

#### Scenario: Cooldown while an earlier code is still live
- **GIVEN** an earlier code for the email is still live
- **WHEN** the cooldown refuses a new request
- **THEN** the user stays on the sign-in screen, and once the wait is over a new request replaces the earlier code
