## 1. Domínio

- [x] 1.1 `Person`: `deactivatedOn`, `leaveTeam`, `deactivate`, `reactivate`, `openMembership`; `moveToTeam` recusa sobreposição e pessoa desativada.
- [x] 1.2 `Team` e `Vertical`: `archivedOn`, `archive`, `restore`, `rename`, `existedFrom`.
- [x] 1.3 `AuditEntry` e `UndoSnapshot` (`domain/audit`); `AccessPolicy` ignora gestão de nó arquivado.
- [x] 1.4 Testes de domínio (`StructureLifecycleDomainTest`, `AuditEntryTest`, `AccessPolicyTest`).

## 2. Aplicação

- [x] 2.1 Ports: `PersonLifecycleUseCase`, `NodeLifecycleUseCase`, `AdminImpactUseCase`, `AdminAuditUseCase`, `AuditPort`.
- [x] 2.2 `AuditTrail` (registro + desfazer com janela de 10 min).
- [x] 2.3 `PersonLifecycleService` (sair, mover/entrar, desativar, reativar, excluir) e `NodeLifecycleService` (renomear, arquivar, restaurar).
- [x] 2.4 `AdminImpactService` (prévia com a atribuição do motor).
- [x] 2.5 `StructureService`/`RepositoryService` recusam destino arquivado; árvore sem arquivados; painéis e heatmap com `existedFrom`.
- [x] 2.6 `UserAccountService`: travas de própria conta e último Admin ativo.
- [x] 2.7 Testes de aplicação.

## 3. Persistência

- [x] 3.1 Flyway `V12__admin_removals.sql` (colunas de data + `admin_audit`).
- [x] 3.2 Entidades e `JpaStructureRepository` com as novas colunas; `JpaAuditRepository` + `UndoSnapshotJson`.
- [x] 3.3 Testes de integração (Testcontainers).

## 4. API

- [x] 4.1 `LifecycleController` (pessoas, times, verticais, auditoria, desfazer) e `ImpactController`.
- [x] 4.2 Registro de auditoria nos endpoints existentes de estrutura, contas e repositórios; ator nas travas de conta.
- [x] 4.3 `LifecycleApiTest` e ajustes nos testes de API existentes; wiring no bootstrap.

## 5. SPA

- [x] 5.1 Admin em 10 abas agrupadas; Estrutura por vertical → time → pessoa; abas Pessoas e Histórico.
- [x] 5.2 Diálogos "O que acontece" (remover do time, mover, desativar, excluir, arquivar, conta, repositório) com a prévia do servidor; aviso com Desfazer.
- [x] 5.3 Nenhuma informação das telas atuais perdida (mapeamento de `proposta.md`).

## 6. Verificação

- [x] 6.1 App em execução: cada fluxo em 1440 e 390, tema escuro e claro, como admin; não-admin sem acesso aos endpoints.
- [x] 6.2 `./gradlew spotlessApply && ./gradlew build` com BUILD SUCCESSFUL.
