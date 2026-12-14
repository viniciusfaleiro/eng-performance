## Why

O Admin não deixa tirar nada do lugar: não há como remover uma pessoa de um time, desativar quem
saiu, arquivar um time ou uma vertical, nem renomear. As duas remoções que existem (conta e
repositório) disparam no clique, sem dizer a consequência — e remover um repositório muda a DORA do
passado sem aviso. Um admin consegue apagar a própria conta ou o último Admin. E nada do que se muda
no Admin fica registrado.

## What Changes

- **Remover pessoa do time**: encerra o vínculo numa data (até hoje, nunca futura) sem abrir outro.
  O passado fica com o time; o trabalho novo fica não atribuído e a pessoa aparece como "sem time".
- **Mover pessoa** e **colocar em um time** passam a ser ações da pessoa, com a opção de passar a
  gestão do time adiante.
- **Desativar / reativar pessoa**: data de saída, vínculo encerrado, identidades mantidas (é o que
  mantém o histórico atribuído), substituto de gestão por time/vertical e, por padrão, a conta de
  acesso desativada junto.
- **Excluir pessoa**: só quando nada está atribuído a ela (nenhuma identidade vinculada).
- **Arquivar / restaurar time e vertical**, com data. O time arquivado sai da navegação e continua
  nos períodos em que existiu; o admin decide o destino dos membros e dos repositórios. Vertical só
  arquiva sem times ativos. **Renomear** time e vertical.
- **Prévia de impacto**: antes de confirmar, o servidor conta nos eventos reais o que fica e o que
  muda de dono.
- **Registro de mudanças** (quem, quando, o quê) para toda alteração de estrutura, pessoas, contas e
  repositórios, com **desfazer imediato** das mudanças reversíveis.
- **Travas de conta**: não se exclui nem se rebaixa a própria conta, nem o último Admin ativo.
- **Admin redesenhado**: 10 abas agrupadas (novas: Pessoas e Histórico), estrutura com uma linha por
  pessoa, gestor trocado com confirmação, e um diálogo "O que acontece" em toda ação destrutiva.

## Capabilities

### New Capabilities
- `admin-audit`: registro das mudanças feitas no Admin e desfazer imediato.

### Modified Capabilities
- `org-structure`: sair do time, desativar/reativar/excluir pessoa, arquivar/restaurar/renomear
  time e vertical, prévia de impacto, navegação sem arquivados.
- `user-accounts`: travas ao excluir ou rebaixar contas; exclusão com confirmação.
- `repository-mapping`: remoção com prévia de impacto; time arquivado não recebe repositório.
- `authorization`: gestão de nó arquivado não abre nada.
- `comparison-heatmap`: nó arquivado só é listado em períodos que começam até a data.

## Non-goals

- **Desfazer tardio pelo Histórico**: o Histórico é só leitura; desfazer existe apenas logo depois
  da mudança.
- **Exclusão definitiva de time ou vertical**: nesta entrega só se arquiva.
- **Mover um time entre verticais**: o vínculo time → vertical não tem data, e mover reescreveria o
  passado. O mesmo vale para dar data ao vínculo repositório → time.
- Agendar uma saída em data futura; editar nome/e-mail de pessoa; mudar quem vê o quê.
