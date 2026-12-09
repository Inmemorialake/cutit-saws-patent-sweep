# API Patent Sweep: backend

Servicio de vigilancia de patentes de la plataforma de Cutit Saws Ltd. — curso 750021C Desarrollo de Software II,
Universidad del Valle, 2026-2.

Este directorio contiene el backend de Patent Sweep: la arquitectura del [DAS V4.0](../docs/arquitectura/DAS_Patent_Sweep_V4.0.pdf) hecha código, con las historias
HU-00 a HU-12 (Sprints 1 a 3), su interfaz web, sus pruebas, CI y despliegue. El arquetipo de registro de patentes del Sprint 0 se
retiró (ver [ADR-006](../docs/adrs/ADR-006-arquetipo-sprint-0-una-transaccion.md) y `docs/progress.md`).

## 1. Resumen arquitectónico

Arquitectura **multicapa** sobre **Java 21 y Spring Boot 3** (DAS DA-02), con base de datos propia **PostgreSQL 16**
(DA-01). Cada capa depende solo de la inferior o de la capa transversal:

```
controller ──► service ──┬──► integration ──► Materiales/Fórmulas y fuente de patentes (RestClient + Resilience4j)
 (REST, DTO)  (reglas,   └──► repository + model ──► PostgreSQL 16 (Flyway)
               transacción)    (Spring Data JPA)
   scheduler: barrido automático (llama a service)
   config / exception: capa transversal (seguridad JWT, OpenAPI, errores ProblemDetail con traceId)
```

Flujo de la búsqueda manual `POST /api/v1/patentes/busqueda` (HU-02):

1. `BusquedaController` exige el rol `ADMINISTRADOR` (`@PreAuthorize`) y valida el `BusquedaRequestDTO` (Bean Validation:
   `formulaId` con el formato `form-NNN`). Toma el usuario de la sesión del token JWT.
2. `BusquedaService.buscar` pide la fórmula a `MaterialesClient.obtenerFormula` (404 si no existe, 409 si está
   `DESCONTINUADA`, 503 si Materiales no responde tras los reintentos de `ResilientExternalCallExecutor`).
3. `ConfiguracionService.criteriosVigentes` aporta las clasificaciones y el rango de fechas activos (HU-10), y
   `MotorCoincidencias.terminosDeBusqueda` arma los términos a partir de los componentes de la fórmula.
4. `FuentePatentesClient` (detrás de `FuentePatentesPort`) consulta las patentes candidatas. Si falla, se registra la
   revisión con `FALLO_TECNICO` en el historial y la API responde 503.
5. `MotorCoincidencias.filtrarConflictos` se queda con las coincidencias y `ConflictoService.registrarNuevos`
   (`@Transactional`) guarda la revisión en el historial y los conflictos nuevos, sin duplicar la pareja fórmula-patente
   (ADR-009, ADR-012), y publica `ConflictoDetectadoEvent` por cada conflicto nuevo.
6. `ConflictoMapper` arma el `BusquedaResponseDTO` (200). Los errores pasan por `GlobalExceptionHandler` y los
   *handlers* de cada HU, que responden en `ProblemDetail` (RFC 9457) con `traceId`.

## 2. Requisitos

| Para | Necesita |
|---|---|
| Ejecutar con Docker | Docker 24+ y Docker Compose v2.24+ (comando `docker compose`) |
| Pruebas y cobertura | JDK 21 y Maven 3.9+; las pruebas de integración necesitan Docker (Testcontainers) |

## 3. Inicio rápido

```bash
cd patent-sweep
cp .env.example .env
docker compose up -d --build --wait
```

- Swagger UI: `http://localhost:8085/swagger-ui.html` (el puerto es `API_PUERTO` de `.env`)
- Health check: `http://localhost:8085/actuator/health`
- Grafana: `http://localhost:3000` (usuario y clave `GRAFANA_ADMIN_*` de `.env`), con los tableros de la API y del servidor
- Métricas: solo dentro de la red de Docker, en `api-patent-sweep:9091/actuator/prometheus` (ADR-010)
- Casos de prueba paso a paso: [GUIA_EJECUCION.md](GUIA_EJECUCION.md)

