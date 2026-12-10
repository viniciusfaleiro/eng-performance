## Context

A SPA é um único `static/index.html` com CSS e JS inline; `static/css/app.css` existia mas não era
referenciado. O protótipo v4 foi construído fora do repositório com dados fictícios e um vocabulário
de classes próprio. A camada de dados da SPA (caches, chamadas de API, estado na URL, RBAC do
lado do cliente) está correta e é o que não pode mudar.

## Goals / Non-Goals

**Goals:** a tela servida igual ao protótipo v4 em 1440 e 390; todos os itens do inventário
presentes; todos os bindings e chamadas de API preservados; tema claro e escuro; PDF; filtros.

**Non-Goals:** mudar visibilidade/RBAC, criar endpoints, introduzir build de frontend.

## Decisions

1. **CSS sai do HTML.** O design system vai para `static/css/app.css` (servido sem autenticação,
   como todo estático) e o `index.html` passa a referenciá-lo. Alternativa: manter inline —
   descartada porque o arquivo já existia para isso e o diff do HTML fica legível.
2. **Fontes locais.** IBM Plex Sans (variável) e Mono em `static/fonts/*.woff2`, com
   `font-display: swap` e fallback de sistema. Sem CDN, como o CLAUDE.md exige.
3. **Tokens por papel, dois temas.** `:root`/`[data-theme=dark]` é o v4; `[data-theme=light]`
   redefine os mesmos papéis com verde e roxo escurecidos para 4,5:1 sobre o cartão branco. Os
   gráficos leem os tokens na hora de desenhar e são redesenhados na troca de tema.
4. **Gráficos desenhados depois do render.** Cada gráfico é um `<div data-ch>` preenchido por uma
   função registrada, na largura real do contêiner (texto do eixo no tamanho da interface em
   qualquer tela). Redesenho em resize, troca de tema e impressão. Alternativa: SVG com `viewBox`
   fixo — descartada, o texto encolhe no mobile.
5. **Camada de dados intocada.** `state`, caches, `ensure*`, `snap`, sincronização de URL, período,
   Admin e login ficam como estão; mudam só os renderizadores e o markup do shell (ids mantidos).
   Respostas de série passam a agendar um único render por quadro.
6. **Nada inventado.** Os fallbacks sintéticos do protótipo antigo (séries, linhas de ranking e de
   heatmap, commits/PRs de exemplo, destaques calculados sobre zero) saem. Ranking, dispersão e
   destaques só incluem nós com valor publicado pela API.
7. **Séries na unidade do card.** `flow_efficiency`, `cfr` e `ai_adoption` chegam 0..1 e são
   multiplicadas por 100; `deploy_freq` chega como contagem do balde e é dividida pelos dias do
   balde. Antes o gráfico de Tendências e o card discordavam.
8. **Fases da pessoa.** O painel individual consulta `/api/dashboards/flow` para o nó da pessoa
   (mesma regra de acesso do painel individual, aplicada pelo servidor) em vez de mostrar zeros.
9. **Visibilidade inalterada.** Nenhuma seção por pessoa nova; o que o servidor devolve por escopo
   continua sendo o que a tela mostra. Onde o servidor não devolve linhas, a tela diz que não há
   dados em vez de listar nomes com zero.

## Itens "novo" do v4

Implementados (computáveis do que a SPA já recebe): DORA resumido no topo do Fluxo; leitura em uma
frase e "por onde começar" (link para a gaveta da Espera); mediana dos 8 períodos anteriores nos
KPIs e marca no medidor; fases em 12 períodos (séries `waiting_time`/`active_time`/`review_time`);
média móvel de 4; dias como unidade de cycle/lead time (horas ao lado); ponto de estado nos
cartões; nome e perfil na sidebar; tabela de todas as métricas com período anterior e 12 períodos.

**Follow-ups (precisam de backend/config, fora desta change):**

- Meta do time (linha "Meta do time" no gráfico de fases).
- Linha de 85% de envelhecimento e lista "em andamento há mais tempo" (itens abertos com idade).
- "Em andamento agora" (snapshot de WIP fora do diário) — o quarto KPI é Lead Time (fluxo), ou
  WIP no diário.
- Linha "sincronizado há X · N% atribuídos" para quem não é admin (`/api/admin/ado/stats` é admin).
- Histórico de 8 períodos por motivo de impedimento.
- "Maior WIP" e "Melhor Flow Efficiency" por filho: a API só devolve throughput e cycle time dos
  filhos; os destaques aparecem quando houver dado.
- Comparar com/sem IA em Tendências para Throughput e Lead Time (só existe série para cycle time).

## Risks / Trade-offs

- Arquivo único grande reescrito na camada de apresentação → verificação visual por tela e por
  persona (admin, gestor, colaborador), console sem erros.
- Tema claro não existe no protótipo → derivado dos mesmos papéis; revisar contraste.
