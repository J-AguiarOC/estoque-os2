-- Quem fez cada movimentação de estoque (AUDITORIA #21). Nulo nas antigas e nas feitas por rotina interna,
-- sem usuário logado. Guarda o login como texto (retrato), como a auditoria: não depende do usuário existir.
ALTER TABLE movimentacoes_estoque ADD COLUMN usuario_login VARCHAR(50);
