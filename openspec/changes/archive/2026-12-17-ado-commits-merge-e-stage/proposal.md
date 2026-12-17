## Why

Três defeitos confirmados no HML (0.0.29/0.0.30) distorcem números que o CIO lê:

- **Commits de merge de teste do PR inflam commits e derrubam o % de IA.** A ingestão lê
  `{repo}/commits` sem filtro de ref, então traz o commit `refs/pull/<n>/merge` que o Azure DevOps
  recria a cada push num PR aberto ("Merge pull request <n> from <origem> into <destino>", 2 pais,
  autor = quem abriu o PR). Na Plataforma em dez/2026 foram 495 desses commits: o card mostra 54% de
  commits com IA quando, sem eles, é 85%; a pessoa ganha volume que não é trabalho e a adoção cai.
- **Regra de stage de produção com espaços ou quebra de linha não casa com o pipeline.** 75
  repositórios ficaram com `"Deploy to   \n  PRD"` (colado), e os deploys de dez/2026 sumiram de todos
  os times. O dado foi corrigido à mão no HML; o código precisa impedir que volte.
- **A lista de builds não pagina.** Um projeto passou de 850 builds desde 01/11; acima do teto da
  chamada, deploys se perdem sem aviso.

(O clique em "Cartões" na barra lateral, terceiro item do mesmo relato, já foi corrigido na 0.0.30.)

## What Changes

- A ingestão de commits descarta o merge de teste do PR, reconhecido pela primeira linha da mensagem
  (`^Merge pull request \d+ from \S+ into \S+$`), antes de qualquer outra leitura. O merge de conclusão
  ("Merged PR <n>: …") continua, com a marca de IA da descrição.
- Migração V13 apaga os merges de teste já gravados (o reprocessamento faz upsert e não apaga nada).
- A regra de stage de produção é normalizada no domínio (pontas aparadas, qualquer sequência de
  espaços — inclusive quebra de linha e tab — vira um espaço), no repositório e no override do time;
  a comparação com o stage do pipeline normaliza as duas pontas. A V13 normaliza os valores gravados.
- A lista de builds é lida em páginas ordenadas pelo término, sem repetir o build da fronteira.

## Non-goals

- Ler commits só das branches reais (`refs?filter=heads/` + `itemVersion`) — ver design D1.
- Tirar do denominador do `ai_share` os merges legítimos de 2 pais feitos localmente ("Merge branch
  …", ~33/mês na Plataforma): decisão de produto, fica registrada para depois.

## Capabilities

### Modified Capabilities

- `ado-integration`: commits de merge de teste de PR não viram evento; builds paginados; stage casa
  com espaços divergentes.
- `repository-mapping`: a regra de stage de produção é guardada normalizada.

## Impact

- `adapter-out-ado` (`AdoEventSource`, `AdoMapper`), `domain` (`Repository`, `Team`, `Validation`),
  migração Flyway V13. Depois do deploy: Reprocessamento (6 meses) para regravar com a regra nova.
