# Estado de las integraciones con otros equipos

Corte: 2026-12-09 (`v1.0.0-beta.7`, Sprint 3 cerrado). La integración con Materiales/Fórmulas se contrastó
parcialmente contra su API real (verificación del 2026-12-02): se verificó la respuesta de detalle de una fórmula y Patent Sweep alcanzó el
endpoint real del dictamen, que respondió 409 porque el ticket enviado no coincidía con el trámite activo. La
prueba end-to-end con un ticket generado por Materiales y el recorrido de todas las fórmulas siguen pendientes.
Las pruebas automatizadas del contrato continúan usando WireMock (`apis-simuladas`,
`patent-sweep/mocks/mappings/`).

## Resumen

| Integración | Dirección | Código en PS | Mock | Pendiente |
|---|---|---|---|---|
| Materiales/Fórmulas: listar aprobadas | PS → Materiales | ✅ `GET /formulas/aprobadas`, páginas de 50 (HU-01) | ✅ | Probar el recorrido completo y la paginación con todas las fórmulas reales |
| Materiales/Fórmulas: consultar fórmula | PS → Materiales | ✅ `obtenerFormula` / `verificarFormula` (HU-02/03/04/05/07) | ✅ | Completar pruebas desde PS con fórmulas reales y validar estados |
| Materiales/Fórmulas: enviar dictamen | PS → Materiales | ✅ `enviarDictamen` (HU-03) | ✅ | Probar aceptación 200 usando el ticket activo generado por Materiales |
| Materiales/Fórmulas: pedir evaluación | Materiales → PS | ✅ `POST /api/v1/patentes/evaluar-formula` (HU-03) | — | Validar la llamada real desde Materiales con cuenta `SERVICIO` y URL pública de PS |
| Materiales/Fórmulas: dictamen del barrido (HU-12) | PS → Materiales | ✅ `DictamenBarridoService`, **apagado por defecto** | ✅ | Que Materiales acepte dictámenes sin ticket y activar `BARRIDO_DICTAMEN_MATERIALES=true` |
| Notificaciones | PS → Notificaciones | ❌ No se implementa: HU-12 se resolvió con el dictamen del barrido (D-24) | ✅ (sin uso) | Solo si su equipo agrega un tipo de alerta de patentes |
| Fuente de patentes | PS → simulador | ✅ `FuentePatentesClient` | ✅ | Nada: no existe una API real para el curso (ADR-001) |

## 1. Materiales/Fórmulas

PS ya consume:

- `GET /formulas/aprobadas?pagina={n}&tamanoPagina=50`: páginas de 50, para el barrido (HU-01).
- `GET /formulas/{codigo}`: detalle con componentes; el mapeo contempla el contrato real (`formulaId`,
  componentes `sku`/`nombre`/`cantidad`/`unidadMedida`). Para verificar la fórmula se usan 5 s sin reintentos.
- `POST /formulas/{codigo}/dictamen-patente`, ruta configurable con `MATERIALES_DICTAMEN_PATH`: 3 reintentos ante
  timeout o 5xx, con 5 s entre intentos (HU-03).

Las llamadas salientes a Materiales incluyen `X-API-Key` cuando `MATERIALES_API_KEY` está configurada en el
entorno. La clave no se guarda en el repositorio.

El dictamen envía `ticketEvaluacionId`, `resultado` y `patentesEnConflicto` (objetos con `conflictoId` y `titulo`);
`formulaId` se envía en la ruta. Los errores HTTP remotos conservan el cuerpo y `X-Trace-Id` para diagnóstico.

Materiales consume `POST /api/v1/patentes/evaluar-formula` con un JWT del rol `SERVICIO`. Materiales genera el
ticket de cada evaluación y lo asocia al trámite activo de la fórmula; Patent Sweep solo debe recibir el ticket
que Materiales generó para esa evaluación.

### Estado de las pruebas contra Materiales real

- Se obtuvo una respuesta real de `GET /formulas/form-001` con `formulaId`, nombre, estado y componentes con
  `sku`, `nombre`, `cantidad` y `unidadMedida`. El DTO de Patent Sweep se adaptó a esa estructura.
- El envío del dictamen alcanzó el endpoint real de Materiales. Materiales respondió `409` porque el
  `ticketEvaluacionId` enviado no correspondía al trámite activo de la fórmula. Esto confirma conectividad con
  la ruta, pero no una entrega aceptada.
- 2026-12-07: Patent Sweep quedó conectado a la API real con la llave de consumidor `patent-sweep`
  (`MATERIALES_URL` y `MATERIALES_API_KEY` en `.env`, no versionado). El listado de aprobadas llega como objeto
  `{pagina, tamanoPagina, totalRegistros, totalPaginas, formulas[], mensaje}`, no como arreglo; el cliente y los
  mocks se adaptaron a esa forma y a `formulaId`. Desde el contenedor, `POST /api/v1/patentes/busqueda` leyó
  `form-002` y `form-003` (200) y devolvió 404 para `form-999`. Esas búsquedas son de solo lectura hacia Materiales.
- La API real devuelve 403 en `GET /formulas` para este consumidor; solo se usan `/formulas/aprobadas` y
  `/formulas/{id}`.
- La evaluación iniciada manualmente en Swagger no sustituye la prueba del flujo completo: para obtener un
  dictamen aceptado, la solicitud debe originarse en Materiales y usar su ticket activo correspondiente.

