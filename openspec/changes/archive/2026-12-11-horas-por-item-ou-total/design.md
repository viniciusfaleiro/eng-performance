## Context

As fases são a participação de cada uma na soma de horas da população (`PhaseComposition`),
aplicada ao Cycle Time do card. A soma bruta por fase já é calculada (`MetricsService.phaseHours`)
mas é descartada depois de virar participação. A quebra da Espera (`ImpedimentReasons`) já serve a
soma bruta (`populationHours`) e cada motivo com sua participação, e é escalada para a Espera do
card — da mesma definição e população de `waiting_time`, então a soma bruta da Espera nas fases e
na quebra é a mesma.

## Decisions

1. **Servir a soma da fase, não recalcular no front.** `PhaseSlice` ganha `totalHours` (a soma
   bruta que `FlowDashboardService` já tem em mãos) e `PhaseDto` a expõe. Alternativa descartada:
   o front multiplicar participação × algum total — não existe total servido para as fases, e
   inventá-lo seria um segundo número sem origem.
2. **Motivos totais = participação × `populationHours`.** É exatamente a fatia antes do
   `scaledTo`, sem novo campo na API. A fila do board é a fatia `queue` da mesma forma.
3. **Um modo para os dois cards, padrão "por item".** Os cards ficam lado a lado e explicam um ao
   outro; modos diferentes neles poriam duas escalas juntas sem aviso. O estado fica no estado da
   SPA e no `localStorage` (com `try/catch`), sobrevivendo a troca de período, nó e aba.
4. **Unidade do total em horas**, sem converter para dias: "300 h impactadas" é a leitura pedida e
   evita confundir com o "dias por item" do modo padrão. O card diz "somadas em N itens".
5. **Botão de ícone com rótulo do modo ao lado** (`aria-pressed`, `title` e `aria-label` descritivos),
   no cabeçalho de cada card.

## Risks / Trade-offs

- [O total cresce com o volume e pode ser lido como piora] → o card diz sobre quantos itens soma, e
  a explicação diz que o total serve para priorizar, não para comparar períodos.

## Migration Plan

Sem migração: campo novo no JSON (aditivo); clientes antigos ignoram.
