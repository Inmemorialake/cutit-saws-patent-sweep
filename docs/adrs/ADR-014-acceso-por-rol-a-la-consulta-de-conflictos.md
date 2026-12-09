# ADR-014: La consulta de conflictos y de su ficha queda solo para `ADMINISTRADOR`

- **Estado:** Aceptada (cierre del Sprint 3); sustituye la decisión D-15
- **Relacionado con:** DA-20, HU-04, HU-07 (D-15), HU-08, HU-12, ADR-008 (restauración de JWT y roles), D-25
- **Fecha:** 2026-12-09

## Contexto

HU-07 (listado de conflictos) y HU-08 (ficha de la patente en conflicto) se escribieron para un «Supervisor de
producción», un rol que el código no define: solo existen `ADMINISTRADOR` y `SERVICIO` (la cuenta técnica de
Materiales/Fórmulas y Fabricación). Para no inventar un rol, D-15 las dejó abiertas a cualquier usuario
autenticado, igual que HU-04.

Esa decisión dejaba a la cuenta `SERVICIO` ver todos los conflictos y las fichas de patentes, aunque su único
trabajo es pedir una evaluación (`POST /evaluar-formula`) y consultar el estado de una fórmula
(`GET /estado/{formulaId}`). La GUI ya ocultaba estas pantallas a ese rol, pero el backend no las protegía.

## Decisión

1. `GET /api/v1/patentes/conflictos` (HU-07) y `GET /api/v1/patentes/conflictos/{conflictoId}` (HU-08) llevan
   `@PreAuthorize("hasRole('ADMINISTRADOR')")`. Con `SERVICIO` responden `403` con el mensaje «No tiene permisos para
   realizar esta operación».
2. El resto de los endpoints conserva su rol:

   | Endpoint | Rol |
   |---|---|
   | `POST /evaluar-formula` (HU-03), `GET /estado/{formulaId}` (HU-04) | `SERVICIO` o `ADMINISTRADOR` |
   | `POST /busqueda` (HU-02), `GET /historial/{formulaId}` (HU-05), `GET /conflictos` (HU-07), `GET /conflictos/{id}` (HU-08), `PATCH /conflictos/{id}/descarte` (HU-09), `GET` y `PUT /configuracion/criterios-busqueda` (HU-11 y HU-10), `PUT /configuracion/frecuencia` (HU-06) | solo `ADMINISTRADOR` |
   | `POST /auth/login`, `/actuator/health`, Swagger y la GUI | públicos |

3. La GUI refleja la misma regla: al rol `SERVICIO` solo le muestra «Estado de Barrido»; los números de conflicto
   de esa pantalla dejan de ser enlaces y la ruta `#conflicto/{id}` lo devuelve a su vista.
4. No se crea el rol «Supervisor de producción». Si el PO lo pide, se añadiría como rol nuevo con su propia
   migración y un ADR.

## Consecuencias

- Una cuenta técnica comprometida ya no puede recorrer los conflictos ni las fichas de patentes; el principio de
  mínimo privilegio se aplica en el servidor y no solo en la interfaz.
- Materiales y Fabricación no pierden nada de lo que usan: evaluar y consultar el estado siguen abiertos a `SERVICIO`.
- Si en el futuro Fabricación necesita listar conflictos, habrá que ampliar el rol del endpoint de forma explícita.
- La documentación de HU-07, HU-08 y de la guía de ejecución se corrigió para reflejar los `403`.