### Pendientes

- [ ] **Prueba de listado completo.** Ejecutar el barrido contra la API real, comprobar la paginación de 50 y
      revisar el resultado de todas las fórmulas aprobadas, no solo una fórmula de muestra.
- [ ] **Prueba del detalle desde PS.** Validar con fórmulas reales los estados, componentes y casos de fórmula
      descontinuada, incluyendo respuestas 404 y errores de Materiales.
- [ ] **Prueba de dictamen aceptado.** Iniciar la evaluación desde Materiales, capturar el ticket que este genera
      para la fórmula y confirmar que el callback de Patent Sweep recibe 200 y completa la evaluación. No
      reutilizar tickets vencidos ni inventados.
- [ ] **Prueba de punta a punta.** Comprobar el flujo Materiales → Patent Sweep (202) → consulta y evaluación →
      dictamen recibido por Materiales (200), además de validar el comportamiento ante ticket incorrecto (409).
- [ ] **Ampliar los mocks de patentes.** Añadir datos sintéticos variados para probar búsquedas sin coincidencias,
      con una coincidencia y con múltiples conflictos, sin cargar datos reales de patentes.
- [x] **Validar Docker Compose con la API real.** Hecho el 2026-12-07 para detalle de fórmula. En el servidor
      de producción falta definir `MATERIALES_URL` y `MATERIALES_API_KEY` en su `.env`.
- [ ] **Cuenta técnica para Materiales.** Crear `SERVICIO_USUARIO`/`SERVICIO_CLAVE` en producción y entregarlas
      por un canal privado, junto con la URL de `POST /api/v1/auth/login`.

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
| `GET /estado/{formulaId}` | `SERVICIO` o `ADMINISTRADOR` |
| `POST /busqueda`, `GET /historial/{formulaId}`, `GET /conflictos`, `GET /conflictos/{id}`, `PATCH /conflictos/{id}/descarte`, `GET` y `PUT /configuracion/criterios-busqueda`, `PUT /configuracion/frecuencia` | solo `ADMINISTRADOR` (con `SERVICIO` responden 403, ADR-014) |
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

## 2. Aviso de conflictos (HU-12)

El PB pedía enviar cada conflicto nuevo a la API de Notificaciones (`POST /api/v1/notificaciones`, con
`conflictoId`, `formulaId`, `patenteId`, `tipoAlerta` y `mensaje`). Esa API solo admite tipos de alerta cerrados
(stock, pedidos y condición urgente) y ninguno sirve para patentes, así que HU-12 se adaptó (D-24): el aviso va a
**Materiales/Fórmulas**, que es quien decide si una fórmula puede producirse.

Cuando el barrido (HU-01) deja conflictos `DETECTADO` en una fórmula aprobada, `DictamenBarridoService` envía
`POST /formulas/{codigo}/dictamen-patente` con este cuerpo, sin `ticketEvaluacionId`:

```json
{
  "resultado": "INFRACCION",
  "origen": "BARRIDO_AUTOMATICO",
  "mensaje": "Conflicto de patente detectado por barrido automático (BARRIDO_AUTOMATICO) ...",
  "patentesEnConflicto": [{ "conflictoId": "123456", "titulo": "Aleación de carburo de tungsteno" }]
}
```

Reutiliza `MaterialesClient.enviarDictamen` (3 reintentos ante timeout o 5xx, 5 s entre intentos). Un fallo solo se
registra en el log y el barrido sigue. El envío está **apagado por defecto** (`BARRIDO_DICTAMEN_MATERIALES=false`
en `.env`); el mock `materiales-dictamen-patente.json` responde 200 a cualquier dictamen.

`ConflictoDetectadoEvent` se sigue publicando, pero ningún listener lo consume. Tampoco existen `NotificacionesClient`
ni `NOTIFICACIONES_URL`; el mock `notificaciones-crear.json` quedó sin uso.

### Pendientes

- [ ] Acordar con el equipo de Materiales que acepte el dictamen sin ticket (mueve la fórmula de `APROBADA` a
      `RECHAZADA_POR_INFRACCION`) y encender `BARRIDO_DICTAMEN_MATERIALES=true` en el servidor.
- [ ] Hacer la prueba conjunta: un conflicto nuevo en una fórmula aprobada, detectado por el barrido, debe dejar la
      fórmula rechazada en Materiales y fuera de `/formulas/aprobadas`.
- [ ] Si el equipo de Notificaciones agrega un tipo de alerta de patentes: escribir `NotificacionesClient` y un
      listener asíncrono que se ejecute después del commit, agregar `NOTIFICACIONES_URL`, acordar la autenticación y
      los códigos que se reintentan, y decidir si hace falta idempotencia por `conflictoId`.

## 3. Fuente de patentes

No depende de otro equipo. Según ADR-001, el curso no tiene una API real de patentes y se simula a propósito
con WireMock. Si algún día aparece una, el cambio es solo `FUENTE_PATENTES_URL`.

## Recordatorios

- Si cambia un mock, hay que subir `co.edu.univalle.patentsweep.mocks-version` en `docker-compose.yml`; si no,
  el CD no recrea WireMock.
- Las URLs, cuentas y claves de producción van solo en el `.env` del servidor, nunca en el repositorio, que es
  público.
