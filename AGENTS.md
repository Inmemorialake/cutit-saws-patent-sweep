# AGENTS.md — Patent Sweep API

## Identidad y prioridad

Módulo **Patent Sweep** de la plataforma Cutit Saws (curso 750021C, Universidad del Valle). Backend Java 21 + Spring Boot 3.5.16 en `patent-sweep/backend`, paquete raíz `co.edu.univalle.patentsweep`. Versión vigente: `v1.0.0-beta.8` (cierre de documentación y deuda técnica sobre `v1.0.0-beta.7`); Sprint 0, Sprint 1 (HU-00, HU-01, HU-02 y HU-04), Sprint 2 (HU-03, HU-05, HU-07, HU-09 y HU-10; HU-08 se adelantó a este sprint) y Sprint 3 (HU-06, HU-11 y HU-12) cerrados. Las doce historias del backlog están implementadas.

**Regla de oro: el estado real del proyecto manda.** Ante discrepancias, este es el orden de precedencia:

1. Código actual, `README.md`, `CHANGELOG.md` y ADR-006 (alcance real del Sprint 0).
2. `CONTRIBUTING.md`, `.github/workflows/` y `pom.xml` (reglas de trabajo y calidad).
3. `docs/arquitectura/DAS_Patent_Sweep_V4.0.pdf` (DAS vigente, al día con el cierre del Sprint 3: DA-01 a DA-20), el backlog V3.0 y ADR-001…007 (diseño original). La V3.0 del DAS se conserva solo como historial.

No implementes funcionalidad «porque está en el DAS»: si el DAS o el backlog no coinciden con el código, manda el código. Para el avance de los sprints, la fuente de verdad es `docs/progress.md` junto con ADR-008…ADR-015.

## Estado actual (Sprint 3 cerrado)

Sí existe:

