## ADDED Requirements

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
