## ADDED Requirements

### Requirement: Removing a repository is confirmed with its consequences
The Admin SHALL confirm the removal of a repository showing how many events it carries and that its
deploys leave the owning team's DORA in every period. Ingested events SHALL NOT be deleted.

#### Scenario: Repository mapped to a team
- **WHEN** an admin asks to remove a repository mapped to a team
- **THEN** the confirmation shows its event and deploy counts and the team that loses them, and nothing changes until it is confirmed

### Requirement: Archived teams do not receive repositories
The system SHALL refuse to register a repository on, or re-map a repository to, an archived team. A
repository already on an archived team SHALL remain valid there.

#### Scenario: Mapping to an archived team
- **WHEN** an admin maps a repository to an archived team
- **THEN** the request is refused with a conflict
