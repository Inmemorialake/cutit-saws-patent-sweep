# AGENTS.md — Patent Sweep API

## Identidad y prioridad

Módulo **Patent Sweep** de la plataforma Cutit Saws (curso 750021C, Universidad del Valle). Backend Java 21 + Spring Boot 3.5.16 en `patent-sweep/backend`, paquete raíz `co.edu.univalle.patentsweep`. Versión vigente: `v1.0.0-beta.6`; Sprint 0, Sprint 1 (HU-00, HU-01, HU-02 y HU-04) y Sprint 2 (HU-03, HU-05, HU-07, HU-09 y HU-10) cerrados, más HU-08 adelantada del Sprint 3; desplegada en producción el 2026-12-02. En `develop`, HU-06 del Sprint 3.

**Regla de oro: el estado real del proyecto manda.** Ante discrepancias, este es el orden de precedencia:

1. Código actual, `README.md`, `CHANGELOG.md` y ADR-006 (alcance real del Sprint 0).
2. `CONTRIBUTING.md`, `.github/workflows/` y `pom.xml` (reglas de trabajo y calidad).
3. `docs/arquitectura/DAS_Patent_Sweep_V3.0.pdf`, backlog V3.0 y ADR-001…007 (diseño y backlog, aún no implementado).

No implementes funcionalidad «porque está en el DAS»: el DAS y el backlog describen el destino, no el estado actual. Para el avance de los sprints, la fuente de verdad es `docs/progress.md` junto con ADR-008…ADR-012.

## Estado actual (Sprint 2 cerrado)

Sí existe:

