## ADDED Requirements

### Requirement: Administrator access cannot be removed by accident
The system SHALL refuse to delete the acting admin's own account, and SHALL refuse any deletion,
profile change or status change that would leave the platform without an active administrator or
take the active Admin profile away from the acting account itself.

#### Scenario: Deleting the own account
- **WHEN** an admin deletes the account they are signed in with
- **THEN** the request is refused with a conflict

#### Scenario: Last active administrator
- **WHEN** an admin disables or deletes the only active administrator account
- **THEN** the request is refused with a conflict

#### Scenario: Another administrator exists
- **WHEN** an admin deletes another administrator while a second active administrator remains
- **THEN** the account is deleted

### Requirement: Removing an account is confirmed with its consequences
The Admin SHALL offer disabling (reversible) and deleting (irreversible) as distinct actions, each
behind a confirmation stating what happens to the login, the linked person and the metrics. Deleting
SHALL require typing the account e-mail. Neither action SHALL change the linked person or any
metric.

#### Scenario: Deleting an account linked to a person
- **WHEN** an admin confirms the deletion of an account by typing its e-mail
- **THEN** the login is removed and the linked person, their team and their events are unchanged
