## ADDED Requirements

### Requirement: Pull request test merges are not ingested as commits
The ingestion SHALL discard every commit whose message's first line matches
`^Merge pull request \d+ from \S+ into \S+$` — the merge Azure DevOps builds for an open pull request
(`refs/pull/<n>/merge`) — before reloading its message, so it SHALL NOT become a COMMIT event, count
in commits, AI share, AI adoption, per-person volume or the individual view, nor be used to discover
committer identities. The pull request completion merge ("Merged PR <n>: …") and every other commit
SHALL be ingested as before, with the AI mark read from their message. Test merges already stored
SHALL be removed by a migration.

#### Scenario: A test merge yields no event
- **WHEN** the commits list carries "Merge pull request 123 from feat/x into main"
- **THEN** no COMMIT event is produced for it and its message is not reloaded

#### Scenario: The completion merge still counts, with its AI mark
- **WHEN** the commits list carries "Merged PR 123: …" whose body has the configured AI trailer
- **THEN** a COMMIT event is produced and marked as AI

#### Scenario: Stored test merges are cleaned up
- **WHEN** the database is migrated
- **THEN** COMMIT events whose summary matches the test-merge format are deleted and every other event is kept

### Requirement: Pipeline runs are read in pages
The ingestion SHALL read the project's builds ordered by finish time in pages, requesting the next page
from the last finish time seen while a page comes back full, and SHALL keep each build once.

#### Scenario: More builds than one page
- **WHEN** a project has more finished builds since the mark than one page holds
- **THEN** every build is read once and each production stage yields its deploy

### Requirement: The production stage matches despite whitespace
The comparison between a pipeline stage and the production-stage rule SHALL trim both and treat any run
of whitespace (spaces, line breaks, tabs) as one space, case-insensitively.

#### Scenario: A rule pasted with a line break
- **WHEN** the rule is "Deploy to   \n  PRD" and the stage is "Deploy to PRD"
- **THEN** the stage is recognised as production