- `POST /api/v1/patentes/busqueda`: búsqueda manual (HU-02) restringida a `ADMINISTRADOR`; consulta Materiales/Fórmulas y la fuente de patentes, filtra con el motor de coincidencias, persiste conflictos/historial y devuelve 200/400/401/403/404/409/503 (D-7, ADR-009).
- `POST /api/v1/patentes/evaluar-formula` (HU-03) → 202/400/401/403/409/500; roles `SERVICIO` o `ADMINISTRADOR`. Registra el ticket único (`tck-NNN`, 409 si se repite), evalúa en segundo plano con origen `EVALUACION_AUTOMATICA` y envía el dictamen a `POST /formulas/{id}/dictamen-patente` de Materiales (3 reintentos ante timeout/5xx, 5 s entre intentos; estados `COMPLETADA`, `FALLIDA` o `PENDIENTE_DE_ENVIO`).
- `GET /api/v1/patentes/estado/{formulaId}` (HU-04) → 200/400/401/404/500/503; devuelve `nombreFormula`, `explicacionEstado` y `alertasActivas`, usa los mensajes del PB y verifica la fórmula en 5 s sin reintentos. El estado se calcula en cada consulta y no se persiste (ADR-003/004). El arquetipo del Sprint 0 (registro de patentes) se retiró.
- `GET /api/v1/patentes/historial/{formulaId}?pagina={n}` (HU-05) → 200/400/401/403/404/500/503; solo `ADMINISTRADOR`. Devuelve páginas de 20 eventos por `fechaRevision` descendente con `fechaEvento`, `tipoOrigen`, `resultado` y `usuarioResponsable` (`SISTEMA` en orígenes automáticos); verifica la fórmula en Materiales/Fórmulas en 5 s sin reintentos y responde 200 con `eventos: []` si no hay registros o la página supera el total.
- `GET /api/v1/patentes/conflictos` (HU-07) → 200/400/401/404/500/503; lista paginada (20 por página, del más reciente al más antiguo) con los filtros opcionales `estadoConflicto` y `formulaId`; la fórmula filtrada se verifica en Materiales (5 s, sin reintentos). Cualquier usuario autenticado puede consultarlo (D-15).
- Barrido automático (HU-01): `BarridoScheduler` con `Trigger` dinámico y ShedLock (el primero corre 30 s después de arrancar, D-14), `MaterialesClient.listarAprobadas` consume `GET /formulas/aprobadas` en páginas de 50, orquestación por fórmula con origen `BARRIDO_AUTOMATICO`, recuperación de barridos huérfanos y métricas `patentsweep.barrido.duracion` / `patentsweep.barrido.formulas{resultado}` / `patentsweep.barrido.ejecuciones{estado}` / `patentsweep.barrido.ultima.ejecucion{estado}` (D-2, D-5, D-10).
- `GET /api/v1/patentes/conflictos` (HU-07) → 200/400/401/404/500/503; lista paginada (20 por página, del más reciente al más antiguo) con los filtros opcionales `estadoConflicto` y `formulaId`; la fórmula filtrada se verifica en Materiales (5 s, sin reintentos). Admite orden con `ordenarPor` (`fechaDeteccion`, `conflictoId`, `version`) y `direccion`, y marca `esUltimaVersion`. Cualquier usuario autenticado puede consultarlo (D-15).
- `GET /api/v1/patentes/conflictos/{conflictoId}` (HU-08, adelantada del Sprint 3) → 200/400/401/404/500; cualquier rol autenticado. Lee la ficha desde la base de PS, sin consultar la fuente externa.
- `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte` (HU-09) → 200/400/401/403/404/409/500; solo `ADMINISTRADOR`. Pasa el conflicto de `DETECTADO` a `DESCARTADO` con motivo (10–500 caracteres), usuario del token y fecha; bloqueo de fila ante descartes simultáneos.
- `PUT /api/v1/patentes/configuracion/frecuencia` (HU-06) → 200/400/401/403/500; solo `ADMINISTRADOR`. Cambia la frecuencia del barrido (`HORAS` 1–720, `DIAS` 1–30, `SEMANAS` 1–4) con una nueva configuración activa que conserva los criterios de HU-10; rige desde la ejecución que sigue al barrido ya agendado (D-20).
- `PUT /api/v1/patentes/configuracion/criterios-busqueda` (HU-10) → 200/400/401/403/500; solo `ADMINISTRADOR`. Guarda una nueva configuración activa con 1–20 clasificaciones del catálogo y rango de fechas opcional (`MESES`/`ANOS`); la usan los siguientes barridos, búsquedas y evaluaciones.
- GUI web en `static/` (`index.html`, `app.js`, `estilos.css`): login, menú lateral con Búsqueda Manual, Estado de Barrido, Historial, Gestión de Conflictos y Configuración de Barrido, y modales de ficha (HU-08) y descarte (HU-09). El CI no la prueba: tras fusiones que toquen `static/`, revisarla en un navegador.
- Barrido automático (HU-01): `BarridoScheduler` con `Trigger` dinámico y ShedLock (el primero corre 30 s después de arrancar, D-14), `MaterialesClient.listarAprobadas` por páginas de 10, orquestación por fórmula con origen `BARRIDO_AUTOMATICO`, recuperación de barridos huérfanos y métricas `patentsweep.barrido.duracion` / `patentsweep.barrido.formulas{resultado}` / `patentsweep.barrido.ejecuciones{estado}` / `patentsweep.barrido.ultima.ejecucion{estado}` (D-2, D-5, D-10).
- Errores `ProblemDetail` (RFC 9457) con `traceId`; Swagger/OpenAPI y Actuator. El health check (`SaludController`) y Swagger son públicos; Actuator corre en el puerto interno `MANAGEMENT_PUERTO` (9091) y Prometheus solo pasa sin JWT por ese puerto; en el puerto de la API las métricas exigen JWT (ADR-008, ADR-010).
- `POST /api/v1/auth/login` autentica usuarios existentes y devuelve un JWT Bearer con expiración, username y rol; no hay registro ni administración de usuarios.
- PostgreSQL 16 con Flyway V1–V9; entidades y repositorios mapeados para todas las tablas del esquema, con enums y excepciones propias.
- Spring Security con JWT y roles `ADMINISTRADOR`/`SERVICIO`, Resilience4j, caché Caffeine, AOP, reloj inyectable, `RestClient` y clientes funcionales para Materiales y la fuente de patentes (HU-00/HU-02, ADR-008).
- Pruebas de JWT, usuarios, filtro, handlers, motores, clientes WireMock, controladores y servicios; `mvn clean verify` pasa con 400 pruebas (las de integración necesitan Docker), JaCoCo y Checkstyle en verde.
- Docker multi-etapa, Compose, CI y CD a EC2 por SSM (sin SSH, imagen fijada por digest de GHCR).
- Monitoreo (ADR-010): Prometheus, Grafana con tableros provisionados (`patent-sweep/monitoring/`) y node-exporter (profile `servidor` en local). En producción Caddy es la única entrada pública (HTTPS en 80/443) y la API escucha solo en `127.0.0.1:8085`.

No existe todavía:

