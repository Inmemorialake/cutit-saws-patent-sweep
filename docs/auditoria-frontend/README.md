# Auditoría del frontend de Patent Sweep

| Campo | Valor |
|---|---|
| **Fecha** | 2026-12-02 |
| **Versión auditada** | `agonzalez` @ `ddee6c4` (`v1.0.0-beta.6` + HU-06) |
| **Alcance** | GUI en `patent-sweep/backend/src/main/resources/static/`: `index.html` (355 líneas), `estilos.css` (675) y `app.js` (1452) |
| **Marcos** | WCAG 2.2 nivel AA, 10 heurísticas de Nielsen, OWASP (frontend), rendimiento y mantenibilidad |
| **Estado** | Correcciones integradas en `v1.0.0-beta.7` (ver `CHANGELOG.md`); el detalle de lo medido y corregido está en §0 |

---

## 0. Estado de las correcciones (medido el 2026-12-02)

Estas correcciones no cambiaron el estilo visual; el nuevo sistema visual («acero templado») se aplicó después, en el Sprint 3. Los colores, radios y sombras quedaron en las
variables de `:root` de `estilos.css`, así que un tema nuevo se aplica cambiando solo esos valores.

### Verificación

| Medición | Antes | Después |
|---|---|---|
| Violaciones de axe en 14 estados (claro y oscuro) | 2 reglas, 17 nodos | **0** |
| Ancho útil a 320 px | 80 px | **320 px**, sin desborde |
| Fechas de HU-04 y HU-08 | día y mes intercambiados, en UTC | **correctas, en UTC-5** |
| Objetivos táctiles de menos de 24 px | 3 | **0** |
| Violaciones de la CSP | sin CSP | **CSP estricta, 0 violaciones** |
| Lighthouse local (rendimiento / accesibilidad / buenas prácticas / SEO) | 100 / 100 / 96 / 90 (login de producción) | **100 / 100 / 100 / 60** (SEO baja a propósito por `noindex`) |
| Pruebas del backend (`mvn clean verify`) | 400 | **408**, en verde |
| Pruebas funcionales de la GUI (`herramientas/funcional.mjs`) | — | **17 de 17** |

### Qué se corrigió

| Hallazgos | Cambio |
|---|---|
| F-01, A-01 | Se cerró la llave del CSS. El archivo se reorganizó por componentes, se quitaron los duplicados y los colores quedaron en variables. |
| F-02, F-03 | Las fechas se formatean como texto, sin `new Date()`. El backend trabaja en America/Bogota y V10 convierte los datos existentes (ADR-013, D-22). |
| F-04, H9 | Mensajes de error genéricos por código y «Referencia para soporte: …». |
| F-05, A-03, A-13 | Patrón común de error: mensaje junto al campo, enlazado con `aria-describedby`, `aria-invalid` correcto, foco al campo y ayuda de formato visible. |
| F-07, P-02 | `favicon.svg` público; `meta description` y `noindex`. |
| F-08, H2 | Catálogos únicos de estados y unidades; rótulos en español («Concedida», «Cada 12 horas», «Últimos 5 años», «Última revisión»). |
| A-02 | Primario de modo oscuro con texto oscuro (5,9:1); bordes de los campos de 3:1 o más (1.4.11). |
| A-04, A-06 | Un solo sistema de toasts que se pausa con el mouse o el foco. Los errores también quedan junto al campo. Los × miden 24–32 px. |
| A-05, A-10 | Cada consulta deja un resumen en la región viva. El foco vuelve al encabezado al ordenar y al botón al paginar. Al quitar un chip, el foco pasa al chip vecino. |
| A-07, A-09, A-11, A-12 | `<h1>` por vista con foco al navegar, `aria-current` en el menú, título por vista, «Saltar al contenido» y `<caption>` en las tablas. |
| A-08 | Aviso dos minutos antes de que venza la sesión. Al volver a entrar se regresa a la misma vista y se conserva lo escrito. |
| A-14 | Con movimiento reducido, el spinner no gira. |
| H3 | URL por vista (`#/conflictos`): Atrás, Adelante y recargar funcionan. Atrás cierra la ficha sin perder los filtros. |
| H4 | Toasts, fechas y paginación unificados; sin migas repetidas. Los rótulos de los botones se mantienen literales del PB (D-23). |
| H5 | `FORM-001 ` se normaliza a `form-001`; los campos numéricos solo aceptan dígitos. |
| S-01, S-02 | CSP estricta en la GUI, enviada por Spring solo en `/` e `/index.html` (Swagger queda fuera). `window.PatentSweep` solo existe en `localhost`. |
| M-03, M-04 | Comentarios desactualizados y conjeturas de nombres de campo eliminados. |

### Sistema visual («acero templado»)

Después de las correcciones se rediseñó la GUI con un lenguaje de capas y movimiento sutil, sin perder nada de lo
anterior. Las comprobaciones se repitieron: axe 0 violaciones, CSP sin violaciones, 17 de 17 pruebas funcionales.

- **Idea:** el acero de una sierra, al templarse, pasa por pajizo, bronce, violeta y azul. Ese degradado es el único
  gesto audaz: la línea bajo la barra superior (que hace un barrido mientras hay consultas en curso), la barra de la
  opción activa del menú y el filo de la tarjeta de ingreso. El login muestra la silueta de un disco de sierra.
