# session Specification

## Purpose
Signing in with a correct code, the access and refresh tokens, the main page, staying signed in
through silent renewal, and signing out.

## Requirements

### Requirement: A correct code signs a known account in
When the code is correct and an account exists for the email, the system SHALL return an access
token and a refresh token for that account and MUST NOT create or change the account. The frontend
SHALL then take the user to the main page.

Source: 003 FR-008, 003 US3, 004 FR-001, 004 US1, 004 SC-001 (003 FR-012 replaced by 004 FR-001)

#### Scenario: Returning user
- **GIVEN** an account exists for "ana@example.com" with first name "Ana" and its code is live
- **WHEN** the correct code is submitted
- **THEN** an access token and a refresh token for that account are returned, the code becomes used, the account is unchanged, and the user is taken to the main page, which shows "Ana"

#### Scenario: The main page comes quickly
- **WHEN** a returning user presses "Verify" with the correct code
- **THEN** they reach the main page within 2 seconds

### Requirement: Access tokens
The access token SHALL be checkable without a server-side lookup and SHALL expire after a
configurable time, 10 minutes by default.

Source: 003 FR-008a

#### Scenario: Expired access token
- **GIVEN** an access token issued 10 minutes ago
- **WHEN** it is used after its expiry and a small clock-skew allowance
- **THEN** it is refused

### Requirement: One refresh token chain per sign-in
Each successful sign-in SHALL record a new refresh token for the account, starting a new chain for
that device and leaving the account's other refresh tokens valid. A refresh token SHALL expire after
a configurable time (default 7 days), MUST be revocable, and MUST be stored only as a one-way hash.

Source: 003 FR-008b, 004 Key Entities

#### Scenario: Second device
- **GIVEN** a user is signed in on one device
- **WHEN** they sign in on another device
- **THEN** a new refresh token is recorded and the first device's token still works

### Requirement: The main page
The main page SHALL be shown only to signed-in users and SHALL greet the user by first name ("Hi
{firstName}") with a "Sign out" action. Visitors who aren't signed in SHALL be taken to the sign-in
screen. Signed-in users who open the sign-in screen, the code screen or the name step SHALL be
taken to the main page.

Source: 004 FR-011, 004 US1, 004 SC-006, 004 contracts/auth-api.md ACCOUNT_NOT_FOUND

#### Scenario: Visitor not signed in
- **WHEN** a visitor who isn't signed in opens the main page
- **THEN** they are taken to the sign-in screen

#### Scenario: Signed-in user opens a sign-in page
- **GIVEN** a signed-in user
- **WHEN** they open the sign-in screen, the code screen or the name step
- **THEN** they are taken to the main page

#### Scenario: Never shown to visitors
- **WHEN** visitors who aren't signed in request the main page
- **THEN** none of them sees it

#### Scenario: Account deleted while signed in
- **GIVEN** a valid access token whose account no longer exists
- **WHEN** the main page asks for the account
- **THEN** the backend answers 401 with "Your session has ended. Sign in again." and the user ends up on the sign-in screen

### Requirement: Silent renewal keeps the user signed in
When the access token has expired or is refused and the refresh token is valid, the system SHALL
issue a new access token and a new refresh token without user action. The new refresh token lasts
the configured lifetime (default 7 days) from renewal, and the old one stops working. If renewal is
refused, the browser MUST drop its sign-in tokens and go to the sign-in screen.

Source: 004 FR-012, 004 US5, 004 SC-007, 004 research R13

#### Scenario: Expired access token, valid refresh token
- **GIVEN** a signed-in user whose access token has expired and whose refresh token is valid
- **WHEN** they open or reload the main page
- **THEN** the page shows normally and they aren't asked to sign in

#### Scenario: Refresh token expired or revoked
- **GIVEN** a user whose refresh token has expired or been revoked
- **WHEN** they open the main page
- **THEN** they are taken to the sign-in screen

#### Scenario: Active user stays signed in
- **GIVEN** a user used TickGeek on a device within the last 7 days and didn't sign out
- **WHEN** they come back on that device
- **THEN** they aren't asked to sign in again

#### Scenario: Token refused during a page render
- **GIVEN** the backend refuses the access token while a page renders
- **WHEN** the page loads
- **THEN** the browser passes once through /auth/renew and ends on the page or on the sign-in screen, never in a redirect loop

### Requirement: Reuse grace and theft detection
A refresh token replaced less than a configurable grace time ago (default 30 seconds) SHALL still
be accepted, so two tabs renewing at once both stay signed in. A replaced token used after the grace
time MUST be treated as stolen: every refresh token of that device's sign-in is revoked and the
request refused.

Source: 004 FR-012a, 004 SC-009, 004 Edge Cases

#### Scenario: Two tabs renew at once
- **GIVEN** two tabs hold the same refresh token
- **WHEN** both renew at the same moment
- **THEN** both succeed and the user stays signed in in both tabs

#### Scenario: Old token reused after the grace time
- **GIVEN** a refresh token was replaced more than 30 seconds ago
- **WHEN** it is used again
- **THEN** the request is refused with "Your session has ended. Sign in again." and every refresh token of that device's sign-in is revoked

#### Scenario: Reuse is always caught
- **WHEN** refresh tokens are reused after their grace time
- **THEN** 100% of them are refused, and the device's other refresh tokens stop working with them

### Requirement: Sign out
"Sign out" SHALL revoke every refresh token of the current device's sign-in, leaving other devices
signed in, remove all sign-in tokens from the browser and take the user to the sign-in screen. If
the server can't be reached, the browser MUST still remove its tokens and show the sign-in screen.

Source: 004 FR-013, 004 US5, 004 SC-008, 004 Edge Cases

#### Scenario: Sign out
- **GIVEN** a signed-in user on the main page
- **WHEN** they press "Sign out"
- **THEN** that device's refresh tokens stop working, the browser holds no sign-in tokens, and the user is taken to the sign-in screen

#### Scenario: The other device stays signed in
- **GIVEN** a user signed in on two devices
- **WHEN** they sign out on one
- **THEN** the other stays signed in

#### Scenario: Server unreachable
- **GIVEN** the server can't be reached
- **WHEN** the user presses "Sign out"
- **THEN** the browser still drops its tokens and shows the sign-in screen, and the refresh token stays valid on the server until it expires

#### Scenario: Revoked tokens stay refused
- **WHEN** any refresh token of a signed-out device's sign-in is used
- **THEN** it is refused, 100% of the time
