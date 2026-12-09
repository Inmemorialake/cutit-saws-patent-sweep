# Cómo ejecutar y probar la API Patent Sweep

Backend Patent Sweep, versión `v1.0.0-beta.7` (alcance actual: Sprints 1 a 3, las doce historias; ver [`docs/progress.md`](../docs/progress.md)).
Curso 750021C Desarrollo de Software II, Universidad del Valle, 2026-2.

---

## 1. Qué trae esta versión

| Funcionalidad | Qué hace | Endpoint |
|---|---|---|
| Iniciar sesión | Valida un usuario existente y devuelve un JWT Bearer | `POST /api/v1/auth/login` |
| Interfaz web | Login y menú lateral con «Búsqueda Manual», «Estado de Barrido», «Historial de Patentes», «Gestión de Conflictos» y «Configuración de Barrido» | `http://localhost:8085/` |
| Buscar conflictos (HU-02) | Ejecuta una búsqueda manual para una fórmula; requiere rol `ADMINISTRADOR` | `POST /api/v1/patentes/busqueda` |
| Evaluar una fórmula (HU-03) | Recibe la solicitud de Materiales/Fórmulas con un ticket único, responde 202 y envía el dictamen en segundo plano; roles `SERVICIO` o `ADMINISTRADOR` | `POST /api/v1/patentes/evaluar-formula` |
| Ficha de un conflicto (HU-08) | Muestra la patente en conflicto, la fórmula histórica que la originó, el estado y, si aplica, los datos del descarte; en la web se abre al hacer clic en una fila de conflictos; requiere rol `ADMINISTRADOR` | `GET /api/v1/patentes/conflictos/{conflictoId}` |
| Descartar un conflicto (HU-09) | Marca un conflicto `DETECTADO` como falso positivo, de forma permanente; requiere rol `ADMINISTRADOR` | `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte` |
| Consultar estado (HU-04) | Calcula el estado actual de una fórmula y sus alertas activas | `GET /api/v1/patentes/estado/{formulaId}` |
| Historial de auditoría (HU-05) | Eventos de revisión de una fórmula, 20 por página y del más reciente al más antiguo; requiere rol `ADMINISTRADOR` | `GET /api/v1/patentes/historial/{formulaId}?pagina=1` |
| Listar conflictos (HU-07) | Lista paginada (20 por página) de los conflictos detectados, con filtros y orden opcionales; requiere rol `ADMINISTRADOR` | `GET /api/v1/patentes/conflictos?estadoConflicto=DETECTADO&formulaId=form-001&pagina=1` |
| Frecuencia del barrido (HU-06) | Cambia cada cuánto corre el barrido automático (entre 1 hora y 30 días); requiere rol `ADMINISTRADOR` | `PUT /api/v1/patentes/configuracion/frecuencia` |
| Criterios de búsqueda (HU-10) | Cambia las clasificaciones IPC/CPC y el rango de fechas que usan los siguientes barridos, búsquedas y evaluaciones; requiere rol `ADMINISTRADOR` | `PUT /api/v1/patentes/configuracion/criterios-busqueda` |
| Consultar la configuración vigente (HU-11) | Devuelve las clasificaciones, el rango de fechas, la frecuencia del barrido y desde cuándo rigen; requiere rol `ADMINISTRADOR` | `GET /api/v1/patentes/configuracion/criterios-busqueda` |
| Barrido automático (HU-01) | Revisa las fórmulas aprobadas 30 s después de arrancar y luego cada 24 h (`BARRIDO_AL_INICIAR`, `BARRIDO_RETRASO_INICIAL`) | Sin endpoint; se ve en Grafana |
| Aviso de conflictos (HU-12) | Si el barrido deja conflictos vigentes en una fórmula aprobada, envía a Materiales/Fórmulas el dictamen `INFRACCION` sin ticket. **Apagado por defecto** (`BARRIDO_DICTAMEN_MATERIALES=false`) | Sin endpoint propio; sale hacia `POST /formulas/{codigo}/dictamen-patente` |
| Operación | Health check público; Prometheus consulta métricas por el puerto interno de management | `GET /actuator/health`; `http://api-patent-sweep:9091/actuator/prometheus` (solo red Docker) |
| Monitoreo | Tableros de la API y del servidor en Grafana | `http://localhost:3000` |
| Documentación | Swagger UI y contrato OpenAPI | `/swagger-ui.html`, `/v3/api-docs` |

