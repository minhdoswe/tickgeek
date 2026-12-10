# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
