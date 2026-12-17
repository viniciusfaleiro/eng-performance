-- 1) Merges de teste de PR (refs/pull/<n>/merge): o Azure DevOps recria esse commit a cada push num
--    PR aberto. Ele virava COMMIT do autor do PR, sempre sem IA, inflando commits e derrubando o %
--    de IA. A ingestão passou a descartá-los; o reprocessamento faz upsert e não apaga nada, então
--    os já gravados saem aqui. O merge de conclusão ("Merged PR <n>: ...") não casa e fica.
DELETE FROM raw_event
 WHERE type = 'COMMIT'
   AND detail->>'summary' ~ '^Merge pull request [0-9]+ from \S+ into \S+$';

-- 2) Regra de stage de produção colada com quebra de linha ou espaços repetidos nunca casava com
--    o stage do pipeline. Normaliza só o que está sujo (btrim só tira espaço, não tab nem quebra de linha — por isso o regex nas pontas); o que já está limpo não é reescrito.
UPDATE repository
   SET production_stage = regexp_replace(regexp_replace(production_stage, '^\s+|\s+$', '', 'g'), '\s+', ' ', 'g')
 WHERE production_stage ~ '\s{2,}|[\r\n\t]|^\s|\s$';

UPDATE team
   SET production_stage_override = regexp_replace(regexp_replace(production_stage_override, '^\s+|\s+$', '', 'g'), '\s+', ' ', 'g')
 WHERE production_stage_override ~ '\s{2,}|[\r\n\t]|^\s|\s$';
