-- Quantidades decimais (KG, M, L) com 3 casas e unidade de medida no produto.
-- INTEGER -> NUMERIC(15,3) não perde dado: todo inteiro atual vira n.000.
-- Os CHECK (>= 0 / > 0) e os DEFAULT 0 de V1 continuam valendo.
-- Portável entre PostgreSQL e H2 (modo PostgreSQL): ambos aceitam SET DATA TYPE.

ALTER TABLE produtos              ALTER COLUMN quantidade_estoque SET DATA TYPE NUMERIC(15,3);
ALTER TABLE produtos              ALTER COLUMN estoque_minimo     SET DATA TYPE NUMERIC(15,3);
ALTER TABLE itens_ordem_servico   ALTER COLUMN quantidade         SET DATA TYPE NUMERIC(15,3);
ALTER TABLE movimentacoes_estoque ALTER COLUMN quantidade         SET DATA TYPE NUMERIC(15,3);
ALTER TABLE movimentacoes_estoque ALTER COLUMN saldo_apos         SET DATA TYPE NUMERIC(15,3);

-- produtos existentes eram contados por unidade
ALTER TABLE produtos ADD COLUMN unidade VARCHAR(3) NOT NULL DEFAULT 'UN';
ALTER TABLE produtos ADD CONSTRAINT ck_produtos_unidade CHECK (unidade IN ('UN','KG','G','M','L'));
