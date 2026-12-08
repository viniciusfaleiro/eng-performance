## Why

O impedimento é registrado no Azure Boards por um **campo Picklist** (`Impediment`), cujo **valor é
o tipo do impedimento** (Infra, Cliente, Aprovação…). Hoje o sistema lê esse campo, mas só para saber
**se** o item travou: o valor é descartado, e o motivo vem de uma **tag com prefixo**
(`Impedimento:infra`), que o time não usa. O resultado é que todo o tempo impedido marcado do jeito
certo cai em "Sem motivo", e a quebra da Espera por motivo (PRD, métricas de Fluxo: cycle time por
fase e flow efficiency) não diz nada do que o time de fato registrou.

## What Changes

- **O campo Picklist passa a ser o único sinal de impedimento.** O item está impedido enquanto o
  campo tem valor diferente de vazio e de "None" (comparação sem diferenciar maiúsculas).
- **O motivo é o valor do campo.** Quando o valor muda (Infra → Cliente) sem passar por vazio, cada
  trecho vai para o motivo que estava valendo nele. A mesma grafia com maiúsculas ou espaços
  diferentes conta como um motivo só, exibido com a grafia do board.
- **BREAKING: o sinal por tag é removido.** O prefixo da tag sai da convenção, da API
  `/api/admin/impediment-convention`, da tela Admin › Impedimento e do banco (migration remove a
  coluna `tag_prefix`).
- **Somem as regras que só existiam por causa da tag.** O balde "Sem motivo" deixa de ser produzido
  na ingestão, porque o campo marcado sempre traz um valor. A divisão de um trecho entre motivos
  simultâneos também perde a razão de existir, porque o Picklist tem um valor por vez. A leitura
  continua tolerando o balde de dado antigo até o reprocessamento.
- **As explicações passam a dizer a nova regra:** o valor do campo nomeia a fatia, sem tag nenhuma.
- **O histórico só reflete a regra depois de reprocessado**: o detalhe por motivo é gravado na
  ingestão, então os dados já ingeridos mudam com um **backfill completo**, que já existe. Não há
  migração de dados.
- Continua igual: o impedimento como camada de espera sobre os estados, o recorte às janelas do
  fluxo, a exclusão do WIP e da distribuição individual, a reconstrução sem request extra ao ADO e
  a "Fila do board" como resíduo.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities
- `impediment-signal`: o reconhecimento passa a ser só pelo campo; o motivo passa a ser o valor
  do campo; saem a tag, o balde "Sem motivo" como regra de ingestão e a divisão entre motivos
  simultâneos.
- `platform-config`: a convenção persistida passa a ter só o reference name do campo; o default
  semeado é `Impediment`.
- `metric-explanation`: as explicações dizem que o valor do campo é o que nomeia o motivo, não a
  tag; a explicação da quebra deixa de citar a tag, o "Sem motivo" e a divisão entre motivos.

## Non-goals

- **Não manter a tag como sinal secundário**: a decisão é ter uma fonte só.
- **Não reprocessar o histórico automaticamente** nem criar migração de dados em `raw_event`: o
  backfill completo que já existe resolve.
- **Não ler a lista de valores do Picklist** na API de processos do ADO: os motivos são os valores
  que aparecem no histórico dos itens.
- **Não mexer** no cálculo das fases, do WIP, da flow efficiency nem na escala da quebra para a
  Espera exibida.

## Impact

- **domain**: `ImpedimentConvention` fica só com `fieldName`.
- **application**: `PlatformConfigUseCase` e `PlatformConfigService` sem o prefixo; textos de
  `ViewExplanations` e `MetricExplanations`.
- **adapter-out-ado**: `ImpedimentTimeline` lê o valor do campo como motivo e perde o parsing de
  tags e a divisão entre motivos.
- **adapter-out-persistence**: migration `V10` remove `impediment_convention.tag_prefix`; a entity e
  o repositório ficam sem o campo.
- **adapter-in-web**: DTO e controller da convenção sem `tagPrefix`; a tela Admin › Impedimento fica
  só com o campo.
- **bootstrap**: `AdminFixtures` semeia só o campo `Impediment`.
- **Operação**: depois do deploy, é preciso rodar um backfill completo para que os períodos já
  ingeridos mostrem os motivos.
