# impediment-signal Specification

## Purpose
TBD - created by archiving change impedimento-como-espera. Update Purpose after archive.
## Requirements
### Requirement: Impeded time counts as waiting, not as work
Impeded time SHALL be an **overlay** over the state classification, never a replacement for it: the
item's states continue to classify its timeline as waiting, active, review or terminal, and the
portion of an **active or review** interval during which the item was impeded SHALL be moved to
**waiting**. Time already classified as waiting SHALL NOT be moved or counted again — it is already
waiting, and adding the overlay to it would report more hours than the item lived.

A board without a blocked column is the reason this exists: without the overlay an item parked for
days inside an active column is reported as pure work, which inflates Flow Efficiency and misstates
every phase of the cycle time.

#### Scenario: Impeded time inside an active state becomes waiting
- **WHEN** part of an interval in an active state was impeded
- **THEN** that part is reported as waiting time and the active time reports only the remainder

#### Scenario: A review interval entirely impeded reports no review time
- **WHEN** a whole interval in a review state was impeded
- **THEN** all of it is reported as waiting and none as review

#### Scenario: Impediment during a waiting state does not double count
- **WHEN** an item was impeded while already in a waiting state
- **THEN** the waiting time is unchanged, and the hours of the item still sum to its cycle

#### Scenario: The sum of the phases is preserved
- **WHEN** the overlay moves time between phases
- **THEN** the item's waiting, active and review hours still sum to the same total they did before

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

### Requirement: The signal costs no additional request to Azure DevOps
Reconstructing the impediment timeline SHALL reuse the work item's **change history already
fetched** for the state transitions. The system SHALL NOT issue an extra request per work item, per
field or per tag to read the signal, so enabling the convention does not change the cost of a sync.

#### Scenario: Enabling the convention does not add requests
- **WHEN** a sync runs with the convention configured and again with it empty
- **THEN** the number of requests to Azure DevOps is the same

### Requirement: Impeded time counts as neither work nor work-in-progress
The time an item spent impeded SHALL NOT count as the person's working time in the individual
panel's distribution, since it is time the item stood still. It SHALL NOT count as work in progress
either: work-in-progress measures what the team has taken on and not delivered, and a blocked item
is not being delivered towards while it is blocked.

The **recorded intervals** of an item being worked on SHALL remain untouched by the signal — the
impeded stretches are recorded apart, and each reading subtracts them for itself. That is what keeps
one reading's decision from silently becoming another's: the individual distribution subtracts them
from the hours it prorates, and work-in-progress reads the committed stretch, which already excludes
them.

#### Scenario: Impeded time leaves the person's working hours
- **WHEN** an item of a person was impeded during part of its in-progress time
- **THEN** the distribution reports only the time that was not impeded

#### Scenario: Impeded time leaves work-in-progress
- **WHEN** an item is impeded for a whole period
- **THEN** it is not counted as work in progress for that period

#### Scenario: The recorded intervals are unchanged
- **WHEN** the impediment signal is read for an item
- **THEN** the intervals recorded for the item being worked on are exactly what they were, and the impeded stretches are recorded apart from them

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

