-- Os valores auditados incluem nome e e-mail de cliente e nome de usuário, que aceitam 120 caracteres;
-- com VARCHAR(100), alterar um valor desses dava 409 e desfazia a alteração inteira.
-- Portável entre PostgreSQL e H2 (modo PostgreSQL): ambos aceitam SET DATA TYPE (ver V4).
ALTER TABLE auditoria ALTER COLUMN valor_anterior SET DATA TYPE VARCHAR(255);
ALTER TABLE auditoria ALTER COLUMN valor_novo     SET DATA TYPE VARCHAR(255);
