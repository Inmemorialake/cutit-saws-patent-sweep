# Changelog

Todos los cambios notables del proyecto **Patent Sweep (Equipo 1)** se documentan en este archivo.

El formato sigue [Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/).
El versionado sigue [Semantic Versioning](https://semver.org/lang/es/).

---

## [Unreleased]

## [1.0.0-beta.8] — 2026-12-09 · Cierre de documentación y deuda técnica del Sprint 3

Cierre de la documentación del Sprint 3 y deuda técnica, después de etiquetar `v1.0.0-beta.7`, más el resumen de
auditoría en la vista de Historial (HU-05).

### Añadido

- HU-05 (GUI): la vista «Historial de Patentes» muestra un «Resumen de auditoría» con el total de eventos y la última
  revisión (fecha, origen, resultado y usuario responsable), que se mantiene al paginar, y debajo el historial
  completo.
- `ArquitecturaTest` (ArchUnit) verifica las reglas del DAS: los controladores no dependen de los repositorios, solo
  `integration` usa `RestClient` (`config` solo construye los beans), los controladores no exponen entidades en sus
  firmas públicas, los repositorios del historial no exponen borrados y las capas van en el sentido
  controller → service → (integration | repository). Las excepciones acordadas (`controller.dto` como contrato
  compartido y `BarridoRecovery` con acceso al repositorio) quedan documentadas en la prueba.
- Colección de Postman: carpeta de HU-11 (`GET /configuracion/criterios-busqueda`) con 200, 401 y 403. El 403 usa
  una cuenta `SERVICIO` opcional (`usernameServicio` y `passwordServicio` en el entorno); sin ella esas peticiones se
  omiten.
- `docs/pruebas/plan-e-informe-de-pruebas.md`: estrategia, número de pruebas por tipo, umbrales y cobertura de
  JaCoCo, la corrida de Newman del 2026-12-02 y lo que no se prueba automáticamente. Es la única fuente del número de
  pruebas.
- DAS V4.0 en `docs/arquitectura/` (PDF y DOCX), con las fuentes PlantUML de sus figuras en
  `docs/arquitectura/diagramas/` y cómo regenerarlas. La V3.0 se conserva como historial.
- ADR-015: `ConflictoDetectadoEvent`, la entidad `Notificacion`, su repositorio, la tabla `notificacion` y el pool
  `notificacionExecutor` siguen sin uso desde D-24, pero se conservan como punto de extensión para un aviso por correo
  con la API de Notificaciones. Sin cambios de código ni de esquema.
- `.mailmap` une las identidades duplicadas del historial.

### Cambiado

- `ConfiguracionRepository` extiende `Repository` en lugar de `JpaRepository` y solo declara `findByActivaTrue` y
  `saveAndFlush`: el historial de configuraciones deja de exponer borrados (DA-10).
- `patent-sweep/README.md`: la sección 1 describe el flujo real de `POST /api/v1/patentes/busqueda`
  (`BusquedaController` → `BusquedaService` → `MaterialesClient`, `FuentePatentesClient`, `MotorCoincidencias` y
  `ConflictoService` → `ProblemDetail`) en lugar del arquetipo retirado del Sprint 0; la estructura lista los
  paquetes y clases reales, la sección 8 relaciona cada decisión DA vigente con el código (DA-05 a DA-11 ya
  volvieron), WireMock deja de describirse en futuro y la cobertura remite al plan de pruebas.
- Los enlaces al DAS de `README.md`, `patent-sweep/README.md`, `AGENTS.md`, `CONTRIBUTING.md`, `docs/progress.md`,
  `docs/HU/HU-00.md` y la plantilla de PR apuntan a la V4.0, y los ADR citan en «Relacionado con» las decisiones DA
  según la tabla 19 (anexo A) del DAS.
- `AGENTS.md`: se retira la trampa del nombre `cutit-saws-materiales-api` (el directorio y el remoto ya se llaman
  `cutit-saws-patent-sweep`) y el número de pruebas deja de repetirse en varios documentos.
- `docs/progress.md`: las ramas de trabajo incluyen `agonzalez` e `ibermudez`.
- ADR-013 (fechas en hora de Colombia) pasa de «Propuesta» a «Aceptada».
- `docs/HU/HU-01.MD` pasa a `HU-01.md` y los archivos de `docs/ia/` dejan de tener espacios en el nombre.

## [1.0.0-beta.7] — 2026-12-09 · Sprint 3

Cierra el Sprint 3: HU-06 (frecuencia del barrido), HU-11 (consulta de los criterios vigentes) y HU-12 (aviso
automático de conflictos, adaptado al flujo con Materiales), más la GUI renovada y la restricción de la consulta de
conflictos al rol `ADMINISTRADOR`. La HU-08, adelantada en `v1.0.0-beta.6`, gana la fórmula histórica.

### Añadido

- HU-06: `PUT /api/v1/patentes/configuracion/frecuencia` (solo `ADMINISTRADOR`) cambia la frecuencia del
  barrido automático: `HORAS` de 1 a 720, `DIAS` de 1 a 30 o `SEMANAS` de 1 a 4. Responde 200/400/401/403/500
  con los mensajes del PB.
  - Guarda una nueva configuración activa que conserva las clasificaciones y el rango de HU-10.
  - Registra quién hizo el cambio, la fecha, el valor anterior y el nuevo.
  - El planificador la usa desde la ejecución que sigue al barrido ya agendado (D-20).
- HU-06: bloque «Frecuencia» en Configuración de Barrido de la GUI, con validación en el navegador y toasts.
- HU-11: `GET /api/v1/patentes/configuracion/criterios-busqueda` (solo `ADMINISTRADOR`) devuelve las clasificaciones,
  el rango de fecha relativo, la frecuencia del barrido y la fecha de vigencia de la configuración activa; si nunca
  se modificó, devuelve la inicial. Falla con 500 y el mensaje del PB si no se puede leer.
- HU-11: «Configuración de Barrido» carga la frecuencia, las clasificaciones y el rango vigentes al abrirse, muestra
  desde cuándo rigen y deshabilita los botones de guardar si la lectura falla (cierra D-21).
- HU-12 (adaptada, D-24): cuando el barrido automático registra conflictos vigentes en una fórmula aprobada, envía a
  Materiales el dictamen `INFRACCION` sin ticket, con `origen: BARRIDO_AUTOMATICO` y un mensaje
  (`DictamenBarridoService`). Se envía un dictamen por fórmula, con los conflictos `DETECTADO` (máximo 50). Está
  apagado por defecto (`BARRIDO_DICTAMEN_MATERIALES=false`) hasta que Materiales lo acepte, y un fallo del envío no
  interrumpe el barrido. `DictamenPatenteDTO` gana `origen` y `mensaje`, que se omiten cuando son nulos. El aviso por
  correo con la API de Notificaciones queda como trabajo futuro: su API no tiene un tipo de alerta de patentes.
- HU-08: la ficha del conflicto incluye la fórmula histórica y su composición desde la revisión que detectó el
  conflicto. En la GUI se puede abrir la comparación desde el botón de la ficha; los conflictos sin instantánea
  histórica se identifican explícitamente.
- HU-07: el listado de conflictos se puede ordenar por conflicto, versión o fecha (`ordenarPor` y `direccion`; en la
  GUI, desde las cabeceras), y marca en verde la versión vista en la última revisión de cada fórmula
  (`esUltimaVersion`).
- HU-03: los rechazos HTTP de Materiales al recibir un dictamen conservan el mensaje y `X-Trace-Id` remotos en los
  logs y en el estado de la evaluación, para identificar la causa del rechazo sin exponerla en respuestas públicas.
- HU-03: los nombres de campos del dictamen fijan explícitamente el camelCase del contrato de Materiales.
- Integración con el detalle de Materiales: se mapean `formulaId`, los campos `sku`/`nombre` de los componentes y sus
  cantidades/unidades para que la búsqueda manual pueda persistir la fórmula recibida.
- Integración con Materiales: el listado aprobado usa el endpoint real
  `GET /formulas/aprobadas?pagina={n}&tamanoPagina=50`, en lugar de `GET /formulas?estado=APROBADA&pagina={n}`.
- Las llamadas a Materiales pueden autenticarse con `X-API-Key`; la clave se configura mediante
  `MATERIALES_API_KEY` y se propaga desde `.env` al contenedor de la API.
- GUI: las pestañas superiores pasan a un menú lateral con las páginas de Patentes, y la barra superior muestra la
  ruta de navegación («Patentes › página actual»). En pantallas angostas el menú queda arriba.
- GUI: el campo de clasificaciones de búsqueda sugiere las seis opciones IPC/CPC precargadas en V2 y permite
  agregarlas con un clic; también conserva la entrada libre de clasificaciones del catálogo.
- GUI: selector de tema (Claro, Oscuro y Sistema) al pie del menú. La elección se recuerda, «Sistema» sigue a
  `prefers-color-scheme` en vivo y el tema se aplica antes de pintar, sin destellos.
- Simulador de patentes: nuevas patentes de un solo material o sin materiales (`PAT-100005` a `PAT-100009`,
  `PAT-200003`, `PAT-200004`, `PAT-400001` a `PAT-400003`) y mock para «Aislante para herramienta industrial». No
  cambian los conflictos esperados de las fórmulas simuladas.
- Pruebas `FrecuenciaBarridoServiceTest`, `FrecuenciaControllerTest` y `FrecuenciaBarridoIntegracionTest`, y
  carpeta HU-06 en la colección de Postman.
- Documentación: perfiles técnicos de integración con Materiales y Fabricación en `docs/perfiles-tecnicos/`,
  auditoría del frontend en `docs/auditoria-frontend/`, ADR-013 (fechas en hora de Colombia) y ADR-014 (acceso por
  rol a la consulta de conflictos).

### Seguridad

- Acceso por rol (ADR-014, D-25): `GET /api/v1/patentes/conflictos` (HU-07) y `GET /api/v1/patentes/conflictos/{id}`
  (HU-08) pasan de «cualquier usuario autenticado» a solo `ADMINISTRADOR`; con `SERVICIO` responden 403. El resto
  conserva su rol: `POST /evaluar-formula` y `GET /estado/{formulaId}` aceptan `SERVICIO` o `ADMINISTRADOR`; búsqueda
  manual, historial, descarte y los endpoints de configuración (HU-06, HU-10 y HU-11) son solo `ADMINISTRADOR`. Los
  denegados devuelven `403 Forbidden` con el mensaje «No tiene permisos para realizar esta operación», y las pruebas
  de controlador e integración se actualizaron.
- GUI: el menú oculta Historial, Gestión de Conflictos, Búsqueda Manual y Configuración al rol `SERVICIO` (solo ve
  Estado de Barrido), los números de conflicto de Estado de Barrido dejan de ser enlaces para ese rol y la ruta de la
  ficha lo devuelve a su vista. El backend sigue autorizando cada endpoint.
- Content-Security-Policy estricta en la GUI (solo recursos propios, sin scripts ni estilos en línea, sin marcos) y
  favicon público.

### Cambiado

- GUI: todas las tablas muestran 10 filas por página como máximo (antes 3 alertas, 7 eventos de historial y 4
  elementos en búsqueda manual). En pantallas anchas y altas, Búsqueda Manual, Historial y Gestión de Conflictos no
  desplazan la página: los filtros quedan arriba, la paginación abajo y las filas se desplazan dentro de su marco con
  el encabezado fijo. En conflictos el código y el título de la patente van en una línea.
- Fechas en hora de Colombia (UTC-5) en toda la aplicación, configurable con `ZONA_HORARIA`. La migración V10
  convierte las fechas existentes (ADR-013).
- GUI accesible (WCAG 2.2 AA, auditoría en `docs/auditoria-frontend/`): 0 violaciones de axe, errores junto al
  campo, un solo sistema de avisos, URL por vista, título y `<h1>` por vista, aviso de sesión por vencer,
  rótulos en español y contraste de 3:1 o más en los controles.
- Nuevo sistema visual de la GUI («acero templado»): degradado de templado en la barra superior, que hace un barrido
  mientras hay consultas en curso; profundidad en tres niveles; tipografía Atkinson Hyperlegible Next alojada en el
  servidor; micro-animaciones que respetan `prefers-reduced-motion`; silueta de disco de sierra en el ingreso.

### Corregido

- Dictamen a Materiales: el identificador del conflicto se envía siempre con seis dígitos y el título se corta a 60
  caracteres, como exige su contrato (hay patentes de 61 y 62 caracteres); el dictamen del barrido envía como máximo 50
  patentes.
- Simulador de patentes: las aplicaciones de prueba reconocen también `FALLO SIMULADO` y `LENTA SIMULADA` (sin guion),
  que son los textos cargados en Materiales; los textos con guion siguen funcionando.
- Integración con Materiales real: `GET /formulas/aprobadas` devuelve un objeto paginado
  (`formulas[]`, `totalPaginas`) y no un arreglo; el cliente lo lee con `PaginaFormulasAprobadasDTO`, acepta
  `formulaId` como código y ya no deserializa `fechaUltimaActualizacion`, que no se usaba. Los mocks y las
  pruebas siguen el formato real.
- GUI: una llave sin cerrar en `estilos.css` desactivaba 16 reglas: el menú no se adaptaba en celulares, la ficha
  medía 512 px y los encabezados de orden se veían como botones.
- GUI: las fechas con hora se mostraban con el día y el mes intercambiados (`new Date()` leía `dd/MM` como `MM/dd`)
  y en UTC.

---

## [1.0.0-beta.6] — 2026-12-02 · Sprint 2

Cierra el Sprint 2 (HU-03, HU-05, HU-07, HU-09 y HU-10) e incluye HU-08, adelantada del Sprint 3. Desplegada en
producción con el PR #59.

### Añadido

- HU-03 completada: recepción asíncrona con ticket único, evaluación de fórmula, registro de conflictos e
  historial, y envío del dictamen a `POST /formulas/{id}/dictamen-patente`. El cuerpo usa el contrato confirmado
  por Materiales (`ticketEvaluacionId`, `resultado` y `patentesEnConflicto` como objetos con `conflictoId` y
  `titulo`); el `formulaId` se envía en la ruta. Los errores técnicos de evaluación no generan dictamen.
- HU-03: reintentos del dictamen para timeout/5xx, estados `COMPLETADA`, `FALLIDA` y `PENDIENTE_DE_ENVIO`,
  mapeo WireMock e integración de extremo a extremo con PostgreSQL/Testcontainers.
- HU-04: `GET /api/v1/patentes/estado/{formulaId}` incluye el nombre de la fórmula y una explicación del estado
  calculado. La GUI muestra ambos campos junto al identificador, las alertas activas y la fecha de revisión.
- HU-05: `GET /api/v1/patentes/historial/{formulaId}?pagina={n}` devuelve el historial de auditoría de una
  fórmula en páginas de 20 eventos, del más reciente al más antiguo, con `fechaEvento`, `tipoOrigen`,
  `resultado` y `usuarioResponsable` (`SISTEMA` en los orígenes automáticos). Verifica la fórmula en
  Materiales/Fórmulas (5 s sin reintentos) y responde 200/400/401/403/404/500/503 con los mensajes del PB;
  una fórmula sin eventos o una página fuera de rango devuelve 200 con `eventos: []`. Solo `ADMINISTRADOR`.
  La GUI incorpora **Patentes > Historial de Patentes** con tabla y paginación anterior/siguiente.
- HU-07: `GET /api/v1/patentes/conflictos` lista los conflictos de patentes con los filtros opcionales
  `estadoConflicto` y `formulaId`, en páginas de 20 y del más reciente al más antiguo; una página fuera de
  rango o sin resultados responde 200 con la lista vacía y el mensaje del PB. Si se filtra por fórmula se
  verifica en Materiales (404 y 503 según el PB). La GUI suma la vista **Patentes > Gestión de Conflictos**
  con filtros, tabla (incluye la versión de la fórmula evaluada), paginación y «Limpiar filtros». Ver
  `docs/HU/HU-07.md`.
- HU-08 (adelantada del Sprint 3): `GET /api/v1/patentes/conflictos/{conflictoId}` devuelve la ficha técnica de
  la patente en conflicto desde la base de Patent Sweep (sin consultar la fuente externa), con reivindicaciones
  como arreglo y los datos del descarte solo si el conflicto está `DESCARTADO`. Responde 200/400/401/404/500 con
  los mensajes del PB. La GUI abre la ficha en un modal desde cualquier fila de conflictos (`#conflicto/{id}`),
  con «Cerrar», «Descartar Conflicto» y «Volver a Conflictos».
- HU-09: `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte` descarta un conflicto `DETECTADO` como falso
  positivo y guarda el motivo (10 a 500 caracteres), el usuario del token y la fecha. El descarte es permanente
  para la pareja fórmula-patente y el conflicto deja de contar como alerta activa en HU-04. Responde
  200/400/401/403/404/409/500 con los mensajes del PB; dos descartes simultáneos se serializan con bloqueo de
  fila (uno 200 y otro 409) y un fallo de la base hace rollback. Solo `ADMINISTRADOR`. La GUI abre el modal
  de descarte desde la ficha de HU-08, muestra un toast verde y recarga la ficha con el estado `DESCARTADO`.
  Postman, README y la guía de ejecución incluyen los casos del descarte.
- HU-10: `PUT /api/v1/patentes/configuracion/criterios-busqueda` permite al `ADMINISTRADOR` configurar y
  actualizar las clasificaciones IPC/CPC (1 a 20 códigos únicos, normalizados y de hasta 15 caracteres) y el
  rango de fecha relativo opcional (`cantidad` positiva y unidad `MESES` o `ANOS`) para futuros barridos,
  búsquedas y evaluaciones, devolviendo los criterios vigentes, `fechaVigencia` y mensaje de confirmación
  (200/400/401/403/500 con `ProblemDetail` y `traceId`). Incluye documentación OpenAPI/Swagger en
  `ConfiguracionController`, vista **Configuración de Barrido > Criterios de búsqueda** en la GUI (`index.html`,
  `estilos.css`, `app.js`) con gestión de chips, validación y notificaciones toast, además de la integración
  con los avances de `develop` y pruebas (`MaterialesClientTest`).
- Documentación del cierre: `docs/HU/HU-03.md` y `HU-05.md`; la colección de Postman pasa a 51 peticiones con las
  carpetas de HU-03, HU-07 y HU-10; `GUIA_EJECUCION.md`, `README.md`, `AGENTS.md` y `docs/progress.md` describen el
  estado del Sprint 2 y lo pendiente del Sprint 3 (HU-06, HU-11 y HU-12).

### Cambiado

- HU-07: el listado de conflictos se puede ordenar por conflicto, versión o fecha (`ordenarPor` y `direccion`; en la
  GUI, desde las cabeceras), y marca en verde la versión vista en la última revisión de cada fórmula
  (`esUltimaVersion`).
- GUI: las pestañas superiores pasan a un menú lateral con las páginas de Patentes, y la barra superior muestra la
  ruta de navegación («Patentes › página actual»). En pantallas angostas el menú queda arriba.

### Corregido

- GUI: al fusionar HU-10 (#57), `index.html` perdió la vista y el botón de **Gestión de Conflictos** (HU-07), dejó
  sin cerrar el formulario de **Configuración de Barrido** y duplicó el modal de descarte, con los modales de HU-08
  y HU-09 dentro de ese formulario. `app.js` se detenía al cargar (`TypeError` por `form-conflictos` inexistente)
  y la página quedaba en blanco. Se restauran las cinco vistas, un solo modal de cada tipo fuera de `<main>` y la
  carga del listado al entrar a Gestión de Conflictos.
- Swagger: `POST /api/v1/patentes/busqueda` no enviaba el token de "Authorize" y respondía 401, porque a
  `BusquedaController` le faltaba `@SecurityRequirement`. También se documenta la respuesta 500.

## [1.0.0-beta.5] — 2026-11-25 · Swagger por HTTPS y barrido al arrancar

### Añadido

- HU-01 (D-14): el primer barrido automático corre 30 s después de arrancar la API, en lugar de esperar una
  frecuencia completa (24 h por defecto); los siguientes siguen la frecuencia de HU-06. Cada despliegue reinicia
  la API, así que antes el barrido casi nunca llegaba a correr. Se controla con `BARRIDO_AL_INICIAR` (por defecto
  `true`) y `BARRIDO_RETRASO_INICIAL` (por defecto `30s`); ShedLock sigue evitando barridos simultáneos.

### Corregido

- Swagger en producción no funcionaba: el contrato OpenAPI anunciaba `http://patent-sweep.inmemorialake.dev` y el
  navegador bloqueaba las peticiones por contenido mixto (página HTTPS que llama a HTTP). Con
  `server.forward-headers-strategy: native`, la API usa las cabeceras `X-Forwarded-Proto/Host` que envía Caddy y
  anuncia `https://`.

## [1.0.0-beta.4] — 2026-11-25 · Barrido funcional en producción

### Corregido

- APIs simuladas: faltaba el mock del listado `GET /formulas?estado=APROBADA&pagina={n}`; WireMock respondía 404 y
  el barrido automático terminaba `FALLIDO`. Ahora la página 1 devuelve `form-001`, `form-002` y `form-004` y las
  siguientes vienen vacías.
- El CD reemplazaba `mocks/` pero no reiniciaba WireMock, que seguía con los mocks viejos. `docker-compose.yml`
  agrega la etiqueta `co.edu.univalle.patentsweep.mocks-version` en `apis-simuladas`: al subirla, el despliegue
  recrea el contenedor.
- `.gitignore` excluía `docs/postman/` (por la regla del workspace local de Postman): la colección nunca se había
  subido. Se agrega la excepción `!docs/postman/`.
- `GUIA_EJECUCION.md` ya no muestra el registro de patentes del Sprint 0 ni la ruta `/estado?formulaId=`.

### Añadido

- Mock de la fórmula `form-004` (aprobada y sin patentes que coincidan): caso `LIBRE` para la demo.
- `MocksDelRepositorioIntegracionTest`: corre el barrido, las búsquedas y el estado contra los mocks de
  `patent-sweep/mocks`, para que el CI detecte un mock roto.
- Colección de Postman: casos «Sin conflictos (form-004)» y «Libre (form-004)» (17 peticiones).

## [1.0.0-beta.3] — 2026-11-25 · Cierre del Sprint 1: HU-01, HU-02 y HU-04, login y GUI

### Cambiado

- HU-04: ruta `GET /estado/{formulaId}`, respuesta con `alertasActivas`, mensaje de éxito y errores del PB (400/503/500) y verificación de la fórmula en 5 s sin reintentos (política `materialesVerificacion`).
- HU-02: la búsqueda manual pasa a `POST /api/v1/patentes/busqueda`, como pide el PB; se retira `POST /buscar-conflictos` (D-7).
- HU-04 (GUI): la vista se llama «Patentes > Estado de Barrido», el botón «Ver Estado de Barrido» y muestra la tabla de `alertasActivas` (o «La fórmula no tiene alertas activas»).
- HU-01 (criterio 1.1): un barrido omitido por haber otro en curso queda en la auditoría (`barrido`) con estado `OMITIDO` y el mensaje «Barrido omitido: existe una ejecución en curso»; antes solo iba al log.
- HU-01/HU-02: el resultado del historial es `CON_CONFLICTO` solo con conflictos vigentes; el barrido guarda el mensaje del PB con la lista vacía y omite las fórmulas `DESCONTINUADAS` sin marcar fallo técnico.
- Integraciones: 20 s por intento y tope de 70 s por llamada lógica (antes 20 s en total).
- HU-02: `BusquedaService` ya no vuelve a consultar Materiales después de guardar conflictos e historial
  (la llamada a `recalcular` descartaba su resultado y podía convertir una búsqueda guardada en un 503).
- Migración V8 (ADR-012): el `UNIQUE` de `conflicto` pasa a `(formula_id, patente_id)`, sin la versión.

### Añadido

- Grafana (tablero *Patent Sweep · API*): paneles «Último barrido hace» (en rojo si pasaron más de 26 h), «Estado del último barrido» y «Barrido: ejecuciones (7 días)», con las métricas nuevas `patentsweep.barrido.ejecuciones{estado}` y `patentsweep.barrido.ultima.ejecucion{estado}`. Los contadores nacen en 0 para que Prometheus cuente también el primer barrido tras un reinicio.
- Colección de Postman en `docs/postman/` (15 peticiones con pruebas y entornos local y producción, sin credenciales).
- `docs/HU/HU-04.md`: especificación de HU-04 (endpoint, reglas de estado, GUI, pruebas y trazabilidad).
- ADR-012 pasa de «Propuesta» a «Aceptada»; se corrige su consecuencia sobre HU-04 (las alertas cuentan por pareja, sin filtrar la versión).
- Pruebas de integración de HU-02 (`@SpringBootTest` con PostgreSQL por Testcontainers y WireMock).

### Corregido

- Límite de memoria de Grafana en producción de 256 a 384 MB: en el EC2 usaba ~242 MB en reposo (94 % del límite) y
  podía reiniciarse por OOM.
- Una ruta inexistente (por ejemplo, la antigua `/buscar-conflictos`) respondía 500 y registraba un «Error interno»; ahora responde 404 `ProblemDetail`, y un método HTTP no soportado, 405.

## [1.0.0-beta.2] — 2026-11-24 · Sprint 1: HU-01, HU-02, monitoreo y HTTPS

### Añadido

- Monitoreo con **Prometheus + Grafana + node-exporter** en Docker Compose, con datasource y tableros provisionados
  (*Patent Sweep · API* y *Patent Sweep · Servidor (EC2)*) e histograma de latencia HTTP para el p95 (ADR-010).
- **Caddy** como única entrada pública en producción: HTTPS con Let's Encrypt para la API y Grafana en subdominios
  propios, redirección HTTP → HTTPS y cabeceras de seguridad (HSTS, `nosniff`, `X-Frame-Options`…).
- ADR-010 con el mapeo de la decisión al OWASP Top 10 (2021).

- ADR-008: restauración del alcance Sprint 1 desde el commit `238806c` y fin del arquetipo de una sola transacción.
- ADR-009: conflicto único por fórmula y patente, sin importar la versión; matiza ADR-002.
- ADR-011: TimeLimiter global de 20 s para integraciones HTTP bloqueantes, aplicado sobre la operación asíncrona completa.
- `docs/discrepancias.md` con las decisiones D-1 a D-12 y `docs/progress.md` como estado de avance del Sprint 1.
- Seguridad JWT con roles `ADMINISTRADOR`/`SERVICIO`, configuración de Resilience4j, caché Caffeine,
  reloj inyectable y clientes `RestClient` base para Materiales y la fuente de patentes (HU-00, ADR-008).
- Variables de entorno para JWT y las URL de integraciones en `.env.example` y Docker Compose.
- `POST /api/v1/auth/login`: autentica usuarios existentes y devuelve un JWT Bearer, el vencimiento en segundos,
  el usuario y el rol; credenciales inválidas responden 401 con `ProblemDetail`.
- Pruebas de autenticación para el login público, validación de entradas, respuesta genérica 401 y claims del JWT.
- Entidades y repositorios JPA para las tablas del esquema V1–V6: `conflicto`, `revision_formula`,
  `configuracion`, `evaluacion_formula`, `notificacion` y `usuario`, con sus enums de estado (P04, P17, P18).
- Excepciones de integración y reglas de negocio, con handlers `ProblemDetail` 404/409/401/403/503 (P07, P19).
- Pruebas base de `JwtProvider`, filtro de seguridad, usuarios semilla y handlers `ProblemDetail` (HU-00).
- `POST /api/v1/patentes/buscar-conflictos`: búsqueda manual restringida a `ADMINISTRADOR`, con filtros por
  clasificación/antigüedad, cálculo del porcentaje de coincidencia, persistencia de conflictos e historial,
  publicación de `ConflictoDetectadoEvent` y respuestas 200/400/401/403/404/409/503 (HU-02, D-7, ADR-009).
- Clientes funcionales `MaterialesClient` y `FuentePatentesClient` con reintentos/circuit breaker, motor
  `MotorCoincidencias`, `ConfiguracionService`, `ConflictoService` y `HistorialService` (HU-02).
- Pruebas de HU-02: motor, clientes con WireMock, controlador, servicios, dedupe por pareja y seguridad
  401/403; `mvn clean verify` pasa con 94 pruebas, JaCoCo y Checkstyle en verde.
- `GET /api/v1/patentes/estado?formulaId=form-NNN` (HU-04): estado calculado en cada consulta, sin tabla
  ni columna de estado persistida, con respuestas 200/400/401/404/500 (ADR-003, D-3 y D-8).
- `EstadoFormulaService.consultarEstado`/`recalcular`: conflicto `DETECTADO` de la versión vigente,
  evaluación abierta, revisión ausente/fallida/de otra versión y `LIBRE`, en ese orden (ADR-004).
- `BusquedaService` invoca `EstadoFormulaService.recalcular(formulaId)` al terminar la búsqueda manual (HU-02).
- Pruebas de HU-04: servicio (11 casos), controlador y integración del flujo; `mvn clean verify` pasa con
  110 pruebas, JaCoCo y Checkstyle en verde.
- Barrido automático (HU-01): planificador `Trigger` con ShedLock y recuperación de barridos huérfanos
  (`V7__shedlock.sql`), cliente de Materiales paginado en 10, orquestación por fórmula con origen
  `BARRIDO_AUTOMATICO`, reintento/timeout de 20 s y cierre con conteos y `Barrido completado exitosamente`.
- Métricas Micrometer del barrido: `patentsweep.barrido.duracion` y
  `patentsweep.barrido.formulas{resultado="con_conflicto|sin_conflicto|no_procesado"}` (D-2, D-5, D-10).
- Pruebas de HU-01: planificador, recuperación, paginación, orquestación, cierre y métricas;
  `mvn clean verify` pasa con 134 pruebas, JaCoCo y Checkstyle en verde.

### Cambiado

- Actuator se sirve en un puerto de management interno (`MANAGEMENT_PUERTO`, 9091): `/actuator/prometheus` deja de ser
  público y solo pasa sin JWT por ese puerto. `/actuator/health` sigue en el puerto de la API con `SaludController`.
- En producción la API queda en `127.0.0.1:8085`; desde Internet se entra por `https://<API_DOMINIO>`. El Security
  Group abre 80/443 y cierra el 8085.
- El documento SSM `PatentSweep-Desplegar` copia `monitoring/` y exige las variables nuevas del `.env`.
- La prueba de humo del despliegue acepta **401** sin token en `/api/v1/patentes/estado/0` además del 404: con la seguridad
  JWT de ADR-008 esa ruta ya no es pública y el CD habría marcado como fallido un despliegue sano.
- node-exporter queda tras el profile `servidor` en local (en Docker Desktop sus montajes del host pueden fallar); en
  producción siempre corre.

- `AGENTS.md` describe el estado real tras HU-00, HU-01, HU-02 y HU-04: seguridad, modelo JPA, búsqueda
  manual, estado calculado y barrido automático restaurados; Prometheus continúa restringido (ADR-008).
- La búsqueda manual usa `POST /buscar-conflictos` con el usuario del JWT; `POST /busqueda` sigue siendo solo de registro (D-7).
- Conviven `GET /estado/{id}` y `GET /estado?formulaId=...`; la primera no se rompe (D-8).
- Un conflicto se identifica por fórmula y patente, sin duplicarse aunque cambie la versión o el estado (ADR-009).

### Corregido

- Las integraciones HTTP aplican el `TimeLimiter` de Resilience4j alrededor de la llamada asíncrona completa,
  incluidos los reintentos, sin interceptar métodos bloqueantes con una anotación incompatible.
- `JwtAuthFilter` se registra como bean en `SecurityConfig` para no romper los slices `@WebMvcTest`.
- CI y Dockerfile toleran el HTTP 429 de Maven Central: caché de Maven con `restore-keys`, espera creciente
  hasta 300 s y reintentos internos de Wagon, sin intervención manual ni infraestructura adicional.
- `SecurityConfig` documenta y suprime `java:S4502`: CSRF no aplica en una API stateless con JWT en la
  cabecera y sin cookies de sesión.

---

## [1.0.0-beta.1] — 2026-11-18 · Cierre del Sprint 0

Primera versión desplegada en producción (AWS EC2) por el CD.

### Añadido

- Despliegue continuo en AWS (`.github/workflows/cd.yml`): imagen en GHCR (SHA y `latest`) desplegada **por digest** en un EC2 con Docker Compose, con health check, prueba de humo y rollback por SHA (ADR-005).
- Despliegue **sin SSH** con SSM Run Command: GitHub solo puede lanzar el documento `PatentSweep-Desplegar` (procedimiento fijo, parámetros validados y solo commits de `main`) en la instancia del proyecto, con un usuario IAM de permiso mínimo. Es compatible con la experiencia de Proyectos de AWS, que bloquea OIDC (ADR-007).
- Plantilla CloudFormation `infra/aws/cd-ssm.yml`: documento SSM de despliegue, usuario IAM de CD y perfil de instancia para SSM.
- `docker-compose.prod.yml` (imagen de GHCR y límites de memoria), `scripts/preparar-ec2.sh` (Docker, swap, agente SSM, SSH endurecido y fail2ban) y guía `docs/despliegue/EC2.md`.
- Job de CI que construye la imagen Docker en cada PR.
- ADR-005 (EC2 + Compose + GHCR), ADR-006 (arquetipo Sprint 0) y ADR-007 (CD por SSM sin SSH).

### Cambiado

- **Arquetipo Sprint 0 de una sola transacción** (ADR-006): el backend queda en registrar (`POST /api/v1/patentes/busqueda`) y consultar (`GET /api/v1/patentes/estado/{id}`) una patente.
- Las rutas usan el prefijo `/api/v1` que exige el PB.
- El CI ejecuta un solo `mvn verify` (pruebas, JaCoCo, Checkstyle y JAR), con las actions fijadas por SHA, concurrencia por PR y timeouts.
- SonarCloud configurado en `pom.xml` (organización, clave, URL y `sonar.qualitygate.wait`). Solo `config`, `model` y `dto` se excluyen de la cobertura, no del análisis.
- Limpieza del repositorio: los prompts pasan a `docs/ia/` y el análisis de HU de Materiales a `docs/referencias/`. `.idea/`, `.vscode/` y los volcados `hs_err_pid*.log` dejan de versionarse.
- README, `patent-sweep/README.md`, `GUIA_EJECUCION.md`, `CONTRIBUTING.md` y la plantilla de PR actualizados al alcance y al flujo reales del Sprint 0.
- Las actualizaciones de dependencias se hacen a mano: se probó Dependabot y se retiró, porque proponía saltos de versión mayor (Spring Boot 4, Java 24/26) como si fueran actualizaciones.

### Eliminado

- Spring Security, JWT (jjwt), Resilience4j, caché (Caffeine), AOP y PostgreSQL embebido, que el arquetipo no usa.
- `RestClientConfig`, `FuentePatentesPort` y el esquema de seguridad Bearer de OpenAPI.
- Variables `JWT_*`, `ADMIN_*`, `SERVICIO_*` y las URL de otras APIs en `docker-compose.yml` y `.env.example`.
- La búsqueda de conflictos, el estado de fórmulas, las notificaciones y la autenticación de `develop`. Se recuperan desde el commit `5d13af5` cuando las pida cada HU.

### Corregido

- La API respondía **401 en todos los endpoints**, incluido `/actuator/health`: quedaba Spring Security sin configuración tras el recorte, y por eso fallaban los healthcheck de Docker y del CD.
- SonarCloud fallaba en silencio (`continue-on-error` sin organización ni clave) y nunca había analizado el proyecto. Ahora el CI falla si el quality gate no pasa.
- El procesador de anotaciones usaba Lombok 1.18.34 fijo, que no compila con JDK 25. Ahora toma la versión de Spring Boot.
- Los badges de cobertura (98 %) y quality gate del README eran fijos. Ahora se leen de SonarCloud.
- El CI fallaba en los push a `develop`: el plan gratuito de SonarCloud solo analiza `main` y los PR. Ahora Sonar corre en esos dos casos y en `develop` se omite con aviso.
- Maven Central respondía HTTP 429 a los runners de GitHub: las dependencias se descargan en un paso previo con reintentos, y en el `Dockerfile` van en una capa propia que solo se rehace cuando cambia `pom.xml`.

### Histórico: funcionalidad de `develop` retirada por el arquetipo

Estas entradas describen trabajo integrado en `develop` antes del recorte (ADR-006). Las migraciones V3 a V6 se
conservan; el código Java se recupera desde `5d13af5`.

- API simulada de la fuente de patentes con WireMock (`GET /patentes/buscar`), con respuestas preconfiguradas: conflicto claro, límite del 50 %, patente con un material menos, fórmula sin conflicto, falla 503 y respuesta lenta para probar reintentos (HU-02).
- `FuentePatentesClient`: cliente HTTP de la fuente de patentes con Retry (3 intentos cada 5 s), Circuit Breaker y traducción de errores; se configura con `FUENTE_PATENTES_URL` (HU-02).
- Versión de la fórmula en cada conflicto (migración V3, DA-17): el conflicto es único por fórmula, patente y versión, y un descarte solo vale para la versión juzgada.
- Auditoría de cada revisión (migración V5): se guarda la versión y una foto de la fórmula (composición con porcentajes), los términos buscados, los filtros y las patentes candidatas (HU-02).
- Estado `PENDIENTE_REVISION` de HU-04, calculado a partir de las evaluaciones abiertas (`EvaluacionFormula`, solo lectura hasta HU-03).
- Restricciones de datos (migración V6): `CHECK` en la base para los estados, los formatos `form-NNN` y `PAT-NNNNNN`, la coherencia del descarte, las fechas de la patente y los valores numéricos de la configuración; las mismas reglas como validaciones en las entidades.
- ADR-001 a ADR-004 en `docs/adrs/`: API simulada de patentes, conflicto único por versión, estado calculado sin tabla `formula` y foto de la fórmula en la revisión.
- El estado de la fórmula (HU-04) se calcula en cada consulta y ya no se guarda; la consulta verifica la fórmula en Materiales y devuelve `NO_PROCESADO` si la versión vigente no se ha revisado.
- `conflicto` y `revision_formula` guardan solo el código de la fórmula (migración V4).
- Tabla `formula` y su repositorio: Materiales/Fórmulas es la dueña de los datos de la fórmula.
- `FuentePatentesMockAdapter` y `patentes_dataset.json`, reemplazados por la API simulada.

### Decisiones pendientes de confirmar

- DA-17 se aparta del PB (HU-01, 6.2 y HU-09, 3.2): el descarte de un conflicto vale solo para la versión de la fórmula juzgada.
- HU-04 devuelve `NO_PROCESADO` cuando la última revisión es de otra versión; el PB no define ese caso.

---

## [0.2.0-beta.1] — Sprint 0

### Añadido

- Módulo completo de **Patent Sweep** implementado bajo arquitectura multicapa (Controller, Service, Integration, Repository) sobre Java 21 y Spring Boot 3.5.16.
- Endpoint `POST /api/v1/patentes/busqueda` para la ejecución de búsqueda y detección de conflictos de patentes por fórmula.
- Endpoint `GET /api/v1/patentes/estado` para la consulta del estado precalculado de la fórmula con tiempos de respuesta óptimos.
- Autenticación y control de acceso basado en roles (`ADMINISTRADOR`, `SERVICIO`) mediante tokens de sesión JWT (`POST /auth/login`).
- Adaptador robusto de fuentes externas de patentes (`FuentePatentesMockAdapter`) desacoplado mediante puertos.
- Persistencia transaccional con PostgreSQL 16 y migraciones automatizadas gestionadas mediante Flyway.
- Manejo global de excepciones estandarizado bajo el formato **ProblemDetail (RFC 9457)** con correlación de `traceId`.
- Suite completa de pruebas unitarias y de integración alcanzando un **98% de cobertura en instrucciones** y **94% en ramas** con JaCoCo.
- Verificación estática de calidad de código con Checkstyle cumpliendo el estándar sin violaciones (`0 violations`).
- `docker-compose.yml` configurado con contenedor backend, base de datos PostgreSQL local y stack de monitoreo.
- Pipeline de CI/CD en GitHub Actions (`ci.yml`) con validación automática de compilación, estilo y pruebas.

### Decisiones arquitectónicas (DAS V3.0)

- **DA-01:** API REST independiente con base de datos propia en PostgreSQL 16, garantizando el desacoplamiento de la plataforma SOA de Cutit Saws.
- **DA-02:** Arquitectura multicapa (Controller - Service - Integration - Repository) sobre Java 21 y Spring Boot 3.5.16 para una estricta separación de responsabilidades.
- **DA-05:** Abstracción de la fuente externa de patentes detrás de un puerto (`FuentePatentesPort`) con un adaptador intercambiable para el dataset local.
- **DA-12:** Manejo de errores unificado mediante el estándar **ProblemDetail (RFC 9457)** acompañado de identificadores de correlación (`traceId`).

### Corregido

- Corrección de desajustes en las rutas de JSON Path y matchers de Mockito en las pruebas de integración de controladores.
- Ajuste de saltos de línea al final de los archivos (`NewlineAtEndOfFile`) exigidos estrictamente por Checkstyle.

---

## [0.1.0-beta.2] — Sprint 0

### Añadido

- Estructura inicial del repositorio backend (`patent-sweep/backend/`).
- Definición formal del Documento de Arquitectura de Software (DAS V3.0) y especificación de contratos de integración con los demás equipos.
- Configuración base de Maven con dependencias de Spring Security, Spring Data JPA y Lombok.
- Configuración inicial de la estrategia de ramificación (`main` ← `develop`).

---

[Unreleased]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.8...HEAD
[1.0.0-beta.8]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.7...v1.0.0-beta.8
[1.0.0-beta.7]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.6...v1.0.0-beta.7
[1.0.0-beta.6]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.5...v1.0.0-beta.6
[1.0.0-beta.5]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.4...v1.0.0-beta.5
[1.0.0-beta.4]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.3...v1.0.0-beta.4
[1.0.0-beta.3]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.2...v1.0.0-beta.3
[1.0.0-beta.2]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/compare/v1.0.0-beta.1...v1.0.0-beta.2
[1.0.0-beta.1]: https://github.com/Inmemorialake/cutit-saws-patent-sweep/tree/v1.0.0-beta.1

<!-- Las entradas 0.2.0-beta.1 y 0.1.0-beta.2 son anteriores a la primera etiqueta y no tienen enlace. -->
