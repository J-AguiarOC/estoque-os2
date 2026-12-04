-- OS ligada (opcionalmente) ao cadastro de clientes. A coluna "cliente" continua com o nome,
-- como retrato do momento: renomear o cliente depois não reescreve as OS antigas.
ALTER TABLE ordens_servico ADD COLUMN cliente_id BIGINT;
ALTER TABLE ordens_servico ADD CONSTRAINT fk_os_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id);
CREATE INDEX idx_os_cliente ON ordens_servico (cliente_id);

-- A lista sem filtro de status ordena por data de abertura (AUDITORIA #24).
CREATE INDEX idx_os_abertura ON ordens_servico (data_abertura);

-- Alinha o total da OS ao subtotal do item, NUMERIC(14,2) (AUDITORIA #14).
ALTER TABLE ordens_servico ALTER COLUMN valor_total SET DATA TYPE NUMERIC(14,2);
