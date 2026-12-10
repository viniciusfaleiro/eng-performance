## ADDED Requirements

### Requirement: The shell offers one row of views with Fluxo first
The navigation shell SHALL present the views of a structure node as a single row of tabs —
Fluxo, DORA, Inteligência Artificial, then Tendências and Comparativo — and SHALL open on Fluxo.
The shell SHALL show, in the sidebar, the name and role of the signed-in account, the sign-out
action and the running version.

#### Scenario: Fluxo is the initial view
- **WHEN** a signed-in user opens the app on a structure node without choosing a view
- **THEN** the Fluxo view of that node is shown and its tab is marked as selected

#### Scenario: Signed-in account is identified
- **WHEN** the shell is rendered for a signed-in user
- **THEN** the sidebar shows that account's name and role next to the sign-out action

### Requirement: The interface has a dark and a light theme over the same tokens
The served interface SHALL define its colours as role tokens with a dark theme (the prototype's)
and a light theme, SHALL remember the user's choice, and SHALL redraw charts when the theme
changes. Fonts SHALL be served by the application itself, with no external request.

#### Scenario: Theme toggle redraws the charts
- **WHEN** the user toggles the theme
- **THEN** surfaces, text and every chart are rendered with the other theme's tokens and the choice persists across reloads

#### Scenario: No external font request
- **WHEN** the app is loaded
- **THEN** every font file is requested from the application's own origin
