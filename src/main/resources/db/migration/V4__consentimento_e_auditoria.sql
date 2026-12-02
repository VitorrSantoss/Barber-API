-- ─────────────────────────────────────────────────────────────────────────
-- LGPD: registro do consentimento do cliente com a política de privacidade.
-- Clientes cadastrados antes desta versão ficam com NULL (não há registro).
-- ─────────────────────────────────────────────────────────────────────────
ALTER TABLE tb_clientes ADD COLUMN consentimento_em DATETIME(6) NULL;
ALTER TABLE tb_clientes ADD COLUMN versao_politica VARCHAR(20) NULL;

-- PIN de 4 dígitos que o próprio cliente cria no primeiro acesso (hash BCrypt).
-- Nulo = cliente cadastrado no balcão que ainda não criou o PIN.
ALTER TABLE tb_clientes ADD COLUMN pin_hash VARCHAR(100) NULL;

-- ─────────────────────────────────────────────────────────────────────────
-- Trilha de auditoria: quem criou/mudou o status de cada agendamento.
-- autor_tipo: BARBEIRO, CLIENTE ou SISTEMA (jobs). autor_id não tem FK de
-- propósito: aponta para tabelas diferentes conforme o tipo, e o histórico
-- precisa sobreviver à remoção/anonimização de quem fez a alteração.
-- ─────────────────────────────────────────────────────────────────────────
CREATE TABLE tb_historico_agendamento (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    agendamento_id  BIGINT      NOT NULL,
    status_anterior VARCHAR(20) NULL,
    status_novo     VARCHAR(20) NOT NULL,
    autor_tipo      VARCHAR(20) NOT NULL,
    autor_id        BIGINT      NULL,
    registrado_em   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_historico_agendamento FOREIGN KEY (agendamento_id) REFERENCES tb_agendamentos (id)
);

CREATE INDEX idx_historico_agendamento ON tb_historico_agendamento (agendamento_id, registrado_em);

-- Relatórios e conflito de horário filtram agendamentos do barbeiro por data
CREATE INDEX idx_agendamento_barbeiro_data ON tb_agendamentos (barbeiro_id, data_hora);
