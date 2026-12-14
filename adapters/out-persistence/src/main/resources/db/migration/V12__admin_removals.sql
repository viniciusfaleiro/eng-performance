-- Remoções no Admin sem perder histórico: nada é apagado, cada coisa ganha a data em que saiu.
-- A pessoa desativada mantém todos os vínculos fechados (é o que mantém o passado atribuído); o
-- time e a vertical arquivados continuam existindo para os períodos até a data.
ALTER TABLE person   ADD COLUMN deactivated_on DATE;
ALTER TABLE team     ADD COLUMN archived_on    DATE;
ALTER TABLE vertical ADD COLUMN archived_on    DATE;

-- Registro do que foi mudado no Admin: quem, quando, o quê. "undo" guarda o estado anterior do que
-- a mudança tocou, para o desfazer imediato; fica nulo quando a mudança não se desfaz pelo registro.
CREATE TABLE admin_audit (
    id               VARCHAR(64)  PRIMARY KEY,
    occurred_at      TIMESTAMPTZ  NOT NULL,
    actor_account_id VARCHAR(128),
    actor_name       VARCHAR(200) NOT NULL DEFAULT '',
    action           VARCHAR(64)  NOT NULL,
    target_type      VARCHAR(32)  NOT NULL,
    target_id        VARCHAR(320),
    target_name      VARCHAR(320) NOT NULL DEFAULT '',
    detail           TEXT         NOT NULL DEFAULT '',
    undo             JSONB,
    undone_at        TIMESTAMPTZ
);

CREATE INDEX idx_admin_audit_time ON admin_audit (occurred_at DESC);
