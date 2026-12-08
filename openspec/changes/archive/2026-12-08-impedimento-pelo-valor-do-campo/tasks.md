## 1. Convenção só com o campo (domain → persistência → web)

- [x] 1.1 `ImpedimentConvention` fica só com `fieldName`; `enabled()` = campo configurado; atualizar `ConfigTest`.
- [x] 1.2 `PlatformConfigUseCase`/`PlatformConfigService.saveImpedimentConvention(fieldName)` sem prefixo; atualizar `PlatformConfigServiceTest` e `AdoSyncServiceTest`.
- [x] 1.3 Migration `V10__impediment_convention_field_only.sql` removendo `tag_prefix`; `ImpedimentConventionEntity` e `JpaPlatformConfigRepository` sem o campo.
- [x] 1.4 `AdminFixtures` semeia só o campo `Impediment` (idempotente).
- [x] 1.5 `ConfigDtos`/`ConfigController`: a convenção recebe e devolve só `fieldName`; atualizar `ImpedimentConventionApiTest`.

## 2. Motivo = valor do Picklist (adapter-out-ado)

- [x] 2.1 `ImpedimentTimeline`: o estado do sinal vira o valor normalizado do campo (ou nenhum), semeado pelo `oldValue` da primeira mudança; o trecho é gravado no motivo vigente; o rótulo é a grafia do board.
- [x] 2.2 Remover o parsing de tags, `TAGS`, `reasons(...)` e a divisão de motivos simultâneos; `hoursByReason` soma o recorte de cada motivo às janelas, sem produzir `?`.
- [x] 2.3 Testes do adapter (`FakeConfig` e testes da linha do tempo e de `WorkItemFlow`): valor vira motivo; "None" e vazio não impedem; troca `Infra → Cliente` divide o trecho por valor e não interrompe o impedimento; grafias diferentes do mesmo valor viram um motivo; tag sozinha não impede; os motivos somam o tempo impedido.

## 3. Leitura e explicações (application)

- [x] 3.1 `ImpedimentBreakdown` mantém o tratamento de `?` só para dado antigo (comentário dizendo por quê); nenhuma outra mudança de cálculo.
- [x] 3.2 `ViewExplanations` (fases e `impediment_reasons`) e `MetricExplanations`: trocar tag, "Sem motivo" e divisão por "o valor do campo de impedimento nomeia o motivo"; dizer que a troca de valor passa o tempo seguinte para o novo motivo; nota de histórico até o backfill completo.

## 4. Tela Admin › Impedimento (SPA)

- [x] 4.1 `adminImpediment` com um input só (reference name do campo) e texto explicando que o valor do Picklist é o motivo; o salvamento envia só `fieldName`.

## 5. Fechamento

- [x] 5.1 `grep -rn -i "tagPrefix\|tag_prefix\|Impedimento:" adapters core app` sem uso remanescente fora de migrations antigas.
- [x] 5.2 Conferir no app rodando a tela Admin › Impedimento e a gaveta da Espera, com comparação visual com o protótipo.
- [x] 5.3 Rodar `./gradlew spotlessApply && ./gradlew build` e garantir **BUILD SUCCESSFUL**.
- [x] 5.4 Avisar o usuário para rodar o backfill completo depois do deploy, para reprocessar o histórico.
