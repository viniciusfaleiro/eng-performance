## 1. Commits de merge de teste do PR

- [x] 1.1 `AdoMapper.isPullRequestTestMerge` (primeira linha `^Merge pull request \d+ from \S+ into \S+$`) e descarte em `fetchRepoActivity` antes de recarregar a mensagem, com contagem no log.
- [x] 1.2 Testes: merge de teste gera zero eventos e nenhuma recarga; "Merged PR" com trailer de IA gera evento com IA; commit normal igual.

## 2. Stage de produção com espaços

- [x] 2.1 `Validation.singleSpaced` em `Repository.productionStage` e `Team.productionStageOverride`; teste de domínio.
- [x] 2.2 `AdoMapper.matchesProduction` normaliza as duas pontas; teste com espaços divergentes.

## 3. Builds paginados

- [x] 3.1 `_apis/build/builds` em páginas por `finishTime` crescente, sem repetir o build da fronteira; teste com 1001 builds.

## 4. Migração

- [x] 4.1 V13: apaga os COMMIT de merge de teste e normaliza `repository.production_stage` e `team.production_stage_override` sujos; teste Testcontainers (V12 → V13).

## 5. Fechamento

- [x] 5.1 Item da barra lateral ("Cartões") conferido: já corrigido na 0.0.30, sem outros ids derivados do nome.
- [x] 5.2 `./gradlew spotlessApply && ./gradlew build` com BUILD SUCCESSFUL.