- `POST /api/v1/patentes/busqueda`: búsqueda manual (HU-02) restringida a `ADMINISTRADOR`; consulta Materiales/Fórmulas y la fuente de patentes, filtra con el motor de coincidencias, persiste conflictos/historial y devuelve 200/400/401/403/404/409/503 (D-7, ADR-009).
- `POST /api/v1/patentes/evaluar-formula` (HU-03) → 202/400/401/403/409/500; roles `SERVICIO` o `ADMINISTRADOR`. Registra el ticket único (`tck-NNN`, 409 si se repite), evalúa en segundo plano con origen `EVALUACION_AUTOMATICA` y envía el dictamen a `POST /formulas/{id}/dictamen-patente` de Materiales (3 reintentos ante timeout/5xx, 5 s entre intentos; estados `COMPLETADA`, `FALLIDA` o `PENDIENTE_DE_ENVIO`).
- `GET /api/v1/patentes/estado/{formulaId}` (HU-04) → 200/400/401/404/500/503; roles `SERVICIO` o `ADMINISTRADOR`; devuelve `nombreFormula`, `explicacionEstado` y `alertasActivas`, usa los mensajes del PB y verifica la fórmula en 5 s sin reintentos. El estado se calcula en cada consulta y no se persiste (ADR-003/004). El arquetipo del Sprint 0 (registro de patentes) se retiró.
- `GET /api/v1/patentes/historial/{formulaId}?pagina={n}` (HU-05) → 200/400/401/403/404/500/503; solo `ADMINISTRADOR`. Devuelve páginas de 20 eventos por `fechaRevision` descendente con `fechaEvento`, `tipoOrigen`, `resultado` y `usuarioResponsable` (`SISTEMA` en orígenes automáticos); verifica la fórmula en Materiales/Fórmulas en 5 s sin reintentos y responde 200 con `eventos: []` si no hay registros o la página supera el total.
- Barrido automático (HU-01): `BarridoScheduler` con `Trigger` dinámico y ShedLock (el primero corre 30 s después de arrancar, D-14), `MaterialesClient.listarAprobadas` consume `GET /formulas/aprobadas` en páginas de 50, orquestación por fórmula con origen `BARRIDO_AUTOMATICO`, recuperación de barridos huérfanos y métricas `patentsweep.barrido.duracion` / `patentsweep.barrido.formulas{resultado}` / `patentsweep.barrido.ejecuciones{estado}` / `patentsweep.barrido.ultima.ejecucion{estado}` (D-2, D-5, D-10).
- `GET /api/v1/patentes/conflictos` (HU-07) → 200/400/401/403/404/500/503; solo `ADMINISTRADOR` (ADR-014); lista paginada (20 por página, del más reciente al más antiguo) con los filtros opcionales `estadoConflicto` y `formulaId`; la fórmula filtrada se verifica en Materiales (5 s, sin reintentos). Admite orden con `ordenarPor` (`fechaDeteccion`, `conflictoId`, `version`) y `direccion`, y marca `esUltimaVersion`. Con `SERVICIO` responde 403 (D-25).
- `GET /api/v1/patentes/conflictos/{conflictoId}` (HU-08) → 200/400/401/403/404/500; solo `ADMINISTRADOR` (ADR-014). Lee la ficha desde la base de PS, sin consultar la fuente externa, e incluye la fórmula histórica (`formulaEvaluada`) de la revisión que detectó el conflicto.
- `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte` (HU-09) → 200/400/401/403/404/409/500; solo `ADMINISTRADOR`. Pasa el conflicto de `DETECTADO` a `DESCARTADO` con motivo (10–500 caracteres), usuario del token y fecha; bloqueo de fila ante descartes simultáneos.
- `PUT /api/v1/patentes/configuracion/frecuencia` (HU-06) → 200/400/401/403/500; solo `ADMINISTRADOR`. Cambia la frecuencia del barrido (`HORAS` 1–720, `DIAS` 1–30, `SEMANAS` 1–4) con una nueva configuración activa que conserva los criterios de HU-10; rige desde la ejecución que sigue al barrido ya agendado (D-20).
- `PUT /api/v1/patentes/configuracion/criterios-busqueda` (HU-10) → 200/400/401/403/500; solo `ADMINISTRADOR`. Guarda una nueva configuración activa con 1–20 clasificaciones del catálogo y rango de fechas opcional (`MESES`/`ANOS`); la usan los siguientes barridos, búsquedas y evaluaciones.
- `GET /api/v1/patentes/configuracion/criterios-busqueda` (HU-11) → 200/401/403/500; solo `ADMINISTRADOR`. Devuelve las clasificaciones, el rango de fechas relativo (`null` si no hay límite), la frecuencia del barrido y la fecha de vigencia de la configuración activa; si nunca se modificó, devuelve la inicial. La GUI lo usa para cargar Configuración de Barrido.
- Aviso automático de conflictos (HU-12, adaptada, D-24): `DictamenBarridoService`, llamado por `BarridoService`, envía a Materiales/Fórmulas el dictamen `INFRACCION` con `origen: BARRIDO_AUTOMATICO`, sin `ticketEvaluacionId`, con los conflictos `DETECTADO` de la fórmula (máximo 50) y reutilizando `MaterialesClient.enviarDictamen`. Está **apagado por defecto** (`BARRIDO_DICTAMEN_MATERIALES=false`) y un fallo no interrumpe el barrido. No hay cliente de Notificaciones: su API no tiene un tipo de alerta de patentes.
- GUI web en `static/` (`index.html`, `app.js`, `estilos.css`, `tema.js` y la fuente en `fuentes/`): login, menú lateral con Búsqueda Manual, Estado de Barrido, Historial, Gestión de Conflictos y Configuración de Barrido (carga los valores vigentes con HU-11), modales de ficha (HU-08) y descarte (HU-09), tema claro/oscuro/sistema, accesibilidad WCAG 2.2 AA y Content-Security-Policy estricta. El menú se adapta al rol: `SERVICIO` solo ve Estado de Barrido. El CI no la prueba: tras fusiones que toquen `static/`, revisarla en un navegador.
- Errores `ProblemDetail` (RFC 9457) con `traceId`; Swagger/OpenAPI y Actuator. El health check (`SaludController`) y Swagger son públicos; Actuator corre en el puerto interno `MANAGEMENT_PUERTO` (9091) y Prometheus solo pasa sin JWT por ese puerto; en el puerto de la API las métricas exigen JWT (ADR-008, ADR-010).
- `POST /api/v1/auth/login` autentica usuarios existentes y devuelve un JWT Bearer con expiración, username y rol; no hay registro ni administración de usuarios.
- PostgreSQL 16 con Flyway V1–V10; entidades y repositorios mapeados para todas las tablas del esquema, con enums y excepciones propias.
- Spring Security con JWT y roles `ADMINISTRADOR`/`SERVICIO`, Resilience4j, caché Caffeine, AOP, reloj inyectable, `RestClient` y clientes funcionales para Materiales y la fuente de patentes (HU-00/HU-02, ADR-008).
- Pruebas de JWT, usuarios, filtro, handlers, motores, clientes WireMock, controladores y servicios; `mvn clean verify` pasa (las de integración necesitan Docker), JaCoCo y Checkstyle en verde; pruebas de arquitectura con ArchUnit (`ArquitecturaTest`). El conteo por tipo y la cobertura están en `docs/pruebas/plan-e-informe-de-pruebas.md`; no repitas la cifra en otros documentos.
- Docker multi-etapa, Compose, CI y CD a EC2 por SSM (sin SSH, imagen fijada por digest de GHCR).
- Monitoreo (ADR-010): Prometheus, Grafana con tableros provisionados (`patent-sweep/monitoring/`) y node-exporter (profile `servidor` en local). En producción Caddy es la única entrada pública (HTTPS en 80/443) y la API escucha solo en `127.0.0.1:8085`.

