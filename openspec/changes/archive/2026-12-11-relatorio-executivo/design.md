## Context

O design visual foi aprovado pelo usuário (três páginas 1920×1080, claras, com selo de
classificação no topo, quatro métricas com gráfico de 12 períodos e "O que melhorar"). As perguntas
em aberto sobre a régua não foram respondidas; as decisões abaixo marcadas **(padrão, revisável)**
são os padrões adotados e podem ser trocadas sem refazer a estrutura — todas vivem em um lugar só.

Hoje só DORA tem `TierBands` (`MetricCatalog`), classificadas por `Benchmark`/`Tier` no domínio. A
SPA é um `index.html` com JS inline (IIFE) e `css/app.css`, sem build e sem CDN.

## Goals / Non-Goals

**Goals:** um PDF único de 3 páginas a partir da seleção atual; régua de Fluxo e IA no backend;
nenhum limiar na SPA; nada de dado por pessoa; mesmas regras de acesso de hoje.

**Non-Goals:** ver `proposal.md`.

## Decisions

### D1. A régua mora no backend; a SPA só desenha
Faixas fixas → `ReportBands` (application, mesmo pacote do `MetricCatalog`), aplicadas às
definições do catálogo com o mesmo `MetricDefinition.graded(TierBands)` das DORA: quem lê o catálogo
recebe a métrica já com a faixa. Ficam em classe própria, e não na lista do catálogo, porque o
arquivo do catálogo está no teto de 400 linhas do Checkstyle e porque são faixas *do produto*, não
benchmark — a separação deixa isso visível. A regra de amostra, a nota relativa do Throughput e a
montagem das páginas → `ReportGrader` + `ExecutiveReportService` (application). A regra do selo → `PageBadge` (domínio).
`GET /api/reports/executive` devolve, por página, o selo e, por métrica, valor, variação, faixa,
motivo de não ter faixa, amostra e os **cortes já na unidade do valor** (benchmark por dia × dias
do período; cortes relativos × mediana de referência). Assim a SPA desenha "Faixa Alto: a partir de
X" sem saber como cada métrica é normalizada.

*Alternativa descartada:* expor os cortes no catálogo e classificar no browser — manteria duas
implementações da mesma regra, que é exatamente o defeito do `tierOf` atual.

### D2. Selo da página **(padrão, revisável)**
Média das faixas das métricas classificadas (Elite 4 … Baixo 1) **arredondada para baixo**, com
teto de **uma faixa acima da pior métrica**. Uma página não lê "Alto" com uma métrica em "Baixo".

### D3. Faixas de Fluxo: cortes fixos, sem quartis entre times **(padrão, revisável)**
| Métrica | Elite | Alto | Médio | Baixo |
|---|---|---|---|---|
| Cycle Time | ≤ 72 h | ≤ 168 h | ≤ 336 h | acima |
| Lead Time (fluxo) | ≤ 168 h (7 d) | ≤ 504 h (21 d) | ≤ 1080 h (45 d) | acima |
| Flow Efficiency | ≥ 40% | ≥ 25% | ≥ 15% | abaixo |

Cycle Time em horas porque é assim que o app o mostra. Não são benchmark da indústria: o rodapé da
página diz "faixas do produto".

### D4. Throughput conta para o selo, relativo ao próprio histórico **(padrão, revisável)**
Razão entre o throughput do período e a **mediana dos 6 períodos anteriores na mesma frequência**:
≥ 110% Elite, ≥ 95% Alto, ≥ 80% Médio, abaixo Baixo. Não existe corte absoluto honesto para
contagem de itens entre times de tamanhos diferentes.

**Período em andamento:** a contagem é parcial e a mediana é de períodos cheios; comparar as duas
daria "Baixo" em toda primeira semana do mês. A referência é então multiplicada pela fração
decorrida do período (dias decorridos ÷ dias do período) — a mesma ideia que o motor já usa no "vs.
período anterior". O relatório escreve "em andamento" no cabeçalho e diz no card que a referência é
proporcional aos dias decorridos.

### D5. IA mantém selo, lido como maturidade de adoção **(padrão, revisável)**
O selo da página de IA se chama **"Maturidade de adoção de IA"**, não desempenho.
| Métrica | Elite | Alto | Médio | Baixo |
|---|---|---|---|---|
| Adoção de IA (devs) | ≥ 80% | ≥ 60% | ≥ 30% | abaixo |
| % de commits com IA | ≥ 50% | ≥ 30% | ≥ 10% | abaixo |
| Cycle time mais rápido c/ IA | ≥ 20% | ≥ 10% | ≥ 0% | mais lento |

O impacto só é classificado quando há PRs **dos dois lados** da comparação; com um lado só, fica
"sem comparação".