Para detener: `docker compose down` (agregue `-v` para borrar también los datos de PostgreSQL).

## 4. Pruebas, cobertura y estilo

```bash
cd backend
mvn clean verify
```

| Qué | Detalle |
|---|---|
| Pruebas | JUnit 5 + Mockito (estilo AAA): pruebas de controladores (`@WebMvcTest`), servicios, clientes (`MockRestServiceServer`), handlers, reglas de arquitectura (ArchUnit) y pruebas de integración con PostgreSQL (Testcontainers) y WireMock |
| Cobertura | JaCoCo. `verify` **falla** si `service` o `exception` bajan del 80 % de líneas o ramas. Reporte en `backend/target/site/jacoco/index.html`. Cobertura actual y número de pruebas por tipo: [plan e informe de pruebas](../docs/pruebas/plan-e-informe-de-pruebas.md) |
| Estilo | Checkstyle (`backend/config/checkstyle/checkstyle.xml`), también ligado a `verify` |

## 5. Integración continua y SonarCloud

[`../.github/workflows/ci.yml`](../.github/workflows/ci.yml) corre en cada PR y en cada push a `main` y `develop`:

| Job | Qué hace |
|---|---|
| **Pruebas, cobertura, estilo y Sonar** | Descarga las dependencias (con reintentos ante el HTTP 429 de Maven Central), ejecuta `mvn clean verify`, sube el JAR como artefacto y corre `mvn sonar:sonar`, que **espera el quality gate** y falla si no pasa |
| **Construir imagen Docker** | Construye la imagen sin publicarla, para que un PR no pueda romper el despliegue |

SonarCloud:

- La organización, la clave del proyecto, la URL y `sonar.qualitygate.wait` están en las propiedades de `backend/pom.xml`.
- La cobertura llega desde el XML de JaCoCo. `config`, `model` y `dto` se excluyen **solo de la cobertura**; su código sí se analiza.
- Requisitos: el secreto `SONAR_TOKEN` en el repositorio y el **análisis automático desactivado** en SonarCloud
  (*Administration → Analysis Method*). Si está activo, el análisis desde el CI falla.
- El plan gratuito analiza **solo los PR y `main`**: en un push a `develop` Sonar se omite con un aviso, porque el PR ya lo analizó.
- Los PR de forks no reciben el token: en ellos Sonar también se omite con un aviso.
- **Primer análisis de una rama:** el quality gate *Sonar way* evalúa el código nuevo respecto del análisis anterior. En el primer
  análisis no hay con qué comparar, el estado queda `NONE` y el CI lo marca como fallido. Se resuelve volviendo a ejecutar el job.
  Ya pasó con `main` y no vuelve a ocurrir.
- Para ejecutarlo en local: `mvn verify sonar:sonar -Dsonar.token=<SU_TOKEN>` desde `backend/`.

### Protección de ramas

`main` y `develop` tienen un *ruleset*: PR obligatorio con **una aprobación**, sin borrar la rama ni hacer *force-push*.
Los checks del CI **todavía no son obligatorios** en la regla. Se recomienda agregar **Pruebas, cobertura, estilo y Sonar**
y **Construir imagen Docker** como *required status checks* (*Settings → Rules → Rulesets*). Mientras tanto, no se fusiona
un PR con el CI en rojo. El flujo completo está en [CONTRIBUTING.md](../CONTRIBUTING.md).

## 6. Despliegue continuo en AWS (EC2)

- [`../.github/workflows/cd.yml`](../.github/workflows/cd.yml) corre cuando el CI pasa en un push a `main` (o a mano).
  Publica la imagen en `ghcr.io/inmemorialake/cutit-saws-patent-sweep` (SHA y `latest`) y la despliega **por digest**.
- **Sin SSH**: el job lanza en el EC2, con **SSM Run Command**, el documento `PatentSweep-Desplegar`. Su procedimiento
  es fijo y solo recibe el SHA (que debe pertenecer a `main`) y el digest de la imagen. El usuario IAM de GitHub no puede
  ejecutar nada más. El puerto 22 queda cerrado.
