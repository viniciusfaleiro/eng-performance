## Why

Em HML, o cycle time dos times perdeu os motivos de espera: todo o tempo parado aparece como "fila
do board", embora os times preencham o campo de impedimento no Azure DevOps. A change
`impedimento-pelo-valor-do-campo` passou a ler o impedimento só por **um** campo Picklist, e o
default semeado (`Impediment`) não existe na organização. A org tem **dois** campos de impedimento:
`Custom.impediment` (toda a Credenciadora, pontualmente o Core Card) e `Custom.Impedimento` (Core
Card). Um único nome de campo não cobre a org.

## What Changes

- A convenção de impedimento passa a aceitar uma **lista** de reference names separados por vírgula,
  em ordem de prioridade (ex.: `Custom.impediment, Custom.Impedimento`). Espaços e entradas vazias
  são ignorados; lista vazia desliga o sinal.
- A linha do tempo considera todos os campos da lista: o item está impedido quando **qualquer** um
  tem valor diferente de vazio/"None", e o motivo de cada trecho é o valor do **primeiro campo da
  lista** setado naquele momento — um motivo por vez, sem dupla contagem.
- A chave do `/updates` é comparada com os nomes configurados **sem diferenciar maiúsculas**.
- O default semeado vira `Custom.impediment, Custom.Impedimento`, e uma migration troca o valor
  exato `Impediment` (o default antigo, gravado em HML) pelo novo default.
- A API de admin mantém `fieldName` (string) — clientes não quebram. A tela Admin › Impedimento
  explica a lista e mostra o default como placeholder.
- As explicações deixam de falar de "o campo" no singular.

## Capabilities

### New Capabilities

### Modified Capabilities
- `impediment-signal`: o sinal vem de uma lista priorizada de campos, com match case-insensitive.
- `platform-config`: a convenção guarda uma lista; novo default e migração do default antigo.
- `metric-explanation`: os textos citam os campos de impedimento configurados.

## Non-goals

- Validar os nomes contra a API de campos do ADO (`_apis/wit/fields`) — follow-up registrado no
  design.
- Reprocessar automaticamente o histórico: o `detail` do `raw_event` só é reescrito na ingestão, e
  o backfill completo continua sendo passo de operação.
- Mudar o cálculo da quebra da espera (`ImpedimentBreakdown`) — a invariante "motivos somam o tempo
  impedido" se mantém.

## Impact

- `core/domain`: `ImpedimentConvention` (lista parseada).
- `adapters/out-ado`: `ImpedimentTimeline` (vários campos, prioridade, case-insensitive) e testes.
- `adapters/out-persistence`: migration `V11` trocando o default antigo.
- `app/bootstrap`: `AdminFixtures` semeia o novo default.
- `adapters/in-web`: texto/placeholder da tela Admin › Impedimento.
- `core/application`: `ViewExplanations`, `MetricExplanations`.
- Métricas de Fluxo (PRD: cycle time e suas fases, Flow Efficiency) voltam a ter motivos depois do
  backfill completo.
