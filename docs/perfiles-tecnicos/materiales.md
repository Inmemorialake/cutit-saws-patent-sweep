# Perfil técnico: integración con Materiales/Fórmulas

Corte: 2026-12-07. Patent Sweep **consume** la API de Materiales y le **envía** el dictamen de patentes. La URL y la
llave no se versionan: van en `MATERIALES_URL` y `MATERIALES_API_KEY` del `.env` de cada entorno.

## Autenticación

Todas las llamadas llevan el encabezado `X-API-Key`. Materiales identifica a Patent Sweep como el consumidor
`patent-sweep` y solo le permite algunos servicios; el resto responde `403`.

| Servicio de Materiales | Permiso de `patent-sweep` | Uso en Patent Sweep |
|---|---|---|
| `GET /formulas/aprobadas?pagina={n}&tamanoPagina=50` | Sí | Barrido (HU-01): páginas de 50 hasta recibir una vacía |
| `GET /formulas/{id}` | Sí | Detalle con componentes (HU-01 a HU-05, HU-07); `404` si no existe |
| `POST /formulas/{id}/dictamen-patente` | Sí (probado hasta el `409`) | Envío del dictamen (HU-03) y, sin ticket y con `origen: BARRIDO_AUTOMATICO`, del aviso del barrido (HU-12, apagado por defecto) |
| `GET /formulas` | No (`403`) | No se usa |
| `POST /formulas` | No (`403`) | No se usa |

## Contrato que usamos

- Listado de aprobadas: objeto `{pagina, tamanoPagina, totalRegistros, totalPaginas, formulas[], mensaje}`.
- Fórmula: `formulaId`, `nombre`, `aplicacionTecnica`, `version` (entero), `estado`, `fechaRegistro`,
  `fechaUltimaActualizacion`, `componentes[{sku, nombre, cantidad, unidadMedida}]`. Las fechas llegan en ISO.
- Estados: `BORRADOR`, `EVALUANDO_PATENTE`, `APROBADA`, `RECHAZADA_POR_INFRACCION`, `DESCONTINUADA`.
- Dictamen: `{ticketEvaluacionId, resultado: SIN_INFRACCION | INFRACCION, patentesEnConflicto:[{conflictoId, titulo}]}`.
  Solo `200` cuenta como entregado; los `5xx` y los timeouts se reintentan 3 veces con 5 s entre intentos.

## Qué depende de Materiales

- El `ticketEvaluacionId` lo genera Materiales cuando inicia la evaluación de una fórmula. Un ticket que no
  corresponde al trámite activo recibe `409`.
- Patent Sweep compara los **nombres** de los componentes con el texto de las patentes. Si Materiales cambia
  mayúsculas, acentos o la clave `nombre`, la detección puede dejar de encontrar conflictos sin mostrar un error.
- La versión de la fórmula se guarda con cada revisión; si cambia, la fórmula se vuelve a revisar.

## Estado de las pruebas

Detalle, listado y barrido completo probados contra la API real el 2026-12-07. Falta el dictamen aceptado (`200`),
que requiere una evaluación iniciada por Materiales. Ver `docs/integraciones.md`.
