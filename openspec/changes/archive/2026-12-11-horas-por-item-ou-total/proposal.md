## Why

Os cards "De que a espera é feita" e "Cycle Time — fases (board)" respondem só "quanto disso há
num item típico" — Infra aparece como 0,3 h, a parte de um item. Para priorizar, o time quer a
outra leitura: **quanto tempo cada tema travou no período inteiro** (ex.: 300 h impactadas por
Infra). É essa soma que mostra o tamanho do problema e convence alguém a atacá-lo.

## What Changes

- Os dois cards ganham um **botão de ícone** que alterna entre duas leituras das mesmas fatias:
  - **Por item** (padrão, como hoje): a participação aplicada ao Cycle Time do card.
  - **Total no período**: as horas somadas sobre todos os itens do período, por fase e por motivo.
- O modo vigente aparece escrito ao lado do botão, e a escolha vale para os dois cards e
  persiste ao trocar período, nó e aba.
- No modo total, o card da Espera diz sobre quantos itens a soma foi feita, e o de fases diz que
  as horas são somadas nos itens do período.
- O endpoint de Fluxo passa a servir, em cada fase, as horas somadas sobre a população
  (`totalHours`), ao lado das horas por item. A espera por motivo já serve a soma
  (`populationHours`) e a participação de cada motivo.
- O card de Cycle Time passa a mostrar o valor em **horas** em vez de fração de dia (`0,9 dia` →
  `21 h`), que é ruim de ler.
- No drawer da Espera, clicar num motivo filtra os itens considerados no cálculo; a API de itens
  passa a servir as horas impedidas de cada item por motivo.
- O seletor "Itens" troca "Contêineres"/"Folhas" por "Features"/"Tasks".
- As explicações das fases e da quebra da Espera descrevem as duas leituras.

## Capabilities

### New Capabilities

### Modified Capabilities
- `flow-dashboard`: os cards de fases e de espera alternam entre horas por item e total no período.
- `metric-explanation`: as explicações dizem o que cada leitura significa.

## Non-goals

- Mudar o cálculo das fases ou da quebra por motivo: as participações são as mesmas nas duas leituras.
- Levar o modo total para os gráficos de evolução (12 períodos), o painel individual ou a gaveta
  da Espera.
- Comparar o total entre períodos ou times como sinal de piora: o total cresce com o volume
  entregue, e o card diz isso.

## Impact

- `core/application`: `PhaseSlice` ganha `totalHours`; `FlowDashboardService` a preenche;
  `ViewExplanations`.
- `adapters/in-web`: `PhaseDto` com `totalHours`; SPA (`static/index.html`) com o botão e as duas
  leituras nos dois cards.
- Métricas do PRD afetadas na apresentação: Cycle Time (fases) e a Espera por motivo de impedimento.
