# Progreso de los sprints

Fuente de verdad para saber qué está implementado. La arquitectura vigente está en el
[DAS V4.0](arquitectura/DAS_Patent_Sweep_V4.0.pdf). Antes de continuar, leer `AGENTS.md`, este archivo y
`git status --short --branch`. Ramas de trabajo: `agonzalez` / `ibermudez` / `jmarin` / `dtaborda` / `vyuan`.

## Estado actual

- [x] **Fase 0 — Gobernanza**: ADR-008 (restauración Sprint 1), ADR-009 (dedupe por pareja),
      ADR-010 (monitoreo y HTTPS), ADR-011 (TimeLimiter global para integraciones), ADR-012 (`UNIQUE` por pareja),
      ADR-013 (fechas en hora de Colombia), ADR-014 (acceso por rol a la consulta de conflictos),
      `docs/discrepancias.md`, este archivo y entrada en `CHANGELOG.md`.
- [x] **Fase 1 — HU-00: cimientos** (commits `edc4a36`, `3a9fc6d` y el cierre de esta fase)
  - [x] 1/3 dependencias, configuración, seguridad JWT, clientes base y variables de entorno.
  - [x] 2/3 modelo JPA, repositorios, enums y excepciones desde `238806c`.
  - [x] 3/3 pruebas base, `mvn clean verify` (33 pruebas, cobertura y Checkstyle en verde) y `AGENTS.md` actualizado.
- [x] **Fase 2 — HU-02: búsqueda manual** (`feat(HU-02)`): `MotorCoincidencias`, `FuentePatentesPort`,
      `MaterialesClient.obtenerFormula`, `FuentePatentesClient`, `ConfiguracionService.criteriosVigentes`,
      `ConflictoService` (dedupe ADR-009 y evento), `HistorialService`, controlador y DTOs de
      `POST /buscar-conflictos`. `mvn clean verify` pasa con 94 pruebas, cobertura y Checkstyle en verde.
- [x] **Fase 3 — HU-04: estado calculado** (`feat(HU-04)`): `EstadoFormulaService.consultarEstado`/`recalcular`,
      endpoint `GET /estado?formulaId=...` junto a `/estado/{id}` (D-8), reglas de ADR-003/004 y llamada desde
      `BusquedaService`. `mvn clean verify` pasa con 110 pruebas, cobertura y Checkstyle en verde.
- [x] **Fase 4 — HU-01: barrido** (4 commits `HU-01-1A` … `HU-01-1D`): planificador dinámico con
      ShedLock, cliente paginado, núcleo por fórmula, cierre/auditoría/métricas. `mvn clean verify`
      pasa con 134 pruebas, cobertura y Checkstyle en verde.
- [x] **Complemento de HU-00 — Login JWT**: `POST /api/v1/auth/login` valida usuarios existentes y emite
      token Bearer con vencimiento, username y rol; `401` genérico para credenciales inválidas y `400` para
      campos vacíos. No incluye registro ni administración de cuentas. `mvn clean verify` pasa con 142
      pruebas; Checkstyle, JaCoCo y la construcción Docker están en verde. Login y uso del token también se
      comprobaron contra PostgreSQL efímero con Docker Compose.
- [x] **Corrección de resiliencia HU-01/HU-02/HU-04**: las integraciones bloqueantes se ejecutan en un pool
      acotado y el `TimeLimiter` de 20 s envuelve la llamada lógica completa, incluidos los reintentos; los
      intentos que vencen el plazo no vuelven a consultar la API externa.
- [x] **Monitoreo y HTTPS (ADR-010)**: Actuator usa un puerto interno para Prometheus, el health check público se
      conserva con `SaludController`, y el Compose incorpora Prometheus, Grafana, node-exporter y Caddy para HTTPS.
      `mvn clean verify` pasa con 146 pruebas, JaCoCo y Checkstyle en verde.
