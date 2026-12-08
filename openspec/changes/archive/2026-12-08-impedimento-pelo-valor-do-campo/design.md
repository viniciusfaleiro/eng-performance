## Context

`ImpedimentTimeline` (adapter-out-ado) reconstrói, a partir do histórico de revisões do work item
(`/updates`, já baixado para os estados), dois sinais: o campo configurado, reduzido a um booleano
por `set(value)`, e as tags com prefixo, de onde sai o motivo. Os trechos impedidos são a união dos
dois sinais. As horas por motivo são calculadas fatiando a linha do tempo pelas fronteiras de cada
motivo e dividindo cada fatia entre os motivos que a cobrem. O tempo impedido sem tag vai para o
balde reservado `?`. `WorkItemFlow` grava o resultado no `detail` do `raw_event` como
`impeded:<motivo>`, `impeded_label:<motivo>` e `impeded_spans`. A leitura (`ImpedimentBreakdown`,
`ImpedimentReasons`) só consome essas chaves.

O time registra o impedimento num **Picklist**: o valor do campo é o próprio motivo. O valor do
campo, que hoje é descartado, passa a ser a única fonte.

## Goals / Non-Goals

**Goals:**
- Motivo = valor do campo, com cada trecho atribuído ao valor que estava valendo nele.
- Uma fonte só: remover a tag do domínio, da persistência, da API e da UI.
- Manter **o mesmo formato** do `detail` (`impeded:*`, `impeded_label:*`, `impeded_spans`), para que
  a leitura, as fases, o WIP e a distribuição individual não mudem.

**Non-Goals:**
- Reprocessar automaticamente o histórico; ler a lista de valores do Picklist na API de processos.
- Mexer em `ImpedimentBreakdown` além do necessário (ver Decisão 3).

## Decisions

### 1. A linha do tempo passa a ser "valor vigente por trecho"
O estado do sinal deixa de ser `(fieldOn: boolean, reasons: Set<String>)` e passa a ser um único
`String` com o motivo normalizado, ou `null` se não está impedido. Cada `Change` guarda
`newValue`/`oldValue` do campo. O valor de partida vem do `oldValue` da primeira mudança que tocou
o campo, como já é feito hoje em `seedField`. `record` grava o trecho em `blockedRaw` e em
`reasonRaw[motivo]`.

Como o Picklist tem **um valor por vez**, os trechos dos motivos são disjuntos por construção.
`hoursByReason` pode somar o recorte de cada motivo às janelas, sem `Intervals.slice` nem divisão.
Trocar de `Infra` para `Cliente` sem passar por vazio mantém o item impedido sem interrupção, porque
os trechos se encostam e `Intervals.union` junta os dois.

*Alternativa considerada:* manter o algoritmo de fatiar e dividir, que funcionaria igual com um
motivo por fatia. Rejeitada porque ele carrega uma regra (motivos simultâneos) que a fonte não
consegue mais produzir, e código sem caso real vira armadilha de manutenção.

### 2. Normalização do motivo
Reaproveita o `normalise` atual: minúsculas, espaços aparados, e troca dos caracteres que quebrariam
a chave do `detail` ou colidiriam com `?`. Assim o mesmo valor com grafia diferente vira uma chave
só. O rótulo exibido é a primeira grafia vista, como hoje em `labels.putIfAbsent`. Valor vazio ou
"None" significa que o item não está impedido (`set(value)` continua decidindo isso).

### 3. O balde "Sem motivo" deixa de ser produzido, mas a leitura continua tolerante
A ingestão não grava mais `impeded:?`, porque o campo marcado sempre traz o motivo. A leitura
(`ImpedimentBreakdown.slices`) **continua** sabendo exibir `?`, porque `raw_event` de antes do
backfill ainda pode conter essa chave. Remover esse tratamento faria o dado antigo aparecer como
um motivo literal chamado "?". O custo é um `if` que some quando o histórico for reprocessado,
o que está registrado como follow-up.

### 4. Remoção do prefixo ponta a ponta
- `ImpedimentConvention(String fieldName)`, com `enabled()` = `fieldName != null`.
- `PlatformConfigUseCase.saveImpedimentConvention(String fieldName)`.
- Migration `V10__impediment_convention_field_only.sql`: `ALTER TABLE impediment_convention DROP
  COLUMN tag_prefix;`. A linha `default` continua válida e o seeder segue idempotente.
- DTO e controller aceitam e devolvem só `fieldName`. Um `tagPrefix` enviado por cliente antigo é
  ignorado pelo Jackson, que não falha com propriedade desconhecida no Spring Boot padrão.
- A tela Admin › Impedimento fica com um input só e passa a explicar que o valor do Picklist é o
  motivo.

### 5. Explicações
`ViewExplanations` (fases e `impediment_reasons`) e `MetricExplanations` passam a citar o campo e o
valor dele, em vez de tags, "Sem motivo" e divisão entre motivos. A explicação da quebra ganha a
nota de histórico: o que foi ingerido antes mostra os motivos antigos até um backfill completo.

## Risks / Trade-offs

- [O histórico continua com os motivos antigos (tags e "Sem motivo") até o backfill] → a explicação
  avisa disso, e o passo de operação está na task final.
- [O reference name do Picklist diferente de `Impediment`, como `Custom.Impediment`] → continua
  configurável em Admin. O default cobre o caso comum.
- [Um Picklist que ganha um valor sem sentido de impedimento, como "Resolvido"] → contaria como
  impedido. Fora de escopo: a regra do usuário é "diferente de vazio ou None".
- [Remover a coluna `tag_prefix` é irreversível] → o valor só tem uso para o sinal removido. Um
  rollback recriaria a coluna vazia, sem perda que importe.

## Migration Plan

1. Deploy com a `V10`, que remove a coluna, e o novo adapter.
2. Conferir em Admin › Impedimento se o reference name do campo está correto.
3. Rodar a sincronização em modo **backfill completo**, para reescrever o `detail` dos work items
   ingeridos.
4. **Rollback:** reverter o deploy. A `V10` não é desfeita automaticamente, e o código antigo
   precisaria da coluna. Para isso, uma migration nova a recriaria como nula, e o sinal por tag
   ficaria desligado.

## Open Questions

Nenhuma bloqueante. Fica como follow-up remover o tratamento de `?` na leitura depois que o
histórico for reprocessado.
