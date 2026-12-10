## MODIFIED Requirements

### Requirement: Impediment is recognised from the configured picklist field
The system SHALL recognise that a work item was impeded from the item's own change history, using
the configured **list of Picklist fields** (by reference name, in priority order, e.g.
`Custom.impediment, Custom.Impedimento`). The item SHALL be impeded while **any** field of the list
holds a value that is neither empty nor "None" (case-insensitive). The field names SHALL be
configuration, not compiled-in values, because the fields are custom per organisation and one
organisation may use more than one. The history's field keys SHALL be matched against the
configured names **case-insensitively**. Tags SHALL NOT be read as an impediment signal.

Each field's value before its first recorded change SHALL be taken from that change's `oldValue`,
and a value still in force on the last revision SHALL run to the read instant.

#### Scenario: The field marks the time as impeded
- **WHEN** a configured field is set to a value other than empty or "None" and later cleared
- **THEN** the interval between the two changes is impeded time

#### Scenario: Either field of the list is a signal
- **WHEN** the list is `Custom.impediment, Custom.Impedimento` and an item only ever sets `Custom.Impedimento`
- **THEN** the time it was set is impeded time

#### Scenario: Field names match regardless of letter case
- **WHEN** the configured name is `custom.IMPEDIMENT` and the history carries `Custom.impediment`
- **THEN** the field is read as configured

#### Scenario: "None" is not an impediment
- **WHEN** a configured field holds "None" (in any letter case)
- **THEN** the time is not impeded by that field

#### Scenario: Tags are not a signal
- **WHEN** a work item carries a tag such as `Impedimento:infra` and the configured fields are empty
- **THEN** no time is recognised as impeded

#### Scenario: An empty convention recognises nothing
- **WHEN** the list of field names is empty
- **THEN** no time is recognised as impeded and every flow figure is exactly what it was before the signal existed

### Requirement: Impeded time is attributed to the reason the team wrote
The **reason** for an impediment SHALL be the **value of the first field of the list that is set**
at that moment — a field holding `Infra` yields the reason `Infra`. When two fields are set at the
same time, the field earlier in the list SHALL prevail, so there is one reason at a time and the
impeded hours are never counted twice. When the reason in force changes without the item leaving
the impeded state, each stretch SHALL be attributed to the reason in force during it, and the item
SHALL remain impeded across the change. Reasons SHALL be compared case-insensitively and with
surrounding whitespace ignored, so the same value written differently is one reason, and SHALL be
reported back in the spelling the board used.

Reason attribution SHALL cover impeded time wherever it occurred inside the stretches the flow
counts, including time that was already waiting by state, because the breakdown has to account for
the whole waiting figure. The invariant SHALL hold: **the reasons of an item sum to its impeded
time**, and they never exceed the item's waiting hours.

#### Scenario: The reason is the field's value
- **WHEN** a work item has a configured field set to `Infra` while impeded
- **THEN** that impeded time is attributed to the reason `Infra`

#### Scenario: A changed value splits the stretch by value
- **WHEN** the field holds `Infra` for six hours and is then changed directly to `Cliente` for four hours before being cleared
- **THEN** six hours are attributed to `Infra`, four hours to `Cliente`, and the item was impeded for ten hours

#### Scenario: The first field of the list prevails
- **WHEN** `Custom.impediment` holds `Parceiro` and `Custom.Impedimento` holds `Infra` over the same four hours, with `Custom.impediment` first in the list
- **THEN** four hours are attributed to `Parceiro`, none to `Infra`, and the item was impeded for four hours

#### Scenario: The same reason written differently is one reason
- **WHEN** two intervals carry the values `Infra` and ` infra `
- **THEN** their time is attributed to a single reason

#### Scenario: Reasons never exceed the waiting total
- **WHEN** the reasons of an item are summed
- **THEN** the sum is at most the item's waiting hours