- Sprint 3: HU-11 (consultar los criterios de búsqueda y la frecuencia; solo existen los `PUT` de HU-06 y HU-10) y HU-12 (notificación automática).
- Registro y administración de usuarios: las cuentas iniciales se siembran desde variables de entorno y se guardan en PostgreSQL (DA-11 restaurado parcialmente, ADR-008).
- `ConflictoDetectadoEvent` ya se publica en HU-02, pero todavía no hay listeners (los tendrá HU-12; `Notificacion` y su repositorio ya existen); el resto del código anterior se recupera desde `238806c` solo cuando una HU lo pida.

## Cómo trabajar en el código

- Arquitectura multicapa `Controller → Service → Repository`. DTOs `record` en `controller.dto`, entidades con Lombok, excepciones y `@RestControllerAdvice` en `exception`.
- Inyección por constructor (`private final`), sin `@Autowired`. Identificadores, mensajes y `@DisplayName` en español; anotaciones Spring en inglés.
- Reglas de negocio y `@Transactional` en los servicios (`BusquedaService`, `ConflictoService`, `BarridoService`, `EvaluacionService`, `DescarteService`, `ConfiguracionService`…); el controlador solo valida y mapea a DTO, nunca expone la entidad.
- Errores nuevos: excepción propia + handler en `GlobalExceptionHandler` con `traceId`. No filtrar mensajes internos en respuestas 500.
- Cada HU nueva lleva pruebas unitarias/de integración, contrato Swagger actualizado y entrada en `CHANGELOG.md`; si cambia una decisión de arquitectura, crear un ADR en `docs/adrs/`.

## Comandos y gates

```bash
cd patent-sweep/backend
mvn clean verify
```

Verifica compilación, pruebas, JaCoCo (≥ 80 % de líneas y ramas en `service` y `exception`), Checkstyle (0 violaciones, también en tests) y el JAR. Reporte de cobertura: `patent-sweep/backend/target/site/jacoco/index.html`.

```bash
cd patent-sweep
cp .env.example .env
docker compose up -d --build --wait
```

API en `localhost:8085` y Grafana en `localhost:3000`; `GUIA_EJECUCION.md` tiene más casos de prueba. El análisis de SonarCloud corre en PR y en `main` (plan gratuito): `mvn verify sonar:sonar -Dsonar.token=< token >` desde `patent-sweep/backend`. Una imagen Docker que no compile rompe el CD: construirla también antes de enviar el PR.

## Flujo Git

- Rama personal `inicialapellido` (p. ej. `agonzalez`) → PR a `develop` con una aprobación → PR de `develop` a `main` con **Create a merge commit** (nunca squash ni rebase) → etiqueta `v1.0.0-beta.N` → actualizar `CHANGELOG.md`.
- No fusionar con el CI en rojo. `main` y `develop` están protegidas: sin force-push ni borrado.
- Conventional Commits en español: `feat|fix|docs|refactor|test|chore|style|ci`, con `Refs: HU-NN` cuando aplique.
- No publicar secretos, IPs, IDs de instancia ni llaves en PRs (repositorio público). `.env` de producción solo en el servidor.
- Dependencias y GitHub Actions se actualizan a mano en PR propio; los Actions van fijados por SHA y un salto de versión mayor es una migración con ADR.

## Trampas del repositorio

- El directorio y el remoto se llaman `cutit-saws-materiales-api`, pero el contenido, el CI y el despliegue son **Patent Sweep** (`cutit-saws-patent-sweep` en README, ADRs e infra). No reescribas el proyecto por el nombre de la carpeta.
- `docs/ia/` y `docs/referencias/` describen **Materiales/Fórmulas**: son referencia de integración, no código de este módulo.
- `docs/HU/` tiene un documento por HU implementada (HU-00 a HU-10); `HU-01.MD` usa extensión `.MD`. Consulta `docs/progress.md` antes de asumir qué HU está implementada.
- ADR-001…004 están a la espera de sus HU; ADR-005 y ADR-007 se leen juntos (SSH quedó sustituido por SSM).
- ADR-008…ADR-011 dejan sin efecto parcial el arquetipo de ADR-006 y la unicidad por versión de ADR-002; el estado real se registra en `docs/progress.md`.
- WireMock (`apis-simuladas`) lee `mocks/mappings` solo al arrancar y el CD no lo reinicia: al cambiar un mock, suba la etiqueta `co.edu.univalle.patentsweep.mocks-version` en `docker-compose.yml` para que el despliegue lo recree. `MocksDelRepositorioIntegracionTest` valida los mocks en el CI.
- No cargar datos reales de patentes en producción; health y Swagger son públicos, las métricas solo salen por el puerto interno de management (ADR-008, ADR-010).
