-- Coerência do fechamento de caixa garantida pelo banco (AUDITORIA #60), sem editar a V5:
-- diferença = contado − esperado (na conferência e no caixa), quem fechou registrado no FECHADO e
-- nada de totais ou de quem fechou enquanto o caixa está ABERTO.
-- A soma das conferências = totais do caixa fica com o domínio (Caixa.fechar): CHECK não cruza tabelas.
ALTER TABLE conferencias_caixa ADD CONSTRAINT ck_conferencias_caixa_diferenca
    CHECK (diferenca = valor_contado - valor_esperado);

ALTER TABLE caixas ADD CONSTRAINT ck_caixas_fechamento CHECK (
    (status = 'ABERTO'  AND fechado_por IS NULL AND total_esperado IS NULL AND total_contado IS NULL
                        AND diferenca IS NULL)
 OR (status = 'FECHADO' AND fechado_por IS NOT NULL AND diferenca = total_contado - total_esperado));