No existe todavía:

- Aviso por correo con la API de Notificaciones, reenvío de avisos fallidos en el siguiente barrido y envío de `SIN_INFRACCION` al descartar el último conflicto (fuera del alcance de HU-12, D-24).
- Registro y administración de usuarios: las cuentas iniciales se siembran desde variables de entorno y se guardan en PostgreSQL (DA-11 restaurado parcialmente, ADR-008).
- `ConflictoDetectadoEvent` se publica en `ConflictoService` cuando un conflicto es nuevo, pero ningún listener lo consume: HU-12 se resolvió con el dictamen del barrido y no con notificaciones. `Notificacion`, su repositorio y el pool `notificacionExecutor` existen sin uso y se conservan a propósito como punto de extensión (ADR-015); el resto del código anterior se recupera desde `238806c` solo cuando una HU lo pida.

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

- `docs/ia/` y `docs/referencias/` describen **Materiales/Fórmulas**: son referencia de integración, no código de este módulo.
- `docs/HU/` tiene un documento por HU implementada (HU-00 a HU-12). Consulta `docs/progress.md` antes de asumir qué HU está implementada.
- ADR-001…004 recogen el diseño original (ADR-002 quedó superada por ADR-009 y ADR-012); ADR-005 y ADR-007 se leen juntos (SSH quedó sustituido por SSM).
- ADR-008…ADR-014 dejan sin efecto parcial el arquetipo de ADR-006 y la unicidad por versión de ADR-002 (ADR-009 y ADR-012), y fijan las fechas en hora de Colombia (ADR-013) y el acceso por rol a la consulta de conflictos (ADR-014); ADR-015 explica por qué se conserva el código de notificaciones sin uso; el estado real se registra en `docs/progress.md`.
- WireMock (`apis-simuladas`) lee `mocks/mappings` solo al arrancar y el CD no lo reinicia: al cambiar un mock, suba la etiqueta `co.edu.univalle.patentsweep.mocks-version` en `docker-compose.yml` para que el despliegue lo recree. `MocksDelRepositorioIntegracionTest` valida los mocks en el CI.
- No cargar datos reales de patentes en producción; health y Swagger son públicos, las métricas solo salen por el puerto interno de management (ADR-008, ADR-010).
