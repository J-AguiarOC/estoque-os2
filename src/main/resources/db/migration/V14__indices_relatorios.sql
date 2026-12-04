-- Relatórios de vendas (AUDITORIA #49): devoluções e fechamentos de caixa filtrados por data.
CREATE INDEX idx_devolucoes_data_hora ON devolucoes (data_hora);
CREATE INDEX idx_caixas_fechamento    ON caixas (data_fechamento);
