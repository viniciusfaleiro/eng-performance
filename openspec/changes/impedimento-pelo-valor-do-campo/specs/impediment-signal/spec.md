## REMOVED Requirements

### Requirement: Impediment is recognised from a configurable field or tag
**Reason**: The team records impediments in a Picklist field whose value is the impediment type;
the tag signal is not used and kept every correctly-marked impediment in the "no reason" bucket.
**Migration**: The tag prefix is dropped from the convention. Impediments are recognised from the
configured field only (see "Impediment is recognised from the configured picklist field"); data
already ingested reflects the new rule after a full backfill.

## ADDED Requirements

### Requirement: Impediment is recognised from the configured picklist field
The system SHALL recognise that a work item was impeded from a single signal on the item's own
change history: the configured **Picklist field** (by its reference name, e.g. `Impediment` or
`Custom.Impediment`) holding a value that is neither empty nor "None" (case-insensitive). The
field's reference name SHALL be configuration, not a compiled-in value, because the field is custom
per organisation. Tags SHALL NOT be read as an impediment signal.

An item whose field already held a value when its history starts SHALL be impeded from the start of
that history, and a value still in force on the last revision SHALL run to the read instant.

#### Scenario: The field marks the time as impeded
- **WHEN** the configured field is set to a value other than empty or "None" and later cleared
- **THEN** the interval between the two changes is impeded time

#### Scenario: "None" is not an impediment
- **WHEN** the configured field holds "None" (in any letter case)
- **THEN** the time is not impeded

#### Scenario: Tags are not a signal
- **WHEN** a work item carries a tag such as `Impedimento:infra` and the configured field is empty
- **THEN** no time is recognised as impeded

#### Scenario: An empty convention recognises nothing
- **WHEN** the field name is not configured
- **THEN** no time is recognised as impeded and every flow figure is exactly what it was before the signal existed

## MODIFIED Requirements

### Requirement: Impeded time is attributed to the reason the team wrote
The **reason** for an impediment SHALL be the **value of the configured Picklist field** while the
item was impeded — the field holding `Infra` yields the reason `Infra`. When the value changes from
one reason to another without passing through empty or "None", each stretch SHALL be attributed to
the value in force during it, and the item SHALL remain impeded across the change. Reasons SHALL be
compared case-insensitively and with surrounding whitespace ignored, so the same value written
differently is one reason, and SHALL be reported back in the spelling the board used.

Reason attribution SHALL cover impeded time wherever it occurred inside the stretches the flow
counts, including time that was already waiting by state, because the breakdown has to account for
the whole waiting figure. The invariant SHALL hold: **the reasons of an item sum to its impeded
time**, and they never exceed the item's waiting hours.

#### Scenario: The reason is the field's value
- **WHEN** a work item has the field set to `Infra` while impeded
- **THEN** that impeded time is attributed to the reason `Infra`

#### Scenario: A changed value splits the stretch by value
- **WHEN** the field holds `Infra` for six hours and is then changed directly to `Cliente` for four hours before being cleared
- **THEN** six hours are attributed to `Infra`, four hours to `Cliente`, and the item was impeded for ten hours

#### Scenario: The same reason written differently is one reason
- **WHEN** two intervals carry the values `Infra` and ` infra `
- **THEN** their time is attributed to a single reason

#### Scenario: Reasons never exceed the waiting total
- **WHEN** the reasons of an item are summed
- **THEN** the sum is at most the item's waiting hours
