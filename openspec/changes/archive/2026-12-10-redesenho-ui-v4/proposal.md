## Why

A interface servida hoje foi montada tela a tela e perdeu hierarquia: tudo tem o mesmo peso, a
resposta à pergunta "onde o time perde tempo" exige abrir gavetas, e as cores não carregam
significado estável. O protótipo v4 (verde + roxo, aprovado pelo usuário) reorganiza as mesmas
informações em torno da leitura do período e passa a ser a spec visual do produto.

## What Changes

- `prototype/index.html` passa a ser o protótipo v4; a SPA servida (`static/index.html` +
  `static/css/app.css`) adota o mesmo design system: tokens (escuro v4 e uma variante clara dos
  mesmos papéis), IBM Plex Sans/Mono servidas de `static/fonts/` (sem CDN) e gráficos de colunas em
  pílula desenhados na largura real do contêiner.
- Shell: sidebar com a árvore, o nome e o perfil de quem está logado, "Sair" e a versão; cabeçalho
  com trilha, título, frequência, período, PDF e tema; uma única linha de abas
  (Fluxo · DORA · Inteligência Artificial | Tendências · Comparativo) no lugar de seletor de visão
  + abas de dashboard; linha de filtros (tipo de trabalho, itens, leitura) com a nota de comparação.
  **Fluxo passa a ser a aba inicial.**
- Fluxo do nó: "Entrega em produção (DORA)" é o primeiro bloco; em seguida a leitura do período em
  uma frase com "por onde começar", os KPIs (cycle time em dias, throughput em destaque, flow
  efficiency com medidor e marca da mediana dos 8 períodos anteriores), o cycle time por fase em 12
  períodos, a composição da Espera na própria página, itens entregues com média móvel e a tabela
  "Todas as métricas de fluxo" com período anterior e evolução de 12 períodos.
- DORA, IA, Tendências, Comparativo, painel individual, gavetas, explicações "i", seletor de
  período, login e Admin recebem a mesma linguagem, sem perder nenhum item do inventário.
- Valores sintéticos que ainda sobravam do protótipo antigo (séries, linhas de ranking, commits e
  PRs de exemplo) deixam de ser desenhados: sem dado da API a tela diz "carregando" ou "sem dados".
- Séries de razão (`flow_efficiency`, `cfr`, `ai_adoption`) e a de `deploy_freq` passam a ser
  lidas na mesma unidade do card (percentual; deploys por dia).

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

- `metrics-navigation`: shell v4 (abas unificadas com Fluxo inicial, identidade de quem está
  logado, tema claro/escuro sobre os mesmos tokens, fontes locais).
- `flow-dashboard`: composição da tela de Fluxo (DORA primeiro, leitura em uma frase, fases em 12
  períodos, composição da Espera na página, tabela de todas as métricas, dias como unidade).
- `metric-charting`: gráficos desenhados na largura do contêiner e nunca com valor inventado.
- `individual-dashboard`: fases do cycle time da pessoa vindas do motor; sem fallback sintético.
- `comparison-heatmap`: marca de desempenho que não depende só de cor; sem linhas sintéticas.

## Non-goals

- **Nenhuma mudança de RBAC ou de visibilidade.** Quem vê o quê continua exatamente como hoje
  (métrica pessoal: a própria pessoa e o gestor); nenhum endpoint, use case ou regra de escopo muda.
- Nenhum endpoint novo e nenhuma mudança em domínio, aplicação ou persistência.
- Itens "novo" do protótipo que dependem de dado ou configuração inexistente ficam de fora (lista
  em `design.md`): meta do time, linha de 85% de envelhecimento e lista de itens abertos, "em
  andamento agora", linha de sincronização/cobertura para não-admin, histórico por motivo.
- Blocos "Decisão pendente" do protótipo não são renderizados no app.
- Sem framework ou build de frontend, sem CDN.
- Sem arquivar a change e sem bump de versão nesta entrega.

## Impact

- `prototype/index.html` (substituído pelo v4).
- `adapters/in-web/src/main/resources/static/index.html`, `static/css/app.css`, `static/fonts/*`.
- Specs: `metrics-navigation`, `flow-dashboard`, `metric-charting`, `individual-dashboard`,
  `comparison-heatmap`.
- Sem impacto em API, banco, domínio ou aplicação.
