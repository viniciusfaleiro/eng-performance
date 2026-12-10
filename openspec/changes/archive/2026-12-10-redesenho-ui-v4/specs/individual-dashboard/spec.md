## ADDED Requirements

### Requirement: The individual panel shows only served data
The served individual panel SHALL render every section — platform access, conventions, commit
calendar, PR assertiveness, delivery, cycle-time phases, code reviews and work-type distribution —
from data served for that person, and SHALL NOT fall back to generated values while loading or
when the request is denied. The cycle-time phases SHALL come from the engine for that person,
under the same access rule as the panel itself.

#### Scenario: Loading shows no generated numbers
- **WHEN** the panel's data has not arrived
- **THEN** the screen states that it is loading and shows no numbers

#### Scenario: Denied panel explains itself
- **WHEN** the server denies the panel for the selected person
- **THEN** the screen states that the panel opens only for the person and for who manages them

#### Scenario: Phases come from the engine
- **WHEN** the panel is rendered for a person the caller may view
- **THEN** the waiting, active and review hours shown are the ones the engine computed for that person