- **Tipografía:** Atkinson Hyperlegible Next (OFL), diseñada para baja visión, servida desde `static/fuentes/`
  (la CSP no permite fuentes externas). Cifras tabulares en tablas y detalles.
- **Profundidad:** tres niveles de sombra teñida de grafito (formularios y tablas, avisos, diálogos) y radios por
  nivel (8, 14 y 18 px). Los colores, sombras y radios están en las variables de `:root`.
- **Tema:** selector Claro, Oscuro y Sistema al pie del menú (`tema.js`, cargado en el `<head>` para aplicarse
  antes de pintar). La opción elegida se marca con `aria-pressed` y un borde de 3:1 o más.
  `herramientas/tema.mjs` comprueba las 8 transiciones.
- **Movimiento:** solo como respuesta a una acción (entrada de la vista, resultados, apertura de diálogos, avisos,
  chips, botones). Con `prefers-reduced-motion` todo queda quieto.

### Qué queda pendiente

| Hallazgos | Motivo |
|---|---|
| F-06, H1 | Depende de HU-11 (consultar los criterios vigentes). |
| A-08 (renovar) | Extender la sesión sin volver a ingresar requiere un endpoint de renovación del token en el backend. |
| H6, H7, H10 | Mejoras de producto: lista de fórmulas, enlaces cruzados y ayuda sobre los estados. |
| M-01, M-02, P-01 | Lint y pruebas E2E con axe en el CI, modularizar `app.js` y caché con `ETag`: fase 3. |
| H3 («Limpiar») | Confirmación al limpiar los criterios. |
| Fase 4 | Prueba con lector de pantalla y con usuarios. |

Capturas de la versión corregida: `capturas/corregido/`. Informe crudo: `herramientas/informe-2026-12-02-corregido.json`.

---

## 1. Resumen ejecutivo

La GUI está bien encaminada:
- **HTML semántico:** etiquetas visibles en todos los campos, `lang="es"` y `<dialog>` nativo para los modales.
- **Seguridad:** nada se construye con `innerHTML`, así que no hay vía de XSS por plantillas.
- **Errores:** usa los mensajes del PB y muestra el `traceId` como referencia.
- **Login:** Lighthouse da 100 en rendimiento y en accesibilidad.

Pero la auditoría encontró **dos defectos críticos que hoy están en producción** y una lista de problemas de accesibilidad y consistencia que conviene atacar en el Sprint 3:

1. **Hay un bloque de CSS sin cerrar (`estilos.css:584`) que desactiva 16 reglas.** Por eso:
   - el menú no se adapta en celulares, y a 320 px el contenido queda en **80 px de ancho**;
   - la ficha de HU-08 mide 512 px en vez de 768;
   - los encabezados que ordenan la tabla se ven como botones azules;
   - las filas no muestran el cursor de enlace.
2. **Las fechas con hora se muestran mal (`app.js:214`).** La API envía `dd/MM/yyyy HH:mm:ss` y `new Date()` lo lee como mes/día:
   - si el día es 12 o menor, el día y el mes se intercambian: el **2 de diciembre aparece como 12 de febrero**;
   - si el día es mayor que 12, la fecha se muestra sin formatear.

   Afecta a HU-04 (última revisión y alertas) y a HU-08 (detección y descarte).
3. **Las horas están en UTC y no se aclara.** Un usuario en Colombia ve 5 horas más.
4. **Los errores de validación no quedan asociados al campo.** En HU-06 y HU-10, además, el error solo aparece en un toast que se cierra a los 4,5 s.
5. **En modo oscuro, el botón primario no cumple el contraste mínimo** (3,16:1; se piden 4,5:1).

### Cifras

| Medición | Resultado |
|---|---|
| Estados de pantalla auditados con axe-core 4.14 (WCAG 2.2 A/AA + buenas prácticas) | 14, en modo claro y oscuro |
| Reglas de axe incumplidas | 2: `color-contrast` (serio, 7 elementos) y `page-has-heading-one` (moderado, 10 estados) |
| Lighthouse en el login de producción | Rendimiento 100 · Accesibilidad 100 · Buenas prácticas 96 · SEO 90 |
| Criterios WCAG 2.2 A/AA revisados (anexo A) | 35: 21 se cumplen, 8 de forma parcial y 6 no |
| Hallazgos con ID | 31: 3 críticos, 7 altos, 11 medios y 10 bajos (más la evaluación de las 10 heurísticas de Nielsen) |

> axe solo detecta alrededor del 40 % de los problemas de WCAG. Por eso la mayoría de los hallazgos de accesibilidad salen de las pruebas manuales con teclado, de las pantallas chicas y de la revisión del código. El cumplimiento de criterios que dependen del contenido (por ejemplo, 2.4.6) es una valoración del auditor.

---

## 2. Método

1. **Revisión del código:** lectura completa de los tres archivos.
2. **Recorrido automatizado:** Chrome headless controlado por el protocolo de depuración (`herramientas/auditar.mjs`), contra el stack local con datos de los mocks y la cuenta `ADMINISTRADOR`. En cada estado se corre axe-core. Los estados recorridos:
   - login y login con error;
   - las cinco vistas, con y sin resultados y con errores de campo;
   - la ficha y el modal de descarte;
   - los toasts;
   - modo oscuro.
