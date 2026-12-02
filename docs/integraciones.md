# Estado de las integraciones con otros equipos

Corte: 2026-12-02 (`v1.0.0-beta.6`, Sprint 2 cerrado). Por ahora todas las integraciones se prueban contra
WireMock (`apis-simuladas`, `patent-sweep/mocks/mappings/`); ninguna se ha validado todavía contra la API
real de otro equipo.

## Resumen

| Integración | Dirección | Código en PS | Mock | Pendiente |
|---|---|---|---|---|
| Materiales/Fórmulas: listar aprobadas | PS → Materiales | ✅ `MaterialesClient.listarAprobadas` (HU-01) | ✅ | URL real, confirmar contrato y prueba conjunta |
| Materiales/Fórmulas: consultar fórmula | PS → Materiales | ✅ `obtenerFormula` / `verificarFormula` (HU-02/03/04/05/07) | ✅ | URL real y prueba conjunta |
| Materiales/Fórmulas: enviar dictamen | PS → Materiales | ✅ `enviarDictamen` (HU-03) | ✅ | Confirmar ruta y respuesta, y hacer la prueba conjunta |
| Materiales/Fórmulas: pedir evaluación | Materiales → PS | ✅ `POST /api/v1/patentes/evaluar-formula` (HU-03) | — | Entregar la cuenta `SERVICIO` y la URL pública de PS |
| Notificaciones | PS → Notificaciones | ❌ Falta (HU-12, Sprint 3) | ✅ | Implementar el cliente y el listener; acordar URL y autenticación |
| Fuente de patentes | PS → simulador | ✅ `FuentePatentesClient` | ✅ | Nada: no existe una API real para el curso (ADR-001) |

## 1. Materiales/Fórmulas

PS ya consume:

- `GET /formulas?estado=APROBADA&pagina={n}`: páginas de 10, para el barrido (HU-01).
- `GET /formulas/{codigo}`: detalle con componentes; para verificar la fórmula se usan 5 s sin reintentos.
- `POST /formulas/{codigo}/dictamen-patente`, ruta configurable con `MATERIALES_DICTAMEN_PATH`: 3 reintentos ante
  timeout o 5xx, con 5 s entre intentos (HU-03).

Materiales consume `POST /api/v1/patentes/evaluar-formula` con un JWT del rol `SERVICIO`.

### Pendientes

- [ ] **URL real.** `MATERIALES_URL` apunta por defecto a `http://apis-simuladas:8080`. Pedir la URL base de
      producción y ponerla en el `.env` del servidor.
- [ ] **Autenticación saliente.** `RestClientConfig` no envía credenciales. Preguntar si su API exige token o
      clave y, si la exige, agregar el encabezado (variable de entorno y no en el repositorio).
- [ ] **Confirmar el contrato** ([discrepancias](discrepancias.md)):
  - D-1: `GET` paginado en lugar del `POST` que proponía el PB.
  - D-2: tamaño de página de 10.
  - D-6: `fechaUltimaActualizacion`.
  - Lista completa de estados de la fórmula (`BORRADOR`, `EVALUANDO_PATENTE`, `APROBADA`,
    `RECHAZADA_POR_INFRACCION`, `DESCONTINUADA`), que su propio análisis deja «a confirmar»
    (`docs/referencias/analisis_hu_materiales.md`).
  - Cuerpo y códigos de respuesta de `dictamen-patente`: PS envía `ticketEvaluacionId`, `resultado` y
    `patentesEnConflicto`.
- [ ] **Cuenta técnica para Materiales.** Crear `SERVICIO_USUARIO`/`SERVICIO_CLAVE` en producción y entregarlas
      por un canal privado, junto con la URL de `POST /api/v1/auth/login`.
- [ ] **Prueba de punta a punta.** Materiales pide la evaluación, PS responde 202, PS envía el dictamen y
      Materiales lo recibe. Hay que verificar también el 409 por ticket repetido.

### Guía de acceso para el equipo de Materiales

**Cómo autentica PS.** PS usa JWT sin sesión en el servidor (ADR-008):

- Las cuentas viven en PostgreSQL con la contraseña guardada como hash. No hay registro de usuarios:
  `UsuarioSeedRunner` crea `ADMIN_*` (rol `ADMINISTRADOR`) y `SERVICIO_*` (rol `SERVICIO`) al arrancar, solo si
  ambas variables tienen valor y la cuenta no existe todavía.
- `POST /api/v1/auth/login` recibe `{ "username", "password" }` y responde con `accessToken`,
  `tokenType: "Bearer"`, `expiresIn` (segundos), `username` y `role`.
