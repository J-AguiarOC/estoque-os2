-- Código de barras (EAN/GTIN) do produto: opcional, único, só dígitos, de 8 a 14.
-- Texto, não número: os zeros à esquerda fazem parte do código.
-- Sem conferir o dígito verificador: etiquetas internas da loja podem não seguir o EAN.
-- REGEXP_LIKE existe no H2 e no PostgreSQL 15+ (o compose usa o 16).
ALTER TABLE produtos ADD COLUMN codigo_barras VARCHAR(14);

ALTER TABLE produtos ADD CONSTRAINT uk_produtos_codigo_barras UNIQUE (codigo_barras);

ALTER TABLE produtos ADD CONSTRAINT ck_produtos_codigo_barras
    CHECK (codigo_barras IS NULL OR REGEXP_LIKE(codigo_barras, '^[0-9]{8,14}$'));