3. **Pruebas manuales simuladas:**
   - 30 pulsaciones de Tab, registrando el elemento enfocado y si el foco es visible;
   - Escape en los modales y a dónde vuelve el foco;
   - anchos de 320, 375, 768, 1024 y 1366 px, buscando desborde horizontal y revisando el reacomodo del menú;
   - tamaño de los objetivos táctiles (mínimo de 24×24 px);
   - `prefers-color-scheme: dark` y `prefers-reduced-motion`;
   - inspección de las reglas que el navegador realmente aplicó del CSS.
4. **Producción:** cabeceras HTTP del dominio público y Lighthouse 12 sobre el login. Fueron solo lecturas.
5. **Fuera de alcance:**
   - el rol `SERVICIO`, porque la cuenta local está vacía;
   - lectores de pantalla reales (NVDA, Orca, VoiceOver); en la fase 4 se recomienda una prueba corta;
   - navegadores distintos de Chrome.

**Severidad:**
- **Crítica:** rompe una función o muestra datos falsos.
- **Alta:** incumple WCAG A/AA o bloquea una tarea.
- **Media:** degrada la experiencia o incumple AA de forma parcial.
- **Baja:** pulido o deuda técnica.

---

## 3. Hallazgos

### 3.1 Defectos funcionales

| ID | Sev. | Hallazgo | Evidencia | Recomendación |
|---|---|---|---|---|
| F-01 | **Crítica** | Falta la `}` de `.toast-cerrar:hover:not(:disabled)`. Con el anidamiento de CSS, las 16 reglas siguientes quedan como hijas de ese selector y nunca se aplican: `.dialogo-ancho`, `.ficha-seccion`, `.ficha-seccion h3`, `.reivindicaciones`, `tr:has(.enlace-conflicto)`, `tr.fila-clic`, `small.suave`, `.paginacion` (2.ª definición), el `@media (max-width: 720px)`, `.insignia.gris`, `.nota-version` y `button.th-orden`. | `estilos.css:584-586`. En el navegador la última regla de primer nivel es `.toast-cerrar:hover…` con 16 reglas anidadas (`herramientas/informe-2026-12-02.json`). Capturas `11-conflictos-320px.jpg` y `08-ficha.jpg`. | Cerrar la llave. Agregar Stylelint al CI (`no-invalid-position-at-import-rule`, `block-no-empty`, sintaxis), que lo habría detectado. |
| F-02 | **Crítica** | `fmtFechaHora` hace `new Date("02/12/2026 17:56:41")`, que se interpreta como 12 de febrero. Con días mayores que 12 da `Invalid Date` y muestra el texto crudo. Así, una misma tabla mezcla fechas falsas y fechas sin formatear. | `app.js:214-220`. Lo usan `pintarAlertas` (`:528`), HU-04 `fechaUltimaRevision` (`:693`) y la ficha (`:1352`, `:1360`). Captura `06-estado.jpg` («12/02/26, 5:56 p. m.» para el 2 de diciembre). | Mostrar el texto que ya formatea el backend (`dd/MM/yyyy HH:mm:ss`, igual que HU-05 y HU-07), o parsearlo explícitamente. Centralizar el formato en una sola función con pruebas. |
| F-03 | Alta | Las horas salen en UTC sin indicarlo: «20:15» cuando en Colombia son las 15:15. Afecta a todas las vistas con fecha y hora. | API local `GET /estado/form-001` → `02/12/2026 20:15:44` a las 15:15 (hora de Colombia). Los contenedores corren en UTC. | En el backend, fijar `TZ=America/Bogota` (o `spring.jackson.time-zone`) o enviar ISO-8601 con zona y formatear en el cliente. Rotular «hora de Colombia». Es una decisión de equipo: registrarla en `discrepancias.md`. |
| F-04 | Media | `describirError` usa mensajes propios de HU-10 como texto por defecto **para cualquier pantalla**: un 400 sin `detail` muestra «El rango de fechas no es válido…» y un 500 sin `detail`, «No fue posible guardar la configuración de criterios de búsqueda». | `app.js:238` y `app.js:245`. | Usar mensajes genéricos por código («La solicitud no es válida», «Ocurrió un error inesperado. Intente nuevamente») y dejar que cada vista pase su propio mensaje. |
| F-05 | Media | HU-06 marca el campo con `toggleAttribute("aria-invalid", …)`, que deja `aria-invalid=""` (valor inválido) y nunca `"false"`. | `app.js:950`. axe lo marca como incompleto (`aria-valid-attr-value`). | `setAttribute("aria-invalid", String(Boolean(error)))`. |
| F-06 | Media | La pantalla de configuración arranca vacía y no muestra los valores vigentes. Al guardar criterios hay que volver a escribirlos todos, con riesgo de borrar alguno sin querer. | D-21. HU-11 todavía no existe. | Hacer HU-11 y cargar ambos formularios al abrir la vista (ver fase 2). |
| F-07 | Baja | `/favicon.ico` responde 401: aparece como error en la consola de cada página y Lighthouse resta en «Buenas prácticas». | `curl` → 401. Consola del recorrido: 5 errores. | Agregar un favicon (SVG en `static/`) y su ruta a `RUTAS_PUBLICAS` de `SecurityConfig`. |
| F-08 | Baja | `ESTADOS_PATENTE` (HU-02) y `VIGENCIA_PATENTE` (HU-08) usan catálogos distintos para el mismo dato (`SOLICITADA` y `EN_TRAMITE`), y HU-02 muestra el enum crudo («CONCEDIDA»). | `app.js:50` y `app.js:1310`. Captura `04-busqueda-resultado.jpg`. | Un solo catálogo `{valor: [texto, clase]}` para el estado de la patente. |

