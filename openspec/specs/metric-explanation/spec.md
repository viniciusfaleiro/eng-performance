# metric-explanation Specification

## Purpose
Explains to the reader how every number the platform displays is calculated — the rule applied, the
event it comes from, what is counted, what is deliberately excluded, the statistic used and a
concrete worked example — offered next to each value in the served UI and served from the metric
catalog as the single source, so no surface keeps its own copy of a definition. Created by
archiving change explicacao-de-metricas.
## Requirements
### Requirement: Every displayed number offers an explanation
The served UI SHALL show an information affordance next to every element that presents a metric
value — cards, charts, comparison cells, individual panels, distributions and coverage — and
opening it SHALL present how that number is calculated. The affordance SHALL be visible without
hovering and SHALL be reachable by keyboard.

#### Scenario: A metric card offers its explanation
- **WHEN** a user views a metric card on any dashboard
- **THEN** an information control is visible next to the metric name, and activating it opens the
  explanation for that metric

#### Scenario: A chart offers its explanation
- **WHEN** a user views a trend chart, the comparison heatmap, or a distribution panel
- **THEN** an information control is available and opens an explanation of what the visualisation
  shows and how its series are built

#### Scenario: Explaining is distinct from drilling down
- **WHEN** a user activates the information control on a card
- **THEN** the explanation opens, and the drilldown of the items behind the value remains reachable
  by its own separate gesture

### Requirement: The explanation states the rule, the source and the boundaries
An explanation SHALL state, in business language: the rule used to compute the value, which event
it is derived from, which events are counted, which are deliberately left out, and the statistic
applied. It SHALL also state the period the value covers and that a period keeps the team a person
belonged to at the time of the event.

An explanation SHALL additionally state **how the item is placed in time** — which date puts it in
the selected period, or, for a metric counted by interval, that the item is placed by the period its
work overlaps. Without it, two computations that differ entirely read as the same sentence: "items in
progress in the period" describes both "items whose last board change fell in the period" and "items
whose work overlapped the period", and the second is not what the first computes.

An explanation SHALL NOT describe behaviour the computation does not have. The explanation text and
the rule that produces the number SHALL be changed together, and a metric whose calculation changes
SHALL have its explanation reviewed in the same change — the text is a promise to the reader, and a
stale promise is worse than a missing one because nothing signals that it should be doubted.

#### Scenario: Reading an explanation
- **WHEN** a user opens the explanation of a delivery metric
- **THEN** it states the originating event, the population counted, what is excluded, and the
  statistic used to aggregate

#### Scenario: Attribution is explained
- **WHEN** a user opens the explanation of any metric attributed to people
- **THEN** it states that the value stays with the team the person belonged to when the event
  happened

#### Scenario: Placement in time is explained
- **WHEN** a user opens the explanation of a metric derived from work items
- **THEN** it states which date or interval puts an item inside the selected period

#### Scenario: A long-running item's duration is placed explicitly
- **WHEN** a user opens the explanation of a metric measured over completed items, such as Cycle Time
- **THEN** it states that the whole duration is attributed to the period in which the item was completed, even if the work spanned earlier periods

#### Scenario: An interval metric says it is not additive
- **WHEN** a user opens the explanation of a metric counted by interval overlap
- **THEN** it states that the same item can be counted in several periods and that a month is therefore not the sum of its days

### Requirement: The explanation includes a worked example
An explanation SHALL include a concrete worked example with illustrative numbers, showing the
inputs and the resulting value, so the rule can be understood without reading the definition
abstractly.

#### Scenario: Example of a median metric
- **WHEN** a user opens the explanation of a metric aggregated by median
- **THEN** it shows sample values and the resulting median, making clear that it is not an average

#### Scenario: Example of a ratio metric
- **WHEN** a user opens the explanation of a metric expressed as a percentage
- **THEN** it shows what the numerator and the denominator are, with sample numbers and the
  resulting percentage

