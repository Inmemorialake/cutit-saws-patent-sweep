# ADR-015: Se conservan sin uso el evento de conflicto, la entidad `Notificacion` y su pool

- **Estado:** Aceptada (2026-12-09)
- **Relacionado con:** DA-07, D-24, HU-12, ADR-008, tabla 18 del DAS V4.0 (deuda técnica)
- **Fecha:** 2026-12-09

## Contexto

El DAS V3.0 (DA-07) planteaba avisar de cada conflicto nuevo a la API de Notificaciones mediante un evento de dominio
asíncrono y un estado persistido, para no detener el barrido y no enviar dos veces el mismo aviso. Con ese diseño
quedaron en el código, desde V1 y la restauración del Sprint 1 (ADR-008):

- `ConflictoDetectadoEvent`, que `ConflictoService` publica por cada conflicto nuevo.
- La entidad `Notificacion`, su enum `EstadoNotificacion`, `NotificacionRepository` y la tabla `notificacion`
  (relación uno a uno con `conflicto`, con restricciones en V6 y fechas convertidas en V10).
- El pool `notificacionExecutor` de `AsyncConfig`, pensado para el listener asíncrono.

HU-12 se resolvió de otra forma (D-24): la API de Notificaciones solo admite tipos de alerta cerrados (stock, pedidos
y condición urgente), así que el barrido avisa a Materiales/Fórmulas con un dictamen `INFRACCION`
(`DictamenBarridoService`). Desde entonces ningún listener consume el evento, nadie escribe en `notificacion` y ningún
`@Async` usa `notificacionExecutor`. El DAS V4.0 lo registra como deuda técnica: retirarlos con una migración y un
ADR, o conservarlos para una futura integración con Notificaciones.

Se evaluaron dos opciones:

| Opción | Consecuencias |
|---|---|
| (a) Retirarlos con una migración V11 (`DROP TABLE notificacion`) | Código y esquema más pequeños. El borrado de la tabla es irreversible en producción, el diagrama ER del DAS V4.0 quedaría desfasado y una integración futura con Notificaciones tendría que recuperar el código de git y volver a crear la tabla. |
| (b) Conservarlos y documentar por qué | Sin cambios de código ni de esquema. Quedan clases y una tabla sin uso, que hay que explicar para que nadie las tome por funcionalidad activa. |

## Decisión

Se conservan sin cambios `ConflictoDetectadoEvent` (y su publicación), `Notificacion`, `EstadoNotificacion`,
`NotificacionRepository`, la tabla `notificacion` y el pool `notificacionExecutor`, como punto de extensión para el
aviso por correo con la API de Notificaciones, que sigue pendiente de que ese equipo agregue un tipo de alerta de
patentes (D-24).

Reglas mientras sigan sin uso:

1. No se agrega lógica que dependa de ellos sin una HU que la pida.
2. Si se integra Notificaciones, el listener de `ConflictoDetectadoEvent` corre en `notificacionExecutor`
   (`@Async(AsyncConfig.EJECUTOR_NOTIFICACIONES)`) después del commit (`@TransactionalEventListener`) y usa la
   restricción `UNIQUE (conflicto_id)` de `notificacion` para no avisar dos veces.
3. Si al cierre del proyecto la integración sigue descartada, se retiran con una migración nueva y un ADR que
   sustituya a este.

## Consecuencias

- Producción no cambia: no hay migración ni despliegue asociado a esta decisión.
- El costo de mantenerlos es bajo: el evento sin listeners no hace nada y el pool no crea hilos hasta recibir tareas.
- `AGENTS.md`, `docs/progress.md` y el DAS V4.0 (DA-07 y tabla 18) ya los describen como código sin uso; este ADR
  deja registrado por qué se conservan.
