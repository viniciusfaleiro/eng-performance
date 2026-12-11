# executive-report Specification

## Purpose
TBD - created by archiving change relatorio-executivo. Update Purpose after archive.
## Requirements
### Requirement: Fluxo and IA metrics are classified into tiers by fixed bands
The system SHALL classify into Elite / Alto / Médio / Baixo, in the backend and next to the DORA
bands: Cycle Time (≤ 72 h / ≤ 168 h / ≤ 336 h), Lead Time de fluxo (≤ 168 h / ≤ 504 h / ≤ 1080 h),
Flow Efficiency (≥ 40% / ≥ 25% / ≥ 15%), Adoção de IA (≥ 80% / ≥ 60% / ≥ 30%), % de commits com IA
(≥ 50% / ≥ 30% / ≥ 10%) and Cycle time mais rápido com IA (≥ 20% / ≥ 10% / ≥ 0%). The bands SHALL
be fixed cuts and SHALL NOT depend on other teams' values.

#### Scenario: Cycle time in hours
- **WHEN** a team's Cycle Time in the period is 96 h over 12 completed items
- **THEN** it is classified as Alto

#### Scenario: AI cohort slower than the other
- **WHEN** PRs with AI are 5% slower than PRs without AI, with PRs on both sides
- **THEN** the AI impact is classified as Baixo

#### Scenario: AI impact without a comparison
- **WHEN** every PR of the period is AI-assisted
- **THEN** the AI impact has no tier and is reported as having no comparison

### Requirement: Throughput is classified against the node's own history
Throughput SHALL be classified by the ratio between the period's count and the median of the six
previous periods at the same frequency: ≥ 110% Elite, ≥ 95% Alto, ≥ 80% Médio, otherwise Baixo.
When the period is a calendar bucket still in progress, the median SHALL be scaled to the elapsed
share of the period before the comparison. When the resulting reference is lower than 5 items,
Throughput SHALL have no tier.

#### Scenario: Above the own median
- **WHEN** a team delivered 44 items and the median of its six previous periods is 40
- **THEN** Throughput is classified as Elite

#### Scenario: A month in progress
- **WHEN** 10 of the 30 days of the month have run, the team delivered 15 items and the median of its six previous months is 40
- **THEN** Throughput is compared against 13.3 items and classified as Elite

#### Scenario: No base to compare against
- **WHEN** the median of the six previous periods is 1 item
- **THEN** Throughput has no tier and is reported as a small sample

### Requirement: Small samples are not classified
A median or ratio metric backed by fewer than 5 items, PRs, deploys or commits in the period SHALL
have no tier, SHALL be reported as "amostra pequena" and SHALL be left out of the page badge. A
count whose value is the measurement itself (Deployment Frequency) SHALL be classified regardless.

#### Scenario: Four completed items
- **WHEN** a team completed 4 items in the period
- **THEN** Cycle Time, Lead Time de fluxo and Flow Efficiency have no tier and read "amostra pequena"

#### Scenario: One deploy in a day
- **WHEN** the daily report covers a day with one deploy
- **THEN** Deployment Frequency is classified and Lead Time for Changes, CFR and MTTR are not

### Requirement: Each page has one badge derived from its metrics
Each report page (Fluxo, DORA, IA) SHALL carry one badge: the average of the tiers of its classified
metrics (Elite 4, Alto 3, Médio 2, Baixo 1) rounded down, capped at one tier above the worst
classified metric. With fewer than two classified metrics the page SHALL carry no badge and SHALL
say "Amostra insuficiente". The IA page's badge SHALL be labelled "Maturidade de adoção de IA".

#### Scenario: Average rounded down
- **WHEN** a page's metrics are Elite, Elite, Alto and Alto
- **THEN** the page badge is Alto

#### Scenario: Capped by the worst metric
- **WHEN** a page's metrics are Elite, Elite, Elite and Baixo
- **THEN** the page badge is Médio

#### Scenario: Not enough classified metrics
- **WHEN** only one metric of a page could be classified
- **THEN** the page shows "Amostra insuficiente" instead of a tier

### Requirement: The classification is served by an API under the caller's access scope
`GET /api/reports/executive` SHALL return, for the selected node, period, frequency, work types and
container filter, the three pages with their badges and, per metric, value, change against the
previous period, tier, the reason when there is no tier, the sample and the band cuts expressed in
the unit of the value. The node SHALL be checked against the caller's access scope exactly as the
dashboards do (403 outside the scope). DORA metrics SHALL ignore the work-type and container
filters, as on the DORA dashboard. The payload SHALL contain no per-person data.