- El script verifica `/actuator/health` y hace una prueba de humo contra la API. El rollback es el mismo workflow con `image_tag=<SHA>`.
- En el servidor se usa `docker-compose.yml` más [`docker-compose.prod.yml`](docker-compose.prod.yml) (imagen de GHCR
  y límites de memoria). El `.env` de producción vive solo en el servidor.
- La infraestructura (documento SSM, usuario de CD y perfil de instancia) está en [`../infra/aws/cd-ssm.yml`](../infra/aws/cd-ssm.yml).
- Guía paso a paso: [docs/despliegue/EC2.md](../docs/despliegue/EC2.md). Decisiones: [ADR-005](../docs/adrs/ADR-005-despliegue-ec2-compose-ghcr.md) y [ADR-007](../docs/adrs/ADR-007-cd-con-ssm-sin-ssh.md).

## 7. Estructura

```
patent-sweep/
├── docker-compose.yml        postgres + api-patent-sweep + apis-simuladas (WireMock)
├── docker-compose.prod.yml   override para el EC2 (imagen de GHCR por digest, límites de memoria)
├── .env.example              variables de entorno documentadas
├── mocks/mappings/           respuestas simuladas de Materiales/Fórmulas, fuente de patentes y Notificaciones (ADR-001)
└── backend/
    ├── Dockerfile            multi-etapa, usuario sin privilegios
    ├── pom.xml
    ├── config/checkstyle/    reglas de inspección estática
    └── src/
        ├── main/java/co/edu/univalle/patentsweep/
        │   ├── controller/   Controllers Layer: Autenticacion, Busqueda, Evaluacion, EstadoFormula, Historial,
        │   │                 Conflicto, FichaConflicto, Descarte, Frecuencia, Configuracion y Salud (*Controller)
        │   │   ├── dto/      records de petición y respuesta
        │   │   └── mapper/   ConflictoMapper e HistorialMapper (entidad → DTO)
        │   ├── service/      Logic Layer: Busqueda, Evaluacion (+ EvaluacionProcesador asíncrono), Barrido,
        │   │                 DictamenBarrido, EstadoFormula, Historial, HistorialConsulta, Conflicto,
        │   │                 ListadoConflictos, FichaConflicto, Descarte, Configuracion, FrecuenciaBarrido,
        │   │                 CatalogoClasificacionCache y Autenticacion (*Service), y MotorCoincidencias
        │   │   └── event/    ConflictoDetectadoEvent
        │   ├── scheduler/    BarridoScheduler (Trigger dinámico + ShedLock) y BarridoRecovery
        │   ├── integration/  Integration Layer: MaterialesClient, FuentePatentesClient (port/FuentePatentesPort),
        │   │                 ResilientExternalCallExecutor (Resilience4j) y dto/ de las APIs externas
        │   ├── repository/   Data Access Layer: un repositorio Spring Data por tabla
        │   ├── model/        Data Access Layer: entidades JPA y enums/
        │   ├── config/       Utility Layer: seguridad JWT (SecurityConfig, JwtProvider, JwtAuthFilter), usuarios
        │   │                 sembrados, RestClient, pools asíncronos, caché, reloj, zona horaria, Jackson y OpenAPI
        │   └── exception/    Utility Layer: GlobalExceptionHandler, handlers por HU (ProblemDetail) y excepciones propias
        ├── main/resources/   application*.yml y db/migration (Flyway V1–V10)
        └── test/             pruebas unitarias, de capa web (@WebMvcTest) y de integración (Testcontainers + WireMock)
```

## 8. Decisiones arquitectónicas clave (DAS)

