# Fórmulas para la demo de Patent Sweep

## La idea en tres líneas

- La fuente de patentes de la demo es un simulador: responde según la **aplicación técnica** de la fórmula.
- Hay **conflicto** si una patente menciona **al menos la mitad** de los materiales de la fórmula (mínimo 2).
- Por eso la aplicación técnica y los materiales deben escribirse **exactos**, con tildes (Níquel). Los códigos `form-NNN` los asigna Materiales.
- Se crean **después de las que ya existen** (`form-001` a `form-013`): no se modifica ninguna de esas; las nuevas toman los códigos siguientes (`form-014` en adelante).

## Patentes del simulador

| Aplicación técnica | Patente | Materiales que menciona |
|---|---|---|
| `Cadena de corte para motosierra Ripit 5000` | `PAT-100001` | Hierro, Cobalto, Níquel |
| | `PAT-100002` | Hierro, Cobalto |
| | `PAT-100003` | Cobalto |
| | `PAT-100004`, `PAT-100007`, `PAT-100008` | Ninguno (mecánica; una en trámite) |
| | `PAT-100005` | Carbono |
| | `PAT-100006` | Níquel (expirada) |
| | `PAT-100009` | Hierro |
| `Disco de corte liviano` | `PAT-200001` | Titanio, Aluminio |
| | `PAT-200002` | Titanio |
| | `PAT-200003` | Magnesio |
| | `PAT-200004` | Ninguno (en trámite) |
| `Aislante para herramienta industrial` | `PAT-400001` | Zirconia |
| | `PAT-400002` | Boro |
| | `PAT-400003` | Ninguno |
| `Prueba FALLO-SIMULADO` | — | La fuente falla (503) |
| `Prueba LENTA-SIMULADA` | — | La fuente tarda 25 s |
| Cualquier otra | — | Sin patentes |

Las patentes nuevas mencionan un solo material o ninguno, así que no cambian los conflictos de abajo.

## Fórmulas aprobadas

| | Nombre | Aplicación técnica | Materiales | Conflictos | Qué muestra |
|---|---|---|---|---|---|
| A1 | Aleación Cuchilla Diamante A | Ripit 5000 | Hierro, Cobalto, Níquel, Carbono | 2 (`PAT-100001`, `PAT-100002`) | Varios conflictos |
| A2 | Aleación Resistente R2 | Ripit 5000 | Hierro, Cobalto | 2 (`PAT-100001`, `PAT-100002`) | Mismas patentes que A1, otra fórmula |
| A3 | Aleación Ligera N3 | Ripit 5000 | Hierro, Níquel, Carbono | 1 (`PAT-100001`) | Un conflicto |
| A4 | Aleación Dura C4 | Ripit 5000 | Cobalto, Níquel, Carbono, Boro | 1 (`PAT-100001`) | Un conflicto |
| A5 | Aleación Compleja K5 | Ripit 5000 | Hierro, Cobalto, Níquel, Carbono, Boro | 1 (`PAT-100001`) | Con 5 materiales se necesitan 3 |
| A6 | Aleación Base H6 | Ripit 5000 | Hierro, Carbono | 0 | Hay patentes pero no alcanzan |
| A7 | Aleación Extensa X7 | Ripit 5000 | Hierro, Cobalto, Carbono, Boro, Zirconia | 0 | Le falta uno para el umbral |
| A8 | Aleación Sin Tilde S8 | Ripit 5000 | Cobalto, **Niquel** (sin tilde), Boro | 1 (`PAT-100001`) | «Niquel» coincide con «Níquel» |
| B1 | Recubrimiento Ligero B | Disco de corte liviano | Titanio, Aluminio, Magnesio | 1 (`PAT-200001`) | Un conflicto |
| B2 | Recubrimiento Duro T2 | Disco de corte liviano | Titanio, Aluminio | 1 (`PAT-200001`) | Un conflicto |
| B3 | Recubrimiento Base M3 | Disco de corte liviano | Titanio, Magnesio | 0 | Hay patentes pero no alcanzan |
| D1 | Compuesto Cerámico D | Aislante para herramienta industrial | Zirconia, Boro, Silicato de litio, Óxido de cerio | 0 | Hay patentes pero no alcanzan |
| D2 | Compuesto Cerámico E | Aislante para herramienta industrial | Zirconia, Boro | 0 | Cada patente menciona solo uno |
| G1 | Prueba de falla de fuente | Prueba FALLO-SIMULADO | Hierro, Carbono | — | Falla de la fuente |
| G2 | Prueba de fuente lenta | Prueba LENTA-SIMULADA | Hierro, Carbono | — | Fuente lenta |

*Ripit 5000 = `Cadena de corte para motosierra Ripit 5000`.* G1 y G2 dan un fallo registrado en cada barrido; se pueden descontinuar al terminar.

## Otras fórmulas (el barrido no las revisa)

| | Nombre | Aplicación técnica | Materiales | Estado |
|---|---|---|---|---|
| C1 | Línea retirada | Línea retirada | Hierro, Carbono | Descontinuada |
| C2 | Cadena retirada | Cadena de corte antigua | Hierro, Cobalto | Descontinuada |
| F1 | Aleación Borrador F1 | Ripit 5000 | Hierro, Cobalto | Borrador |
| F2 | Aleación Rechazada F2 | Ripit 5000 | Hierro, Cobalto | Rechazada por infracción |
| F3 | Aleación En Evaluación F3 | Ripit 5000 | Hierro, Cobalto | Evaluando patente (si se puede) |

**Total: 20 fórmulas y 10 conflictos.**

## Opcional: dos páginas en el listado

Seis fórmulas aprobadas más (R7 a R12, «Aleación Resistente R7»…), con aplicación Ripit 5000 y materiales **Hierro, Cobalto, Carbono**. Cada una da 2 conflictos y el total pasa a 22.

## Materiales que tienen que existir

Hierro, Cobalto, Níquel, **Niquel** (solo para A8), Carbono, Boro, Titanio, Aluminio, Magnesio, Zirconia, Silicato de litio y Óxido de cerio. Los que falten se crean con `POST /materiales`. Si no quieren crear «Niquel», se omite A8.

## Cómo cargarlas

- Lo mejor: que las **carguen directo con el estado indicado**. Por el ciclo normal, las que tienen conflicto quedarían rechazadas.
- Por su API: `POST /formulas` y `POST /formulas/{id}/evaluacion-patente`; las descontinuadas con `PATCH /formulas/{id}/descontinuar`.