### Requirement: Explanations are served from a single source
The system SHALL serve metric explanations from the metric catalog, and every surface that explains
a metric SHALL read from it. No surface SHALL carry its own copy of an explanation.

#### Scenario: The drawer and the information modal agree
- **WHEN** the same metric is explained in the drawer and in the information modal
- **THEN** both present the same text, because both read the catalog

#### Scenario: Explanation travels with the catalog
- **WHEN** a client reads the metric catalog
- **THEN** each entry carries its explanation alongside its key, label, unit and aggregation

### Requirement: No metric ships without an explanation
The system SHALL guarantee that every metric published in the catalog has a complete explanation,
and that no explanation refers to a metric that does not exist. This SHALL be enforced
automatically, so that adding a metric without explaining it fails the build.

#### Scenario: A metric added without explanation
- **WHEN** a new metric is added to the catalog and no explanation is written for it
- **THEN** the build fails identifying the metric that lacks an explanation

#### Scenario: An orphan explanation
- **WHEN** an explanation exists for a key that is not in the catalog
- **THEN** the build fails identifying the orphan explanation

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

### Requirement: The WIP explanation states what the count covers and why it is daily-only
The WIP explanation SHALL state that the count covers the stretch between the team taking an item on
and delivering it — queue included — that **impeded time is excluded**, that **containers are
counted unless the reader filters them out**, and that the figure is offered only at the daily
frequency because it cannot be summed across periods nor compared across periods of different
lengths.

It SHALL also state that the rule applies to what is ingested from now on, so a reader who compares
a recent period with an older one is told why the two were not measured the same way.

#### Scenario: The explanation describes the committed stretch
- **WHEN** a reader opens the WIP explanation
- **THEN** it states that an item counts from commitment to delivery, including time waiting in a queue

#### Scenario: The explanation states the impediment exclusion
- **WHEN** a reader opens the WIP explanation
- **THEN** it states that impeded stretches are not counted

#### Scenario: The explanation says why the metric is daily-only
- **WHEN** a reader opens the WIP explanation
- **THEN** it states that the figure is not additive and is therefore offered only at the daily frequency

#### Scenario: The explanation warns about history
- **WHEN** a reader opens the WIP explanation
- **THEN** it states that periods ingested before the rule changed were measured differently until reprocessed

### Requirement: The phase explanations state the population and the composition rule
The explanation of the cycle-time phases, and of each phase metric, SHALL state **which items are
counted** — completed items that entered a working state, with items closed without ever being
worked left out because they have no cycle — and **how the value is formed**: the share that phase
took of the counted items' time, applied to the Cycle Time shown above it, which is why the three
add up to the card.

A reader who cannot tell whether a phase is a median, a sum or a share has no way to judge whether
the phases disagreeing with the card is a bug or arithmetic, and that was exactly the doubt the
previous texts left.

#### Scenario: The explanation states the population
- **WHEN** a reader opens the explanation of the phase breakdown
- **THEN** it states that items closed without entering a working state are not counted, and why

#### Scenario: The explanation states why the phases sum to the card
- **WHEN** a reader opens the explanation of the phase breakdown or of a phase metric
- **THEN** it states that each phase is that phase's share of the counted items' time applied to the Cycle Time

### Requirement: The breakdown explanations describe both hour readings
The explanations of the cycle-time phases and of the waiting breakdown by reason SHALL describe the
two hour readings: per item (the share applied to the Cycle Time, comparable across periods and
teams) and total in the period (the hours summed over the period's items, useful to size and
prioritise a theme), and SHALL warn that the total grows with the number of items delivered.

#### Scenario: The phase explanation describes both readings
- **WHEN** a reader opens the explanation of the cycle-time phases
- **THEN** it states what the per-item and the total readings mean and that the total grows with volume

#### Scenario: The waiting explanation describes both readings
- **WHEN** a reader opens the explanation of the waiting breakdown by reason
- **THEN** it states that the total reading is each reason's share of the hours of waiting summed over the period's items