**Tecnología:** Java 21, Spring Boot 3.5, arquitectura multicapa, PostgreSQL 16 con Flyway, errores ProblemDetail
(RFC 9457) con `traceId`, Docker multi-etapa y Docker Compose.

**Qué no trae todavía:** registro o administración de usuarios, ni el aviso por correo con la API de Notificaciones
(HU-12 avisa a Materiales con un dictamen, D-24). El acceso a los endpoints protegidos requiere un JWT obtenido
mediante el login; la cuenta `SERVICIO` solo puede evaluar fórmulas y consultar el estado, y recibe 403 en el resto.

---

## 2. Requisitos

- Git
- Docker Desktop, o Docker Engine 24+ con Docker Compose v2.24+ (comando `docker compose`)

No hace falta instalar Java, Maven ni PostgreSQL para usar la API.

---

## 3. Ejecutar la API

```bash
git clone https://github.com/Inmemorialake/cutit-saws-patent-sweep.git
cd cutit-saws-patent-sweep/patent-sweep
cp .env.example .env
docker compose up -d --build --wait
```

En PowerShell, en lugar de `cp` use `Copy-Item .env.example .env`.

La primera vez tarda unos minutos porque compila el proyecto. Cuando `--wait` termina, la API está lista. Se levantan cinco servicios:

| Servicio | Para qué sirve |
|---|---|
| `postgres` | Base de datos PostgreSQL 16 (solo accesible dentro de la red de Docker) |
| `apis-simuladas` | WireMock con respuestas simuladas de Materiales/Fórmulas y de la fuente de patentes para HU-01/HU-02 |
| `api-patent-sweep` | La API Patent Sweep, expuesta en el puerto `API_PUERTO` |
| `prometheus` | Recolecta métricas de la API por la red interna de Docker; no publica puertos |
| `grafana` | Muestra los tableros en `http://localhost:3000`; requiere las credenciales de Grafana del `.env` |

`node-exporter` se inicia aparte con el perfil `servidor` y está pensado para Linux/EC2, no para Docker Desktop.

Para detener: `docker compose down` (con `-v` también borra los datos de la base).

---

## 4. Archivo `.env`

Copie `.env.example` como `.env`. Los valores que trae funcionan tal cual para pruebas locales.
**Nunca suba el `.env` al repositorio** (está en el `.gitignore`).

