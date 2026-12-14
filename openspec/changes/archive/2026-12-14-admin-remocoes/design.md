## Context

`team_membership` já tem datas e `MembershipResolver.teamOn` resolve o time de cada evento na data
em que ocorreu; sem vínculo cobrindo a data, o evento fica não atribuído. `raw_event` guarda só a
identidade do committer e o repositório. `repository.team_id` e `team.vertical_id` não têm data. O
port já declarava `deletePerson/deleteTeam/deleteVertical`, sem nenhum caso de uso. Não havia
auditoria nem colunas de arquivado/desativado.

## Goals / Non-Goals

**Goals:** remover sem mudar o que já foi medido; mostrar a consequência antes; registrar e permitir
desfazer na hora.

**Non-Goals:** os do proposal (desfazer tardio, excluir time/vertical, mover time de vertical).

## Decisions

### D1. Nada é apagado: cada coisa ganha a data em que saiu
`person.deactivated_on`, `team.archived_on`, `vertical.archived_on`. Os vínculos fechados da pessoa
ficam; é isso que mantém o passado atribuído. `raw_event` não é tocado por nenhuma operação.

### D2. Sair do time = fechar o vínculo, sem abrir outro
`Person.leaveTeam(lastDay)`. O domínio já aceitava pessoa sem vínculo aberto. Entrar de novo usa o
`moveToTeam`, que passa a recusar data que sobreponha um vínculo anterior.

### D3. Datas: do início do vínculo até hoje
Data futura é recusada (422). Uma data retroativa recalcula os dias entre ela e hoje — a prévia
mostra essa contagem separada.

### D4. Gestão é um papel à parte
Sair do time não remove a gestão. O admin escolhe manter, trocar ou deixar sem gestor; a troca é
validada antes de qualquer escrita, para que uma substituição recusada não deixe a pessoa movida
pela metade. Ao desativar, o substituto é pedido para cada time/vertical gerido.

### D5. Excluir pessoa só sem identidade vinculada
Um evento só chega à pessoa por uma identidade; sem identidade não há nada atribuído. A regra é
barata de checar e não depende de varrer eventos.

### D6. Arquivado some a partir da data, não do passado
A árvore de navegação ignora arquivados. As listas de filhos dos painéis e do heatmap usam
`existedFrom(period.start())`: o nó aparece em todo período que começa até a data do arquivamento.
O agregado da vertical continua somando o time arquivado, porque a atribuição não mudou.

### D7. Repositórios do time arquivado ficam nele por padrão
Como o vínculo repositório → time não tem data, passar para outro time levaria o histórico DORA
inteiro. A opção existe, com esse aviso.

### D8. Prévia de impacto calculada como o motor calcula
`AdminImpactService` usa o mesmo `StructureIndex` (identidade → pessoa → time na data; senão
repositório → time). Os números do diálogo são os que os painéis vão mostrar.

### D9. Auditoria com snapshot para desfazer
`admin_audit` guarda quem/quando/o quê e, nas mudanças reversíveis, o estado anterior do que foi
tocado (`undo`, jsonb). Desfazer regrava esse estado e só vale por 10 minutos: depois disso o estado
pode ter andado, e regravar apagaria uma mudança posterior. O desfazer também é registrado.
Reversões simples (gestor, renomear, conta desativada, restaurar) usam a operação inversa.

### D10. Travas de conta no caso de uso
`UserAccountService` recebe quem está agindo e recusa (409) tirar o acesso de Admin ativo da própria
conta ou do último Admin ativo — por exclusão, mudança de perfil ou de status.

### D11. Serviços novos, os antigos quase intactos
`PersonLifecycleService`, `NodeLifecycleService`, `AdminImpactService` e `AuditTrail` (application,
sem Spring). `StructureService` só deixa de listar arquivados e recusa destino arquivado.

## Risks / Trade-offs

- As operações gravam em mais de uma chamada ao port, sem transação única (como o resto do
  cadastro). A validação inteira acontece antes da primeira escrita para reduzir o risco.
- A prévia de impacto lê todos os eventos; custa o mesmo que a tela "O que está carregado na base".
- Listas de pessoas do time (heatmap, IA) continuam pelo vínculo atual, como já era para quem muda
  de time: quem saiu não aparece nem em períodos antigos.
