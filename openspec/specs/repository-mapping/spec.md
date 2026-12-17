# repository-mapping Specification

## Purpose
TBD - created by archiving change estrutura-cadastro. Update Purpose after archive.
## Requirements
### Requirement: One repository maps to one team
The system SHALL let an admin register repositories **one by one** — each with its Azure DevOps
**organization**, project, repository key, and a **production-stage rule** — and map each to at most
one Team, replacing any prior mapping so a repository always belongs to exactly one team. The admin
MAY edit or delete a registered repository. There is no global, all-orgs discovery; the `repo-discovery`
capability lets an admin discover and diff the repositories of one explicitly named organization and
project at a time — it registers repositories through this same one-by-one mechanism (still unmapped,
still requiring the admin to assign a team) rather than replacing it. This registration is the basis
for attributing repository- and pipeline-scoped metrics (DORA) to a team.

#### Scenario: Register a repository and map it to a team
- **WHEN** an admin registers a repository (organization, project, key) and assigns it to a team
- **THEN** the repository is stored with its organization and reports that team as its owner

#### Scenario: A repository belongs to exactly one team
- **WHEN** an admin re-maps a repository that already belongs to a team
- **THEN** the previous mapping is replaced and the repository still belongs to exactly one team

#### Scenario: A repository carries its own production-stage rule
- **WHEN** an admin sets a repository's production stage
- **THEN** that rule is stored on the repository and is used to classify its production deploys

#### Scenario: Discovered repositories still require manual team assignment
- **WHEN** a repository is registered through discovery's diff-apply rather than the manual form
- **THEN** it is stored with no team, same as a manually registered repository, until an admin assigns one

### Requirement: Unmapped repositories are out of DORA scope
A repository not mapped to any team SHALL be flagged as unattributed and
excluded from team-level DORA scope.

#### Scenario: Unmapped repository is flagged
- **WHEN** the repositories view is shown and a repository has no team
- **THEN** that repository is marked as out of DORA scope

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

### Requirement: The production-stage rule is stored normalised
A repository's production-stage rule and a team's production-stage override SHALL be stored trimmed,
with every run of whitespace collapsed into one space; a blank rule SHALL be stored as absent. Rules
already stored with extra whitespace SHALL be normalised by a migration, leaving clean ones untouched.

#### Scenario: Registering a rule pasted with a line break
- **WHEN** an admin saves the rule "Deploy to   \n  PRD"
- **THEN** it is stored as "Deploy to PRD"

