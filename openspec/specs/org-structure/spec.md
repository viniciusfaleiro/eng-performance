# org-structure Specification

## Purpose
TBD - created by archiving change estrutura-cadastro. Update Purpose after archive.
## Requirements
### Requirement: Fixed three-level hierarchy
The system SHALL model the organization as exactly three levels — Vertical →
Team → Person — and MUST reject any attempt to nest levels beyond this depth.

#### Scenario: Register a full hierarchy
- **WHEN** an admin creates a vertical, a team under that vertical, and a person on that team
- **THEN** the person resolves to that team and the team resolves to that vertical

#### Scenario: Reject a team without a vertical
- **WHEN** an admin creates a team referencing a non-existent vertical
- **THEN** the system rejects the operation with a validation error

### Requirement: Dated team membership (as-of-event)
A Person SHALL belong to exactly one team at any given time through a
`TeamMembership` with a start date and an optional end date. The current team is
the membership without an end date.

#### Scenario: Person has a single current team
- **WHEN** a person is created on a team with an effective date
- **THEN** a membership with that start date and no end date exists and is the current team

#### Scenario: Reject overlapping open memberships
- **WHEN** a person already has an open membership and another open membership is created
- **THEN** the system rejects the operation

### Requirement: Moving a person preserves history
When a person changes teams, the system SHALL close the current membership on the
day before the effective date and open a new membership from the effective date,
so past periods remain attributable to the team of record.

#### Scenario: Team change keeps the prior membership
- **WHEN** an admin moves a person to a new team effective on a date
- **THEN** the previous membership is closed with an end date before that date
- **AND** a new open membership on the new team starts on the effective date

### Requirement: Manual managers for team and vertical
The system SHALL let an admin set, for each Team and each Vertical, a manager
that is a registered Person. Managers are not derived from the ADO.

#### Scenario: Assign a team manager
- **WHEN** an admin sets a person as the manager of a team
- **THEN** the team reports that person as its manager

### Requirement: Structure tree navigation
The system SHALL expose the organization as a navigable tree (Vertical → Team →
Person) rooted at an "overview" node.

#### Scenario: Tree reflects the registered structure
- **WHEN** the structure tree is requested
- **THEN** it returns the overview root containing every vertical, its teams, and their current people

### Requirement: A person can be taken off a team without losing history
The system SHALL let an admin end a person's open membership on a given day without opening
another. Periods up to that day SHALL keep resolving to the team; events after it SHALL resolve to
no team (unattributed) until the person joins a team again. The day SHALL NOT be in the future nor
before the membership start, and defaults to today.

#### Scenario: Leaving on a date
- **WHEN** an admin removes Bruno from Checkout with last day 30/11
- **THEN** Bruno has no current team, an event of 30/11 still resolves to Checkout and an event of 01/12 is unattributed

#### Scenario: Future date
- **WHEN** an admin removes a person with a last day after today
- **THEN** the request is rejected and the membership is unchanged

#### Scenario: Joining again leaves the gap unattributed
- **WHEN** a person without a team since 31/10 is placed on SRE from 30/11
- **THEN** events between those dates stay unattributed and events from 30/11 resolve to SRE

### Requirement: Leaving a team does not silently change its management
When the person leaving or moving is the manager of the team they leave, the admin SHALL choose to
keep them as manager, hand the role to another active person, or leave the team without a manager.
A refused replacement SHALL leave the person where they were.

#### Scenario: Hand-over on leaving
- **WHEN** Ana, manager of Checkout, leaves it and the admin names Bruno
- **THEN** Bruno becomes the manager of Checkout

#### Scenario: Invalid replacement
- **WHEN** the named replacement is not a registered active person
- **THEN** the request is rejected and Ana is still on Checkout

### Requirement: A person can be deactivated and reactivated
The system SHALL let an admin deactivate a person as of a day: the open membership ends on that day,
committer identities stay linked, every team or vertical the person manages gets the replacement
the admin named (or none), and the linked login account is disabled unless the admin chose to keep
it. No past period SHALL change. A deactivated person SHALL NOT join a team until reactivated;
reactivating MAY place them on a team from a given day.

#### Scenario: Deactivating someone who left
- **WHEN** an admin deactivates Ana with last day 30/11, naming Bruno for Checkout
- **THEN** Ana is deactivated on 30/11, her events up to 30/11 still resolve to her teams, Bruno manages Checkout and Ana's account is disabled

#### Scenario: Keeping the account
- **WHEN** an admin deactivates a person choosing to keep the account
- **THEN** the account status is unchanged

#### Scenario: Reactivating
- **WHEN** an admin reactivates a person naming a team and a day
- **THEN** the person is active and on that team from that day

### Requirement: A person is deleted only when nothing is attributed to them
The system SHALL allow deleting a person only when no committer identity is linked to them. Deleting
SHALL clear management roles and account links pointing at the person. Otherwise the request SHALL
be refused, and deactivation is the available path.

#### Scenario: Mistaken entry
- **WHEN** an admin deletes a person with no linked identity
- **THEN** the person and their memberships are removed and no metric changes

#### Scenario: Person with history
- **WHEN** an admin deletes a person with a linked identity
- **THEN** the request is refused with a conflict and the person is unchanged

### Requirement: Teams and verticals are archived, not deleted
The system SHALL let an admin archive a team as of a day, deciding whether its members move to
another team from the next day or stay without a team, and whether its repositories stay on the
archived team or move to another team. A vertical SHALL be archived only when it has no active
team. Archived nodes SHALL keep their history and MAY be restored; a team SHALL NOT be restored
while its vertical is archived. An archived team or vertical SHALL NOT receive people, teams or
repositories.

#### Scenario: Archiving with members moved
- **WHEN** an admin archives Checkout on 30/11 moving its members to Antifraude
- **THEN** Checkout is archived on 30/11, members resolve to Checkout up to 30/11 and to Antifraude from 01/12, and its repositories stay on Checkout

#### Scenario: Vertical with active teams
- **WHEN** an admin archives a vertical that still has an active team
- **THEN** the request is refused with a conflict

#### Scenario: Archived destination
- **WHEN** an admin creates or moves a person into an archived team
- **THEN** the request is refused with a conflict

### Requirement: Archived nodes leave navigation
The structure tree SHALL NOT list archived verticals or teams, nor people without a current team.

#### Scenario: Tree after archiving
- **WHEN** a team is archived and the structure tree is requested
- **THEN** the team is not in the tree and its vertical is

### Requirement: Teams and verticals can be renamed
The system SHALL let an admin rename a team or a vertical. The id and the history SHALL NOT change;
the new name applies to every period.

#### Scenario: Renaming a team
- **WHEN** an admin renames Checkout to Checkout Web
- **THEN** the team keeps its id, members and events under the new name

### Requirement: A removal shows its consequences before it is confirmed
The system SHALL provide, for a person, team, vertical or repository, a read-only preview counted on
the ingested events with the engine's own attribution: for a person on a date, the events that stay
with the current team and the ones after the date, each past stay with its events, linked
identities, managed nodes, linked account and whether deletion is possible; for a team on a date,
events up to and after the date, members and repositories; for a vertical, its active teams; for a
repository, its events and deploys.

#### Scenario: Retroactive date
- **WHEN** the preview is requested for a person with a date 14 days ago
- **THEN** it reports separately the events up to that date and the events after it

#### Scenario: Deletable person
- **WHEN** the preview is requested for a person with no linked identity
- **THEN** it reports zero attributed events and that deletion is possible