### 3.2 Accesibilidad (WCAG 2.2 AA)

| ID | Sev. | Criterio | Hallazgo | Evidencia | Recomendación |
|---|---|---|---|---|---|
| A-01 | **Crítica** | 1.4.10 Reflow (AA) | A 320 px el menú lateral sigue ocupando 240 px, al contenido le quedan 80 px y los textos se cortan. Es consecuencia de F-01. | `responsive` en el informe: `columnasApp: "240px 80px"`. Captura `11-conflictos-320px.jpg`. | Corregir F-01 y volver a probar 320 px y 400 % de zoom. |
| A-02 | Alta | 1.4.3 Contraste mínimo | En modo oscuro, el texto blanco sobre `--primario #5b8cff` da 3,16:1. El `small` del aviso de login (opacidad 0,8) da 4,32:1. | axe `color-contrast`: 7 elementos en `oscuro-*` y `login-error`. | En modo oscuro, usar texto oscuro (`#0b1220`) sobre el primario o bajar el primario a `#3b6fe0`. Quitar `opacity` de `.aviso small` y usar `--suave`. |
| A-03 | Alta | 3.3.1 Identificación de errores, 1.3.1 y 4.1.2 | Los mensajes de error de campo (`*-error-campo`) no están vinculados con `aria-describedby`: el lector de pantalla anuncia «inválido» pero no el motivo. Aparecen centrados bajo un formulario alineado a la izquierda. | `errorCampo.describedby: null` en HU-02. Ocurre igual en HU-04, HU-05, HU-07 y HU-10. El único que lo hace bien es el modal de descarte (`index.html:333`). | Un patrón común: `aria-describedby` hacia el error, `aria-invalid="true"`, error alineado bajo su campo, foco al primer campo inválido. |
| A-04 | Alta | 2.2.1 Tiempo ajustable y 3.3.1 | HU-06 y HU-10 muestran los errores de validación **solo** en un toast que se cierra a los 4,5 s, sin pausa al pasar el mouse o al enfocarlo. El toast lleva `role="alert"` dentro de un contenedor `aria-live="polite"`, así que se anuncia dos veces. | `app.js:170-188`, `:952`, `:1129`. Comprobación `toastFrecuencia`: `errorJuntoAlCampo: false`. | Errores siempre junto al campo (A-03); el toast queda solo para confirmar. Los toasts de error no se cierran solos. Pausar el temporizador al pasar el mouse o al enfocar. Usar una sola región viva. |
| A-05 | Alta | 4.1.3 Mensajes de estado | Los resultados («3 conflicto(s)», «Sin conflictos», tablas) se pintan en contenedores sin región viva. El lector de pantalla anuncia «Buscando…» y después nada. | `*-resultado` sin `aria-live`. Solo `*-estado` lo tiene, y se vacía al terminar. | Dejar en `*-estado` un resumen breve («Se encontraron 3 conflictos», «Fórmula sin alertas activas») en lugar de vaciarlo. |
| A-06 | Media | 2.5.8 Tamaño del objetivo (AA) | El botón × de los chips mide 15×15 px y el × del toast, 20×19 px. | `objetivosChicos` en el informe. | Mínimo 24×24 px (`min-width`/`min-height` y padding). |
| A-07 | Media | 2.4.2 Página titulada | El `<title>` siempre es «Patent Sweep», sin importar la vista ni si hay un modal abierto. | `estructura.titulo`. | `document.title = "<Vista> · Patent Sweep"` en `irA` y al abrir la ficha. |
| A-08 | Media | 2.2.1 Tiempo ajustable | La sesión vence (60 min) y se cierra sin aviso; lo que se estaba escribiendo se pierde (`limpiarResultados` y `reset`). | `app.js:92-99`. | Avisar 2 minutos antes, con un diálogo accesible que ofrezca volver a iniciar sesión, y conservar el contenido de los formularios. Un endpoint de renovación del token queda como opción en el backend. |
| A-09 | Media | 1.3.1 y buena práctica | La app no tiene `<h1>`: cada vista empieza en `<h2>`. El botón activo del menú no lleva `aria-current="page"`. | axe `page-has-heading-one` en 10 estados. `navActivoAriaCurrent: [null]`. | `<h1>` oculto visualmente o visible con el nombre de la vista. `aria-current="page"` en el botón activo. |
| A-10 | Media | 2.4.3 Orden del foco y 2.4.11 Foco no oculto | Después de buscar, el foco se queda en el campo y los resultados aparecen sin que el foco ni el lector se enteren. Al ordenar la tabla, la tabla se vuelve a pintar y el foco se pierde en `<body>`. | `focoTrasBuscar: busqueda-formula`. `focoTrasCargar: BODY` en HU-07. | Al ordenar, devolver el foco al encabezado pulsado. Al terminar una consulta, anunciarlo con A-05; no hace falta mover el foco. |
| A-11 | Media | 1.3.1 Información y relaciones | Las tablas no tienen `<caption>`. Los botones de orden dicen «Conflicto ↕» y la flecha se lee como símbolo. | `caption: false`. `cabecera()` en `app.js:783`. | `<caption>` (puede ser visualmente oculto). Flecha con `aria-hidden` y `aria-label="Ordenar por Conflicto"`; `aria-sort` ya está bien. |
| A-12 | Baja | 2.4.1 Evitar bloques | No hay enlace «Saltar al contenido». Las regiones `main` y `nav` cubren el criterio de forma parcial. | `saltoAlContenido: false`. | Enlace oculto que aparezca al recibir el foco y lleve a `<main>`. |
| A-13 | Baja | 3.3.2 Etiquetas o instrucciones | Los campos obligatorios no se marcan como tales (ni visualmente ni con `required`/`aria-required` en HU-06 y HU-10). El formato `form-NNN` solo aparece en el placeholder. | `index.html:100-107` y `:207`. | Texto de ayuda visible («Formato: form-001») vinculado con `aria-describedby`, y marca de campo obligatorio. |
| A-14 | Baja | 2.3.3 Animación por interacción (AAA, recomendado) | Con `prefers-reduced-motion` el spinner solo se hace más lento (3 s). | `movimientoReducido: "3s"`. | Con movimiento reducido, reemplazar el spinner por un texto o un pulso de opacidad. |