### D6. Cobertura no cabeçalho só para quem já vê cobertura **(padrão, revisável)**
A cobertura de atribuição hoje só aparece no Admin (`/api/admin/ado/stats`, restrito a admin). O
relatório lê o mesmo endpoint quando o usuário é admin e omite a linha para os demais. Nenhuma
regra de acesso muda.

### D7. Amostra mínima **(padrão, revisável)**
Menos de **5** itens/PRs/deploys/commits no período → métrica sem faixa ("amostra pequena"), fora do
selo. Menos de **2** métricas classificadas → "Amostra insuficiente" no lugar do selo.
- Amostra de Cycle Time, Lead Time (fluxo) e Flow Efficiency = itens concluídos (throughput).
- Amostra de Lead Time for Changes, CFR e MTTR = deploys do período.
- Amostra das duas métricas de adoção = commits; do impacto = PRs das duas coortes.
- **Contagens não têm regra de amostra**: em Deployment Frequency o número baixo *é* a medida. O
  Throughput fica sem faixa quando a mediana de referência é menor que 5 (não há base de comparação).

### D8. O relatório segue a frequência selecionada **(padrão, revisável)**
Cabeçalho, comparação ("vs. dia/semana/mês anterior"), rótulos dos 12 períodos e textos seguem
Diário/Semanal/Mensal. No Diário, quando alguma métrica cai na regra de amostra, a página mostra o
aviso de amostra pequena. Com intervalo personalizado, a comparação é "vs. intervalo anterior".

### D9. Impressão pelo navegador, um documento só
O botão busca os dados, monta as três `section.pg` num contêiner fora do app e chama
`window.print()`. Durante a impressão do relatório, uma classe no `<html>` esconde o app e uma
regra `@page{size:1920px 1080px;margin:0}` é **injetada só nesse momento** (e retirada no
`afterprint`): o botão "PDF" continua usando o `@page` A4 do `app.css`, e os dois não brigam.
Cada página tem altura fixa e `break-after: page` (menos a última) — três folhas, nenhuma em branco.

*Alternativa descartada:* PDF no servidor — exigiria biblioteca nova e duplicaria o desenho dos
gráficos fora da SPA.

### D10. Código do relatório separado
`static/js/report.js` (renderer puro: recebe os dados e devolve o HTML das páginas; expõe
`window.EPReport`) e `static/css/report.css` (tudo sob `.rep`). O `index.html` ganha o botão, as
duas tags e um bloco de cola que junta a seleção atual e chama o renderer. Continuam sendo arquivos
estáticos servidos pelo `adapter-in-web`, sem build e sem CDN.

### D11. De onde vêm os dados
`/api/reports/executive` (valores, faixas, selos) + endpoints que já existem, com a mesma seleção:
`/api/metrics/{key}/series` (12 períodos), `/api/dashboards/flow` (fases e impedimentos),
`/api/dashboards/ai` (ciclo com × sem IA) e, para admin, `/api/admin/ado/stats` (cobertura).

### D12. "O que melhorar" = frases de modelo, por regra
Até três itens por página, nesta ordem, cada um só quando o dado existe:
1. a métrica de **pior faixa**, com a distância até o corte da faixa seguinte;
2. a métrica com **maior piora** entre o primeiro e o último dos 12 períodos;
3. Fluxo: a participação da **espera** no ciclo e o principal motivo declarado; DORA/IA: a métrica
   que **mais melhorou**, como "o que manter".
Sem dado para nenhuma frase, a página diz que não há recomendação para o período.

### D13. Impedimentos na página de Fluxo
Leitura **total no período**: horas do motivo = participação × `impediments.populationHours` — a
mesma conta do botão "total no período" do app. Até 5 motivos, o restante somado em "Outros", mais
"Fila do board", com horas e % da espera, e a linha "N de M itens com sinal de impedimento". Sem
nenhum item com sinal, um texto diz isso no lugar da lista.

### D14. Faixa DORA na SPA só do servidor
`tierOf` (cortes próprios: lead < 24/72/168 h, CFR ≤ 5/10/20%, MTTR < 1/24/72 h, deploy ≥
1/0,25/0,06 por dia) é removido. Onde a faixa do servidor não existe para o nó, a tela não mostra
faixa. Efeito visível: gaveta da métrica e Tendências, que usavam sempre os cortes próprios, passam
a mostrar a mesma faixa do card.

## Risks / Trade-offs

- **Faixas de Fluxo/IA são do produto, não de mercado** → rótulo "faixas do produto" no rodapé e
  decisões D2–D7 marcadas como revisáveis.
- **Relatório e dashboard DORA divergem na amostra pequena** (o dashboard classifica com 1 deploy; o
  relatório não) → o relatório escreve "amostra pequena" e o número de deploys.
- **Tamanho de página em px depende do navegador** → validado no Chrome (PDF de 3 páginas 16:9);
  outros navegadores podem pedir "ajustar à página".
- **Mais chamadas no clique** (≈ 15 GETs em paralelo) → só no clique do botão, com estado de
  "gerando".
