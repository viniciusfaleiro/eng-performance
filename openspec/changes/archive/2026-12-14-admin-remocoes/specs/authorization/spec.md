## ADDED Requirements

### Requirement: Managing an archived node grants nothing
The access scope SHALL NOT grant a team, its members' individual views or a vertical to an account
only because its person is recorded as manager of an archived team or vertical. Admin endpoints,
including removal, archive, impact preview and audit, SHALL remain admin-only.

#### Scenario: Manager of an archived team
- **WHEN** the scope is resolved for a person recorded as manager of an archived team they do not belong to
- **THEN** the team and its members' individual views are outside the scope

#### Scenario: Non-admin calling a removal
- **WHEN** a manager calls the endpoint that removes a person from a team
- **THEN** the request is denied
