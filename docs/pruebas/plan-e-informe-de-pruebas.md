# Plan e informe de pruebas — Patent Sweep

Estado al cierre de la documentación del Sprint 3 (después de `v1.0.0-beta.7`, 2026-12-09). Este documento es la
única fuente del número de pruebas y de la cobertura: el resto de la documentación remite aquí.

## 1. Estrategia

| Nivel | Herramientas | Qué cubre | Dónde corre |
|---|---|---|---|
| Unitarias | JUnit 5, Mockito, AssertJ; reloj fijo (`Clock.fixed`) | Reglas de negocio de los servicios, motor de coincidencias, planificador y recuperación del barrido, mappers, handlers de errores, JWT, siembra de usuarios, zona horaria, ejecutor resiliente y restricciones de las entidades | `mvn clean verify`, sin Docker |
| Clientes HTTP | `MockRestServiceServer` sobre el `RestClient` real | Contratos de `MaterialesClient` y `FuentePatentesClient`: rutas, cuerpos, códigos 4xx/5xx, reintentos y respuestas ilegibles | `mvn clean verify`, sin Docker |
| Capa web | `@WebMvcTest` con la configuración de seguridad | Validación de entrada, códigos HTTP, mensajes del PB en `ProblemDetail`, 401/403 por rol y contrato JSON de cada endpoint | `mvn clean verify`, sin Docker |
| Arquitectura | ArchUnit (`ArquitecturaTest`) | Reglas del DAS sobre el bytecode de producción (ver la sección 4) | `mvn clean verify`, sin Docker |
| Integración | `@SpringBootTest` con PostgreSQL 16 en Testcontainers y WireMock para Materiales y la fuente de patentes | Flujos completos con base real y Flyway V1–V10: búsqueda manual y su resiliencia, historial, listado, ficha y descarte de conflictos, frecuencia y criterios, seguridad de la GUI y validez de los mocks de `patent-sweep/mocks` | `mvn clean verify`, **con Docker** |
| API desplegada | Newman con la colección de `docs/postman/` | Contrato de la API en el entorno real, con los mocks de producción | Manual, contra producción o local |
| GUI | Revisión manual en el navegador (y Chrome headless en las HU que la tocaron) | Pantallas, navegación, modales, accesibilidad | Manual |

Criterios generales:

- Cada HU llega con pruebas unitarias de su servicio, pruebas `@WebMvcTest` de su controlador y, cuando toca la base
  o una API externa, una prueba de integración (Definición de Hecho en `CONTRIBUTING.md`).
- Las pruebas siguen el patrón AAA, con nombres y `@DisplayName` en español.
- El CI (`ci.yml`) ejecuta `mvn verify` con Docker disponible en el runner, así que las pruebas de integración corren
  en cada PR y en cada push a `main` y `develop`.

## 2. Número de pruebas por tipo

Contado en el código y en los reportes de Surefire de `mvn clean verify` (2026-12-09, rama `agonzalez` sobre
`develop`), no estimado:

| Tipo | Clases | Pruebas |
|---|---:|---:|
| Unitarias (JUnit 5 + Mockito) | 34 | 222 |
| Clientes HTTP (`MockRestServiceServer`) | 2 | 33 |
| Capa web (`@WebMvcTest`) | 11 | 126 |
| Arquitectura (ArchUnit) | 1 | 5 |
| Integración (Testcontainers + WireMock) | 10 | 56 |
| **Total** | **58** | **442** |

Resultado: 442 ejecutadas, 0 fallos, 0 errores, 0 omitidas.

Para volver a contarlas: `mvn clean verify` y luego revisar `target/surefire-reports/` (un `TEST-*.xml` por clase con
el atributo `tests`). Las clases de integración son las de `src/test/java/.../integration/` que terminan en
`IntegracionTest` o `ResilienciaTest`.

## 3. Cobertura (JaCoCo)

Umbrales que hace cumplir `mvn verify` (regla `check` en `pom.xml`): **80 % de líneas y 80 % de ramas** en los paquetes
`service` y `exception`. Si alguno baja, el build falla. `config`, `model` y `PatentSweepApplication` se excluyen del
reporte.

Cobertura actual, del reporte `target/site/jacoco/jacoco.xml` de la misma corrida:

| Paquete | Líneas | Ramas |
|---|---:|---:|
| `service` (umbral) | 98,5 % (805/817) | 96,2 % (200/208) |
| `exception` (umbral) | 97,4 % (148/152) | 91,2 % (62/68) |
| `controller` | 100 % (93/93) | 100 % (18/18) |
| `controller.mapper` | 99,0 % (98/99) | 85,2 % (46/54) |
| `integration` | 96,1 % (149/155) | 93,5 % (43/46) |
| `scheduler` | 100 % (31/31) | 100 % (4/4) |
| **Total del reporte** | **98,4 % (1392/1415)** | **93,3 % (392/420)** |

Checkstyle: 0 violaciones (también en las pruebas). SonarCloud analiza la cobertura del mismo XML en cada PR y en
`main`.

## 4. Pruebas de arquitectura

`ArquitecturaTest` verifica cinco reglas del DAS V4.0:

1. Los controladores no dependen de los repositorios.
2. Solo el paquete `integration` usa `RestClient`. Excepción: `config/RestClientConfig` construye los beans.
3. Los métodos públicos de los `@RestController` no usan entidades de `model` en el retorno ni en los parámetros
   (los enums de `model.enums` sí se permiten).
4. Los repositorios del historial (`RevisionFormulaRepository` y `ConfiguracionRepository`) no heredan de
   `CrudRepository` ni declaran métodos `delete*` (DA-10).
5. Las capas van en el sentido controller → service → (integration | repository), con el scheduler como otro punto
   de entrada a los servicios.

Excepciones aceptadas en la regla 5, que quedan como deuda técnica:

- `ConfiguracionService` y `FrecuenciaBarridoService` (HU-06, HU-10 y HU-11) reciben y devuelven records de
  `controller.dto`; la prueba trata ese paquete como contrato compartido entre controlador y servicio.
- `BarridoRecovery` (scheduler) usa `BarridoRepository` para cerrar los barridos huérfanos al arrancar, sin pasar por
  un servicio.

## 5. Newman contra producción (2026-12-02)

Se corrió la colección de Postman contra producción al cerrar el Sprint 2, **sin la carpeta de HU-09**, porque el
descarte es irreversible. Las 44 peticiones respondieron y pasaron **89 de 96 comprobaciones**. Las 7 que fallaron
dependen de datos que dejaron pruebas anteriores, no de errores de la API:

- `form-001` ya tenía sus 2 conflictos descartados, así que su estado es `LIBRE` en lugar de `CON_CONFLICTO`, y la
  ficha de HU-08 no encuentra ninguna alerta activa que consultar.
- `form-003` ya había sido evaluada por HU-03, así que ya no está `NO_PROCESADO`.

Después de la corrida se restauraron los criterios de búsqueda que había en producción.

Desde entonces la colección suma HU-06 y HU-11 (62 peticiones). La carpeta de HU-11 se corrió con Newman contra el
entorno local de Docker Compose el 2026-12-09: 15 de 15 comprobaciones, incluido el 403 con una cuenta `SERVICIO`.
Las peticiones que necesitan esa cuenta se omiten si el entorno no trae `usernameServicio` y `passwordServicio`.

## 6. Lo que no se prueba automáticamente

- **GUI web (`static/`)**: el CI no la prueba. Tras cada fusión que toque `static/` se revisa en un navegador
  (login, menú por rol, vistas, modales de ficha y descarte, toasts y temas). La auditoría de accesibilidad de
  `docs/auditoria-frontend/` (axe, 14 estados) se hizo a mano.
- **Prueba de punta a punta con Materiales/Fórmulas**: las integraciones se prueban contra WireMock con los contratos
  confirmados, pero falta la prueba conjunta con la API real: la evaluación iniciada por Materiales con su ticket
  (HU-03) y el dictamen sin ticket del barrido (HU-12, apagado con `BARRIDO_DICTAMEN_MATERIALES=false`). Está en la
  tabla 18 del DAS V4.0 y en `docs/integraciones.md`.
- **Prueba conjunta con Fabricación** (consulta de estado de HU-04 con la cuenta `SERVICIO`).
- **Carga y rendimiento**: no hay pruebas de carga; el barrido se observa con las métricas de Grafana.