- El token se firma con HS256 usando `JWT_SECRET` y dura `JWT_EXPIRACION_MINUTOS` (60 por defecto). No hay
  token de renovación: cuando vence se vuelve a hacer login.
- Cada petición lleva `Authorization: Bearer <token>`. Una cuenta con `activo = false` no puede entrar.

| Endpoint | Rol |
|---|---|
| `POST /api/v1/patentes/evaluar-formula` | `SERVICIO` o `ADMINISTRADOR` |
| `POST /busqueda`, `GET /historial/{formulaId}`, `PATCH /conflictos/{id}/descarte`, `PUT /configuracion/criterios-busqueda` | solo `ADMINISTRADOR` |
| `GET /estado/{formulaId}`, `GET /conflictos`, `GET /conflictos/{id}` | cualquier usuario autenticado |
| Login, `/actuator/health`, Swagger y la GUI | públicos |

**Cómo darles acceso:**

1. En el `.env` del servidor, definir `SERVICIO_USUARIO` (por ejemplo `materiales`) y una `SERVICIO_CLAVE` larga
   y aleatoria. Después reiniciar la API (`docker compose up -d`) y comprobar que el log muestra «Usuario
   inicial creado con rol SERVICIO».
2. Entregarles por un canal privado la URL HTTPS pública de la API y las credenciales. Nada de esto va en el
   repositorio, en issues ni en PRs.
3. Su cliente debe:
   - hacer login y guardar el token en memoria;
   - llamar a `evaluar-formula` con el encabezado `Bearer`;
   - ante un 401, o cuando esté por vencer `expiresIn`, volver a hacer login y repetir la llamada una sola vez.
4. Prueba conjunta: con su token, `evaluar-formula` debe responder 202 y `POST /busqueda` debe responder 403.
   Así se confirma que tienen solo los permisos necesarios.

**Cosas a tener en cuenta:**

- La creación de cuentas solo actúa la primera vez. Cambiar `SERVICIO_CLAVE` en el `.env` no cambia la
  contraseña de una cuenta que ya existe. Para rotarla hay que actualizar el hash en la base de datos, o crear
  un usuario con otro nombre y desactivar el anterior.
- Hay una sola cuenta técnica. Si otro equipo necesitara llamar a PS, habría que agregar otra variable o un
  mecanismo de alta; eso sería trabajo nuevo y probablemente pediría un ADR.
- Cambiar `JWT_SECRET` invalida todos los tokens emitidos. Su cliente debe recuperarse volviendo a hacer
  login al recibir el 401.

## 2. Notificaciones (HU-12)

El PB fija `POST /api/v1/notificaciones` con este cuerpo:

```json
{
  "conflictoId": "123456",
  "formulaId": "form-001",
  "patenteId": "PAT-998822",
  "tipoAlerta": "CONFLICTO_PATENTE_DETECTADO",
  "mensaje": "Se ha identificado un conflicto de patente en la fórmula form-001."
}
```

Hoy existen `ConflictoDetectadoEvent`, la entidad `Notificacion`, `EstadoNotificacion`, `NotificacionRepository`
y el mock `notificaciones-crear.json` (201). El evento se publica en `ConflictoService` solo cuando el
conflicto es nuevo; ese servicio lo comparten el barrido (HU-01), la búsqueda (HU-02) y la evaluación (HU-03),
así que el listener cubrirá los tres orígenes.

### Pendientes

- [ ] Escribir `NotificacionesClient` y el listener asíncrono (que se ejecute después del commit), y agregar la variable
      `NOTIFICACIONES_URL`: está prevista en `integration/LEEME.txt` pero aún no existe en `application.yml`
      ni en `.env.example`.
- [ ] Acordar con el equipo de Notificaciones:
  - la URL;
  - la autenticación;
  - los códigos de respuesta, para decidir qué se reintenta;
  - si hace falta idempotencia por `conflictoId`.
- [ ] Hacer la prueba conjunta: un conflicto nuevo debe producir una notificación recibida por su API.

## 3. Fuente de patentes

No depende de otro equipo. Según ADR-001, el curso no tiene una API real de patentes y se simula a propósito
con WireMock. Si algún día aparece una, el cambio es solo `FUENTE_PATENTES_URL`.

## Recordatorios

- Si cambia un mock, hay que subir `co.edu.univalle.patentsweep.mocks-version` en `docker-compose.yml`; si no,
  el CD no recrea WireMock.
- Las URLs, cuentas y claves de producción van solo en el `.env` del servidor, nunca en el repositorio, que es
  público.
