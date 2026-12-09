-- ADR-013: hasta V9 la API corría en UTC (zona por defecto de los contenedores) y guardaba la hora UTC en columnas
-- TIMESTAMP sin zona. Desde ahora registra la hora de Colombia, así que las fechas existentes se convierten de UTC a
-- America/Bogota para que el historial y los listados no mezclen las dos horas. ShedLock y Flyway no se tocan: usan
-- la hora del servidor de base de datos y no se muestran.
UPDATE barrido SET fecha_inicio = (fecha_inicio AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                   fecha_fin = (fecha_fin AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE configuracion SET vigente_desde = (vigente_desde AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE conflicto SET fecha_deteccion = (fecha_deteccion AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                     fecha_descarte = (fecha_descarte AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                     created_at = (created_at AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                     updated_at = (updated_at AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE evaluacion_formula SET fecha_solicitud = (fecha_solicitud AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                              fecha_finalizacion = (fecha_finalizacion AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE notificacion SET fecha_creacion = (fecha_creacion AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota',
                        fecha_envio = (fecha_envio AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE patente SET created_at = (created_at AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE revision_formula SET fecha_revision = (fecha_revision AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
UPDATE usuario SET created_at = (created_at AT TIME ZONE 'UTC') AT TIME ZONE 'America/Bogota';
