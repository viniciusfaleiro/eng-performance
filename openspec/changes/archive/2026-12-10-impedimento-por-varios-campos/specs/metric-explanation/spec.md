## MODIFIED Requirements

### Requirement: The explanations state the impediment rule where it changes a number
Every explanation whose number the impediment overlay changes SHALL describe the rule: the phase
breakdown, the waiting, active and review phase metrics, the Flow Efficiency and the individual
panel's work distribution. The explanation SHALL say that impeded time is reported as waiting
wherever it occurred, and SHALL tell the team what produces a reason — the **value chosen in one of the
configured impediment fields**, the first of the list prevailing when more than one is set — since the breakdown's usefulness depends on the team filling it in.

An explanation that still describes only the board's columns is worse than missing, because the
reader has no way to tell that the rule moved.

#### Scenario: The phase explanation describes the overlay
- **WHEN** a reader opens the explanation of the cycle-time phase breakdown
- **THEN** it states that time the item was impeded is reported as waiting even inside an active column

#### Scenario: Flow Efficiency explains why it dropped
- **WHEN** a reader opens the Flow Efficiency explanation
- **THEN** it states that impeded time counts on the wait side of the ratio

#### Scenario: The team learns what to write
- **WHEN** a reader opens the explanation of the phase breakdown
- **THEN** it states that the value chosen in the impediment fields is what names the reason in the breakdown, that the first field of the list prevails, and does not mention tags

#### Scenario: The individual distribution explains the exclusion
- **WHEN** a reader opens the explanation of the individual work distribution
- **THEN** it states that impeded time is not counted as work

### Requirement: The impediment breakdown has its own explanation
The breakdown of waiting time by impediment reason SHALL carry an explanation of the same shape as
every other, describing that a reason is the value of the first configured impediment field that is set, that a change of value
moves the following time to the new reason, what the residual means, and that the parts add up to
the waiting figure shown on the board. It SHALL also state that periods ingested before this rule
show the old reasons until a full backfill reprocesses them.

#### Scenario: The breakdown is explainable
- **WHEN** a reader opens the information affordance on the impediment breakdown
- **THEN** an explanation is shown covering the value of the impediment fields, in list order, as the source of the reasons, the change of value, the residual, and the fact that they sum to the waiting figure on the board

#### Scenario: The explanation warns about history
- **WHEN** a reader opens the explanation of the impediment breakdown
- **THEN** it states that periods ingested before the rule changed keep the old reasons until reprocessed by a full backfill