**Lo que funciona bien:**
- `lang="es"` y etiquetas visibles en todos los campos;
- foco visible en todos los controles (salvo `<body>`);
- los modales `<dialog>` atrapan el foco, se cierran con Escape y devuelven el foco al enlace de origen;
- regiones `nav`, `aside`, `header` y `main`;
- migas con `aria-current`;
- las insignias combinan texto y color, sin depender solo del color (1.4.1);
- sin desborde horizontal en ningún ancho;
- el descarte, que es irreversible, pide confirmación con un motivo;
- el modo oscuro respeta la preferencia del sistema.

### 3.3 Heurísticas de Nielsen

Severidad de 0 a 4, según la escala de Nielsen.

| # | Heurística | Sev. | Hallazgos |
|---|---|---|---|
| H1 | Visibilidad del estado del sistema | 3 | La configuración no muestra los valores vigentes (F-06). No se ve cuándo vence la sesión (A-08). Al cambiar de vista desaparecen los resultados anteriores sin aviso. Bien: spinner y botón deshabilitado mientras se consulta. |
| H2 | Coincidencia con el mundo real | 3 | Rótulos técnicos en camelCase: HU-02 (`conflictoId`, `tituloPatente`, `tipoProducto`, `estadoPatente`, `fechaConcesion`), HU-04 (`formulaId`, `estado`, `fechaUltimaRevision`, `mensaje`) y HU-10 (`clasificaciones`, `rangoFechaRelativo`, `fechaVigencia`). Enums crudos: «CONCEDIDA», «ANOS» en lugar de «Años», «DIAS» en lugar de «Días». El menú dice «Historial de Patentes» y la vista, «Historial de auditoría de patentes». |
| H3 | Control y libertad del usuario | 2 | Las vistas no tienen URL propia: recargar o usar «Atrás» devuelve a la vista inicial (solo la ficha usa `#conflicto/{id}`). «Limpiar» en criterios borra todo sin confirmar. Bien: Cancelar y Escape en los modales, y «Volver a Conflictos» en el 404. |
| H4 | Consistencia y estándares | 3 | Dos sistemas de toast (HU-09 abajo a la derecha, HU-06/HU-10 arriba a la derecha). La validación se muestra distinto en cada vista (debajo del campo, solo toast o ambos). Tres formatos de fecha (`dd/MM/yyyy HH:mm:ss`, `d/M/yy h:mm a. m.` y crudo). Mayúsculas en botones sin criterio fijo («Buscar Coincidencias» y «Aplicar filtros»). Migas repetidas en Configuración (barra superior y `migas-seccion`). Paginación con textos y etiquetas distintas en HU-05 y HU-07. |
| H5 | Prevención de errores | 1 | Validación en el cliente con los mensajes del PB, `maxlength`, recorte de espacios y confirmación del descarte. Mejorable: `FORM-001` se rechaza en vez de pasarse a minúsculas; los campos `number` aceptan «e» y «-». |
| H6 | Reconocer antes que recordar | 2 | Hay que recordar y escribir el código `form-NNN`: no hay lista ni autocompletado de fórmulas, ni historial de búsquedas recientes. Los filtros de HU-07 sí se mantienen al paginar. |
| H7 | Flexibilidad y eficiencia | 1 | Enter envía todos los formularios y HU-07 permite ordenar. Faltan: ordenar las demás tablas, enlazar de una tabla a la vista de estado o historial de la fórmula, y exportar. |
| H8 | Estética y diseño minimalista | 1 | Diseño limpio y sobrio. Ruido: la fila «mensaje: Estado de la fórmula consultado correctamente» en HU-04 y «(última revisión)» repetido en cada fila de HU-07. |
| H9 | Ayudar a reconocer y recuperarse de errores | 2 | Bien: mensajes del PB y «Referencia: traceId». Mal: los mensajes por defecto equivocados (F-04) y los errores que se esfuman (A-04). La referencia es un hash de 32 caracteres sin explicación («Cite esta referencia a soporte»). |
| H10 | Ayuda y documentación | 2 | No hay ayudas contextuales: no se explica qué significan «Libre», «Pendiente de revisión» o «No procesado», ni qué es una clasificación IPC/CPC. Las descripciones de Configuración son lo único parecido. |

### 3.4 Seguridad del frontend

