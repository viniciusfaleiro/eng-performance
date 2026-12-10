-- O default antigo ('Impediment') não existe na org: os campos reais de impedimento são
-- Custom.impediment (Credenciadora) e Custom.Impedimento (Core Card). A convenção passa a aceitar
-- uma lista priorizada separada por vírgula, guardada como texto na mesma coluna (200 caracteres
-- comportam a lista). Só o valor exato do default antigo é trocado, para não sobrescrever uma
-- configuração feita de propósito por um admin.
UPDATE impediment_convention
   SET field_name = 'Custom.impediment, Custom.Impedimento'
 WHERE field_name = 'Impediment';
