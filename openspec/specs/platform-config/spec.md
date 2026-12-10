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
The system SHALL persist the convention that marks a work item as impeded: a **list of reference
names of Picklist fields**, separated by commas and in priority order, whose values signal the
impediment and name its reason. Surrounding spaces and empty entries SHALL be ignored. It SHALL be
editable by an administrator and SHALL survive a restart. The convention SHALL NOT carry a tag
prefix, and the admin API SHALL keep exchanging it as a single `fieldName` string.

A **default** convention SHALL be seeded on first boot with `Custom.impediment, Custom.Impedimento`,
and seeding SHALL be idempotent. A platform still holding the previous default `Impediment` exactly
SHALL be moved to the new default; any other saved value SHALL be kept. An empty list SHALL be a
valid configuration meaning "no impediment signal", in which case no flow figure changes.

#### Scenario: Save and read back the convention
- **WHEN** an admin saves ` Custom.impediment , , Custom.Impedimento `
- **THEN** reading the convention returns `Custom.impediment, Custom.Impedimento`

#### Scenario: A default exists before anyone configures it
- **WHEN** the platform boots for the first time
- **THEN** the impediment convention already holds `Custom.impediment, Custom.Impedimento`

#### Scenario: The previous default is replaced
- **WHEN** the platform is upgraded with the convention holding exactly `Impediment`
- **THEN** the convention holds `Custom.impediment, Custom.Impedimento`

#### Scenario: A deliberate configuration is kept
- **WHEN** the platform is upgraded with the convention holding `Custom.Bloqueio`
- **THEN** the convention still holds `Custom.Bloqueio`

#### Scenario: An empty convention disables the signal
- **WHEN** an admin clears the field names
- **THEN** no work item is reported as impeded and the flow figures match what they were without the signal

