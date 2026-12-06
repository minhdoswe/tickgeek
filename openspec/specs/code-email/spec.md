# code-email Specification

## Purpose
How the email carrying a sign-in code is delivered through Brevo: when delivery starts, retries,
giving up, replaced codes, what a finished job keeps, and the stand-in for local development.

## Requirements

### Requirement: Delivery starts right after the code request
The system SHALL start delivering a code email as soon as the code request that created it has
been saved, without the user waiting for delivery.

Source: 002 FR-001, 002 US1, 002 SC-001

#### Scenario: Email handed to Brevo
- **GIVEN** a code request was saved and its email job queued
- **WHEN** the job runs
- **THEN** Brevo receives one email to the recipient containing the 6-digit code

#### Scenario: Delivery speed
- **GIVEN** Brevo is working
- **WHEN** codes are requested
- **THEN** 95% of code emails are accepted by Brevo within 5 seconds of the code request

### Requirement: Brevo is the only provider
The system SHALL deliver code emails through one provider, Brevo, with one call per attempt. A
call that is refused, returns an error or doesn't answer within a configurable time limit MUST
count as a failed attempt.

Source: 002 FR-002, 002 FR-003, 002 US1, 002 Edge Cases

#### Scenario: Brevo refuses or doesn't answer
- **WHEN** Brevo refuses the email, returns an error or doesn't answer in time
- **THEN** the attempt counts as failed and a retry is scheduled

#### Scenario: Trouble on Brevo's side
- **WHEN** Brevo fails because of wrong credentials, quota or rate limits, an outage or an error
- **THEN** the attempt counts as an ordinary failure, followed by a retry

### Requirement: Failed attempts are retried with growing waits
After a failed attempt the system SHALL schedule another one after 5 × 2ⁿ seconds (5, 10, 20, then
40), up to 4 retries and 5 attempts in all. The base wait and the number of retries are
configurable.

Source: 002 FR-004, 002 US2

#### Scenario: Retry schedule
- **GIVEN** Brevo fails on the first attempt
- **WHEN** the attempt ends
- **THEN** the next attempt runs 5 seconds later, and later retries wait 10, 20 and 40 seconds

#### Scenario: A retry succeeds
- **GIVEN** Brevo failed on the first two attempts
- **WHEN** it accepts the third
- **THEN** the outcome is the same as a first-time success and no further retries run

### Requirement: Acceptance makes the code live
When Brevo accepts the email, the system SHALL make the code live with an expiry 10 minutes (the
configured code lifetime) after acceptance, record the job as sent with the time, log which
provider sent it, and stop all further attempts. A code MUST NOT be live unless its email was
accepted.

Source: 002 FR-006, 002 US1, 002 SC-003 (provider stored replaced by 002 research R7: logged)

#### Scenario: Email accepted
- **WHEN** Brevo accepts the email
- **THEN** the code becomes live, expiring 10 minutes after acceptance, and the job is recorded as sent with the time

#### Scenario: No live code without an accepted email
- **WHEN** a code's email has not been accepted by a provider
- **THEN** the code is not live

### Requirement: Giving up invalidates the code
When the last allowed attempt fails, the system SHALL stop, invalidate the code and record the job
as failed with the reason for the last failure. A rejected recipient address is handled like any
other failure and retried on the normal schedule.

Source: 002 FR-007, 002 US3, 002 SC-004 (FR-007a and SC-006 replaced by 002 research R6)

#### Scenario: Every attempt fails
- **GIVEN** Brevo fails on the first attempt and on each of the 4 retries
- **WHEN** the last retry ends
- **THEN** no further attempt is scheduled, the code is invalidated and the job is recorded as failed with the last error

#### Scenario: Attempts while Brevo keeps failing
- **GIVEN** Brevo keeps failing
- **WHEN** a code is requested
- **THEN** its email gets exactly 5 attempts and 5 provider calls within about 75 seconds of the request, and the code is invalidated after the last one

#### Scenario: Rejected recipient address
- **WHEN** Brevo rejects the recipient address as one that can't receive email
- **THEN** the attempt counts as an ordinary failure and is retried on the normal schedule

### Requirement: A replaced code's email is not sent
When a code stops being pending because a newer code was requested, the system MUST NOT start
another provider call for it, and SHALL record its job as cancelled the next time that job runs.
Until then the job keeps its code and recipient.

Source: 002 FR-007b, 002 US4, 002 SC-007, 002 Edge Cases (immediate cancel replaced by 002 research R5)

#### Scenario: Code replaced while waiting for a retry
- **GIVEN** code A's email is waiting for a retry
- **WHEN** code B is requested for the same email
- **THEN** code A's job makes no further provider call and is recorded as cancelled when it next runs, while code B's email is sent

#### Scenario: Code replaced during a provider call
- **GIVEN** an attempt for code A is already talking to Brevo
- **WHEN** code B is requested
- **THEN** that one email may still go out with code A, and no attempt for code A starts afterwards

### Requirement: Finished jobs keep no code or address
When a job finishes, whatever the outcome, the system SHALL remove the code and the recipient
address from it. Outside local development, recorded errors and logs MUST NOT contain the code.

Source: 002 FR-008, 002 US1, 002 US3, 002 US4, 002 SC-005

#### Scenario: Sent job
- **WHEN** a job is recorded as sent
- **THEN** neither the code nor the recipient address is stored on it

#### Scenario: Failed job
- **WHEN** a job is recorded as failed
- **THEN** neither the code nor the recipient address is stored on it, and the recorded error contains neither

#### Scenario: Cancelled job
- **WHEN** a job is recorded as cancelled
- **THEN** neither the code nor the recipient address is stored on it

#### Scenario: No finished job holds them
- **WHEN** any finished job is inspected
- **THEN** it holds no code and no recipient address

### Requirement: Jobs survive restarts and run once
Scheduled attempts SHALL survive a restart or redeploy, and each attempt MUST run only once even
when more than one copy of the system is running. A job that has already finished MUST NOT be sent
again when it is announced again.

Source: 002 FR-009, 002 FR-010, 002 Edge Cases

#### Scenario: Restart while waiting for a retry
- **GIVEN** a job is waiting for a retry
- **WHEN** the system restarts or is redeployed
- **THEN** the job runs at its scheduled time, or as soon as possible after the system is back if that time has passed, and its attempt count is kept

#### Scenario: Several copies running
- **WHEN** more than one copy of the system is running
- **THEN** each attempt for a job runs only once

#### Scenario: Finished job announced again
- **WHEN** a sent, failed or cancelled job is announced again
- **THEN** nothing is sent

#### Scenario: Accepted but not recorded
- **GIVEN** Brevo accepted an email but the system stopped before recording it
- **WHEN** the job runs again
- **THEN** the email may be sent again, so the user gets two emails with the same code

### Requirement: The email content
The code email SHALL contain the 6-digit code and say that it is valid for 10 minutes. It is sent
from one sender name and address.

Source: 002 FR-011

#### Scenario: Email text
- **WHEN** a code email is composed
- **THEN** it contains the 6-digit code and says the code is valid for 10 minutes

### Requirement: Local development logs the email
In the local development setup, the system SHALL write code emails to the application log instead
of sending them through Brevo.

Source: 002 FR-012

#### Scenario: Local profile
- **GIVEN** the backend runs with the local profile
- **WHEN** a code email is sent
- **THEN** the email, with its code, is written to the application log and Brevo is not called
