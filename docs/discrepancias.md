# Discrepancias y decisiones del Sprint 1

Este archivo recoge las desviaciones entre el DAS/backlog, las historias de usuario y el estado real del
código. La precedencia es la de `AGENTS.md`: código y documentación del Sprint 0 primero, después
convenciones de trabajo y, por último, DAS/backlog.

| ID | Tema | Fuentes en conflicto | Decisión adoptada |
|---|---|---|---|
| D-1 | Contrato de Materiales | El PB pedía `POST`; el Swagger real confirma `GET /formulas/aprobadas` con `pagina` y `tamanoPagina`. | Se usa la ruta real paginada; `nombre` → título, `aplicacionTecnica` → descripción. |
| D-2 | Tamaño de página | Swagger real: `tamanoPagina` con 50 por defecto y máximo 100. | 50 registros por página, fijos en el cliente. |
| D-3 | Nombre del estado | PB: `NO_PROCESADA`; HU-04/DAS: `NO_PROCESADO`. | `NO_PROCESADO`; contador `noProcesadas`. |
| D-4 | Endpoint `/barridos` | DAS lo propone; HU-01 lo condiciona al PO. | Fuera de alcance; resultados se consultan en HU-05/HU-07. |
| D-5 | Tiempos de resiliencia | 3 reintentos de 5 s + timeout de 20 s pueden exceder el límite global (S-07). | 20 s por intento (timeout de lectura HTTP); el tope de la llamada lógica en Resilience4j es 70 s (3 × 20 s + 2 × 5 s). |
| D-6 | `fechaUltimaActualizacion` | Aparece en el contrato de Materiales. | No se usa en la lógica; solo se conserva en el DTO si hace falta. |
| D-7 | Ruta de búsqueda manual | PB/DAS: `POST /busqueda`; el Sprint 0 la usaba para registrar patentes. | Se retiró el registro del Sprint 0 y la búsqueda manual pasa a `POST /busqueda` con `{ "formulaId" }`, como pide el PB. |
| D-8 | Ruta de estado | Sprint 0: `/estado/{id}`; PB HU-04: `/estado/{formulaId}`. | Solo `GET /estado/{formulaId}` (se retiró la ruta del Sprint 0); responde con `alertasActivas`, mensajes del PB y 5 s sin reintentos para verificar la fórmula. |
| D-9 | Unicidad de conflictos | ADR-002/V3: por fórmula + patente + versión; PB/HU-01: por fórmula + patente. | Dedupe por pareja en el servicio (ADR-009) y `UNIQUE (formula_id, patente_id)` en la base desde V8 (ADR-012). HU-04 cuenta los conflictos `DETECTADO` por pareja, sin filtrar la versión de la fórmula. |
| D-10 | Columnas de `barrido` | V1: `total_fallidos`/`mensaje_error`; HU-01: `noProcesadas`/mensaje de cierre. | Se reutilizan las columnas existentes mapped a nombres de dominio; sin migración nueva. |
| D-11 | Seguridad y dependencias | ADR-006 retiró JWT, Resilience4j y caché; HU-00/HU-01 los exigen. | Se restauran con ADR-008; `/health` abierto y `/prometheus` restringido. |
| D-12 | Documentación HU | `AGENTS.md` decía que HU-00/HU-02 estaban vacías; están versionadas con contenido. | Se corrige `AGENTS.md` y se usa `docs/progress.md` como estado de avance. |
| D-13 | Interfaz web y enlace a HU-08 en HU-02 | Las especificaciones iniciales asumían entrega solo por API, pero el PB V3.01 describe interacciones GUI y navegación a HU-08 (aún no implementada). | Se habilita interfaz liviana en `static/` reutilizando la base visual de HU-04, con enlace provisional (`#conflicto/{conflictoId}`) hacia HU-08 y mensajes alineados al PB. |
| D-14 | Primer barrido | HU-01 (criterio 1) inicia el barrido «cuando se cumple el intervalo configurado»; cada despliegue reinicia la API y el reloj, así que con despliegues frecuentes el barrido casi nunca llegaba a correr. | El primer barrido corre 30 s después de arrancar (`BARRIDO_AL_INICIAR=true`, `BARRIDO_RETRASO_INICIAL=30s`) y los siguientes según la frecuencia de HU-06. Usa el mismo `Trigger` con ShedLock, así que no hay barridos simultáneos. Con `false` se vuelve al comportamiento literal del PB. |
| D-15 | Rol de HU-07 | El PB pide al «Supervisor de producción», un rol que el código no define (`ADMINISTRADOR` y `SERVICIO`). | El listado lo consulta cualquier usuario autenticado, igual que HU-04; no se agrega un rol nuevo. |
| D-16 | Parámetros de HU-07 | El PB pide el 400 «El número de página no es válido» para cualquier `pagina` que no sea un entero ≥ 1; tipar el parámetro como número daría un error de conversión distinto. | `pagina` llega como texto y se valida con `^[1-9]\d{0,6}$` (hasta 7 dígitos, para no desbordar el desplazamiento de la consulta); una página mayor al total responde 200 con la lista vacía (criterio 4.1). |
| D-17 | Versión de la fórmula en HU-07 | El PB V3.0 no incluye la versión en el listado; el conflicto guarda `version_formula` al detectarse (V3). | Se muestra como dato informativo (`versionFormula` y columna «Versión»); no se filtra ni se cuenta por versión, porque la unicidad es por fórmula y patente (D-9, ADR-012). |
| D-18 | Orden del listado de HU-07 | El PB fija el orden por `fechaDeteccion` descendente; el equipo quiere ordenar también por conflicto y por versión. | Parámetros opcionales `ordenarPor` y `direccion`; sin ellos se conserva el orden del PB. |
| D-19 | Versión vigente en el listado de HU-07 | Marcar la versión actual exigiría consultar a Materiales por cada fórmula de la página. | Se marca la versión de la última revisión guardada (`esUltimaVersion`), sin llamadas externas; puede ir atrasada hasta la siguiente revisión. |