| ID | Sev. | Hallazgo | Recomendación |
|---|---|---|---|
| S-01 | Alta | Producción no envía `Content-Security-Policy`. Las demás cabeceras están bien (HSTS, `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy` y `Permissions-Policy`). El JWT vive en `sessionStorage`, así que un XSS podría robarlo; una CSP estricta es la defensa principal. | En el `Caddyfile`: `default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'`. Es viable porque el HTML no tiene `style=` ni `<script>` en línea (verificado). Probar primero con `Content-Security-Policy-Report-Only`. |
| S-02 | Media | `window.PatentSweep` deja `abrirFicha` y `abrirDescarte` expuestos globalmente «para probar desde la consola». | Quitarlo o exponerlo solo en `localhost`. |
| S-03 | Baja | El bloqueo por rol del menú es solo visual. Es correcto, porque el backend autoriza cada endpoint. | Mantenerlo; documentar que no es un control de seguridad. |

Bien: la GUI no usa `innerHTML`, `insertAdjacentHTML` ni `outerHTML` (0 apariciones): todo se construye con `textContent`. No guarda la contraseña. Ante un 401 cierra la sesión.

### 3.5 Rendimiento

En el login, Lighthouse dio FCP y LCP de 1,0 s, TBT de 0 ms y CLS de 0. Los recursos son livianos: 48 KB de JS y 12 KB de CSS, comprimidos con gzip.

| ID | Sev. | Hallazgo | Recomendación |
|---|---|---|---|
| P-01 | Baja | Los recursos estáticos se sirven con `Cache-Control: no-store`, así que se descargan completos en cada visita. | `no-cache` con `ETag` (se revalida y no se descargan de nuevo si no cambiaron), o nombres versionados con caché larga. |
| P-02 | Baja | Falta `<meta name="description">` (SEO 90). | Agregarla. Como es una herramienta interna, también `noindex`. |

### 3.6 Mantenibilidad

| ID | Sev. | Hallazgo | Recomendación |
|---|---|---|---|
| M-01 | Alta | El CI no prueba la GUI: no hay lint de CSS ni de JS, ni pruebas de extremo a extremo. Por eso F-01 y F-02 llegaron a producción (`AGENTS.md` ya lo advierte). | ESLint, Prettier y Stylelint en el CI. Playwright con `@axe-core/playwright` contra `docker compose`, reutilizando el recorrido de `herramientas/auditar.mjs`. |
| M-02 | Media | `app.js` es un IIFE de 1452 líneas con secciones por HU y lógica repetida: cinco manejadores casi iguales (validar, cargando, llamar, pintar, error), dos funciones de toast (`mostrarToastHu10` y `mostrarToast`) y dos validadores de `formulaId`. | Módulos ES nativos sin paso de build (`api.js`, `ui.js`, `formato.js`, `vistas/*.js`) y una función `consultar({ form, validar, llamar, pintar })`. |
| M-03 | Baja | Estilo mezclado por fusiones: sangría de 2 y 4 espacios en `app.js`; `.paginacion` definida dos veces (`estilos.css:441` y `:623`); `select:focus-visible` repetido (`:100` y `:102`); secciones CSS nombradas por HU en vez de por componente. | Prettier y reorganización del CSS por componentes, con los tokens arriba. |
| M-04 | Baja | Comentarios desactualizados: `app.js:874` dice «HU-08 (detalle) aún no existe». `etiquetaFormulaConsultada` adivina cuatro nombres de campo. | Limpiar. |

---

## 4. Plan de mejoramiento

Cuatro fases ordenadas por riesgo y valor. El esfuerzo es aproximado para una persona: **S** ≤ medio día, **M** 1–2 días, **L** 3–5 días.

### Fase 0 — Correcciones urgentes (antes de la próxima demo)

| # | Tarea | Hallazgos | Esf. | Criterio de aceptación |
|---|---|---|---|---|
| 0.1 | Cerrar la llave de `estilos.css:584` | F-01, A-01 | S | El navegador muestra las 16 reglas en el primer nivel. A 320 px el menú pasa arriba y no hay desborde. La ficha mide 768 px. |
| 0.2 | Arreglar `fmtFechaHora`: usar el texto del backend o parsear `dd/MM/yyyy HH:mm:ss` | F-02 | S | El 2 de diciembre se ve como `02/12/2026 …` en HU-04, alertas y ficha. Prueba con días 1–12 y 13–31. |
| 0.3 | Mensajes de error genéricos en `describirError` | F-04 | S | Un 500 sin `detail` en HU-02 no menciona «criterios de búsqueda». |
| 0.4 | `aria-invalid` correcto en HU-06 | F-05 | S | axe sin incompletos `aria-valid-attr-value`. |
| 0.5 | Contraste del primario en modo oscuro y de `.aviso small` | A-02 | S | axe `color-contrast` en 0 en los 14 estados. |
| 0.6 | Favicon público | F-07 | S | `/favicon.ico` o un SVG responde 200 y la consola queda sin errores. |

### Fase 1 — Accesibilidad AA (Sprint 3)

