## Context

`ImpedimentTimeline.changes()` lê `fields[<fieldName>]` com match exato. HML tem `Impediment`
gravado (default semeado), campo que não existe na org; os campos reais são `Custom.impediment`
(Credenciadora, 101 itens impedidos em 180 dias) e `Custom.Impedimento` (Core Card, 10 itens), ambos
Picklist com os valores Infra, Business, Parceiro, Devops, Cyber, AppSec. O formato do `/updates` já
é o que o código espera (ex.: `Custom.impediment: None → Parceiro → Infra → Parceiro`); só a chave
diverge.

## Goals / Non-Goals

**Goals:** cobrir a org inteira com uma configuração; manter um motivo por vez; não quebrar a API.

**Non-Goals:** validar nomes contra o ADO; mudar o schema; mudar a leitura (`ImpedimentBreakdown`).

## Decisions

1. **Lista em texto, sem mudança de schema.** `impediment_convention.field_name` (VARCHAR(200))
   guarda a lista como texto. O default tem 37 caracteres; 200 comporta várias entradas, então a
   coluna não muda. O domínio parseia: `ImpedimentConvention(String fieldName)` normaliza o texto
   para `a, b` (sem espaços extras nem vazios; `null` se vazio) e expõe `fieldNames()` como lista.
   `enabled()` = lista não vazia. Persistência e DTO seguem com a string — nenhum cliente quebra.
2. **Prioridade pela ordem da lista.** Em cada trecho, o motivo é o valor do primeiro campo setado.
   Alternativa descartada: contar os dois motivos ao mesmo tempo — dobraria horas e quebraria a
   invariante "motivos somam o tempo impedido" de que `hoursByReason` depende.
3. **Uma varredura sobre as mudanças de todos os campos.** Cada mudança carrega o índice do campo;
   o estado é um vetor de valores, semeado pelo `oldValue` da primeira mudança de cada campo. As
   mudanças são ordenadas por instante; entre duas mudanças o trecho vai para o motivo vigente. A
   ponta aberta corre até `now`, como antes.
4. **Match case-insensitive** com `Locale.ROOT`: `Custom.Impediment` configurado casa com a chave
   `Custom.impediment` do `/updates`. Os dois campos reais diferem por mais que caixa
   (`impediment` × `Impedimento`), então não colidem.
5. **Migração do default antigo.** `AdminFixtures` só semeia com a convenção desligada, e HML já
   tem `Impediment`. A migration `V11` troca **só** o valor exato `Impediment` pelo novo default,
   para não sobrescrever uma configuração intencional.

## Risks / Trade-offs

- [Um nome errado na lista não dá erro, só não detecta] → follow-up de validar contra
  `_apis/wit/fields`; a tela explica que é o reference name.
- [Histórico já ingerido segue sem motivo] → backfill completo pós-deploy (passo de operação no PR).

## Migration Plan

Deploy → `V11` ajusta a convenção → conferir Admin › Impedimento → backfill completo → validar no
time Plataforma (Nov/2026) que aparecem motivos como Parceiro e Infra. Rollback: reconfigurar o
campo pela tela; a migration só altera um valor de configuração.

## Open Questions / Follow-ups

- Validar os reference names configurados contra a API de campos do ADO (`_apis/wit/fields`) e
  avisar na tela quando um nome não existe na org.
