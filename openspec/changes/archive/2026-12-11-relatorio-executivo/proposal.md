## Why

Quem decide sobre um time (diretoria, o próprio gestor numa reunião de resultado) não abre o
dashboard: recebe um PDF. O botão "PDF" de hoje imprime a tela, com filtros, cards e gráficos
pensados para quem investiga — não responde, numa página, "como está, está melhorando e o que
fazer". Falta um **relatório executivo**: três páginas (Fluxo, DORA, IA), cada uma com uma
classificação, as métricas com a evolução e o que melhorar.

Além disso, só as métricas DORA têm faixas (Elite/Alto/Médio/Baixo); Fluxo e IA não têm régua, e a
SPA ainda guarda cortes DORA próprios, mais rígidos que os do catálogo, usados como fallback.

## What Changes

- Botão **"Relatório executivo"** ao lado do "PDF": monta o relatório da seleção atual (nó, período,
  frequência, tipo de trabalho, itens) e abre o diálogo de impressão do navegador. Sai **um único
  PDF de 3 páginas** paisagem 16:9 — Fluxo, DORA, IA —, uma por folha.
- Cada página traz: cabeçalho (nó, período, frequência, filtros, comparação), a **classificação da
  página**, as métricas com valor, faixa, variação contra o período anterior e gráfico de 12
  períodos com a linha da próxima faixa, e **"O que melhorar"** — frases de modelo preenchidas com
  os números reais. A página de Fluxo traz também **os maiores impedimentos e as horas que
  consumiram** no período.
- **Faixas para Fluxo e IA** no catálogo de métricas, ao lado das faixas DORA, e a **regra da
  classificação da página**, no domínio. Um endpoint novo, `GET /api/reports/executive`, serve
  faixas, cortes e classificações; a SPA não guarda limiar nenhum.
- **Amostra mínima**: métrica com menos de 5 itens/PRs/deploys no período fica sem faixa ("amostra
  pequena") e fora da classificação; com menos de duas métricas classificadas a página diz "Amostra
  insuficiente".
- A exibição de faixa DORA na SPA passa a usar **só** a faixa que o servidor calcula; o fallback
  com cortes próprios (mais rígidos) sai.

## Capabilities

### New Capabilities
- `executive-report`: classificação de Fluxo, DORA e IA por página e exportação em PDF de 3 páginas.

### Modified Capabilities
- `dora-dashboard`: a faixa exibida vem sempre do servidor; a tela não classifica por conta própria.

## Non-goals

- Gerar PDF no servidor ou adicionar biblioteca de PDF: o relatório é impresso pelo navegador.
- Mudar quem vê o quê: o relatório segue o escopo de acesso de hoje (403 fora do escopo) e a linha
  de cobertura só aparece para quem já vê cobertura (admin).
- Dados por pessoa: o relatório é do nó selecionado, agregado; não há ranking nem linha por pessoa.
- Mostrar as faixas de Fluxo e IA nos dashboards, no heatmap ou no painel individual — por ora elas
  existem só no relatório.
- Quartis entre times: as faixas de Fluxo são cortes fixos, para não transformar a régua em
  comparação entre times.
- Texto livre ou gerado por IA em "O que melhorar": só frases de modelo com números do período.
- Agendar, enviar por e-mail ou guardar histórico de relatórios.
- Mudar as faixas DORA do catálogo ou o cálculo de qualquer métrica.