| # | Tarea | Hallazgos | Esf. | Criterio de aceptación |
|---|---|---|---|---|
| 1.1 | Patrón común de validación: error inline con `aria-describedby`, foco al primer campo inválido y ayuda de formato visible | A-03, A-13, H4 | M | Las 7 pantallas con formulario usan el mismo componente. Un lector de pantalla anuncia el motivo del error. |
| 1.2 | Un solo sistema de toasts: el de error no se cierra solo; pausa al pasar el mouse o al enfocar; × de 24 px; una sola región viva | A-04, A-06, H4 | M | Se elimina `#toast`. Los errores de HU-06 y HU-10 aparecen junto al campo. |
| 1.3 | Resúmenes de resultado en `*-estado` y foco devuelto al ordenar | A-05, A-10 | S | Tras cada consulta queda un texto en la región viva. Al ordenar, el foco queda en el encabezado. |
| 1.4 | Estructura: `<h1>`, `aria-current` en el menú, título por vista, enlace para saltar al contenido y `<caption>` en las tablas | A-07, A-09, A-11, A-12 | S | axe en 0 violaciones (incluidas las de buenas prácticas). |
| 1.5 | Aviso de sesión por vencer y conservación de los formularios | A-08 | M | 2 minutos antes aparece un diálogo; al volver a entrar se recupera lo escrito. |
| 1.6 | Chips y × de 24×24 px; spinner alternativo con movimiento reducido | A-06, A-14 | S | `objetivosChicos` vacío. |

### Fase 2 — Experiencia de uso (Sprint 3–4)

| # | Tarea | Hallazgos | Esf. | Criterio de aceptación |
|---|---|---|---|---|
| 2.1 | HU-11 y carga de los valores vigentes en Configuración | F-06, H1 | M | Al abrir la vista se ven la frecuencia y los criterios actuales, con la fecha de vigencia. |
| 2.2 | Rótulos en español y catálogos únicos de estados y unidades («Años», «Días», «Concedida») | H2, F-08 | S | No queda ningún camelCase ni enum crudo en pantalla. |
| 2.3 | Formato de fecha único y zona horaria acordada | F-03, H4 | S | Todas las fechas se ven `dd/MM/yyyy HH:mm` en hora de Colombia. Decisión registrada en `discrepancias.md`. |
| 2.4 | URL por vista (`#/conflictos`, `#/estado/form-001`), que funcione con recargar, Atrás y enlaces compartidos | H3 | M | Recargar conserva la vista y la consulta. |
| 2.5 | Normalizar `FORM-001` → `form-001`; confirmar «Limpiar»; textos de ayuda de los estados (Libre, Pendiente…) | H5, H3, H10 | S | — |
| 2.6 | Coherencia visual: mayúsculas de los botones, una sola miga, paginación igual en HU-05 y HU-07, quitar el ruido de «mensaje» | H4, H8 | S | Guía corta de estilo en `docs/`. |
| 2.7 | Enlaces cruzados: desde una fila de conflicto, ir al estado o al historial de la fórmula | H6, H7 | S | — |

### Fase 3 — Seguridad, calidad y prevención (Sprint 4)

| # | Tarea | Hallazgos | Esf. | Criterio de aceptación |
|---|---|---|---|---|
| 3.1 | CSP en Caddy (primero en modo *Report-Only*) y quitar `window.PatentSweep` | S-01, S-02 | S | Cabecera presente en producción y consola sin violaciones. |
| 3.2 | ESLint, Prettier y Stylelint en el CI | M-01, M-03 | S | El CI falla ante una llave sin cerrar o una sangría mezclada. |
| 3.3 | Playwright con axe en el CI contra `docker compose` (los 14 estados de esta auditoría, en modo claro y oscuro, a 320 y 1366 px) | M-01 | M | Job `gui` en verde y obligatorio para fusionar. |
| 3.4 | Modularizar `app.js` (módulos ES) y unificar los manejadores | M-02, M-04 | L | Ningún archivo supera las 400 líneas y las pruebas de 3.3 siguen en verde. |
| 3.5 | Caché `no-cache` con `ETag` y `meta description`/`noindex` | P-01, P-02 | S | Lighthouse ≥ 95 en todas las categorías. |

### Fase 4 — Validación con personas

- Prueba corta con NVDA (Windows) u Orca (Linux) en las tres tareas principales: buscar conflictos, descartar uno y cambiar la frecuencia.
- Prueba de usabilidad con 3–5 compañeros que no hayan hecho la GUI: tareas con tiempo medido y la escala SUS.
- Repetir esta auditoría con `herramientas/auditar.mjs` y comparar contra `informe-2026-12-02.json`.

### Indicadores de salida

| Indicador | Hoy | Meta |
|---|---|---|
| Violaciones de axe (WCAG 2.2 AA + buenas prácticas) en 14 estados | 2 reglas, 17 nodos | 0 |
| Criterios WCAG A/AA que no se cumplen | 6 (más 8 parciales) | 0 |
| Ancho útil del contenido a 320 px | 80 px | ≥ 288 px, sin desborde |
| Fechas correctas en HU-04 y HU-08 | 0 % (formato o valor) | 100 % |
| Lighthouse (login) | 100 / 100 / 96 / 90 | ≥ 95 en todas |
| Pruebas automáticas de la GUI en el CI | 0 | Job `gui` obligatorio |

---

## Anexo A — Matriz WCAG 2.2 (A y AA)

✅ se cumple · ⚠️ parcial · ❌ no se cumple · — no aplica

