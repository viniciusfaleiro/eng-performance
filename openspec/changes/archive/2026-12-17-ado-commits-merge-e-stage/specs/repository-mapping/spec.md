## ADDED Requirements

### Requirement: The production-stage rule is stored normalised
A repository's production-stage rule and a team's production-stage override SHALL be stored trimmed,
with every run of whitespace collapsed into one space; a blank rule SHALL be stored as absent. Rules
already stored with extra whitespace SHALL be normalised by a migration, leaving clean ones untouched.

#### Scenario: Registering a rule pasted with a line break
- **WHEN** an admin saves the rule "Deploy to   \n  PRD"
- **THEN** it is stored as "Deploy to PRD"
