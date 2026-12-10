## 1. Convenção como lista (domain → persistência → bootstrap)

- [x] 1.1 `ImpedimentConvention` parseia a lista separada por vírgula (trim, ignora vazios), normaliza o texto e expõe `fieldNames()`; `enabled()` = lista não vazia; constante do default. Testes em `ConfigTest`.
- [x] 1.2 Migration `V11` trocando `field_name = 'Impediment'` pelo novo default (coluna de 200 comporta a lista).
- [x] 1.3 `AdminFixtures` semeia `Custom.impediment, Custom.Impedimento`.

## 2. Linha do tempo com vários campos (adapter-out-ado)

- [x] 2.1 `ImpedimentTimeline` lê todos os campos da lista com match case-insensitive; impedido quando qualquer um está setado; motivo = primeiro campo setado na ordem; semente por campo pelo `oldValue` da primeira mudança.
- [x] 2.2 Testes: só `Custom.impediment`; só `Custom.Impedimento`; os dois ao mesmo tempo (prevalece o primeiro, sem dupla contagem); case-insensitive; lista com espaços e vazios; lista vazia desliga. Fixture e testes de fluxo com os nomes reais `Custom.*`.

## 3. Web e explicações

- [x] 3.1 Admin › Impedimento: texto explicando a lista em ordem de prioridade e o default como placeholder; API segue com `fieldName`.
- [x] 3.2 `ViewExplanations` e `MetricExplanations` deixam de citar "o campo" no singular.

## 4. Fechamento

- [x] 4.1 Conferir no app rodando a tela Admin › Impedimento e a migração do default antigo.
- [x] 4.2 Rodar `./gradlew spotlessApply && ./gradlew build` e garantir **BUILD SUCCESSFUL**.