| Criterio | Nivel | Estado | Nota |
|---|---|---|---|
| 1.1.1 Contenido no textual | A | ✅ | El spinner lleva `aria-hidden`; no hay imágenes. |
| 1.3.1 Información y relaciones | A | ⚠️ | Errores no vinculados (A-03), tablas sin `caption` (A-11), sin `h1` (A-09). |
| 1.3.2 Secuencia significativa | A | ✅ | — |
| 1.3.4 Orientación | AA | ✅ | — |
| 1.3.5 Identificar el propósito de la entrada | AA | ✅ | `autocomplete` en el login. |
| 1.4.1 Uso del color | A | ✅ | Las insignias tienen texto. |
| 1.4.3 Contraste mínimo | AA | ❌ | Modo oscuro y aviso de login (A-02). |
| 1.4.4 Cambio de tamaño del texto | AA | ⚠️ | A 200 % el ancho útil cae por F-01. |
| 1.4.10 Reflow | AA | ❌ | 80 px a 320 px (A-01). |
| 1.4.11 Contraste de elementos no textuales | AA | ⚠️ | Borde de campos `#d5dbe1` sobre blanco ≈ 1,4:1; el foco sí cumple. Reforzar el borde a `#8a96a3`. |
| 1.4.12 Espaciado del texto | AA | ✅ | Sin alturas fijas en los textos. |
| 1.4.13 Contenido al pasar el mouse o al enfocar | AA | ✅ | No hay tooltips propios. |
| 2.1.1 Teclado | A | ✅ | Todo se alcanza con Tab; las filas tienen enlace. |
| 2.1.2 Sin trampas para el foco | A | ✅ | Los modales se cierran con Escape. |
| 2.2.1 Tiempo ajustable | A | ❌ | Toasts de error de 4,5 s y sesión sin aviso (A-04, A-08). |
| 2.2.2 Pausar, detener, ocultar | A | ✅ | — |
| 2.3.1 Tres destellos | A | ✅ | — |
| 2.4.1 Evitar bloques | A | ⚠️ | Hay regiones, pero no enlace para saltar (A-12). |
| 2.4.2 Página titulada | A | ❌ | El título no cambia (A-07). |
| 2.4.3 Orden del foco | A | ⚠️ | El foco se pierde al ordenar (A-10). |
| 2.4.4 Propósito de los enlaces | A | ✅ | — |
| 2.4.6 Encabezados y etiquetas | AA | ⚠️ | Rótulos en camelCase (H2). |
| 2.4.7 Foco visible | AA | ✅ | Contorno de 2 px. |
| 2.4.11 Foco no oculto (mínimo) | AA | ✅ | — |
| 2.5.3 Etiqueta en el nombre | A | ✅ | — |
| 2.5.8 Tamaño del objetivo (mínimo) | AA | ❌ | 15×15 y 20×19 px (A-06). |
| 3.1.1 Idioma de la página | A | ✅ | `lang="es"`. |
| 3.2.1 Al recibir el foco | A | ✅ | — |
| 3.2.2 Al recibir entradas | A | ✅ | — |
| 3.3.1 Identificación de errores | A | ❌ | Errores solo en toast y sin vínculo (A-03, A-04). |
| 3.3.2 Etiquetas o instrucciones | A | ✅ | Hay etiquetas; mejorar la ayuda de formato (A-13). |
| 3.3.7 Entrada redundante | A | ⚠️ | No se incumple de forma estricta: los criterios se vuelven a escribir en otra sesión, no dentro del mismo proceso. Se resuelve igual con F-06. |
| 3.3.8 Autenticación accesible (mínimo) | AA | ✅ | Admite el gestor de contraseñas y pegar. |
| 4.1.2 Nombre, función y valor | A | ✅ | `aria-invalid=""` (F-05) es menor. |
| 4.1.3 Mensajes de estado | AA | ⚠️ | Resultados no anunciados (A-05). |

## Anexo B — Evidencias

| Archivo | Muestra |
|---|---|
| `capturas/11-conflictos-320px.jpg`, `capturas/11-conflictos-375px.jpg` | Menú lateral fijo y contenido aplastado (F-01, A-01). |
| `capturas/11-conflictos-1024px.jpg` | La misma vista en escritorio. |
| `capturas/08-ficha.jpg` | Ficha de 512 px y botones de orden azules detrás (F-01). |
| `capturas/06-estado.jpg` | «12/02/26, 5:56 p. m.» para el 2 de diciembre (F-02) y rótulos en camelCase (H2). |
| `capturas/04-busqueda-resultado.jpg` | Encabezados técnicos y enum crudo (H2, F-08). |
| `capturas/13-oscuro-conflictos.jpg`, `capturas/14-oscuro-configuracion.jpg` | Contraste del botón primario en modo oscuro (A-02). |
| `capturas/09-descarte.jpg` | Modal de descarte, con su error bien vinculado (buen ejemplo para el patrón común). |
| `capturas/10-configuracion.jpg` | Error de HU-06 solo en toast (A-04). |
| `capturas/01-login.jpg` | Login. |
| `herramientas/informe-2026-12-02.json` | Salida cruda: axe por estado, recorrido de teclado, responsive, CSS aplicado y objetivos chicos. |

## Anexo C — Cómo repetir la auditoría

```bash
# 1. Stack local con la versión a auditar
cd patent-sweep && docker compose up -d --build --wait

# 2. Herramientas en una carpeta aparte (no en el repo)
mkdir -p /tmp/auditoria && cd /tmp/auditoria && npm init -y && npm i axe-core@4 lighthouse@12

# 3. Recorrido (lee ADMIN_USUARIO/ADMIN_CLAVE del .env sin imprimirlos)
node <repo>/docs/auditoria-frontend/herramientas/auditar.mjs <repo>/patent-sweep/.env ./salida ./node_modules/axe-core/axe.min.js
```

Requiere Google Chrome y Node 22 o superior. Escribe `salida/informe.json` y `salida/capturas/*.png`.
