-- Venda ligada (opcionalmente) ao cadastro de clientes, escopo 4.2. O nome fica como retrato do
-- momento (como na OS): renomear o cliente depois não reescreve as vendas nem os comprovantes.
ALTER TABLE vendas ADD COLUMN cliente_id BIGINT;
ALTER TABLE vendas ADD COLUMN cliente_nome VARCHAR(120);
ALTER TABLE vendas ADD CONSTRAINT fk_venda_cliente FOREIGN KEY (cliente_id) REFERENCES clientes (id);
CREATE INDEX idx_venda_cliente ON vendas (cliente_id);