| Variable | Qué controla |
|---|---|
| `SPRING_PROFILES_ACTIVE` | Perfil de Spring: `dev` (más logs) o `prod` |
| `API_PUERTO` | Puerto de la API (8085 por defecto; se evita el 8080, por recomendación de OWASP) |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD` | Conexión a PostgreSQL (la base se crea con estos datos) |
| `DB_POOL_MAX` | Máximo de conexiones del pool HikariCP |
| `JWT_SECRET`, `JWT_EXPIRACION_MINUTOS` | Firma y duración del JWT (60 minutos por defecto) |
| `ADMIN_USUARIO`, `ADMIN_CLAVE` | Usuario administrador inicial para el demo |
| `SERVICIO_USUARIO`, `SERVICIO_CLAVE` | Cuenta opcional para integraciones; no se usa en la GUI |
| `MATERIALES_URL`, `MATERIALES_API_KEY` | URL de Materiales/Fórmulas y su llave (`X-API-Key`); la llave no se versiona |
| `BARRIDO_AL_INICIAR`, `BARRIDO_RETRASO_INICIAL` | Primer barrido al arrancar (`true`) y cuánto espera (`30s`) |
| `BARRIDO_DICTAMEN_MATERIALES` | HU-12: `true` envía a Materiales el dictamen `INFRACCION` cuando el barrido deja conflictos vigentes; `false` (por defecto) no lo envía |
| `ZONA_HORARIA` | Zona de las fechas de la API y de la GUI (`America/Bogota` por defecto, ADR-013) |
| `MANAGEMENT_PUERTO` | Puerto interno de Actuator para Prometheus (9091; no se publica y debe ser distinto de `API_PUERTO`) |
| `GRAFANA_ADMIN_USUARIO`, `GRAFANA_ADMIN_CLAVE` | Usuario administrador de Grafana |
| `API_DOMINIO`, `GRAFANA_DOMINIO` | Solo producción: subdominios que Caddy sirve por HTTPS |

Si el puerto `8085` está ocupado, cambie `API_PUERTO` y use ese puerto en todas las URL de esta guía.
Las cuentas se crean en PostgreSQL al iniciar la aplicación si no existen. En un `.env` de demo basta con la
cuenta `ADMINISTRADOR`; para no crear la cuenta técnica, deje vacías ambas variables `SERVICIO_*`. Cambiar una
contraseña en `.env` no actualiza la contraseña de un usuario ya creado en la base de datos.

---

## 5. Probar desde Swagger

Abra **http://localhost:8085/swagger-ui.html**, despliegue el endpoint y pulse *Try it out*.
Primero ejecute el login. Copie `accessToken` de la respuesta, pulse **Authorize** y pegue el token; Swagger
agregará `Bearer` al usar endpoints protegidos.

### `POST /api/v1/auth/login`

```json
{
  "username": "admin",
  "password": "<ADMIN_CLAVE configurada en .env>"
}
```

Respuesta `200 OK`:

```json
{
  "accessToken": "<JWT>",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "username": "admin",
  "role": "ADMINISTRADOR"
}
```

Credenciales inválidas devuelven `401` con `ProblemDetail`; campos vacíos devuelven `400`.

### Datos de prueba (APIs simuladas)

Docker Compose levanta WireMock con los mocks de `mocks/mappings` (los mismos de producción). Fórmulas disponibles:

| Fórmula | Estado en Materiales | Búsqueda manual (HU-02) | Estado tras buscar o tras el barrido (HU-04) |
|---|---|---|---|
| `form-001` | `APROBADA` | **200** con 2 conflictos | `CONFLICTO_DETECTADO` con 2 alertas |
| `form-002` | `APROBADA` | **200** con 1 conflicto | `CONFLICTO_DETECTADO` con 1 alerta |
| `form-004` | `APROBADA` | **200** sin conflictos: «No se detectaron conflictos relacionados con su búsqueda» | `LIBRE` |
| `form-003` | `DESCONTINUADA` | **409** «No se puede buscar patentes para una fórmula DESCONTINUADA» | `NO_PROCESADO` |
| `form-999` | No existe | **404** «La fórmula consultada no fue encontrada» | **404** |

El listado de aprobadas que usa el barrido (`GET /formulas/aprobadas?pagina=1&tamanoPagina=50`) devuelve `form-001`,
`form-002` y `form-004`; la página 2 viene vacía. Un barrido con estos datos termina `COMPLETADO` con 2 fórmulas
con conflicto y 1 sin conflicto. `MocksDelRepositorioIntegracionTest` lo comprueba en cada CI.

### `POST /api/v1/patentes/busqueda`

| Cuerpo | Resultado esperado |
|---|---|
| `{"formulaId":"form-001"}` | **200** con los conflictos de la tabla anterior |
| `{"formulaId":"abc"}` | **400** «El código de la fórmula es obligatorio y debe tener el formato form-NNN» |
| Sin token | **401**; con un usuario `SERVICIO`, **403** |

### `GET /api/v1/patentes/estado/{formulaId}`

| `formulaId` | Resultado esperado |
|---|---|
| `form-001` (después de buscarla) | **200** `CONFLICTO_DETECTADO` con `alertasActivas` |
| `form-004` (después de buscarla) | **200** `LIBRE` con `alertasActivas: []` |
| `abc` | **400** «El identificador de la fórmula no es válido» |

### `GET /api/v1/patentes/conflictos/{conflictoId}`

| `conflictoId` | Resultado esperado |
|---|---|
| Uno de `alertasActivas` de `form-001` | **200** con la ficha de la patente; datos del descarte en `null` mientras esté `DETECTADO` |
| `12345` | **400** «El identificador del conflicto no es válido» |
| `999999` | **404** «El conflicto consultado no fue encontrado» |
| Sin token / usuario `SERVICIO` | **401** / **403** |

En la web, la ficha se abre al hacer clic en una fila de los resultados de la búsqueda manual o de las alertas
activas. Con rol `ADMINISTRADOR` y el conflicto `DETECTADO` aparece el botón «Descartar Conflicto».

### `PATCH /api/v1/patentes/conflictos/{conflictoId}/descarte`

Tome un `conflictoId` de `alertasActivas` en el estado de `form-001` (después de buscarla). El descarte es
**permanente**: para repetir las pruebas en local, recree la base con `docker compose down -v`.

| Petición | Resultado esperado |
|---|---|
| Cuerpo `{"motivoDescarte":"La patente protege una aleación con titanio, que la fórmula no usa."}` | **200** `DESCARTADO`, con el usuario del token y `fechaDescarte` |
| El mismo conflicto otra vez | **409** «El conflicto ya fue descartado previamente» |
| `{"motivoDescarte":"corto"}` o sin cuerpo | **400** «El motivo de descarte es obligatorio y debe tener al menos 10 caracteres» |
| Motivo de 501 caracteres | **400** «El motivo de descarte no puede superar los 500 caracteres» |
| `conflictoId` = `12345` | **400** «El identificador del conflicto no es válido» |
| `conflictoId` = `999999` | **404** «El conflicto consultado no fue encontrado» |
| Sin token / usuario `SERVICIO` | **401** / **403** |

Después de descartar los dos conflictos de `form-001`, su estado pasa a **`LIBRE`** con `alertasActivas: []`.

### `POST /api/v1/patentes/evaluar-formula`

Lo llama Materiales/Fórmulas con la cuenta `SERVICIO` (también lo acepta `ADMINISTRADOR`). Responde de inmediato y la
evaluación sigue en segundo plano: registra conflictos e historial (origen `EVALUACION_AUTOMATICA`) y envía el dictamen a
`POST /formulas/{formulaId}/dictamen-patente` del Materiales simulado. El ticket no se puede repetir.

| Cuerpo | Resultado esperado |
|---|---|
| `{"formulaId":"form-004","ticketEvaluacionId":"tck-101"}` (ticket nuevo) | **202** «Evaluación recibida y en proceso» |
| El mismo ticket otra vez | **409** «La evaluación para este ticket ya fue recibida» |
| `{"formulaId":"abc","ticketEvaluacionId":"tck-101"}` | **400** «El código de la fórmula es obligatorio y debe tener el formato form-NNN» |
| `{"formulaId":"form-004","ticketEvaluacionId":"ticket-1"}` | **400** «El ticketEvaluacionId es obligatorio y debe tener el formato tck-NNN» |
| Sin token | **401** |

### `GET /api/v1/patentes/historial/{formulaId}?pagina={n}`

| Petición | Resultado esperado |
|---|---|
| `form-001`, `pagina=1` (después de buscarla) | **200** con `eventos` (`fechaEvento`, `tipoOrigen`, `resultado`, `usuarioResponsable`) |
| `form-001`, `pagina=999` | **200** con `eventos: []` |
| `pagina=0` o `formulaId` = `abc` | **400** |
| `form-999` | **404** «La fórmula consultada no fue encontrada» |
| Usuario `SERVICIO` | **403** |

### `GET /api/v1/patentes/conflictos`

Parámetros opcionales: `estadoConflicto` (`DETECTADO` o `DESCARTADO`), `formulaId`, `pagina` (desde 1), `ordenarPor`
(`fechaDeteccion`, `conflictoId` o `version`) y `direccion` (`desc` o `asc`).

| Petición | Resultado esperado |
|---|---|
| Sin parámetros | **200** «Listado de conflictos obtenido correctamente», del más reciente al más antiguo |
| `?formulaId=form-001&estadoConflicto=DETECTADO` | **200** solo con los conflictos vigentes de `form-001` |
| `?pagina=9999` | **200** con `conflictos: []` y «No se encontraron conflictos con los filtros aplicados» |
| `?estadoConflicto=ABIERTO` | **400** «El estado de conflicto indicado no es válido» |
| `?formulaId=form-999` | **404** «La fórmula consultada no fue encontrada» |
| Sin token / usuario `SERVICIO` | **401** / **403** |

### `GET /api/v1/patentes/configuracion/criterios-busqueda`

Consulta de solo lectura (HU-11). La GUI la usa al abrir «Configuración de Barrido».

| Petición | Resultado esperado |
|---|---|
| Con token `ADMINISTRADOR` | **200** con `clasificaciones`, `rangoFechaRelativo` (`null` si no hay límite), `frecuencia`, `fechaVigencia` y «Criterios de búsqueda vigentes obtenidos correctamente»; si nunca se modificó, la configuración inicial |
| Sin token / usuario `SERVICIO` | **401** / **403** |

### `PUT /api/v1/patentes/configuracion/frecuencia`

Cambia la frecuencia del barrido automático. La configuración activa conserva los criterios de HU-10, y el nuevo
intervalo rige desde la ejecución que sigue al barrido ya agendado.

| Cuerpo | Resultado esperado |
|---|---|
| `{"valorFrecuencia":12,"unidadTiempo":"HORAS"}` | **200** con la frecuencia, `fechaActualizacion` y «Frecuencia de barrido actualizada correctamente» |
| `{"unidadTiempo":"HORAS"}` | **400** «La frecuencia es obligatoria» |
| `{"valorFrecuencia":12.5,"unidadTiempo":"HORAS"}` | **400** «La frecuencia debe ser un número entero positivo» |
| `{"valorFrecuencia":12}` | **400** «La unidad de tiempo es obligatoria» |
| `{"valorFrecuencia":12,"unidadTiempo":"MINUTOS"}` | **400** «La unidad de tiempo debe ser HORAS, DIAS o SEMANAS» |
| `{"valorFrecuencia":31,"unidadTiempo":"DIAS"}` | **400** «La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días» |
| `{"valorFrecuencia":1,"unidadTiempo":"DIAS"}` (frecuencia inicial) | **200** |
| Usuario `SERVICIO` | **403** |

### `PUT /api/v1/patentes/configuracion/criterios-busqueda`

Cambia la configuración activa: los siguientes barridos, búsquedas y evaluaciones usan los criterios nuevos. El
catálogo trae `B27B 17/00`, `B24D 3/00`, `B23D 61/00`, `C22C 38/00`, `C22C 19/07` y `B22F 3/00`.

| Cuerpo | Resultado esperado |
|---|---|
| `{"clasificaciones":["B27B 17/00","B24D 3/00"],"rangoFechaRelativo":{"cantidad":5,"unidad":"ANOS"}}` (valores iniciales) | **200** con los criterios, `fechaVigencia` y «Configuración de criterios de búsqueda actualizada correctamente» |
| `{"clasificaciones":[]}` | **400** «Debe especificarse al menos una clasificación de patente» |
| 21 clasificaciones | **400** «No se pueden especificar más de 20 clasificaciones» |
| `["B27B 17/00","b27b 17/00"]` | **400** «Las clasificaciones deben tener máximo 15 caracteres y no pueden repetirse» |
| `["Z99Z 99/99"]` | **400** «Clasificación de patente no reconocida» |
| `"rangoFechaRelativo":{"cantidad":0,"unidad":"DIAS"}` | **400** «El rango de fechas no es válido. Indique cantidad y unidad (MESES o ANOS)» |
| Usuario `SERVICIO` | **403** |

La colección de Postman de [`docs/postman/`](../docs/postman/README.md) automatiza todos estos casos.

Todos los errores vienen en formato ProblemDetail con un `traceId`, que también aparece en el log
(`docker compose logs api-patent-sweep`).

### Alternativa con `curl`

```bash
curl -s -X POST http://localhost:8085/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"<ADMIN_CLAVE>"}'

