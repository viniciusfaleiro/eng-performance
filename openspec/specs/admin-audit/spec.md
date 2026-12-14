# admin-audit Specification

## Purpose
TBD - created by archiving change admin-remocoes. Update Purpose after archive.
## Requirements
### Requirement: Admin changes are recorded
The system SHALL record every change made through the Admin to the structure, people, login accounts
and repositories: when, the acting account, the action, the target and a description. The record
SHALL be readable by admins, most recent first.

#### Scenario: A removal is recorded
- **WHEN** an admin removes a person from a team
- **THEN** the record has an entry with the admin's name, the action, the person and the last day

#### Scenario: Reading the record
- **WHEN** an admin opens the history
- **THEN** the entries are listed most recent first

### Requirement: Reversible changes can be undone right away
The system SHALL keep, with each reversible change, the prior state of what it touched, and SHALL
let an admin undo it for a short window after it was made (10 minutes). Undoing SHALL restore that
state, SHALL be recorded as its own entry and SHALL be possible only once. After the window, or for
an irreversible change, undo SHALL be refused. The history SHALL NOT offer undo.

#### Scenario: Undo after deactivating
- **WHEN** an admin deactivates a person and undoes it within the window
- **THEN** the membership, the management roles and the account status are as before, and the undo is recorded

#### Scenario: Window elapsed
- **WHEN** undo is requested 11 minutes after the change
- **THEN** it is refused with a conflict and nothing changes

#### Scenario: Irreversible change
- **WHEN** undo is requested for a deleted person or account
- **THEN** it is refused

