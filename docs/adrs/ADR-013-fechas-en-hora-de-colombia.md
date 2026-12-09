# ADR-013: Fechas en hora de Colombia (UTC-5)

- **Estado:** Aceptada (2026-12-09; propuesta el 2026-12-02 e implementada en la migración V10)
- **Relacionado con:** DA-18, auditoría del frontend (F-02 y F-03), HU-04, HU-05, HU-07, HU-08, HU-09 y HU-10
- **Fecha:** 2026-12-02

## Contexto

La API corre en contenedores cuya zona por defecto es UTC. El reloj inyectable (`Clock.systemDefaultZone()`) y las
entidades que llaman a `LocalDateTime.now()` registraban la hora UTC en columnas `TIMESTAMP` sin zona, y la API la
devolvía como `dd/MM/yyyy HH:mm:ss` sin indicar la zona. Para un usuario en Colombia, todas las horas aparecían
adelantadas 5 horas (un evento de las 15:15 se mostraba a las 20:15). Además, la GUI pasaba esas fechas por
`new Date()`, que lee `dd/MM` como mes/día.

Los usuarios y los equipos con los que se integra el módulo están en Colombia, y el PB expresa las fechas en hora
local.

## Decisión

1. La aplicación trabaja en **America/Bogota** (UTC-5, sin horario de verano), configurable con la variable
   `ZONA_HORARIA`:
   - `PatentSweepApplication.main` la fija como zona por defecto de la JVM antes de arrancar Spring
     (`ZonaHoraria`). Así la toman `LocalDateTime.now()` y la sesión de PostgreSQL, porque el driver la hereda de la
     JVM.
   - `ClockConfig` crea el `Clock` con `patentsweep.zona-horaria` (por defecto `${ZONA_HORARIA:America/Bogota}`).
2. Las columnas siguen siendo `TIMESTAMP` sin zona y guardan la hora local de Colombia. El formato de la API no
   cambia (`dd/MM/yyyy HH:mm:ss`).
3. La migración **V10** convierte las fechas ya guardadas de UTC a America/Bogota en `barrido`, `configuracion`,
   `conflicto`, `evaluacion_formula`, `notificacion`, `patente`, `revision_formula` y `usuario`. ShedLock y Flyway no
   se tocan: usan la hora del servidor de base de datos y no se muestran.
4. La GUI reformatea las fechas como texto, sin `new Date()`. No muestra la zona: toda la aplicación usa la misma.

## Consecuencias

- **Positivas:**
  - las horas coinciden con las de los usuarios;
  - el historial no mezcla dos zonas;
  - la GUI ya no intercambia el día y el mes.
- **Negativas:**
  - si algún día se necesitara otra zona, el valor guardado no lleva el desfase. Pasar a `TIMESTAMPTZ` y enviar
    ISO-8601 con desfase sería la alternativa más general, pero exige cambiar el contrato de la API acordado con
    Materiales y los mensajes del PB;
  - V10 supone que los datos existentes se guardaron en UTC. Es cierto en producción y en Docker Compose. Una base
    que se haya llenado ejecutando la API fuera de Docker en Colombia quedaría corrida 5 horas: en ese caso, recrear
    la base local.
- **Pruebas:**
  - `ZonaHorariaTest` cubre la zona por defecto, una zona configurada y una inválida;
  - `GuiSeguridadIntegracionTest` verifica que el `Clock` de la aplicación esté en America/Bogota;
  - V10 se ejecuta en todas las pruebas de integración.
