## ADDED Requirements

### Requirement: Archived nodes are listed only where they existed
The heatmap and the dashboards' child lists SHALL include an archived team or vertical in every
period that starts on or before its archive date, and SHALL omit it from periods that start after.

#### Scenario: Period before the archive date
- **WHEN** the heatmap of May is requested and a team was archived on 20/05
- **THEN** the team is a row

#### Scenario: Period after the archive date
- **WHEN** the heatmap of June is requested for the same structure
- **THEN** the team is not a row
