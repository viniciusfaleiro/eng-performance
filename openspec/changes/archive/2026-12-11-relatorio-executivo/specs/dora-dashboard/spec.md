## ADDED Requirements

### Requirement: The tier shown on screen is always the one the server computed
The served SPA SHALL display, for every DORA metric, only the benchmark tier returned by the
server, and SHALL NOT hold tier thresholds of its own. Where the server returned no tier for a node,
the screen SHALL show no tier instead of classifying the value itself.

#### Scenario: Card, drawer and trend agree
- **WHEN** a team's Lead Time for Changes is 100 h and the server classifies it as Alto
- **THEN** the DORA card, the metric drawer and the Tendências tile all show Alto

#### Scenario: No server tier, no badge
- **WHEN** a DORA value is displayed for a node the server returned no tier for
- **THEN** no tier badge is shown for it

## MODIFIED Requirements

### Requirement: DORA metrics are classified into benchmark tiers
The system SHALL classify each DORA metric value into a benchmark tier
(`ELITE`, `ALTO`, `MEDIO`, `BAIXO`) using global, direction-aware thresholds declared
with the metric. Metrics outside DORA SHALL be classified only where the product declares
its own bands for them (the Fluxo and IA metrics of the executive report), and those bands
SHALL NOT be presented as the DORA benchmark. Deployment Frequency SHALL
be classified on a normalized deploys-per-day value so the tier is independent of the
selected frequency bucket.

#### Scenario: A fast lead time is Elite
- **WHEN** Lead Time for a node is under 24 hours
- **THEN** it is classified as ELITE

#### Scenario: A poor change failure rate is Baixo
- **WHEN** Change Failure Rate for a node is above 45%
- **THEN** it is classified as BAIXO

#### Scenario: Deployment Frequency tier is frequency-independent
- **WHEN** the same underlying deploy rate is viewed at daily, weekly and monthly frequency
- **THEN** the Deployment Frequency tier is the same because it is normalized per day

#### Scenario: A metric with no declared bands has no tier
- **WHEN** a metric such as Work in Progress or PR Size is read
- **THEN** it has no tier