- [x] **Ajustes PB (C-1 a C-9) y cierre de HU-02**: retiro del arquetipo del Sprint 0, `alertasActivas` y mensajes de HU-04, `CON_CONFLICTO` solo con conflictos vigentes, mensaje de lista vacía, 20 s por intento y omisión de fórmulas descontinuadas. `mvn clean verify` pasa con 160 pruebas (con Docker), cobertura y Checkstyle en verde. Cierre de HU-02: pruebas de integración
      (`IntegracionBase`, `BusquedaManualIntegracionTest`, `BusquedaManualResilienciaTest`), retiro de la llamada
      redundante a `recalcular` en `BusquedaService` y migración V8 (ADR-012, aceptada el 2026-11-25).
- [x] **Complemento GUI HU-02 (`static/`)**: adaptación de la interfaz web liviana (`index.html`, `app.js`,
      `estilos.css`) reutilizando la base visual de HU-04 para la vista **Patentes > Búsqueda Manual**, botón
      **“Buscar Coincidencias”**, validación `form-NNN`, manejo de estados/mensajes del PB y enlaces provisionales
      (`#conflicto/{conflictoId}`) listos para HU-08.
- [x] **Cierre de brechas del PB en HU-02/HU-04**: la búsqueda manual pasa a `POST /api/v1/patentes/busqueda`
      (D-7, criterio 2 de HU-02) y la GUI de HU-04 se alinea con el criterio 3.5: vista «Patentes > Estado de
      Barrido», botón «Ver Estado de Barrido», tabla de `alertasActivas` con enlace a HU-08 y el mensaje «La
      fórmula no tiene alertas activas». HU-01 (criterio 1.1): el barrido omitido queda en la tabla `barrido`
      con estado `OMITIDO` (sin migración: la columna es `VARCHAR`). Se agrega `docs/HU/HU-04.md` y ADR-012 pasa a
      «Aceptada».
- [x] **HU-05 — Historial de auditoría**: `GET /api/v1/patentes/historial/{formulaId}?pagina={n}` (solo
      `ADMINISTRADOR`) devuelve páginas de 20 eventos por `fechaRevision` descendente, verifica la fórmula en
      Materiales/Fórmulas en 5 s sin reintentos y usa los mensajes del PB para 400/404/503/500; sin eventos o
      página fuera de rango responde 200 con `eventos: []`. El `usuarioResponsable` es el usuario que ejecutó
      la `BUSQUEDA_MANUAL` y `SISTEMA` en los orígenes automáticos. Incluye `HistorialMapper`,
      `HistorialExceptionHandler`, consulta append-only en `RevisionFormulaRepository`, pruebas unitarias,
      `@WebMvcTest`, integración con Testcontainers/WireMock, seguridad y la vista web
      **Patentes > Historial de Patentes** con tabla y paginación anterior/siguiente. `mvn clean verify` pasa
      con 207 pruebas, cobertura y Checkstyle en verde.
- [x] **Sprint 2 — HU-03: evaluación automática de patente**: recibe solicitudes con ticket único, responde 202 y
  procesa la evaluación en segundo plano; consulta Materiales y la fuente de patentes, registra conflictos e
  historial, y envía el dictamen a `POST /formulas/{id}/dictamen-patente`. El cuerpo sigue el contrato confirmado
  por Materiales: `ticketEvaluacionId`, `resultado` y `patentesEnConflicto` como objetos con `conflictoId` y
  `titulo` (el `formulaId` se envía en la ruta). Ante timeout/5xx del dictamen reintenta hasta 3 veces, con 5 s
  entre intentos; los 4xx no se reintentan. Estados terminales: `COMPLETADA`, `FALLIDA` o `PENDIENTE_DE_ENVIO`;
  los fallos durante la evaluación no envían dictamen y quedan en el historial como `FALLO_TECNICO`.
  `mvn -f patent-sweep/backend/pom.xml clean verify` pasa con 197 pruebas, JaCoCo (umbrales de `service` y
  `exception`) y Checkstyle en verde; incluye la integración PostgreSQL/Testcontainers + WireMock.
