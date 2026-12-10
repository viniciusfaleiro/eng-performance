## ADDED Requirements

### Requirement: Charts are drawn at the container's width from served values only
Every chart SHALL be drawn at the real width of its container, so axis text keeps the interface's
size on any screen, and SHALL be redrawn when the viewport is resized. A chart SHALL plot only
values served by the API: while the data is loading or absent it SHALL say so instead of drawing
placeholder values. A series SHALL be plotted in the same unit as the card of its metric.

#### Scenario: Chart follows the viewport
- **WHEN** the viewport width changes
- **THEN** each visible chart is redrawn at its container's new width with axis text at the same size

#### Scenario: No placeholder values
- **WHEN** the series of a chart has not arrived or the API published none
- **THEN** the chart area states that it is loading or has no data and draws no bars

#### Scenario: Ratio series read as percentages
- **WHEN** the series of a ratio metric such as flow efficiency is plotted
- **THEN** its values are shown as percentages, matching the metric's card