| Decisión | Dónde se ve en el código |
|---|---|
| DA-01 base de datos propia | `application.yml`, `db/migration/V1__esquema.sql` |
| DA-02 multicapa, Java 21, Spring Boot 3 | paquetes `controller`, `service`, `integration`, `repository`, `model` |
| DA-03 barrido con planificador dinámico | `scheduler/BarridoScheduler` (`Trigger` que lee la frecuencia en cada ciclo) |
| DA-04 evaluación asíncrona con dictamen por callback | `EvaluacionService`, `EvaluacionProcesador` (`@Async`), `MaterialesClient.enviarDictamen` |
| DA-05 puerto de la fuente de patentes | `integration/port/FuentePatentesPort`, `FuentePatentesClient` (ADR-001) |
| DA-06 resiliencia de las integraciones | `integration/ResilientExternalCallExecutor`, Resilience4j (ADR-011) |
| DA-07 avisos desacoplados del barrido (modificada, D-24) | `DictamenBarridoService`; `ConflictoDetectadoEvent` se publica, pero nadie lo consume |
| DA-08 estado precalculado (reemplazada) | `EstadoFormulaService` calcula el estado en cada consulta (ADR-003) |
| DA-09 catálogo IPC/CPC con caché | `CatalogoClasificacionCacheService`, `config/CacheConfig` (Caffeine) |
| DA-10 historial append-only | `HistorialService`, `RevisionFormulaRepository`, configuraciones con una sola activa (ADR-004) |
| DA-11 login, JWT y RBAC | `config/SecurityConfig`, `JwtProvider`, `JwtAuthFilter`, `@PreAuthorize` (ADR-008) |
| DA-12 errores ProblemDetail con `traceId` | `exception/GlobalExceptionHandler` y los handlers por HU, Micrometer Tracing |
| DA-14 interfaz web ligera | `src/main/resources/static/` |
| DA-15 HTTPS y management interno | Caddy en producción, `MANAGEMENT_PUERTO` (ADR-010) |
| DA-17 conflicto único por fórmula y patente | `ConflictoService`, `V8__conflicto_unico_por_formula_y_patente.sql` (ADR-009, ADR-012) |
| DA-18 fechas en hora de Colombia | `config/ZonaHoraria`, `V10__fechas_en_hora_de_colombia.sql` (ADR-013) |
| DA-19 Flyway y ShedLock | `db/migration`, `V7__shedlock.sql`, `@SchedulerLock` |
| DA-20 mínimo privilegio por rol | `@PreAuthorize` de cada controlador (ADR-014) |
| P23/P28 salud y métricas | Actuator (`health`, `prometheus`) en el puerto interno de management (ADR-010) |
| P24 contrato OpenAPI | `config/OpenApiConfig`, anotaciones de los controladores |

Las decisiones DA-05 a DA-11 volvieron con las HU que las necesitaban (ADR-008). La relación completa entre
decisiones, ADR e historias está en la tabla 19 (anexo A) del
[DAS V4.0](../docs/arquitectura/DAS_Patent_Sweep_V4.0.pdf).

### Adiciones que no están en el DAS ([Archetype Convention Addition])

| Adición | Justificación |
|---|---|
| Flyway (`db/migration`) | El ER exige índices únicos parciales, columnas JSONB y el catálogo IPC/CPC precargado. Las migraciones son versionadas (guía del curso) |
| JaCoCo | Umbral mínimo de 80 % de líneas y ramas en `service` y `exception` |
| WireMock (`apis-simuladas`) | Simula Materiales/Fórmulas y la fuente de patentes para probar las HU de integración sin depender de las APIs de otros equipos, en Compose y en las pruebas de integración |

## 9. Limitaciones conocidas

- La autenticación JWT está activa. `POST /api/v1/auth/login` valida cuentas existentes sembradas desde variables
  de entorno; no hay registro ni administración de usuarios. Reemplace los valores de ejemplo antes de usar datos reales.
- El health check es público en el puerto de la API. Swagger UI también es pública y en producción se sirve por HTTPS;
  si se decide restringirla, se puede desactivar con `springdoc.swagger-ui.enabled=false`.
- `/actuator/prometheus` solo es accesible sin JWT por el puerto interno de management; por el puerto de la API exige JWT
  (ADR-008, ADR-010).
- Las doce historias están implementadas (HU-12 adaptada: avisa a Materiales con un dictamen, apagado por defecto); consulte el estado vigente en
  [`docs/progress.md`](../docs/progress.md).
- `restart: unless-stopped` reinicia el contenedor si el proceso termina, pero no si queda `unhealthy`.
- Spring Boot 3.5.x puede quedar fuera del soporte de código abierto. Migrar a 4.x es una tarea planificada: exige
  springdoc 3.x y revisar la configuración de pruebas (`@WebMvcTest`).