- [x] **Sprint 2 — HU-09: descarte de un conflicto (backend)**: `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte`
  (solo `ADMINISTRADOR`) pasa el conflicto de `DETECTADO` a `DESCARTADO` con motivo, usuario del token y fecha.
  Bloqueo de fila para descartes simultáneos (200 + 409), rollback ante fallo de la base y mensajes del PB para
  400/404/409/500. Sin migración. Detalle en `docs/HU/HU-09.md`. `mvn clean verify` pasa con 263 pruebas,
  cobertura y Checkstyle en verde.
- [x] **HU-09 — GUI del descarte**: modal `<dialog>` con motivo, contador, «Confirmar Descarte»/«Cancelar»,
  errores de la API y toast verde; se abre con `abrirDescarte(conflictoId, alTerminar)`.
- [x] **Ajuste de HU-04 — nombre y explicación del estado**: la respuesta de
  `GET /api/v1/patentes/estado/{formulaId}` incluye `nombreFormula` desde Materiales y `explicacionEstado` para
  los cuatro estados; la GUI presenta ambos sin cambiar el significado del campo `mensaje`.
  `mvn -f patent-sweep/backend/pom.xml clean verify` pasa con 263 pruebas, JaCoCo y Checkstyle en verde;
  la sintaxis de `app.js`, Compose y la imagen Docker también se verificaron.
- [x] **HU-08 — ficha de la patente en conflicto (adelantada del Sprint 3)**: `GET /api/v1/patentes/conflictos/{conflictoId}`
  (solo `ADMINISTRADOR` desde el Sprint 3, ADR-014) lee la ficha de la base de PS, sin consultar la fuente externa; 400/403/404/500 con los
  mensajes del PB. La GUI la abre en un modal desde cualquier fila con `#conflicto/{id}` (HU-02, HU-04 y HU-07),
  con «Cerrar», «Descartar Conflicto» (HU-09) y «Volver a Conflictos» en el 404. Detalle en `docs/HU/HU-08.md`.

- [x] **HU-07 — Listado consolidado de conflictos** (rama `vyuan-hu07`): `GET /api/v1/patentes/conflictos` con
      filtros `estadoConflicto` y `formulaId`, 20 por página y orden por `fechaDeteccion` descendente
      (`ListadoConflictosService`, `ConflictoController`, `ConflictoRepository` con `Specification`), mensajes del
      PB en `ListadoConflictosExceptionHandler` y vista **Patentes > Gestión de Conflictos** en `static/`. Pruebas
      de servicio, controlador, mapper e integración (esta última necesita Docker). Documentación en
      `docs/HU/HU-07.md`; decisiones D-15, D-16 y D-17.
