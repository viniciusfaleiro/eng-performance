## 1. Backend (application → web)

- [x] 1.1 `PhaseSlice` ganha `totalHours`; `FlowDashboardService` a preenche com a soma bruta da fase; testes do serviço.
- [x] 1.2 `PhaseDto` expõe `totalHours`; `FlowDashboardApiTest` cobre o campo.
- [x] 1.3 `ViewExplanations` (fases e `impediment_reasons`) descrevem as duas leituras e o aviso de volume.

## 2. SPA

- [x] 2.1 Estado do modo (padrão "por item", persistido em `localStorage` com try/catch) e botão de ícone com rótulo no cabeçalho dos dois cards.
- [x] 2.2 "Cycle Time — fases": no modo total, horas por fase = `totalHours`, com "somadas nos itens do período".
- [x] 2.3 "De que a espera é feita": no modo total, centro e motivos = participação × `populationHours`, fila incluída; texto do card com "somadas em N itens".

- [x] 2.4 Card de Cycle Time da página de Fluxo em horas, não em dias.
- [x] 2.5 `MetricDrilldownItem`/`DrilldownItemDto` com `impededHours` por motivo; testes do item e da API.
- [x] 2.6 Drawer da Espera: clicar no motivo (ou fila, ou Outros) filtra os itens considerados, com contagem, horas no motivo e "Limpar filtro".
- [x] 2.7 Seletor "Itens": Contêineres/Folhas → Features/Tasks, com as explicações usando os mesmos nomes.

## 3. Fechamento

- [x] 3.1 Conferir no app rodando (dados locais) os dois modos, nos dois cards, em 1440 e 390, tema escuro e claro, e que a escolha persiste ao trocar período.
- [x] 3.2 Rodar `./gradlew spotlessApply && ./gradlew build` e garantir **BUILD SUCCESSFUL**.
