## ADDED Requirements

### Requirement: Phases and waiting reasons switch between per-item and period-total hours
The "Cycle Time — fases (board)" and "De que a espera é feita" cards SHALL offer an icon button that
switches the hours they show between two readings of the same slices: **per item** (the default:
each slice's share applied to the Cycle Time shown) and **total in the period** (each slice's hours
summed over every item of the period's population). The shares SHALL be identical in both readings.
The current reading SHALL be written next to the button, SHALL apply to both cards at once and
SHALL persist across changes of period, node and tab. In the total reading the waiting card SHALL state
how many items the sum covers, and the phases card SHALL say the hours are summed over the period's
items.

The flow dashboard endpoint SHALL serve, for each phase, the hours summed over the population
(`totalHours`) alongside the per-item hours.

#### Scenario: Per item is the default
- **WHEN** a reader opens the Fluxo page for the first time
- **THEN** both cards show the hours per item, as the Cycle Time card does

#### Scenario: The button switches to the period total
- **WHEN** the reader presses the button in either card
- **THEN** both cards show each phase and each waiting reason as the hours summed over the items of the period, and the label next to the button says "total no período"

#### Scenario: A reason's total is its share of the summed waiting
- **WHEN** the summed waiting of the period is 1000 h and the reason Infra holds 30% of it
- **THEN** the total reading shows 300 h for Infra

#### Scenario: The shares do not change
- **WHEN** the reader switches between the readings
- **THEN** every slice keeps the same percentage

#### Scenario: The choice persists
- **WHEN** the reader switches to the total reading and then changes the period
- **THEN** the cards keep showing the total reading

#### Scenario: The endpoint serves the phase totals
- **WHEN** the flow dashboard is requested
- **THEN** each phase carries `totalHours`, the sum of its hours over the population, and the per-item hours are unchanged

### Requirement: The Cycle Time card reads in hours
The Cycle Time card on the Fluxo page SHALL show its value in **hours** (e.g. `21 h`), not as a
fraction of days, because a figure such as `0,9 dia` is hard to read. The change against the
previous period, the 8-period median line and the sparkline SHALL keep their meaning.

#### Scenario: A sub-day cycle reads in hours
- **WHEN** the Cycle Time of the period is 21.6 hours
- **THEN** the card shows `21,6 h` (or `22 h`) and not `0,9 dias`

### Requirement: A waiting reason filters the drawer's items
In the waiting drawer ("Espera — por que o item parou"), selecting a reason SHALL filter the list
"Itens considerados no cálculo" to the items that spent impeded hours on that reason, showing how
many items remain out of the total and each item's hours on that reason; selecting "Fila do board"
SHALL keep the items that waited beyond their impeded hours, and "Outros" SHALL keep the items of
any reason summed in it. Selecting the same reason again, or "Limpar filtro", SHALL show every item.
Each item served by the items endpoint SHALL carry its impeded hours by reason.

#### Scenario: Selecting a reason filters the items
- **WHEN** the reader selects "Infra" in the waiting drawer
- **THEN** only the items with impeded hours on Infra are listed, with "N de M itens com Infra" and each item's hours on Infra

#### Scenario: The queue keeps items that waited beyond their impediments
- **WHEN** the reader selects "Fila do board"
- **THEN** the items whose waiting exceeds their impeded hours are listed

#### Scenario: Clearing the filter
- **WHEN** the reader selects the selected reason again or "Limpar filtro"
- **THEN** every item considered in the calculation is listed again

### Requirement: The container selector reads Features and Tasks
The "Itens" selector SHALL label its options "Todos", "Features" (items that group work: Epic,
Feature and any item with ingested children) and "Tasks" (items that do not group others), and the
explanations SHALL use the same names. The filter's behaviour SHALL NOT change.

#### Scenario: The selector uses the new names
- **WHEN** a reader looks at the "Itens" selector
- **THEN** the options read "Todos", "Features" and "Tasks", with the same filtering as before
