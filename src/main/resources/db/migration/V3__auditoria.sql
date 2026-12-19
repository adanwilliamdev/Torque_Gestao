-- Auditoria geral: quem alterou usuário/papel, peça (preços) e cliente, e quando.
-- O histórico de status da OS continua em service_order_status_history.
CREATE TABLE audit_log (
    id           uuid          PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_type  varchar(30)   NOT NULL,
    entity_id    uuid          NOT NULL,
    action       varchar(30)   NOT NULL,
    actor_id     uuid          REFERENCES users (id) ON DELETE SET NULL,
    actor_email  varchar(255),
    details      varchar(2000),
    created_at   timestamptz   NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_log_entity ON audit_log (entity_type, entity_id, created_at DESC);
CREATE INDEX ix_audit_log_created_at ON audit_log (created_at DESC);