- [x] **Sprint 2 — HU-10: criterios de búsqueda** (rama `dtaborda`, #57): `PUT /api/v1/patentes/configuracion/criterios-busqueda`
  (solo `ADMINISTRADOR`) guarda una nueva configuración activa con 1 a 20 clasificaciones IPC/CPC únicas,
  normalizadas, de hasta 15 caracteres y presentes en el catálogo `clasificacion_patente`, y un rango de fecha
  relativo opcional (`MESES`/`ANOS`). Conserva la frecuencia vigente, deja auditoría en el log con `traceId` y
  responde 200/400/401/403/500 con los mensajes del PB. Barrido (HU-01), búsqueda (HU-02) y evaluación (HU-03)
  leen `criteriosVigentes()` en cada ejecución. Vista **Configuración de Barrido > Criterios de búsqueda** con
  chips y toast. Detalle en `docs/HU/HU-10.md`.
- [x] **Reparación de la GUI tras la fusión de HU-10 (#57)**: `index.html` vuelve a tener las vistas de HU-02, HU-04,
  HU-05, HU-07 y HU-10, los modales de HU-08 y HU-09 una sola vez y fuera de `<main>`, y `irA` recorre todas las
  vistas sin fallar si alguna falta. Verificado con Chrome headless: login, menú, Configuración, Gestión de
  Conflictos, ficha, descarte, toast, 404 y «Volver a Conflictos», sin errores de JavaScript.

- [x] **Cierre del Sprint 2 (`v1.0.0-beta.6`)**: PR #59 a `main` y despliegue del 2026-12-02. `mvn clean verify`
  pasa con 364 pruebas (con Docker), JaCoCo y Checkstyle en verde. Se completan `docs/HU/HU-03.md` y `HU-05.md`,
  la colección de Postman (51 peticiones: se suman HU-03, HU-07 y HU-10), `GUIA_EJECUCION.md`, `README.md`,
  `AGENTS.md` y el `CHANGELOG.md` de la versión. Etiqueta `v1.0.0-beta.6` sobre `22aed44`, el merge desplegado.
- [x] **Newman contra producción (2026-12-02)**: se corrió la colección sin HU-09, que es irreversible. Las 44
  peticiones respondieron y pasaron 89 de 96 comprobaciones. Las 7 que fallan dependen de datos de pruebas
  anteriores, no de errores de la API:
  - `form-001` ya tenía sus 2 conflictos descartados, así que su estado es `LIBRE`, y la ficha de HU-08 no
    encuentra ninguna alerta activa para consultar.
  - `form-003` ya había sido evaluada por HU-03, así que ya no está `NO_PROCESADO`.

  Después de la corrida se restauraron los criterios de búsqueda que había en producción.

## Sprint 3 (cerrado — `v1.0.0-beta.7`)

- [x] HU-08 — ficha del conflicto (adelantada al Sprint 2; ver arriba). En el Sprint 3 gana la fórmula histórica
      (`formulaEvaluada`) y la comparación desde el botón de la ficha.
- [x] HU-06 — `PUT /api/v1/patentes/configuracion/frecuencia` (solo `ADMINISTRADOR`), con `FrecuenciaController`
      y `FrecuenciaBarridoService`. Guarda una nueva configuración activa que conserva los criterios de HU-10, y
      la GUI suma el bloque «Frecuencia» en Configuración de Barrido. La frecuencia rige desde la ejecución que
      sigue al barrido ya agendado (D-20). Detalle en `docs/HU/HU-06.md`. `mvn clean verify` pasa con 400 pruebas
      (con Docker), JaCoCo y Checkstyle en verde; la GUI se revisó en Chrome headless (validaciones, guardado y
      restauración) y Newman pasa las carpetas de HU-06 y HU-10.
- [x] HU-11 — `GET /api/v1/patentes/configuracion/criterios-busqueda` (solo `ADMINISTRADOR`): devuelve en una
      respuesta las clasificaciones, el rango de fecha relativo, la frecuencia y la fecha de vigencia de la
      configuración activa (la inicial si nunca se modificó), con 401/403/500 y el mensaje del PB. La GUI de
      Configuración de Barrido carga esos valores al abrirse y bloquea los botones de guardar si la lectura falla;
      cierra D-21. Detalle en `docs/HU/HU-11.md`.
- [x] HU-12 — aviso automático de conflictos, **adaptado** (D-24): en lugar de la API de Notificaciones (que no
      tiene un tipo de alerta de patentes), `DictamenBarridoService` envía a Materiales el dictamen `INFRACCION` sin
      ticket (`origen: BARRIDO_AUTOMATICO`) cuando el barrido deja conflictos `DETECTADO` en una fórmula aprobada.
      Apagado por defecto (`BARRIDO_DICTAMEN_MATERIALES=false`) hasta que Materiales acepte dictámenes sin ticket;
      un fallo no interrumpe el barrido. Pruebas en `DictamenBarridoServiceTest` y `BarridoServiceTest`; falta la
      prueba conjunta con Materiales. Detalle en `docs/HU/HU-12.md`.
- [x] Restricción de acceso por rol (ADR-014, D-25): `GET /conflictos` (HU-07) y `GET /conflictos/{id}` (HU-08)
      pasan a ser solo `ADMINISTRADOR` y responden 403 con `SERVICIO`; la GUI muestra a `SERVICIO` solo Estado de
      Barrido. Pruebas de controlador e integración actualizadas.
- [x] Auditoría y corrección del frontend: `docs/auditoria-frontend/`, ADR-013 (fechas en UTC-5, migración V10) y
      D-22/D-23. 0 violaciones de axe en 14 estados; Content-Security-Policy estricta; nuevo sistema visual
      («acero templado») con selector de tema claro/oscuro/sistema, 10 filas por página en las tablas y fuente
      alojada en el servidor.
- [x] **Cierre del Sprint 3 (`v1.0.0-beta.7`)**: documentación al día con el código (`README.md`, `AGENTS.md`,
      `CHANGELOG.md`, `docs/progress.md`, `docs/discrepancias.md`, `docs/integraciones.md`, las HU, las guías y
      ADR-014) y etiqueta `v1.0.0-beta.7` sobre el merge de `develop` en `main`. `mvn clean verify` pasa (con Docker), JaCoCo y
      Checkstyle en verde; el conteo de pruebas está en [`pruebas/plan-e-informe-de-pruebas.md`](pruebas/plan-e-informe-de-pruebas.md).

## `v1.0.0-beta.8`: cierre de documentación y deuda técnica

- [x] ADR-015: se conservan sin uso `ConflictoDetectadoEvent`, `Notificacion`, su repositorio, la tabla
      `notificacion` y el pool `notificacionExecutor`, como punto de extensión para un aviso por correo con
      Notificaciones; se retirarían con una migración y un ADR nuevo si esa integración se descarta.
- [x] Pruebas de arquitectura con ArchUnit (`ArquitecturaTest`, 5 reglas del DAS) y `ConfiguracionRepository` sin
      operaciones de borrado (DA-10).
- [x] Carpeta de HU-11 en la colección de Postman (200, 401 y 403), probada con Newman en local.
- [x] [`pruebas/plan-e-informe-de-pruebas.md`](pruebas/plan-e-informe-de-pruebas.md): estrategia, número de pruebas
      por tipo, cobertura, Newman y lo que no se prueba automáticamente.
- [x] Documentación al día (README del backend, `AGENTS.md`, DAS V4.0 con sus fuentes PlantUML, ADR-013 aceptada,
      `.mailmap`) y etiqueta y GitHub Releases de `v1.0.0-beta.1` a `v1.0.0-beta.7`.
- [x] HU-05 (GUI, #76): «Resumen de auditoría» con el total de eventos y la última revisión en la vista de Historial;
      revisada en Chrome headless (paginación y cambio de fórmula, sin errores de JavaScript).

**Pendientes después del Sprint 3** (no bloquean la versión):

- Prueba conjunta con Materiales del dictamen sin ticket (HU-12) y activación de `BARRIDO_DICTAMEN_MATERIALES`.
- Aviso por correo con la API de Notificaciones, si su equipo agrega un tipo de alerta de patentes.

Las integraciones con otros equipos (Materiales/Fórmulas y Notificaciones), sus pendientes y la guía de acceso
para la cuenta `SERVICIO` están en [`docs/integraciones.md`](integraciones.md).

## Cómo reanudar en otra sesión

```bash
git status --short --branch
git log --oneline -8
mvn -f patent-sweep/backend/pom.xml -q -DskipTests compile
```

Buscar el primer ítem sin marcar, ejecutar solo ese corte, pasar `mvn clean verify` y hacer commit con
mensaje Conventional Commit en español según `AGENTS.md`. Actualizar este archivo antes de terminar.

## Gates

- `cd patent-sweep/backend && mvn clean verify`: compilación, pruebas, JaCoCo ≥ 80 % en `service` y
  `exception`, Checkstyle sin violaciones y JAR.
- `cd patent-sweep && docker compose up -d --build --wait`: API en `localhost:8085`.
- SonarCloud en PR y `main`; no fusionar con CI en rojo.
