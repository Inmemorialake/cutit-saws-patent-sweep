(() => {
  "use strict";

  /* ==========================================================================
     Configuración y catálogos
     ========================================================================== */
  const API = "/api/v1";
  const CLAVE_SESION = "ps.sesion";
  const FORMATO_FORMULA = /^form-\d{3}$/;
  const AVISO_SESION_MS = 2 * 60 * 1000; // aviso dos minutos antes de que venza la sesión (WCAG 2.2.1)
  const TAMANO_PAGINA_BACKEND = 20;
  const TAMANO_BUSQUEDA_UI = 4;
  const TAMANO_ALERTAS_UI = 3;
  const TAMANO_HISTORIAL_UI = 7;
  const TAMANO_CONFLICTOS_UI = 4;
  /* Filas por página de Gestión de Conflictos: se ajustan a la altura de la pantalla para que la página no se desplace.
     Tienen que dividir en partes iguales la página del backend (20); si no, una página de la GUI cruzaría dos. */
  const FILAS_CONFLICTOS_POSIBLES = [2, 4, 5, 10];

  const MSG_FORMATO = "El código de la fórmula es obligatorio y debe tener el formato form-NNN";
  const MSG_FORMATO_HISTORIAL = "El identificador de la fórmula no es válido";
  const MSG_FILTRO_FORMULA = "El identificador de la fórmula no es válido";

  // HU-10
  const MSG_CLASIFICACIONES_VACIAS = "Debe especificarse al menos una clasificación de patente";
  const MSG_MAX_CLASIFICACIONES = "No se pueden especificar más de 20 clasificaciones";
  const MSG_LONGITUD_O_REPETIDOS =
    "Las clasificaciones deben tener máximo 15 caracteres y no pueden repetirse";
  const MSG_RANGO_INVALIDO = "El rango de fechas no es válido. Indique cantidad y unidad (MESES o ANOS)";
  const MSG_ERROR_CRITERIOS = "No fue posible guardar la configuración de criterios de búsqueda";
  const MSG_ERROR_CARGA_CRITERIOS = "No fue posible obtener el estado de los criterios de búsqueda";
  const MSG_CRITERIOS_OK = "Configuración de criterios de búsqueda actualizada correctamente";
  const CLASIFICACIONES_PREDETERMINADAS = [
    { codigo: "B27B 17/00", tipo: "IPC", descripcion: "Sierras de cadena y equipos relacionados" },
    { codigo: "B24D 3/00", tipo: "IPC", descripcion: "Cuerpos abrasivos: características físicas y constituyentes" },
    { codigo: "B23D 61/00", tipo: "IPC", descripcion: "Herramientas para máquinas o dispositivos de aserrado" },
    { codigo: "C22C 38/00", tipo: "IPC", descripcion: "Aleaciones ferrosas, p. ej. aceros aleados" },
    { codigo: "C22C 19/07", tipo: "CPC", descripcion: "Aleaciones basadas en cobalto" },
    { codigo: "B22F 3/00", tipo: "IPC", descripcion: "Fabricación de piezas a partir de polvo metálico" },
  ];

  // HU-06
  const MSG_FRECUENCIA_OBLIGATORIA = "La frecuencia es obligatoria";
  const MSG_FRECUENCIA_NO_ENTERA = "La frecuencia debe ser un número entero positivo";
  const MSG_UNIDAD_OBLIGATORIA = "La unidad de tiempo es obligatoria";
  const MSG_FRECUENCIA_FUERA_DE_RANGO = "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días";
  const MSG_ERROR_FRECUENCIA = "No fue posible guardar la configuración de frecuencia";
  const MSG_FRECUENCIA_OK = "Frecuencia de barrido actualizada correctamente";
  const MAXIMO_POR_UNIDAD = { HORAS: 720, DIAS: 30, SEMANAS: 4 };

  // HU-09
  const MOTIVO_MINIMO = 10;
  const MOTIVO_MAXIMO = 500;
  const MSG_MOTIVO_MINIMO = "El motivo de descarte es obligatorio y debe tener al menos 10 caracteres";
  const MSG_MOTIVO_MAXIMO = "El motivo de descarte no puede superar los 500 caracteres";

  /* Catálogos [texto visible, clase de insignia]: un solo lugar para cada dato. */
  const ORIGENES_HISTORIAL = {
    BARRIDO_AUTOMATICO: "Barrido automático",
    BUSQUEDA_MANUAL: "Búsqueda manual",
    EVALUACION_AUTOMATICA: "Evaluación automática",
  };
  const RESULTADOS_HISTORIAL = {
    CON_CONFLICTO: ["Con conflicto", "error"],
    SIN_CONFLICTO: ["Sin conflicto", "ok"],
    FALLO_TECNICO: ["Fallo técnico", "alerta"],
  };
  const ESTADOS_FORMULA = {
    LIBRE: ["Libre", "ok"],
    CONFLICTO_DETECTADO: ["Conflicto detectado", "error"],
    PENDIENTE_REVISION: ["Pendiente de revisión", "alerta"],
    NO_PROCESADO: ["No procesado", "neutro"],
  };
  const ESTADOS_PATENTE = {
    CONCEDIDA: ["Concedida", "ok"],
    SOLICITADA: ["Solicitada", "alerta"],
    EN_TRAMITE: ["En trámite", "alerta"],
    EXPIRADA: ["Expirada", "neutro"],
  };
  const ESTADOS_CONFLICTO = {
    DETECTADO: ["Detectado", "error"],
    DESCARTADO: ["Descartado", "neutro"],
  };
  const UNIDADES_FRECUENCIA = { HORAS: ["hora", "horas"], DIAS: ["día", "días"], SEMANAS: ["semana", "semanas"] };
  const UNIDADES_RANGO = { MESES: ["mes", "meses"], ANOS: ["año", "años"] };

  /* Vistas de la aplicación: el título y los roles salen del menú lateral (los rótulos son los del PB). */
  const VISTAS = ["busqueda", "historial", "estado", "conflictos", "configuracion"];
  const RUTA_VISTA = /^#\/([a-z]+)$/;
  const RUTA_FICHA = /^#conflicto\/(\d{6})$/;

  const $ = (id) => document.getElementById(id);

  /* ==========================================================================
     Utilidades de DOM, formato y avisos
     ========================================================================== */
  function el(etiqueta, props = {}, ...hijos) {
    const n = document.createElement(etiqueta);
    for (const [k, v] of Object.entries(props)) {
      if (k === "class") n.className = v;
      else if (v !== null && v !== undefined && v !== false) n.setAttribute(k, v === true ? "" : v);
    }
    for (const h of hijos) {
      if (h === null || h === undefined || h === "") continue;
      n.append(h instanceof Node ? h : document.createTextNode(h));
    }
    return n;
  }

  const plural = (n, [uno, varios]) => `${n} ${n === 1 ? uno : varios}`;

  /*
   * Fechas (ADR-013): el backend ya las envía en hora de Colombia como «dd/MM/yyyy» o «dd/MM/yyyy HH:mm:ss».
   * Se reformatean como texto, sin pasar por Date, que las leería como mes/día o les aplicaría otra zona.
   */
  const RE_FECHA_LOCAL = /^(\d{2})\/(\d{2})\/(\d{4})(?:[ T](\d{2}):(\d{2})(?::\d{2})?)?$/;
  const RE_FECHA_ISO = /^(\d{4})-(\d{2})-(\d{2})(?:[ T](\d{2}):(\d{2}))?/;

  function partesFecha(v) {
    const texto = String(v).trim();
    let m = RE_FECHA_LOCAL.exec(texto);
    if (m) return { d: m[1], mes: m[2], a: m[3], h: m[4], min: m[5] };
    m = RE_FECHA_ISO.exec(texto);
    if (m) return { d: m[3], mes: m[2], a: m[1], h: m[4], min: m[5] };
    return null;
  }
  function fmtFecha(v) {
    if (!v) return "—";
    const p = partesFecha(v);
    return p ? `${p.d}/${p.mes}/${p.a}` : String(v);
  }
  function fmtFechaHora(v) {
    if (!v) return "—";
    const p = partesFecha(v);
    if (!p) return String(v);
    return p.h ? `${p.d}/${p.mes}/${p.a} ${p.h}:${p.min}` : `${p.d}/${p.mes}/${p.a}`;
  }

  function insignia(catalogo, valor) {
    const [texto, clase] = catalogo[valor] || [valor || "—", "neutro"];
    return el("span", { class: "insignia " + clase }, texto);
  }

  function mostrarAviso(contenedor, tipo, titulo, detalle, traceId) {
    contenedor.className = "aviso " + tipo;
    contenedor.replaceChildren(el("strong", {}, titulo));
    if (detalle) contenedor.append(detalle);
    if (traceId) contenedor.append(el("small", {}, "Referencia para soporte: " + traceId));
    contenedor.hidden = false;
  }

  function cargando(contenedor, texto) {
    contenedor.replaceChildren(
      el("div", { class: "cargando" }, el("span", { class: "spinner", "aria-hidden": "true" }), texto),
    );
  }

  /* Deja un resumen en la región viva de la vista para que el lector de pantalla lo anuncie (WCAG 4.1.3). */
  function anunciar(contenedor, texto) {
    contenedor.replaceChildren(el("span", { class: "visualmente-oculto" }, texto));
  }

  /*
   * Avisos breves (toasts): un solo sistema para toda la aplicación. El contenedor es la región viva; el aviso no
   * se cierra mientras el puntero o el foco están sobre él (WCAG 2.2.1) y los de error duran más.
   */
  function avisar(tipo, mensaje) {
    const cont = $("toast-contenedor");
    const cerrar = el("button", { type: "button", class: "toast-cerrar", "aria-label": "Cerrar aviso" }, "×");
    const toast = el("div", { class: "toast " + tipo }, el("span", {}, mensaje), cerrar);
    const duracion = tipo === "ok" ? 5000 : 9000;
    let temporizador = null;
    const eliminar = () => {
      clearTimeout(temporizador);
      toast.remove();
    };
    const programar = () => {
      clearTimeout(temporizador);
      temporizador = setTimeout(eliminar, duracion);
    };
    const pausar = () => clearTimeout(temporizador);
    cerrar.addEventListener("click", eliminar);
    toast.addEventListener("mouseenter", pausar);
    toast.addEventListener("mouseleave", programar);
    toast.addEventListener("focusin", pausar);
    toast.addEventListener("focusout", programar);
    cont.append(toast);
    programar();
  }

  /*
   * Error de un campo (WCAG 3.3.1 y 4.1.2): marca aria-invalid, muestra el mensaje junto al campo y lo enlaza con
   * aria-describedby, sin perder la ayuda que el campo ya tenía.
   */
  function marcarCampo(controles, errorEl, mensaje) {
    const lista = Array.isArray(controles) ? controles : [controles];
    for (const control of lista) {
      control.setAttribute("aria-invalid", mensaje ? "true" : "false");
      const ids = new Set((control.getAttribute("aria-describedby") || "").split(/\s+/).filter(Boolean));
      if (mensaje) ids.add(errorEl.id);
      else ids.delete(errorEl.id);
      if (ids.size) control.setAttribute("aria-describedby", [...ids].join(" "));
      else control.removeAttribute("aria-describedby");
    }
    errorEl.textContent = mensaje || "";
    errorEl.hidden = !mensaje;
  }

  /* ==========================================================================
     Errores HTTP
     ========================================================================== */
  class ErrorApi extends Error {
    constructor(estado, titulo, detalle, traceId) {
      super(detalle || titulo || "");
      this.estado = estado;
      this.titulo = titulo;
      this.detalle = detalle;
      this.traceId = traceId;
    }
  }

  /*
   * Título, detalle y tipo de aviso para un error. El detalle por defecto es genérico: cada vista puede pasar el
   * mensaje del PB que le corresponde para los errores internos.
   */
  function describirError(e, mensajeInterno) {
    const base = {
      0: ["Sin conexión", "error", "No se pudo contactar con el servidor. Intente de nuevo."],
      400: ["Solicitud inválida", "error", "La solicitud no es válida. Revise los datos e intente de nuevo."],
      401: ["No autenticado", "error", "Su sesión expiró. Inicie sesión nuevamente."],
      403: ["Acceso denegado", "error", "No tiene permisos para realizar esta operación."],
      404: ["Recurso no encontrado", "alerta", "No se encontró el recurso solicitado."],
      409: ["Operación no permitida", "alerta", "La operación no es posible en el estado actual."],
      503: ["Servicio no disponible", "error", "Un servicio externo no respondió. Intente nuevamente en unos minutos."],
    }[e.estado] || ["Error", "error", mensajeInterno || "Ocurrió un error inesperado. Intente nuevamente."];
    const detalle = e.detalle && e.detalle !== e.titulo ? e.detalle : base[2];
    return { titulo: e.titulo || base[0], detalle, tipo: base[1], traceId: e.traceId };
  }

  function pintarError(contenedor, e, mensajeInterno) {
    const d = describirError(e, mensajeInterno);
    const caja = el("div");
    contenedor.replaceChildren(caja);
    mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    return d;
  }

  /* ==========================================================================
     Sesión (solo sessionStorage; nunca la contraseña)
     ========================================================================== */
  let temporizadorSesion = null;
  let temporizadorAvisoSesion = null;

  function esAdministrador() {
    const sesion = leerSesion();
    return Boolean(sesion && sesion.role === "ADMINISTRADOR");
  }

  function leerSesion() {
    try {
      const s = JSON.parse(sessionStorage.getItem(CLAVE_SESION));
      if (s && s.accessToken && s.expiraEn > Date.now()) return s;
    } catch (_) {
      /* sesión corrupta */
    }
    sessionStorage.removeItem(CLAVE_SESION);
    return null;
  }

  function guardarSesion(r) {
    const sesion = {
      accessToken: r.accessToken,
      username: r.username,
      role: r.role,
      expiraEn: Date.now() + (Number(r.expiresIn) || 3600) * 1000,
    };
    sessionStorage.setItem(CLAVE_SESION, JSON.stringify(sesion));
    return sesion;
  }

  /* Al cerrar la sesión se borran los resultados, pero no lo escrito en los formularios ni la ruta de la vista:
     al volver a entrar, el usuario regresa a la misma pantalla con sus datos. */
  function cerrarSesion(mensaje) {
    sessionStorage.removeItem(CLAVE_SESION);
    clearTimeout(temporizadorSesion);
    clearTimeout(temporizadorAvisoSesion);
    for (const d of [$("ficha-dialogo"), $("descarte-dialogo")]) if (d.open) d.close();
    limpiarResultados();
    mostrarLogin(mensaje);
  }

  function programarExpiracion(sesion) {
    clearTimeout(temporizadorSesion);
    clearTimeout(temporizadorAvisoSesion);
    const resto = sesion.expiraEn - Date.now();
    const limite = (ms) => Math.min(Math.max(ms, 0), 2147483647);
    temporizadorSesion = setTimeout(
      () => cerrarSesion("Su sesión expiró. Inicie sesión nuevamente; volverá a la misma pantalla."),
      limite(resto),
    );
    if (resto > AVISO_SESION_MS)
      temporizadorAvisoSesion = setTimeout(
        () => avisar("alerta", "Su sesión vence en 2 minutos. Después deberá iniciar sesión de nuevo."),
        limite(resto - AVISO_SESION_MS),
      );
  }

  /* ==========================================================================
     Cliente HTTP
     ========================================================================== */
  /* Mientras haya consultas en curso, la línea templada de la barra hace un barrido (indicador visual; el texto de
     «Consultando…» sigue en la región viva de cada vista). */
  let consultasEnCurso = 0;
  function marcarOcupado(delta) {
    consultasEnCurso = Math.max(0, consultasEnCurso + delta);
    document.body.classList.toggle("ocupado", consultasEnCurso > 0);
  }

  async function llamar(ruta, opciones = {}) {
    marcarOcupado(1);
    try {
      return await llamarSinIndicador(ruta, opciones);
    } finally {
      marcarOcupado(-1);
    }
  }

  async function llamarSinIndicador(ruta, { metodo = "GET", cuerpo, conToken = true } = {}) {
    const cabeceras = { Accept: "application/json" };
    if (cuerpo !== undefined) cabeceras["Content-Type"] = "application/json";
    if (conToken) {
      const s = leerSesion();
      if (!s) {
        cerrarSesion("Su sesión expiró. Inicie sesión nuevamente.");
        throw new ErrorApi(401, "Sesión expirada");
      }
      cabeceras.Authorization = "Bearer " + s.accessToken;
    }

    let resp;
    try {
      resp = await fetch(API + ruta, {
        method: metodo,
        headers: cabeceras,
        body: cuerpo !== undefined ? JSON.stringify(cuerpo) : undefined,
      });
    } catch (_) {
      throw new ErrorApi(0, "Sin conexión", "No se pudo contactar con el servidor. Intente de nuevo.");
    }

    if (resp.ok) return resp.json();

    let p = {};
    try {
      p = await resp.json();
    } catch (_) {
      /* cuerpo vacío o no JSON */
    }
    // 401 en rutas protegidas = token vencido o inválido: se vuelve al login
    if (resp.status === 401 && conToken) cerrarSesion("Su sesión expiró. Inicie sesión nuevamente.");
    throw new ErrorApi(resp.status, p.title, p.detail, p.traceId);
  }

  /* ==========================================================================
     Navegación: una URL por vista (#/conflictos) y la ficha como #conflicto/{id}
     ========================================================================== */
  let vistaActual = null;

  const botonVista = (vista) => document.querySelector(`.nav-btn[data-vista="${vista}"]`);
  const tituloVista = (vista) => (botonVista(vista)?.textContent || "").trim();

  function vistaPermitida(vista, sesion) {
    const boton = botonVista(vista);
    if (!boton || !VISTAS.includes(vista)) return false;
    const roles = boton.dataset.roles;
    return !roles || roles.split(",").includes(sesion.role);
  }

  function vistaInicial(sesion) {
    return sesion.role === "ADMINISTRADOR" ? "busqueda" : "estado";
  }

  function mostrarLogin(mensaje) {
    $("vista-app").hidden = true;
    $("vista-login").hidden = false;
    document.title = "Iniciar sesión · Patent Sweep";
    $("form-login").reset();
    const aviso = $("login-aviso");
    if (mensaje) mostrarAviso(aviso, "info", mensaje);
    else aviso.hidden = true;
    $("login-usuario").focus();
  }

  function mostrarApp(sesion) {
    $("vista-login").hidden = true;
    $("vista-app").hidden = false;
    const roles = { ADMINISTRADOR: "Administrador", SERVICIO: "Servicio" };
    $("sesion-info").replaceChildren(
      el("span", {}, sesion.username),
      el("span", { class: "insignia rol" }, roles[sesion.role] || sesion.role),
    );
    // El menú oculta lo que el rol no puede usar; el backend sigue autorizando cada endpoint.
    document.querySelectorAll(".nav-btn").forEach((b) => {
      b.hidden = !vistaPermitida(b.dataset.vista, sesion);
    });
    programarExpiracion(sesion);
    enrutar();
  }

  /* Muestra una vista, actualiza el menú, las migas y el título, y lleva el foco al encabezado (WCAG 2.4.2, 2.4.3). */
  function mostrarVista(vista, { enfocar = true } = {}) {
    const sesion = leerSesion();
    if (!sesion) return;
    if (!vistaPermitida(vista, sesion)) vista = vistaInicial(sesion);
    vistaActual = vista;
    $("aviso-global").hidden = true;
    for (const v of VISTAS) {
      const seccion = $("pantalla-" + v);
      seccion.hidden = v !== vista;
      seccion.classList.remove("entrar");
    }
    // La vista entra con un desplazamiento corto; se reinicia la animación aunque sea la misma vista.
    const actual = $("pantalla-" + vista);
    void actual.offsetWidth;
    actual.classList.add("entrar");
    document.querySelectorAll(".nav-btn").forEach((b) => {
      if (b.dataset.vista === vista) b.setAttribute("aria-current", "page");
      else b.removeAttribute("aria-current");
    });
    const titulo = tituloVista(vista);
    $("miga-actual").textContent = titulo;
    document.title = `${titulo} · Patent Sweep`;
    if (location.hash !== "#/" + vista) history.replaceState(null, "", "#/" + vista);
    if (vista === "conflictos") abrirConflictos();
    if (vista === "configuracion") cargarConfiguracionVigente();
    if (enfocar) {
      const encabezado = $("pantalla-" + vista).querySelector("h1");
      encabezado.setAttribute("tabindex", "-1");
      encabezado.focus();
    }
  }

  function irA(vista) {
    if (location.hash === "#/" + vista) mostrarVista(vista);
    else location.hash = "#/" + vista; // deja la vista en el historial: Atrás funciona
  }

  /* Decide qué mostrar según la URL. Si la ficha está abierta y se vuelve a la vista de origen, solo se cierra. */
  function enrutar() {
    const sesion = leerSesion();
    if (!sesion) return;
    const ficha = RUTA_FICHA.exec(location.hash);
    if (ficha) {
      if (!vistaActual) mostrarVista(vistaInicial(sesion), { enfocar: false });
      if (sesion.role !== "ADMINISTRADOR") {
        history.replaceState(null, "", "#/" + vistaActual); // sin permiso para la ficha: se queda en la vista
        return;
      }
      return abrirFicha(ficha[1]);
    }
    const ruta = RUTA_VISTA.exec(location.hash);
    const vista = ruta ? ruta[1] : vistaInicial(sesion);
    if ($("ficha-dialogo").open && vista === vistaActual) return cerrarFicha();
    mostrarVista(vista);
  }
  window.addEventListener("hashchange", enrutar);

  function limpiarResultados() {
    for (const id of [
      "busqueda-estado", "busqueda-resultado", "historial-estado", "historial-resultado",
      "estado-estado", "estado-resultado", "conflictos-estado", "conflictos-resultado",
      "cfg-estado", "cfg-resultado", "frec-estado", "frec-resultado", "cfg-carga-estado",
    ])
      $(id).replaceChildren();
    $("toast-contenedor").replaceChildren();
    $("aviso-global").hidden = true;
  }

  /* ==========================================================================
     Login
     ========================================================================== */
  $("form-login").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const username = $("login-usuario").value.trim();
    const password = $("login-clave").value;
    const aviso = $("login-aviso");
    if (!username || !password) {
      mostrarAviso(aviso, "error", "Ingrese usuario y contraseña.");
      (username ? $("login-clave") : $("login-usuario")).focus();
      return;
    }
    const boton = $("login-boton");
    boton.disabled = true;
    boton.textContent = "Ingresando…";
    aviso.hidden = true;
    try {
      const r = await llamar("/auth/login", { metodo: "POST", cuerpo: { username, password }, conToken: false });
      $("login-clave").value = "";
      mostrarApp(guardarSesion(r));
    } catch (e) {
      // 401 en el login = credenciales incorrectas (no es una sesión vencida)
      const d = describirError(e);
      mostrarAviso(
        aviso,
        "error",
        e.estado === 401 ? "Credenciales incorrectas" : d.titulo,
        e.estado === 401 ? "Verifique su usuario y contraseña." : d.detalle,
        d.traceId,
      );
      $("login-clave").select();
    } finally {
      boton.disabled = false;
      boton.textContent = "Ingresar";
    }
  });

  $("btn-salir").addEventListener("click", () => cerrarSesion());

  /* Selector de tema: los botones reflejan la preferencia con aria-pressed; tema.js aplica y guarda la elección. */
  const botonesTema = document.querySelectorAll("[data-tema-opcion]");
  function pintarSelectorTema() {
    const elegida = window.PatentSweepTema ? window.PatentSweepTema.preferencia() : "sistema";
    botonesTema.forEach((b) => b.setAttribute("aria-pressed", String(b.dataset.temaOpcion === elegida)));
  }
  botonesTema.forEach((b) =>
    b.addEventListener("click", () => window.PatentSweepTema && window.PatentSweepTema.elegir(b.dataset.temaOpcion)),
  );
  document.addEventListener("tema-cambiado", pintarSelectorTema);
  pintarSelectorTema();

  /* «Saltar al contenido» (WCAG 2.4.1): mueve el foco sin tocar la URL, que el enrutador usa para las vistas. En el
     login lleva al formulario, porque el contenido de la aplicación está oculto. */
  document.querySelector(".saltar").addEventListener("click", (ev) => {
    ev.preventDefault();
    if (!$("vista-app").hidden) $("contenido").focus();
    else $("login-usuario").focus();
  });
  document.querySelectorAll(".nav-btn").forEach((b) => b.addEventListener("click", () => irA(b.dataset.vista)));

  /* ==========================================================================
     Componentes compartidos: código de fórmula, tablas y paginación
     ========================================================================== */
  /* Acepta mayúsculas y espacios («FORM-001 » → «form-001»): se normaliza en el campo antes de validar. */
  function leerFormula(input, errorEl, mensaje, { opcional = false } = {}) {
    const valor = input.value.trim().toLowerCase();
    input.value = valor;
    const ok = (opcional && valor === "") || FORMATO_FORMULA.test(valor);
    marcarCampo(input, errorEl, ok ? null : mensaje);
    if (!ok) input.focus();
    return ok ? valor : null;
  }

  /* Tabla con título para lectores de pantalla (WCAG 1.3.1). cabeceras: textos o nodos <th>. */
  function tabla(titulo, cabeceras, filas) {
    return el(
      "div",
      { class: "tabla-wrap" },
      el(
        "table",
        {},
        el("caption", { class: "visualmente-oculto" }, titulo),
        el("thead", {}, el("tr", {}, ...cabeceras.map((c) => (c instanceof Node ? c : el("th", { scope: "col" }, c))))),
        el("tbody", {}, ...filas),
      ),
    );
  }

  /* Paginación común de HU-05 y HU-07. Al cambiar de página el foco vuelve al mismo botón (WCAG 2.4.3). */
  function paginacion({ pagina, totalPaginas, texto, alCambiar, enfocar }) {
    const anterior = el("button", { type: "button", class: "secundario", "aria-label": "Página anterior" }, "Anterior");
    const siguiente = el("button", { type: "button", class: "secundario", "aria-label": "Página siguiente" }, "Siguiente");
    anterior.disabled = pagina <= 1;
    siguiente.disabled = pagina >= totalPaginas;
    anterior.addEventListener("click", () => alCambiar(pagina - 1, "anterior"));
    siguiente.addEventListener("click", () => alCambiar(pagina + 1, "siguiente"));
    const nav = el("nav", { class: "paginacion", "aria-label": "Paginación" }, anterior, el("span", {}, texto), siguiente);
    if (enfocar) {
      const destino = enfocar === "anterior" ? anterior : siguiente;
      queueMicrotask(() => (destino.disabled ? (destino === anterior ? siguiente : anterior) : destino).focus());
    }
    return nav;
  }

  function paginasTotales(total, tamano) {
    return Math.ceil(total / tamano);
  }

  function inicioPagina(pagina, tamano) {
    return (pagina - 1) * tamano;
  }

  /* Cada enlace abre la ficha de HU-08; un clic en cualquier parte de la fila hace lo mismo (ver más abajo). */
  function enlaceConflicto(conflictoId, texto) {
    // La ficha es solo para el ADMINISTRADOR: el rol SERVICIO ve el número sin enlace.
    if (!esAdministrador()) return el("span", {}, texto);
    return el("a", { href: "#conflicto/" + conflictoId, class: "enlace-conflicto" }, texto);
  }

  /* ==========================================================================
     HU-02: búsqueda manual
     ========================================================================== */
  $("form-busqueda").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const estado = $("busqueda-estado");
    const salida = $("busqueda-resultado");
    const boton = $("busqueda-boton");
    salida.replaceChildren();
    const formulaId = leerFormula($("busqueda-formula"), $("busqueda-error-campo"), MSG_FORMATO);
    if (!formulaId) return estado.replaceChildren();

    boton.disabled = true;
    cargando(estado, "Buscando conflictos…");
    try {
      const r = await llamar("/patentes/busqueda", { metodo: "POST", cuerpo: { formulaId } });
      const total = pintarBusqueda(r, salida, formulaId);
      anunciar(estado, total ? `Se encontraron ${plural(total, ["conflicto", "conflictos"])} para ${formulaId}.`
        : r.mensaje || "No se encontraron conflictos para la fórmula.");
    } catch (e) {
      if (e.estado !== 401) pintarError(estado, e);
    } finally {
      boton.disabled = false;
    }
  });

  function pintarBusqueda(r, salida, formulaId, pagina = 1, enfocar) {
    salida.replaceChildren();
    if (r.nombreFormula)
      salida.append(el("p", { class: "resumen" }, "Fórmula consultada: ", el("strong", {}, `${r.nombreFormula} (${formulaId})`)));
    const lista = r.conflictos || [];
    if (lista.length === 0) {
      const caja = el("div");
      salida.append(caja);
      mostrarAviso(caja, "info", "Sin conflictos", r.mensaje || "No se encontraron conflictos para la fórmula.");
      return 0;
    }
    if (r.mensaje) salida.append(el("p", { class: "resumen" }, r.mensaje));
    const totalPaginas = paginasTotales(lista.length, TAMANO_BUSQUEDA_UI);
    const conflictosPagina = lista.slice(inicioPagina(pagina, TAMANO_BUSQUEDA_UI), pagina * TAMANO_BUSQUEDA_UI);
    const filas = conflictosPagina.map((c) =>
      el(
        "tr",
        { class: "fila-clic" },
        el("td", {}, enlaceConflicto(c.conflictoId, c.conflictoId)),
        el("td", { class: "ancho" }, c.tituloPatente || "—"),
        el("td", {}, c.tipoProducto || "—"),
        el("td", {}, insignia(ESTADOS_PATENTE, c.estadoPatente)),
        el("td", {}, fmtFecha(c.fechaConcesion)),
      ),
    );
    salida.append(
      tabla(
        `Conflictos de la fórmula ${formulaId}`,
        ["Conflicto", "Patente", "Tipo de producto", "Estado de la patente", "Fecha de concesión"],
        filas,
      ),
    );
    if (totalPaginas > 1) {
      salida.append(
        paginacion({
          pagina,
          totalPaginas,
          texto: `Página ${pagina} de ${totalPaginas} (${plural(lista.length, ["conflicto", "conflictos"])})`,
          alCambiar: (nuevaPagina, boton) => pintarBusqueda(r, salida, formulaId, nuevaPagina, boton),
          enfocar,
        }),
      );
    }
    return lista.length;
  }

  /* ==========================================================================
     HU-05: historial de auditoría
     ========================================================================== */
  $("form-historial").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    $("historial-resultado").replaceChildren();
    const formulaId = leerFormula($("historial-formula"), $("historial-error-campo"), MSG_FORMATO_HISTORIAL);
    if (!formulaId) return $("historial-estado").replaceChildren();
    cacheHistorial.clear();
    await cargarHistorial(formulaId, 1);
  });

  const cacheHistorial = new Map();

  async function obtenerPaginaHistorial(formulaId, paginaApi) {
    const clave = `${formulaId}:${paginaApi}`;
    if (cacheHistorial.has(clave)) return cacheHistorial.get(clave);
    const respuesta = await llamar(
      "/patentes/historial/" + encodeURIComponent(formulaId) + "?pagina=" + encodeURIComponent(paginaApi),
    );
    cacheHistorial.set(clave, respuesta);
    return respuesta;
  }

  async function cargarHistorial(formulaId, pagina, enfocar) {
    const estado = $("historial-estado");
    const salida = $("historial-resultado");
    const boton = $("historial-boton");
    boton.disabled = true;
    salida.replaceChildren();
    cargando(estado, "Consultando historial…");
    try {
      // Una página visual de 7 puede cruzar el límite de 20 eventos del API.
      const inicio = inicioPagina(pagina, TAMANO_HISTORIAL_UI);
      const paginaApiInicial = Math.floor(inicio / TAMANO_PAGINA_BACKEND) + 1;
      const respuestaInicial = await obtenerPaginaHistorial(formulaId, paginaApiInicial);
      const total = respuestaInicial.totalEventos || 0;
      const fin = Math.min(inicio + TAMANO_HISTORIAL_UI, total);
      const ultimaPaginaApi = fin > inicio
        ? Math.floor((fin - 1) / TAMANO_PAGINA_BACKEND) + 1
        : paginaApiInicial;
      const eventosPagina = [];
      for (let paginaApi = paginaApiInicial; paginaApi <= ultimaPaginaApi; paginaApi++) {
        const respuesta = paginaApi === paginaApiInicial
          ? respuestaInicial : await obtenerPaginaHistorial(formulaId, paginaApi);
        const inicioRespuesta = (paginaApi - 1) * TAMANO_PAGINA_BACKEND;
        const desde = Math.max(inicio, inicioRespuesta) - inicioRespuesta;
        const hasta = Math.min(fin, inicioRespuesta + (respuesta.eventos || []).length) - inicioRespuesta;
        eventosPagina.push(...(respuesta.eventos || []).slice(desde, hasta));
      }
      const r = { ...respuestaInicial, eventos: eventosPagina };
      pintarHistorial(r, salida, formulaId, pagina, enfocar);
      anunciar(estado, eventosPagina.length
        ? `Historial de ${formulaId}: página ${pagina} de ${
          paginasTotales(total, TAMANO_HISTORIAL_UI)
        }, ${plural(total, ["evento", "eventos"])}.`
        : r.mensaje || "No se encontraron registros de historial para esta fórmula");
    } catch (e) {
      if (e.estado !== 401) pintarError(estado, e);
    } finally {
      boton.disabled = false;
    }
  }

  function pintarHistorial(r, salida, formulaId, pagina, enfocar) {
    const eventos = r.eventos || [];
    if (eventos.length === 0) {
      const caja = el("div");
      salida.append(caja);
      mostrarAviso(caja, "info", "Sin registros", r.mensaje || "No se encontraron registros de historial para esta fórmula");
      return;
    }
    if (r.mensaje) salida.append(el("p", { class: "resumen" }, r.mensaje));
    const total = r.totalEventos || 0;
    const totalPaginas = paginasTotales(total, TAMANO_HISTORIAL_UI);
    const filas = eventos.map((evento) =>
      el(
        "tr",
        {},
        el("td", {}, fmtFechaHora(evento.fechaEvento)),
        el("td", {}, ORIGENES_HISTORIAL[evento.tipoOrigen] || evento.tipoOrigen || "—"),
        el("td", {}, insignia(RESULTADOS_HISTORIAL, evento.resultado)),
        el("td", {}, evento.usuarioResponsable || "SISTEMA"),
      ),
    );
    salida.append(tabla(`Historial de auditoría de ${formulaId}`, ["Fecha", "Origen", "Resultado", "Usuario"], filas));
    if (totalPaginas > 1) {
      salida.append(
        paginacion({
          pagina,
          totalPaginas,
          texto: `Página ${pagina} de ${totalPaginas} (${plural(total, ["evento", "eventos"])})`,
          alCambiar: (p, boton) => cargarHistorial(formulaId, p, boton),
          enfocar,
        }),
      );
    }
  }

  /* ==========================================================================
     HU-04: estado de barrido
     ========================================================================== */
  $("form-estado").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const estado = $("estado-estado");
    const salida = $("estado-resultado");
    const boton = $("estado-boton");
    salida.replaceChildren();
    const formulaId = leerFormula($("estado-formula"), $("estado-error-campo"), MSG_FORMATO);
    if (!formulaId) return estado.replaceChildren();

    boton.disabled = true;
    cargando(estado, "Consultando estado…");
    try {
      const r = await llamar("/patentes/estado/" + encodeURIComponent(formulaId));
      const [textoEstado] = ESTADOS_FORMULA[r.estado] || [r.estado || "—"];
      salida.append(
        el(
          "dl",
          { class: "detalle tarjeta" },
          el("dt", {}, "Fórmula"),
          el("dd", {}, r.formulaId),
          el("dt", {}, "Nombre de la fórmula"),
          el("dd", {}, r.nombreFormula || "—"),
          el("dt", {}, "Estado"),
          el("dd", {}, insignia(ESTADOS_FORMULA, r.estado)),
          el("dt", {}, "Última revisión"),
          el("dd", {}, fmtFechaHora(r.fechaUltimaRevision)),
          el("dt", {}, "Explicación del estado"),
          el("dd", {}, r.explicacionEstado || "—"),
        ),
      );
      const alertas = r.alertasActivas || [];
      pintarAlertas(alertas, salida, formulaId);
      anunciar(estado, `${formulaId}: ${textoEstado}. ${alertas.length
        ? plural(alertas.length, ["alerta activa", "alertas activas"]) + "." : "Sin alertas activas."}`);
    } catch (e) {
      if (e.estado !== 401) pintarError(estado, e);
    } finally {
      boton.disabled = false;
    }
  });

  /* HU-04 (criterio 3.5): alertas activas; cada fila lleva a la ficha del conflicto (HU-08). */
  function pintarAlertas(alertas, salida, formulaId) {
    salida.append(el("h2", { class: "subtitulo-resultado" }, "Alertas activas"));
    const panel = el("div");
    salida.append(panel);
    if (alertas.length === 0) {
      mostrarAviso(panel, "info", "Sin alertas", "La fórmula no tiene alertas activas");
      return;
    }
    pintarPaginaAlertas(alertas, panel, formulaId, 1);
  }

  function pintarPaginaAlertas(alertas, panel, formulaId, pagina, enfocar) {
    const inicio = inicioPagina(pagina, TAMANO_ALERTAS_UI);
    const alertasPagina = alertas.slice(inicio, inicio + TAMANO_ALERTAS_UI);
    const filas = alertasPagina.map((a) =>
      el(
        "tr",
        { class: esAdministrador() ? "fila-clic" : null },
        el("td", {}, enlaceConflicto(a.conflictoId, a.conflictoId)),
        el("td", { class: "ancho" }, a.tituloPatente || "—"),
        el("td", {}, fmtFechaHora(a.fechaDeteccion)),
      ),
    );
    const totalPaginas = paginasTotales(alertas.length, TAMANO_ALERTAS_UI);
    const contenido = [
      tabla(`Alertas activas de ${formulaId}`, ["Conflicto", "Patente", "Fecha de detección"], filas),
    ];
    if (totalPaginas > 1) {
      contenido.push(
        paginacion({
          pagina,
          totalPaginas,
          texto: `Página ${pagina} de ${totalPaginas} (${plural(alertas.length, ["alerta", "alertas"])})`,
          alCambiar: (nuevaPagina, boton) => pintarPaginaAlertas(alertas, panel, formulaId, nuevaPagina, boton),
          enfocar,
        }),
      );
    }
    panel.replaceChildren(...contenido);
  }

  /* ==========================================================================
     HU-07: gestión de conflictos
     ========================================================================== */
  let filtrosConflictos = {}; // filtros aplicados: la paginación y el orden los conservan
  let filasConflictos = TAMANO_CONFLICTOS_UI;
  let paginaConflictos = 1;
  const cacheConflictos = new Map();
  const ORDEN_INICIAL = { ordenarPor: "fechaDeteccion", direccion: "desc" };
  let ordenConflictos = { ...ORDEN_INICIAL };

  /* Criterio 1: al abrir la vista se consulta el listado sin filtros. */
  function abrirConflictos() {
    $("form-conflictos").reset();
    marcarCampo($("conflictos-filtro-formula"), $("conflictos-error-campo"), null);
    ordenConflictos = { ...ORDEN_INICIAL };
    cacheConflictos.clear();
    cargarConflictos(1, {});
  }

  async function cargarConflictos(pagina, filtros, enfocar) {
    const estado = $("conflictos-estado");
    const salida = $("conflictos-resultado");
    const boton = $("conflictos-boton");
    const params = new URLSearchParams();
    if (filtros.estadoConflicto) params.set("estadoConflicto", filtros.estadoConflicto);
    if (filtros.formulaId) params.set("formulaId", filtros.formulaId);
    const { ordenarPor, direccion } = ordenConflictos;
    if (ordenarPor !== ORDEN_INICIAL.ordenarPor || direccion !== ORDEN_INICIAL.direccion) {
      params.set("ordenarPor", ordenarPor);
      params.set("direccion", direccion);
    }
    const inicio = inicioPagina(pagina, filasConflictos);
    const paginaApi = Math.floor(inicio / TAMANO_PAGINA_BACKEND) + 1;
    if (paginaApi > 1 || params.size > 0) params.set("pagina", String(paginaApi));
    const consulta = params.toString();
    const claveCache = consulta || "pagina=1";

    salida.replaceChildren();
    boton.disabled = true;
    if (!cacheConflictos.has(claveCache)) cargando(estado, "Consultando conflictos…");
    try {
      let r = cacheConflictos.get(claveCache);
      if (!r) {
        r = await llamar("/patentes/conflictos" + (consulta ? "?" + consulta : ""));
        cacheConflictos.set(claveCache, r);
      }
      filtrosConflictos = filtros;
      paginaConflictos = pagina;
      pintarConflictos(r, salida, pagina, enfocar);
      if (ajustarFilasConflictos()) return cargarConflictos(Math.floor(inicio / filasConflictos) + 1, filtros, enfocar);
      anunciar(estado, (r.conflictos || []).length
        ? `${plural(r.totalConflictos, ["conflicto", "conflictos"])}. Página ${pagina} de ${
          paginasTotales(r.totalConflictos, filasConflictos)
        }.`
        : r.mensaje || "No se encontraron conflictos con los filtros aplicados");
    } catch (e) {
      if (e.estado !== 401) pintarError(estado, e);
    } finally {
      boton.disabled = false;
    }
  }

  /* Mide cuánto se pasa (o cuánto sobra) la página frente a la ventana y elige cuántas filas muestra la tabla.
     Devuelve true si cambió el número de filas y hay que volver a pintar. */
  function ajustarFilasConflictos() {
    const filas = document.querySelectorAll("#conflictos-resultado tbody tr");
    if (!filas.length || $("pantalla-conflictos").hidden) return false;
    const altoFila = filas[0].offsetHeight || 1;
    // Base del contenido (con su margen inferior) frente a la altura de la ventana; scrollHeight no sirve porque
    // nunca baja de la altura de la ventana y no deja ver cuánto sobra.
    const base = document.querySelector(".contenido").getBoundingClientRect().bottom + window.scrollY;
    const exceso = base - window.innerHeight;
    // Con la tabla llena, cada fila de más cuesta altoFila píxeles; con filas de menos, sobran.
    const filasPosibles = FILAS_CONFLICTOS_POSIBLES.filter((n) => {
      const alturaConN = exceso + (n - filas.length) * altoFila;
      return alturaConN <= 0;
    });
    const nuevas = filasPosibles.length ? Math.max(...filasPosibles) : FILAS_CONFLICTOS_POSIBLES[0];
    if (nuevas === filasConflictos) return false;
    // Solo se crece si la tabla estaba llena: con menos filas que el máximo, el alto no dice nada.
    if (nuevas > filasConflictos && filas.length < filasConflictos) return false;
    filasConflictos = nuevas;
    return true;
  }
  let temporizadorAjuste = null;
  window.addEventListener("resize", () => {
    clearTimeout(temporizadorAjuste);
    temporizadorAjuste = setTimeout(() => {
      if ($("pantalla-conflictos").hidden || !$("vista-app") || $("vista-app").hidden) return;
      if (ajustarFilasConflictos()) cargarConflictos(Math.floor(((paginaConflictos - 1) * filasConflictos) / filasConflictos) + 1, filtrosConflictos);
    }, 250);
  });

  function limpiarFiltrosConflictos() {
    abrirConflictos();
    $("conflictos-filtro-estado").focus();
  }

  function enlaceFormula(conflicto) {
    const boton = el(
      "button",
      {
        type: "button",
        class: "enlace-formula",
        "aria-label": `Comparar la fórmula ${conflicto.formulaId} con la patente ${conflicto.patenteId}`,
      },
      conflicto.formulaId,
    );
    boton.addEventListener("click", () => abrirFicha(conflicto.conflictoId, true));
    return boton;
  }

  /* Cabecera que ordena: alterna descendente y ascendente. aria-sort indica el orden actual (WCAG 1.3.1). */
  function cabecera(titulo, campo) {
    if (!campo) return el("th", { scope: "col" }, titulo);
    const activa = ordenConflictos.ordenarPor === campo;
    const ascendente = activa && ordenConflictos.direccion === "asc";
    const boton = el(
      "button",
      { type: "button", class: "th-orden", "data-campo": campo },
      titulo,
      el("span", { "aria-hidden": "true" }, activa ? (ascendente ? " ▲" : " ▼") : " ↕"),
    );
    boton.addEventListener("click", () => {
      ordenConflictos = { ordenarPor: campo, direccion: activa && !ascendente ? "asc" : "desc" };
      cargarConflictos(1, filtrosConflictos, "orden:" + campo);
    });
    return el("th", { scope: "col", "aria-sort": activa ? (ascendente ? "ascending" : "descending") : null }, boton);
  }

  /* Criterio 3.5: tabla Conflicto, Fórmula, Versión, Patente, Estado y Fecha; cada fila abre la ficha (HU-08). */
  function pintarConflictos(r, salida, pagina, enfocar) {
    const lista = r.conflictos || [];
    if (lista.length === 0) {
      const caja = el("div");
      salida.append(caja);
      mostrarAviso(caja, "info", "Sin conflictos", r.mensaje || "No se encontraron conflictos con los filtros aplicados");
      const limpiar = el("button", { type: "button", class: "secundario" }, "Limpiar filtros");
      limpiar.addEventListener("click", limpiarFiltrosConflictos);
      caja.append(el("div", {}, limpiar));
      return;
    }
    const total = r.totalConflictos || 0;
    const totalPaginas = paginasTotales(total, filasConflictos);
    const offset = inicioPagina(pagina, filasConflictos) % TAMANO_PAGINA_BACKEND;
    const conflictosPagina = lista.slice(offset, offset + filasConflictos);
    salida.append(
      el("p", { class: "resumen" }, `${plural(total, ["conflicto", "conflictos"])}, página ${pagina} de ${totalPaginas}`),
    );
    const filas = conflictosPagina.map((c) =>
      el(
        "tr",
        { class: "fila-clic" },
        el("td", {}, enlaceConflicto(c.conflictoId, c.conflictoId)),
        el("td", {}, enlaceFormula(c)),
        el(
          "td",
          {},
          el("span", { class: "insignia " + (c.esUltimaVersion ? "ok" : "gris") }, c.versionFormula || "—"),
          c.esUltimaVersion ? el("span", { class: "nota-version" }, " (última revisión)") : null,
        ),
        el("td", { class: "ancho" }, el("div", {}, c.patenteId), el("small", { class: "suave" }, c.tituloPatente)),
        el("td", {}, insignia(ESTADOS_CONFLICTO, c.estadoConflicto)),
        el("td", {}, fmtFechaHora(c.fechaDeteccion)),
      ),
    );
    const cabeceras = [
      cabecera("Conflicto", "conflictoId"),
      cabecera("Fórmula"),
      cabecera("Versión", "version"),
      cabecera("Patente"),
      cabecera("Estado"),
      cabecera("Fecha de detección", "fechaDeteccion"),
    ];
    salida.append(tabla("Conflictos detectados", cabeceras, filas));
    if (totalPaginas > 1) {
      salida.append(
        paginacion({
          pagina,
          totalPaginas,
          texto: `Página ${pagina} de ${totalPaginas} (${plural(total, ["conflicto", "conflictos"])})`,
          alCambiar: (p, boton) => cargarConflictos(p, filtrosConflictos, boton),
          enfocar: enfocar && !String(enfocar).startsWith("orden:") ? enfocar : null,
        }),
      );
    }
    // Tras ordenar, el foco vuelve al encabezado pulsado para seguir con el teclado.
    if (enfocar && String(enfocar).startsWith("orden:"))
      salida.querySelector(`button.th-orden[data-campo="${String(enfocar).slice(6)}"]`)?.focus();
  }

  $("form-conflictos").addEventListener("submit", (ev) => {
    ev.preventDefault();
    const formulaId = leerFormula($("conflictos-filtro-formula"), $("conflictos-error-campo"), MSG_FILTRO_FORMULA,
      { opcional: true });
    if (formulaId === null) return;
    cacheConflictos.clear();
    cargarConflictos(1, { estadoConflicto: $("conflictos-filtro-estado").value, formulaId });
  });
  $("conflictos-limpiar").addEventListener("click", limpiarFiltrosConflictos);

  /* ==========================================================================
     HU-06: frecuencia del barrido
     ========================================================================== */
  /* Mismas reglas y mensajes del PB que el servidor, que vuelve a validar (criterio 4). */
  function validarFrecuencia(rawValor, unidad) {
    if (!rawValor) return MSG_FRECUENCIA_OBLIGATORIA;
    if (!/^\d+$/.test(rawValor) || Number(rawValor) <= 0) return MSG_FRECUENCIA_NO_ENTERA;
    if (!unidad) return MSG_UNIDAD_OBLIGATORIA;
    if (Number(rawValor) > MAXIMO_POR_UNIDAD[unidad]) return MSG_FRECUENCIA_FUERA_DE_RANGO;
    return null;
  }

  $("form-frecuencia").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const valorEl = $("frec-valor");
    const unidadEl = $("frec-unidad");
    const errorEl = $("frec-error-campo");
    const rawValor = valorEl.value.trim();
    const unidad = unidadEl.value;
    const error = validarFrecuencia(rawValor, unidad);
    const campoConError = error === MSG_UNIDAD_OBLIGATORIA ? unidadEl : valorEl;
    marcarCampo([valorEl, unidadEl], errorEl, null);
    if (error) {
      marcarCampo(campoConError, errorEl, error);
      campoConError.focus();
      avisar("alerta", error); // el PB pide el toast; el error también queda junto al campo
      return;
    }

    const boton = $("frec-guardar-btn");
    const estado = $("frec-estado");
    const salida = $("frec-resultado");
    boton.disabled = true;
    salida.replaceChildren();
    cargando(estado, "Guardando la frecuencia del barrido…");
    try {
      const r = await llamar("/patentes/configuracion/frecuencia", {
        metodo: "PUT",
        cuerpo: { valorFrecuencia: Number(rawValor), unidadTiempo: unidad },
      });
      const nombres = UNIDADES_FRECUENCIA[r.unidadTiempo] || [r.unidadTiempo, r.unidadTiempo];
      salida.replaceChildren(
        el(
          "dl",
          { class: "detalle tarjeta" },
          el("dt", {}, "Frecuencia"),
          el("dd", {}, "Cada " + plural(r.valorFrecuencia, nombres)),
          el("dt", {}, "Fecha de actualización"),
          el("dd", {}, fmtFechaHora(r.fechaActualizacion)),
        ),
      );
      estado.replaceChildren();
      actualizarVigencia(r.fechaActualizacion);
      avisar("ok", r.mensaje || MSG_FRECUENCIA_OK);
    } catch (e) {
      if (e.estado === 401) return;
      const mensaje = e.estado >= 500 ? MSG_ERROR_FRECUENCIA : e.detalle || MSG_FRECUENCIA_NO_ENTERA;
      if (e.estado === 400) {
        estado.replaceChildren();
        marcarCampo(valorEl, errorEl, mensaje);
      } else pintarError(estado, e, MSG_ERROR_FRECUENCIA);
      avisar(e.estado >= 500 ? "error" : "alerta", mensaje);
    } finally {
      boton.disabled = false;
    }
  });

  /* ==========================================================================
     HU-10: criterios de búsqueda
     ========================================================================== */
  let clasificacionesCfg = [];

  function renderizarSugerenciasClasificacion() {
    const sugerencias = $("cfg-sugerencias");
    sugerencias.replaceChildren(
      ...CLASIFICACIONES_PREDETERMINADAS.map(({ codigo, tipo, descripcion }) => {
        const seleccionada = clasificacionesCfg.includes(codigo);
        const boton = el(
          "button",
          {
            type: "button",
            class: "sugerencia-clasificacion",
            "aria-label": `${seleccionada ? "Ya agregada" : "Agregar"} ${codigo}, ${tipo}: ${descripcion}`,
            disabled: seleccionada || clasificacionesCfg.length >= 20,
          },
          el("span", { class: "sugerencia-codigo" }, codigo),
          el("span", { class: "sugerencia-tipo" }, tipo),
          el("span", { class: "sugerencia-descripcion" }, descripcion),
          seleccionada ? el("span", { class: "sugerencia-estado" }, "Agregada") : null,
        );
        boton.addEventListener("click", () => agregarClasificacion(codigo));
        return boton;
      }),
    );
  }

  function errorClasificacion(mensaje, { toast = true } = {}) {
    marcarCampo($("cfg-clasificacion-input"), $("cfg-error-campo"), mensaje);
    if (mensaje) {
      $("cfg-clasificacion-input").focus();
      if (toast) avisar("alerta", mensaje);
    }
  }

  function renderizarClasificaciones() {
    const lista = $("cfg-lista-clasificaciones");
    lista.replaceChildren(
      ...clasificacionesCfg.map((codigo) => {
        const quitar = el(
          "button",
          { type: "button", class: "chip-quitar", "aria-label": `Quitar la clasificación ${codigo}` },
          "×",
        );
        quitar.addEventListener("click", () => {
          const indice = clasificacionesCfg.indexOf(codigo);
          clasificacionesCfg = clasificacionesCfg.filter((c) => c !== codigo);
          errorClasificacion(null);
          renderizarClasificaciones();
          // El foco pasa al chip vecino o, si no quedan, al campo (no se pierde en <body>).
          const botones = lista.querySelectorAll(".chip-quitar");
          (botones[Math.min(indice, botones.length - 1)] || $("cfg-clasificacion-input")).focus();
        });
        return el("li", { class: "chip-cfg" }, codigo, quitar);
      }),
    );
    lista.hidden = clasificacionesCfg.length === 0;
    $("cfg-contador").textContent = `${clasificacionesCfg.length} de 20 clasificaciones`;
    renderizarSugerenciasClasificacion();
  }

  function agregarClasificacion(codigo) {
    const input = $("cfg-clasificacion-input");
    const normalizada = codigo.trim().toUpperCase().replace(/\s+/g, " ");
    if (!normalizada) return errorClasificacion(MSG_CLASIFICACIONES_VACIAS);
    if (normalizada.length > 15 || clasificacionesCfg.includes(normalizada))
      return errorClasificacion(MSG_LONGITUD_O_REPETIDOS);
    if (clasificacionesCfg.length >= 20) return errorClasificacion(MSG_MAX_CLASIFICACIONES);
    clasificacionesCfg.push(normalizada);
    input.value = "";
    errorClasificacion(null);
    renderizarClasificaciones();
    input.focus();
  }

  function agregarClasificacionDesdeInput() {
    agregarClasificacion($("cfg-clasificacion-input").value);
  }

  const selectorClasificacion = $("cfg-selector-clasificacion");
  const inputClasificacion = $("cfg-clasificacion-input");
  inputClasificacion.addEventListener("focus", () => {
    renderizarSugerenciasClasificacion();
    $("cfg-sugerencias").hidden = false;
    inputClasificacion.setAttribute("aria-expanded", "true");
  });
  selectorClasificacion.addEventListener("focusout", () => {
    window.setTimeout(() => {
      if (selectorClasificacion.contains(document.activeElement)) return;
      $("cfg-sugerencias").hidden = true;
      inputClasificacion.setAttribute("aria-expanded", "false");
    }, 0);
  });
  document.addEventListener("pointerdown", (ev) => {
    if (selectorClasificacion.contains(ev.target)) return;
    $("cfg-sugerencias").hidden = true;
    inputClasificacion.setAttribute("aria-expanded", "false");
  });

  $("cfg-agregar-btn").addEventListener("click", agregarClasificacionDesdeInput);
  inputClasificacion.addEventListener("keydown", (ev) => {
    if (ev.key === "Enter") {
      ev.preventDefault();
      agregarClasificacionDesdeInput();
    }
  });

  function limpiarRango() {
    $("cfg-rango-cantidad").value = "";
    $("cfg-rango-unidad").value = "";
    marcarCampo([$("cfg-rango-cantidad"), $("cfg-rango-unidad")], $("cfg-rango-error"), null);
  }

  $("cfg-usar-rango").addEventListener("change", (ev) => {
    const activo = ev.target.checked;
    ev.target.setAttribute("aria-expanded", String(activo));
    $("cfg-campos-rango").hidden = !activo;
    if (!activo) limpiarRango();
  });

  $("cfg-limpiar-btn").addEventListener("click", () => {
    clasificacionesCfg = [];
    $("cfg-clasificacion-input").value = "";
    $("cfg-usar-rango").checked = false;
    $("cfg-usar-rango").setAttribute("aria-expanded", "false");
    $("cfg-campos-rango").hidden = true;
    limpiarRango();
    $("cfg-estado").replaceChildren();
    $("cfg-resultado").replaceChildren();
    errorClasificacion(null);
    renderizarClasificaciones();
    anunciar($("cfg-estado"), "Formulario de criterios limpio.");
    $("cfg-clasificacion-input").focus();
  });

  $("form-configuracion").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    errorClasificacion(null);
    marcarCampo([$("cfg-rango-cantidad"), $("cfg-rango-unidad")], $("cfg-rango-error"), null);

    if (clasificacionesCfg.length === 0) return errorClasificacion(MSG_CLASIFICACIONES_VACIAS);
    if (clasificacionesCfg.length > 20) return errorClasificacion(MSG_MAX_CLASIFICACIONES);
    if (new Set(clasificacionesCfg).size !== clasificacionesCfg.length || clasificacionesCfg.some((c) => c.length > 15))
      return errorClasificacion(MSG_LONGITUD_O_REPETIDOS);

    let rangoFechaRelativo = null;
    if ($("cfg-usar-rango").checked) {
      const cantidadEl = $("cfg-rango-cantidad");
      const unidadEl = $("cfg-rango-unidad");
      const rawCant = cantidadEl.value.trim();
      const unidad = unidadEl.value;
      if (!/^\d+$/.test(rawCant) || Number(rawCant) <= 0 || !UNIDADES_RANGO[unidad]) {
        const campo = !/^\d+$/.test(rawCant) || Number(rawCant) <= 0 ? cantidadEl : unidadEl;
        marcarCampo(campo, $("cfg-rango-error"), MSG_RANGO_INVALIDO);
        campo.focus();
        avisar("alerta", MSG_RANGO_INVALIDO);
        return;
      }
      rangoFechaRelativo = { cantidad: Number(rawCant), unidad };
    }

    const boton = $("cfg-guardar-btn");
    const estado = $("cfg-estado");
    const salida = $("cfg-resultado");
    boton.disabled = true;
    salida.replaceChildren();
    cargando(estado, "Guardando criterios de búsqueda…");
    try {
      const r = await llamar("/patentes/configuracion/criterios-busqueda", {
        metodo: "PUT",
        cuerpo: { clasificaciones: [...clasificacionesCfg], rangoFechaRelativo },
      });
      const rango = r.rangoFechaRelativo;
      salida.replaceChildren(
        el(
          "dl",
          { class: "detalle tarjeta" },
          el("dt", {}, "Clasificaciones"),
          el("dd", {}, (r.clasificaciones || []).join(", ") || "—"),
          el("dt", {}, "Rango de fechas"),
          el("dd", {}, rango ? "Últimos " + plural(rango.cantidad, UNIDADES_RANGO[rango.unidad] || [rango.unidad, rango.unidad])
            : "Sin límite de fecha"),
          el("dt", {}, "Vigente desde"),
          el("dd", {}, fmtFechaHora(r.fechaVigencia)),
        ),
      );
      estado.replaceChildren();
      actualizarVigencia(r.fechaVigencia);
      avisar("ok", r.mensaje || MSG_CRITERIOS_OK);
    } catch (e) {
      if (e.estado === 401) return;
      const mensaje = e.estado >= 500 ? MSG_ERROR_CRITERIOS : e.detalle || MSG_RANGO_INVALIDO;
      if (e.estado === 400) {
        estado.replaceChildren();
        if (mensaje === MSG_RANGO_INVALIDO) marcarCampo($("cfg-rango-cantidad"), $("cfg-rango-error"), mensaje);
        else errorClasificacion(mensaje, { toast: false });
      } else pintarError(estado, e, MSG_ERROR_CRITERIOS);
      avisar(e.estado >= 500 ? "error" : "alerta", mensaje);
    } finally {
      boton.disabled = false;
    }
  });

  renderizarClasificaciones();

  /* ==========================================================================
     HU-11: carga de la configuración vigente al abrir «Configuración de Barrido»
     ========================================================================== */
  let cargaConfiguracion = 0; // descarta respuestas viejas si el usuario sale y vuelve a entrar

  /* Tras guardar, el texto de vigencia pasa a la fecha del cambio sin volver a pedir la configuración. */
  function actualizarVigencia(fecha) {
    const vigencia = $("cfg-vigencia");
    vigencia.textContent = "Configuración vigente desde el " + fmtFechaHora(fecha) + ".";
    vigencia.hidden = false;
  }

  function habilitarGuardadoConfiguracion(habilitado) {
    $("frec-guardar-btn").disabled = !habilitado;
    $("cfg-guardar-btn").disabled = !habilitado;
  }

  /* Rellena los dos formularios con la respuesta de GET /patentes/configuracion/criterios-busqueda (PB HU-11, 3). */
  function pintarConfiguracionVigente(r) {
    const frecuencia = r.frecuencia || {};
    $("frec-valor").value = frecuencia.valorFrecuencia == null ? "" : String(frecuencia.valorFrecuencia);
    $("frec-unidad").value = frecuencia.unidadTiempo || "";
    clasificacionesCfg = [...(r.clasificaciones || [])];
    renderizarClasificaciones();
    const rango = r.rangoFechaRelativo;
    const usarRango = $("cfg-usar-rango");
    usarRango.checked = Boolean(rango);
    usarRango.setAttribute("aria-expanded", String(Boolean(rango)));
    $("cfg-campos-rango").hidden = !rango;
    $("cfg-rango-cantidad").value = rango ? String(rango.cantidad) : "";
    $("cfg-rango-unidad").value = rango ? rango.unidad : "";
    actualizarVigencia(r.fechaVigencia);
  }

  async function cargarConfiguracionVigente() {
    const numero = ++cargaConfiguracion;
    const estado = $("cfg-carga-estado");
    habilitarGuardadoConfiguracion(false);
    $("cfg-vigencia").hidden = true;
    cargando(estado, "Cargando la configuración vigente…");
    try {
      const r = await llamar("/patentes/configuracion/criterios-busqueda");
      if (numero !== cargaConfiguracion) return;
      pintarConfiguracionVigente(r);
      estado.replaceChildren();
      habilitarGuardadoConfiguracion(true);
    } catch (e) {
      if (numero !== cargaConfiguracion || e.estado === 401) return;
      // PB HU-11, 4: toast de alerta y los botones de guardar siguen deshabilitados hasta que la carga sea exitosa
      const mensaje = e.estado >= 500 ? MSG_ERROR_CARGA_CRITERIOS : e.detalle || MSG_ERROR_CARGA_CRITERIOS;
      pintarError(estado, e, MSG_ERROR_CARGA_CRITERIOS);
      avisar(e.estado >= 500 ? "error" : "alerta", mensaje);
    }
  }

  /* ==========================================================================
     HU-09: descarte de un conflicto como falso positivo
     ========================================================================== */
  let descarteActual = null;

  function validarMotivo(texto) {
    if (texto.length < MOTIVO_MINIMO) return MSG_MOTIVO_MINIMO;
    if (texto.length > MOTIVO_MAXIMO) return MSG_MOTIVO_MAXIMO;
    return null;
  }

  function actualizarContadorMotivo() {
    $("descarte-contador").textContent = `${$("descarte-motivo").value.length} de ${MOTIVO_MAXIMO} caracteres`;
  }

  /**
   * Abre el modal de descarte (PB HU-09, 1). La ficha de HU-08 lo llama desde «Descartar Conflicto» cuando el
   * conflicto está DETECTADO; alTerminar(respuesta) recibe el 200 para actualizar la ficha.
   */
  function abrirDescarte(conflictoId, alTerminar) {
    descarteActual = { conflictoId: String(conflictoId), alTerminar };
    $("descarte-conflicto").textContent = descarteActual.conflictoId;
    $("descarte-motivo").value = "";
    actualizarContadorMotivo();
    $("descarte-estado").replaceChildren();
    $("descarte-confirmar").disabled = false;
    marcarCampo($("descarte-motivo"), $("descarte-error-campo"), null);
    $("descarte-dialogo").showModal();
    $("descarte-motivo").focus();
  }

  function cerrarDescarte() {
    descarteActual = null;
    if ($("descarte-dialogo").open) $("descarte-dialogo").close();
  }

  $("descarte-motivo").addEventListener("input", (ev) => {
    actualizarContadorMotivo();
    if (ev.target.getAttribute("aria-invalid") === "true")
      marcarCampo(ev.target, $("descarte-error-campo"), validarMotivo(ev.target.value.trim()));
  });
  $("descarte-cancelar").addEventListener("click", cerrarDescarte);
  $("descarte-dialogo").addEventListener("close", () => (descarteActual = null));

  $("descarte-form").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!descarteActual) return;
    const motivo = $("descarte-motivo").value.trim();
    const invalido = validarMotivo(motivo);
    marcarCampo($("descarte-motivo"), $("descarte-error-campo"), invalido);
    if (invalido) {
      $("descarte-motivo").focus();
      return;
    }

    const { conflictoId, alTerminar } = descarteActual;
    const boton = $("descarte-confirmar");
    const estado = $("descarte-estado");
    boton.disabled = true;
    cargando(estado, "Descartando conflicto…");
    try {
      const r = await llamar("/patentes/conflictos/" + encodeURIComponent(conflictoId) + "/descarte", {
        metodo: "PATCH",
        cuerpo: { motivoDescarte: motivo },
      });
      cerrarDescarte();
      avisar("ok", r.mensaje || "Conflicto descartado correctamente");
      if (typeof alTerminar === "function") alTerminar(r);
    } catch (e) {
      if (e.estado === 401) return cerrarDescarte();
      pintarError(estado, e);
    } finally {
      boton.disabled = false;
    }
  });

  /* ==========================================================================
     HU-08: ficha técnica de la patente en conflicto
     ========================================================================== */
  let fichaActual = null;
  let mostrarComparacionFormula = false;

  function seccionFicha(titulo, filas) {
    const dl = el("dl", { class: "detalle" });
    for (const [etiqueta, valor] of filas) dl.append(el("dt", {}, etiqueta), el("dd", {}, valor ?? "—"));
    return el("section", { class: "ficha-seccion" }, el("h3", {}, titulo), dl);
  }

  function seccionFormulaEvaluada(f) {
    if (!f.formulaEvaluada) {
      return el(
        "section",
        { class: "ficha-seccion" },
        el("h3", {}, "Fórmula evaluada"),
        el("p", { class: "ayuda" },
          "No se conservó una instantánea de la fórmula para este conflicto; no se consultará la fórmula actual "
          + "porque podría corresponder a otra versión."),
      );
    }

    const formula = f.formulaEvaluada;
    const componentes = Array.isArray(formula.componentes) ? formula.componentes : [];
    const filas = componentes.map((componente) =>
      el(
        "tr",
        {},
        el("td", {}, componente.skuMaterial || "—"),
        el("td", {}, componente.nombreMaterial || "—"),
        el("td", {}, componente.porcentaje == null ? "—" : `${componente.porcentaje}%`),
        el("td", {}, componente.cantidad ?? "—"),
        el("td", {}, componente.unidadMedida || "—"),
      ),
    );
    const contenidoComponentes = filas.length
      ? tabla("Composición histórica de la fórmula", ["SKU", "Material", "Porcentaje", "Cantidad", "Unidad"], filas)
      : el("p", { class: "ayuda" }, "La instantánea no contiene componentes.");

    return el(
      "section",
      { class: "ficha-seccion" },
      el("h3", {}, "Fórmula evaluada"),
      el("p", { class: "ayuda" },
        `Instantánea guardada al detectar el conflicto · Versión ${f.versionFormula || "no disponible"}. `
        + "No se consulta la fórmula actual de Materiales."),
      el("dl", { class: "detalle" },
        el("dt", {}, "Nombre"),
        el("dd", {}, formula.nombre || "—"),
        el("dt", {}, "Aplicación técnica"),
        el("dd", {}, formula.aplicacionTecnica || "—"),
        el("dt", {}, "Estado al evaluarse"),
        el("dd", {}, formula.estado || "—"),
      ),
      contenidoComponentes,
    );
  }

  /* PB HU-08, 3.6: datos de la patente, del conflicto y, si aplica, del descarte. */
  function pintarFicha(f) {
    const reivindicaciones = (f.reivindicaciones || []).length
      ? el("ul", { class: "reivindicaciones" }, ...f.reivindicaciones.map((r) => el("li", {}, r)))
      : "—";
    const patente = seccionFicha("Datos de la patente", [
        ["Patente", f.patenteId],
        ["Título", f.tituloPatente],
        ["Tipo de producto", f.tipoProducto],
        ["Estado de la patente", insignia(ESTADOS_PATENTE, f.estadoPatente)],
        ["Fecha de solicitud", fmtFecha(f.fechaSolicitud)],
        ["Fecha de concesión", fmtFecha(f.fechaConcesion)],
        ["Fecha de vencimiento", fmtFecha(f.fechaVencimiento)],
        ["Jurisdicción", f.jurisdiccion],
        ["Resumen", f.resumen],
        ["Reivindicaciones", reivindicaciones],
      ]);
    const panelFormula = el(
      "div",
      { id: "ficha-comparacion", hidden: Boolean(f.formulaEvaluada) && !mostrarComparacionFormula },
      seccionFormulaEvaluada(f),
    );
    const comparacion = el(
      "div",
      { class: "comparacion-fichas" + (f.formulaEvaluada && !mostrarComparacionFormula ? " sin-comparacion" : "") },
      patente,
      panelFormula,
    );
    const secciones = [
      comparacion,
      seccionFicha("Datos del conflicto", [
        ["Conflicto", f.conflictoId],
        ["Fórmula", f.formulaId],
        ["Versión evaluada", f.versionFormula],
        ["Estado", insignia(ESTADOS_CONFLICTO, f.estadoConflicto)],
        ["Fecha de detección", fmtFechaHora(f.fechaDeteccion)],
      ]),
    ];
    if (f.estadoConflicto === "DESCARTADO")
      secciones.push(
        seccionFicha("Datos del descarte", [
          ["Motivo", f.motivoDescarte],
          ["Usuario", f.usuarioDescarte],
          ["Fecha", fmtFechaHora(f.fechaDescarte)],
        ]),
      );
    $("ficha-contenido").replaceChildren(...secciones);
    $("ficha-comparar").hidden = !f.formulaEvaluada;
    $("ficha-comparar").setAttribute("aria-expanded", String(mostrarComparacionFormula));
    $("ficha-comparar").textContent = mostrarComparacionFormula ? "Ocultar comparación" : "Comparar con fórmula";

    // PB HU-08, 3.6 y HU-09, 1: «Descartar Conflicto» solo si está DETECTADO y la sesión es de un ADMINISTRADOR.
    const sesion = leerSesion();
    $("ficha-descartar").hidden = !(f.estadoConflicto === "DETECTADO" && sesion && sesion.role === "ADMINISTRADOR");
  }

  async function cargarFicha(conflictoId) {
    const estado = $("ficha-estado");
    $("ficha-contenido").replaceChildren();
    $("ficha-descartar").hidden = true;
    $("ficha-comparar").hidden = true;
    $("ficha-volver").hidden = true;
    cargando(estado, "Cargando la ficha de la patente…");
    try {
      const f = await llamar("/patentes/conflictos/" + encodeURIComponent(conflictoId));
      if (fichaActual !== conflictoId) return; // se cerró o se abrió otra mientras cargaba
      pintarFicha(f);
      anunciar(estado, `Ficha del conflicto ${conflictoId} cargada.`);
    } catch (e) {
      if (e.estado === 401) return cerrarFicha();
      pintarError(estado, e);
      // PB HU-08, 4.2: el 404 ofrece volver al listado de conflictos (HU-07).
      $("ficha-volver").hidden = e.estado !== 404;
    }
  }

  function abrirFicha(conflictoId, compararFormula = false) {
    if (!leerSesion()) return;
    fichaActual = conflictoId;
    mostrarComparacionFormula = compararFormula;
    document.title = `Conflicto ${conflictoId} · Patent Sweep`;
    const dialogo = $("ficha-dialogo");
    if (!dialogo.open) dialogo.showModal();
    cargarFicha(conflictoId);
  }

  function cerrarFicha() {
    if ($("ficha-dialogo").open) $("ficha-dialogo").close();
  }

  /* Al cerrar, la URL vuelve a la vista de origen (sin recargarla) y el título también. */
  $("ficha-dialogo").addEventListener("close", () => {
    fichaActual = null;
    if (vistaActual) {
      if (RUTA_FICHA.test(location.hash)) history.replaceState(null, "", "#/" + vistaActual);
      document.title = `${tituloVista(vistaActual)} · Patent Sweep`;
    }
  });
  $("ficha-cerrar").addEventListener("click", cerrarFicha);
  $("ficha-comparar").addEventListener("click", () => {
    const panel = $("ficha-comparacion");
    if (!panel) return;
    panel.hidden = !panel.hidden;
    mostrarComparacionFormula = !panel.hidden;
    panel.closest(".comparacion-fichas").classList.toggle("sin-comparacion", panel.hidden);
    $("ficha-comparar").setAttribute("aria-expanded", String(mostrarComparacionFormula));
    $("ficha-comparar").textContent = mostrarComparacionFormula ? "Ocultar comparación" : "Comparar con fórmula";
    if (mostrarComparacionFormula) panel.scrollIntoView({ behavior: "smooth", block: "nearest" });
  });
  $("ficha-volver").addEventListener("click", () => {
    cerrarFicha();
    irA("conflictos");
  });
  $("ficha-descartar").addEventListener("click", () => {
    const conflictoId = fichaActual;
    if (conflictoId)
      abrirDescarte(conflictoId, () => {
        if (fichaActual === conflictoId) cargarFicha(conflictoId);
      });
  });

  /* PB HU-08, 1: un clic en cualquier parte de una fila con enlace abre la ficha. Con teclado se usa el enlace. */
  document.addEventListener("click", (ev) => {
    if (ev.target.closest("a, button, input, select, textarea")) return;
    const enlace = ev.target.closest("tr.fila-clic")?.querySelector("a.enlace-conflicto");
    if (enlace) location.hash = enlace.getAttribute("href");
  });

  /* Ganchos para pruebas manuales y automáticas; solo existen al trabajar en local. */
  if (["localhost", "127.0.0.1"].includes(location.hostname))
    window.PatentSweep = Object.freeze({ abrirFicha, abrirDescarte });

  /* ==========================================================================
     Arranque
     ========================================================================== */
  const sesion = leerSesion();
  if (sesion) mostrarApp(sesion);
  else mostrarLogin();
})();
