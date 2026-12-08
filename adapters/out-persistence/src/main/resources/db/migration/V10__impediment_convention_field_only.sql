-- O impedimento passa a ser lido só pelo campo Picklist, cujo valor é o próprio motivo: o sinal por
-- tag com prefixo foi removido, e a coluna que o configurava não tem mais leitor.
ALTER TABLE impediment_convention DROP COLUMN tag_prefix;
