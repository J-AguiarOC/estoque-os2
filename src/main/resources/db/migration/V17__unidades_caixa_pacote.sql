-- Escopo do PDV, 4.1: caixa (CX) e pacote (PCT), unidades inteiras como UN.
ALTER TABLE produtos DROP CONSTRAINT ck_produtos_unidade;
ALTER TABLE produtos ADD CONSTRAINT ck_produtos_unidade CHECK (unidade IN ('UN','CX','PCT','KG','G','M','L'));