# Copie accessToken de la respuesta en la variable TOKEN.
TOKEN="<JWT>"

curl -s -X POST http://localhost:8085/api/v1/patentes/busqueda \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"formulaId":"form-001"}'

curl -s http://localhost:8085/api/v1/patentes/estado/form-001 \
  -H "Authorization: Bearer $TOKEN"

# Use un conflictoId de alertasActivas. El descarte no se puede revertir.
curl -s -X PATCH http://localhost:8085/api/v1/patentes/conflictos/<conflictoId>/descarte \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer $TOKEN" \
  -d '{"motivoDescarte":"La patente protege una aleación con titanio, que la fórmula no usa."}'
```

En PowerShell use `curl.exe` y escape las comillas del JSON, o use `Invoke-RestMethod`.

---

## 6. Pruebas unitarias y cobertura (opcional)

Requiere JDK 21 y Maven 3.9 o superior (no requiere Docker):

```bash
cd backend
mvn clean verify
```

Ejecuta las pruebas, Checkstyle y JaCoCo. El reporte de cobertura queda en `backend/target/site/jacoco/index.html`.
La compilación falla si `service` o `exception` bajan del 80 % de líneas o ramas.

---

## 7. Si algo falla

| Problema | Qué hacer |
|---|---|
| La API no queda `healthy` | `docker compose logs api-patent-sweep` y revise el error |
| Puerto ocupado | Cambie `API_PUERTO` en `.env` y vuelva a ejecutar `docker compose up -d --wait` |
| Quiere empezar de cero | `docker compose down -v` y luego `docker compose up -d --build --wait` |
| `failed to add the host <=> sandbox pair interfaces: operation not supported` (Linux) | El kernel se actualizó y no se ha reiniciado: reinicie el equipo |