#### Scenario: A manager and the own team
- **WHEN** a manager requests the report of a team they manage
- **THEN** the response is 200 with the pages fluxo, dora and ia

#### Scenario: Outside the scope
- **WHEN** a user requests the report of a node their access scope does not include
- **THEN** the response is 403, exactly as the dashboards answer for that node

#### Scenario: A person is not a report
- **WHEN** the report of a person node is requested
- **THEN** the response is 400 and no report is produced

#### Scenario: Bands in the unit of the value
- **WHEN** the monthly report of a 30-day period is requested
- **THEN** the Deployment Frequency cuts are served as deploys in the period (Elite from 30)

### Requirement: The executive report is exported as one three-page PDF
The SPA SHALL offer a "Relatório executivo" button next to the PDF button. Pressing it SHALL render
the report for the current selection and open the browser's print dialog, producing **one single
document with exactly three landscape 16:9 pages** — Fluxo, DORA, IA, in this order — with a page
break between pages, no page content split across sheets and no blank page. The existing PDF button
SHALL keep printing the current screen as before.

#### Scenario: One file, three pages
- **WHEN** the reader exports the report of a team and saves it as PDF
- **THEN** the result is one PDF file with exactly 3 pages, all landscape 16:9, one area per page

#### Scenario: The screen export is unchanged
- **WHEN** the reader presses the PDF button after having exported an executive report
- **THEN** the current screen is printed in A4 landscape, as before

### Requirement: Each page states the selection, the classification, the metrics and what to improve
Each page SHALL show: the area and node, the structure path, the period and the frequency; the
active filters, written with the names the app uses ("Features" / "Tasks"); what the numbers are
compared against; the generation date; the page badge with the four-step scale; every metric with
its value, tier (or the reason it has none), change against the previous period marked as better or
worse, and a chart of the last 12 periods with the cut of the next tier; and "O que melhorar", up to
three sentences built from fixed templates filled only with numbers of the selection. Cycle Time
SHALL be shown in hours. The report SHALL contain no per-person data.

#### Scenario: Sentences come from the data
- **WHEN** the worst-tier metric of the DORA page is Lead Time for Changes at 41 h and Elite is up to 24 h
- **THEN** "O que melhorar" states the 17 h missing to reach the next tier

#### Scenario: Nothing to recommend
- **WHEN** no template has data to fill in for a page
- **THEN** the page says there is no recommendation for the period instead of inventing one

### Requirement: The report follows the selected frequency
The report SHALL follow the selected frequency in its header, comparison wording ("vs. dia
anterior", "vs. semana anterior", "vs. mês anterior"), the 12 period labels and its texts. In the daily reading, when a metric
is left without a tier for its small sample, the page SHALL show a small-sample warning.

#### Scenario: Weekly
- **WHEN** the report is exported with Semanal selected
- **THEN** the header reads "Leitura semanal" and the changes read "vs. semana anterior"

#### Scenario: Daily with few items
- **WHEN** the report is exported with Diário selected and fewer than 5 items were completed that day
- **THEN** the Fluxo page warns that the day's sample is small

### Requirement: The Fluxo page shows the biggest impediments and the hours they took
The Fluxo page SHALL show the declared impediment reasons of the period in the period-total reading
— each reason's hours are its share of the waiting applied to the waiting hours summed over the
period's items — as a ranked list of up to five reasons, the remainder summed as "Outros", with the
hours and the percentage of the waiting, plus the "Fila do board" hours and the line "N de M itens
com sinal de impedimento". When no item carries an impediment signal the page SHALL say so instead
of showing an empty block. The page SHALL still fit one 16:9 page.

#### Scenario: Ranked reasons with hours
- **WHEN** the period's summed waiting is 1000 h and the reason Infra holds 30% of it
- **THEN** the Fluxo page lists Infra with 300 h and 30% of the waiting

#### Scenario: More than five reasons
- **WHEN** seven reasons were declared in the period
- **THEN** the five largest are listed and the other two are summed as "Outros"

#### Scenario: No impediment signal
- **WHEN** no item of the period carries an impediment signal
- **THEN** the page states that no item had a declared impediment

### Requirement: Coverage appears only to who already sees coverage
The attribution-coverage line in the report header SHALL be shown only to users who can already see
attribution coverage in the app (administrators) and SHALL be omitted for everyone else. The report
SHALL introduce no new access rule.

#### Scenario: Admin
- **WHEN** an administrator exports the report
- **THEN** the header shows the attribution coverage of the node

#### Scenario: Manager or contributor
- **WHEN** a manager or a contributor exports the report
- **THEN** the header has no coverage line

