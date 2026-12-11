## 1. Régua no backend (domain → application)

- [x] 1.1 `Tier.score()/ofScore()` e `PageBadge` (média arredondada para baixo, teto pior+1, mínimo de 2 métricas) no domínio, com `PageBadgeTest`.
- [x] 1.2 Faixas de Fluxo (Cycle Time, Lead Time de fluxo, Flow Efficiency) e de IA (adoção, % de commits, impacto) em `ReportBands`, aplicadas às definições do `MetricCatalog` ao lado das DORA; constantes do Throughput relativo.
- [x] 1.3 `ReportGrader` (faixa fixa com amostra mínima, contagem, Throughput vs. mediana dos 6 anteriores — proporcional aos dias decorridos em período em andamento —, impacto de IA com as duas coortes, selo da página) com `ReportGraderTest`, incluindo os casos de amostra pequena.
- [x] 1.4 `ExecutiveReportUseCase` + `ExecutiveReportService` (três páginas; Fluxo/IA com a seleção, DORA sem filtro) com `ExecutiveReportServiceTest`; bean no `MetricsWiring`.

## 2. API (adapter-in-web)

- [x] 2.1 `GET /api/reports/executive` (`ExecutiveReportController` + `ReportDtos`): selo, faixa, motivo, amostra e cortes na unidade do valor; 403 fora do escopo; 400 para nó de pessoa.
- [x] 2.2 `ExecutiveReportApiTest`: campos, página sem selo, seleção repassada, gestor no próprio time × fora do escopo, pessoa recusada.

## 3. SPA — faixa DORA só do servidor

- [x] 3.1 Remover `tierOf` e usar a faixa do servidor em card, painel de classificação, gaveta, Tendências e contagem de "Elite"; sem faixa do servidor, sem selo.

## 4. SPA — relatório

- [x] 4.1 `static/css/report.css` (páginas 1920×1080 sob `.rep`, regras de impressão) e `static/js/report.js` (renderer: cabeçalho, selo + escala, cards, gráficos de 12 períodos com a linha da próxima faixa, painel com × sem IA, rodapé).
- [x] 4.2 "O que melhorar" por frases de modelo (pior faixa, maior piora em 12 períodos, espera/impedimento em Fluxo, o que manter em DORA/IA) e texto de "sem recomendação".
- [x] 4.3 Página de Fluxo: maiores impedimentos em horas totais do período (até 5 + "Outros" + "Fila do board", % da espera, "N de M itens com sinal") e o texto para quando não há sinal.
- [x] 4.4 Botão "Relatório executivo" ao lado do "PDF": busca os dados da seleção atual, monta as 3 páginas e abre a impressão com `@page` 16:9 injetado só nesse momento; o botão "PDF" segue em A4.
- [x] 4.5 Frequência: cabeçalho, "vs. dia/semana/mês anterior", rótulos dos 12 períodos e aviso de amostra pequena no Diário; filtros escritos como "Features"/"Tasks"; Cycle Time em horas.
- [x] 4.6 Linha de cobertura só para admin (lida de `/api/admin/ado/stats`); ausente para os demais.

## 5. Verificação no app rodando (porta 8082)

- [x] 5.1 Exportar em Diário, Semanal e Mensal, para um time e para "Visão geral", como admin: cada PDF é um arquivo único com exatamente 3 páginas paisagem 16:9 (contagem conferida), sem página em branco nem conteúdo cortado.
- [x] 5.2 Exportar como gestor e como colaborador: sem linha de cobertura; fora do escopo o relatório não é gerado (403).
- [x] 5.3 Conferir no PDF a lista de impedimentos da página de Fluxo (horas, % e "N de M itens") e o caso sem sinal.
- [x] 5.4 Conferir que o botão "PDF" continua imprimindo a tela em A4 depois de um relatório, e que as faixas DORA da tela batem com as do servidor.

## 6. Fechamento

- [x] 6.1 Rodar `./gradlew spotlessApply && ./gradlew build` e garantir **BUILD SUCCESSFUL**.
