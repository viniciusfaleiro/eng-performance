## Context

`AdoEventSource.fetchRepoActivity` lê `GET {repo}/commits?searchCriteria.fromDate=…&$top=1000` sem
`itemVersion`. A lista inclui os commits das refs de PR (`refs/pull/<n>/merge`), que o ADO recria a
cada push no PR para checar conflito e rodar o build de validação. Esses commits entram como COMMIT do
autor do PR e são lidos por `commit_count`, `ai_share`, `ai_adoption`, volume por pessoa e pela
descoberta de identidades (`IdentityService.reload`, que deriva tudo de `raw_event`).

## Decisions

### D1 — Critério por mensagem, não por branch

O critério estrutural (listar `refs?filter=heads/` e ler `commits?searchCriteria.itemVersion.version=
<branch>` para cada branch, deduplicando quem aparece em várias) custa **1 + B requisições por
repositório por sync**, onde B é o número de branches — dezenas em repositórios com branches de
feature abertas, contra **1** hoje; e cada branch longa repete os mesmos commits já lidos. O
critério por mensagem custa **zero** requisições: a primeira linha do merge de teste é gerada pelo ADO
num formato fixo, "Merge pull request <n> from <origem> into <destino>", que um commit humano
praticamente nunca escreve (o merge local é "Merge branch …"; o de conclusão é "Merged PR <n>: …").
O filtro roda antes de `CommitComments.full`, então o merge de teste truncado também não custa a
requisição de recarga.

### D2 — Descartar na ingestão, limpar com migração

Descartado na ingestão, o commit não chega a `raw_event` e some de todas as leituras de uma vez —
métricas, visão individual e descoberta de identidades — sem filtro espalhado no motor. Os já gravados
saem pela V13 (`DELETE … WHERE type='COMMIT' AND detail->>'summary' ~ '^Merge pull request …$'`),
porque o reprocessamento só faz upsert. O `commit_count` das identidades é recalculado no próximo
"Recarregar identidades".

### D3 — Normalizar o stage no domínio e na comparação

`Repository` e `Team` guardam a regra com as pontas aparadas e cada sequência de espaço em branco
(`\s+`, inclusive `\n` e `\t`) trocada por um espaço. `AdoMapper.matchesProduction` aplica a mesma
normalização às duas pontas antes de comparar (igualdade ou contém, sem diferenciar maiúsculas). A V13
normaliza só as linhas sujas; o Postgres `btrim` apara só espaço, então as pontas saem por regex.

### D4 — Builds em páginas pelo término

`_apis/build/builds` devolve no máximo `$top` itens e a próxima página vem num header
(`x-ms-continuationtoken`) que o `AdoRestClient` não expõe. Em vez de mudar o cliente, a leitura pede
`queryOrder=finishTimeAscending&$top=1000` e, com a página cheia, pede a próxima a partir do último
`finishTime` visto, ignorando ids repetidos (o build da fronteira volta). Custa uma requisição a mais
a cada 1000 builds.

## Risks / Trade-offs

- Um commit humano com a primeira linha exatamente no formato do ADO seria descartado. Aceito: o
  formato é gerado pela ferramenta e o custo do critério estrutural é alto.
- Com `minTime` por término, um build ainda em andamento no sync fica para o próximo sync — o mesmo
  que já acontecia com o stage de produção sem resultado.
- Fora de escopo: merges locais de 2 pais ("Merge branch …") no denominador do `ai_share`.
