## ADDED Requirements

### Requirement: Heatmap cells do not rely on colour alone and rows are never invented
Each heatmap cell SHALL mark the best and the worst of its column with a symbol in addition to
the colour, and the screen SHALL render only the rows served for the caller's scope: when no row
is served it SHALL say so instead of listing structure members with placeholder values.

#### Scenario: Best and worst carry a symbol
- **WHEN** the heatmap is rendered with at least two rows
- **THEN** the best cell of a column shows an upward mark and the worst a downward mark, besides their colours

#### Scenario: No served rows
- **WHEN** the heatmap response has no rows for the caller
- **THEN** the table states there is nothing to compare at this level and shows no names or values
