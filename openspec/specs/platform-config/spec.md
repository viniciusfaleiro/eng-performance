# platform-config Specification

## Purpose
TBD - created by archiving change estrutura-cadastro. Update Purpose after archive.
## Requirements
### Requirement: AI detection convention is configured and persisted
The system SHALL persist the convention that marks a commit as AI-assisted
(strategy trailer/tag plus a detection regex).

#### Scenario: Save and read back the convention
- **WHEN** an admin saves a strategy and a detection regex
- **THEN** reading the convention returns the saved strategy and regex

### Requirement: Impediment convention is configured and persisted
The system SHALL persist the convention that marks a work item as impeded: the **reference name of
the Picklist field** whose value signals the impediment and names its reason. It SHALL be editable
by an administrator and SHALL survive a restart. The convention SHALL NOT carry a tag prefix.

A **default** convention SHALL be seeded on first boot with the field `Impediment`, so a team that
uses the common reference name gets the behaviour without configuring anything, and seeding SHALL
be idempotent. Leaving the field empty SHALL be a valid configuration meaning "no impediment
signal", in which case no flow figure changes.

#### Scenario: Save and read back the convention
- **WHEN** an admin saves a field reference name
- **THEN** reading the convention returns the saved field

#### Scenario: A default exists before anyone configures it
- **WHEN** the platform boots for the first time
- **THEN** the impediment convention already holds the field name `Impediment`

#### Scenario: An empty convention disables the signal
- **WHEN** an admin clears the field name
- **THEN** no work item is reported as impeded and the flow figures match what they were without the signal

