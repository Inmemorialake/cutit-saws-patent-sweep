# Perfil técnico: cómo consume Fabricación a Patent Sweep

Corte: 2026-12-07. Fabricación **llama** a Patent Sweep; Patent Sweep no llama a Fabricación en ninguna historia del PB.
La URL pública y las credenciales de la cuenta técnica las entrega el equipo de Patent Sweep por un canal privado.

## Uso en dos pasos

1. `POST /api/v1/auth/login` con `{ "username": "...", "password": "..." }`. Responde `accessToken`, `tokenType`,
   `expiresIn` (segundos), `username` y `role`. La cuenta de Fabricación tiene el rol `SERVICIO`.
2. `GET /api/v1/patentes/estado/{formulaId}` con `Authorization: Bearer <accessToken>`.

`formulaId` tiene el formato `form-NNN` (por ejemplo `form-002`).

## Respuesta de `estado`

```json
{
  "formulaId": "form-002",
  "estado": "CONFLICTO_DETECTADO",
  "fechaUltimaRevision": "2026-12-07T00:42:25",
  "alertasActivas": [
    { "conflictoId": "100003", "tituloPatente": "Disco de corte con ...", "fechaDeteccion": "2026-12-07T00:45:32" }
  ],
  "mensaje": "...",
  "nombreFormula": "...",
  "explicacionEstado": "..."
}
```

| `estado` | Significado | Qué debería hacer Fabricación |
|---|---|---|
| `LIBRE` | Revisada, sin conflictos vigentes | Puede autorizar la orden |
| `CONFLICTO_DETECTADO` | Hay conflictos vigentes (`alertasActivas`) | No autorizar hasta resolverlos |
| `PENDIENTE_REVISION` | Hay una evaluación en proceso o pendiente de envío a Materiales | Esperar y volver a consultar |
| `NO_PROCESADO` | No hay una revisión exitosa para la versión vigente: nunca se revisó, cambió de versión o el último intento falló | No autorizar; esperar la próxima revisión |

El estado se calcula en cada consulta; no se guarda. Patent Sweep verifica la fórmula en Materiales con un límite de 5 s.

## Códigos de error

| Código | Causa |
|---|---|
| `400` | `formulaId` con formato inválido |
| `401` | Sin token, o token vencido |
| `404` | La fórmula no existe en Materiales |
| `503` | Materiales no respondió en 5 s |
| `500` | Error interno; el cuerpo trae un `traceId` para diagnóstico |

## Estado de las pruebas

El endpoint está implementado y documentado en Swagger (HU-04). La prueba con la API real de Fabricación sigue
pendiente: depende de que ese módulo lo consuma.
