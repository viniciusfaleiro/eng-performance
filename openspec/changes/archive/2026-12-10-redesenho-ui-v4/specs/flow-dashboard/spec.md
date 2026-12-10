## ADDED Requirements

### Requirement: The Fluxo screen opens with production delivery and a reading of the period
The served Fluxo screen SHALL show, as its first block, the node's four DORA metrics (value, tier
and evolution) with a link to the DORA view, followed by a one-sentence reading of the period
built only from served data: the cycle time in days, the share of it that was waiting, the largest
declared impediment reason when there is one, and the largest phase. Without served phase data
the sentence SHALL NOT be shown.

#### Scenario: DORA summary comes first
- **WHEN** the Fluxo screen is rendered for a node
- **THEN** the "Entrega em produção (DORA)" block is the first item of the page content

#### Scenario: Reading is built from served data
- **WHEN** the Fluxo dashboard returned cycle time and the three phases for the node
- **THEN** the sentence states the cycle time in days and the waiting share, and offers a link that opens the waiting breakdown

#### Scenario: No phases, no sentence
- **WHEN** the dashboard returned no phase data for the period
- **THEN** no reading sentence is rendered

### Requirement: The Fluxo screen shows phases over time and the waiting composition
The served Fluxo screen SHALL show the cycle time of the last twelve periods split into waiting,
active and review, in days per delivered item, and SHALL show on the page what the waiting time
of the period was made of (impeded versus board queue, and the hours per reason), keeping the
drawer with the considered items. It SHALL list every Fluxo metric with its value, the previous
period, the evolution and the twelve-period series, each row opening the metric's detail.

#### Scenario: Phases of twelve periods
- **WHEN** the series of cycle time and of the three phases are available
- **THEN** each period is drawn as one column split into the three phases whose total is that period's cycle time

#### Scenario: Waiting composition on the page
- **WHEN** the dashboard returned the impediment breakdown
- **THEN** the page shows the impeded and queue shares and the hours of each reason, and a link opens the considered items

#### Scenario: Every metric is listed and opens its detail
- **WHEN** the user activates a row of the metrics table
- **THEN** the metric's detail drawer opens with definition, current and previous values, evolution and considered items
