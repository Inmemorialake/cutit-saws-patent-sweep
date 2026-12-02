-- HU-03: la base rechaza tickets, estados y dictámenes fuera de dominio aunque el código se equivoque.
ALTER TABLE evaluacion_formula
    ADD CONSTRAINT ck_evaluacion_ticket_formato CHECK (ticket ~ '^tck-[0-9]{3}$'),
    ADD CONSTRAINT ck_evaluacion_estado
        CHECK (estado IN ('EN_PROCESO', 'COMPLETADA', 'PENDIENTE_DE_ENVIO', 'FALLIDA')),
    ADD CONSTRAINT ck_evaluacion_dictamen
        CHECK (dictamen IS NULL OR dictamen IN ('SIN_INFRACCION', 'INFRACCION'));