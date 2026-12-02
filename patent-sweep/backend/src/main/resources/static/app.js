(() => {
  "use strict";

  /* ---------- Configuración ---------- */
  const API = "/api/v1";
  const CLAVE_SESION = "ps.sesion";
  const FORMATO_FORMULA = /^form-\d{3}$/;
  const MSG_FORMATO =
      "El código de la fórmula es obligatorio y debe tener el formato form-NNN";
  const MSG_FORMATO_HISTORIAL = "El identificador de la fórmula no es válido";

  const MSG_CLASIFICACIONES_VACIAS =
      "Debe especificarse al menos una clasificación de patente";
  const MSG_MAX_CLASIFICACIONES =
      "No se pueden especificar más de 20 clasificaciones";
  const MSG_LONGITUD_O_REPETIDOS =
      "Las clasificaciones deben tener máximo 15 caracteres y no pueden repetirse";
  const MSG_RANGO_INVALIDO =
      "El rango de fechas no es válido. Indique cantidad y unidad (MESES o ANOS)";
  const MSG_ERROR_PERSISTENCIA =
      "No fue posible guardar la configuración de criterios de búsqueda";

  /* HU-06: mensajes del PB y rango permitido por unidad (entre 1 hora y 30 días). */
  const MSG_FRECUENCIA_OBLIGATORIA = "La frecuencia es obligatoria";
  const MSG_FRECUENCIA_NO_ENTERA = "La frecuencia debe ser un número entero positivo";
  const MSG_UNIDAD_OBLIGATORIA = "La unidad de tiempo es obligatoria";
  const MSG_FRECUENCIA_FUERA_DE_RANGO =
      "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días";
  const MSG_ERROR_FRECUENCIA = "No fue posible guardar la configuración de frecuencia";
  const MSG_FRECUENCIA_OK = "Frecuencia de barrido actualizada correctamente";
  const MAXIMO_POR_UNIDAD = { HORAS: 720, DIAS: 30, SEMANAS: 4 };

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
  const ESTADOS_PATENTE = { CONCEDIDA: "ok", SOLICITADA: "alerta" };
  const ESTADOS_CONFLICTO = {
    DETECTADO: ["Detectado", "error"],
    DESCARTADO: ["Descartado", "neutro"],
  };

  const VISTAS = ["busqueda", "historial", "estado", "conflictos", "configuracion"];

  const $ = (id) => document.getElementById(id);

  /* ---------- Sesión (solo sessionStorage; nunca la contraseña) ---------- */
  let temporizador = null;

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

  function cerrarSesion(mensaje) {
    sessionStorage.removeItem(CLAVE_SESION);
    clearTimeout(temporizador);
    limpiarResultados();
    mostrarLogin(mensaje);
  }

  function programarExpiracion(sesion) {
    clearTimeout(temporizador);
    const resto = sesion.expiraEn - Date.now();
    temporizador = setTimeout(
        () => cerrarSesion("Su sesión expiró. Inicie sesión nuevamente."),
        Math.min(Math.max(resto, 0), 2147483647),
    );
  }

  /* ---------- Cliente HTTP ---------- */
  class ErrorApi extends Error {
    constructor(estado, titulo, detalle, traceId) {
      super(detalle || titulo);
      this.estado = estado;
      this.titulo = titulo;
      this.traceId = traceId;
    }
  }

  async function llamar(
      ruta,
      { metodo = "GET", cuerpo, conToken = true } = {},
  ) {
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
      throw new ErrorApi(
          0,
          "Sin conexión",
          "No se pudo contactar con el servidor. Intente de nuevo.",
      );
    }

    if (resp.ok) return resp.json();

    let p = {};
    try {
      p = await resp.json();
    } catch (_) {
      /* cuerpo vacío o no JSON */
    }
    const err = new ErrorApi(resp.status, p.title, p.detail, p.traceId);

    // 401 en rutas protegidas = token vencido/inválido: cerrar sesión y volver al login
    if (resp.status === 401 && conToken) {
      cerrarSesion("Su sesión expiró. Inicie sesión nuevamente.");
    }
    throw err;
  }

  /* ---------- Utilidades de DOM y Toast ---------- */
  function el(etiqueta, props = {}, ...hijos) {
    const n = document.createElement(etiqueta);
    for (const [k, v] of Object.entries(props)) {
      if (k === "class") n.className = v;
      else if (v !== null && v !== undefined) n.setAttribute(k, v);
    }
    for (const h of hijos)
      n.append(h instanceof Node ? h : document.createTextNode(h ?? ""));
    return n;
  }

  function mostrarToastHu10(tipo, mensaje) {
    const cont = $("toast-contenedor");
    if (!cont) return;
    const cerrar = el(
        "button",
        { type: "button", class: "toast-cerrar", "aria-label": "Cerrar aviso" },
        "×",
    );
    const toast = el(
        "div",
        { class: "toast " + tipo, role: tipo === "ok" ? "status" : "alert" },
        el("span", {}, mensaje),
        cerrar,
    );
    const eliminar = () => toast.remove();
    cerrar.addEventListener("click", eliminar);
    cont.append(toast);
    setTimeout(eliminar, 4500);
  }

  function mostrarAviso(contenedor, tipo, titulo, detalle, traceId) {
    contenedor.className = "aviso " + tipo;
    contenedor.replaceChildren(el("strong", {}, titulo));
    if (detalle) contenedor.append(detalle);
    if (traceId) contenedor.append(el("small", {}, "Referencia: " + traceId));
    contenedor.hidden = false;
  }

  function cargando(contenedor, texto) {
    contenedor.replaceChildren(
        el(
            "div",
            { class: "cargando" },
            el("span", { class: "spinner", "aria-hidden": "true" }),
            texto,
        ),
    );
  }

  const fmtFecha = (v) => {
    if (!v) return "—";
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(v);
    return m ? `${m[3]}/${m[2]}/${m[1]}` : String(v);
  };
  const fmtFechaHora = (v) => {
    if (!v) return "—";
    const d = new Date(v);
    return isNaN(d)
        ? String(v)
        : d.toLocaleString("es-CO", { dateStyle: "short", timeStyle: "short" });
  };

  function insignia(texto, clase) {
    return el("span", { class: "insignia " + clase }, texto);
  }

  /* Texto de error según el ProblemDetail y el código HTTP */
  function describirError(e) {
    const base = {
      400: ["Solicitud inválida", "error"],
      401: ["No autenticado", "error"],
      403: ["Acceso denegado", "error"],
      404: ["Recurso no encontrado", "alerta"],
      409: ["Operación no permitida", "alerta"],
      503: ["Servicio no disponible", "error"],
    }[e.estado] || ["Error", "error"];
    const titulo = e.titulo || base[0];
    let detalle = e.message;
    if (e.estado === 400 && !detalle) detalle = MSG_RANGO_INVALIDO;
    if (e.estado === 403 && (!detalle || detalle === e.titulo))
      detalle = "No tiene permisos para realizar esta operación.";
    if (e.estado === 503 && !detalle)
      detalle =
          "Un servicio externo no respondió. Intente nuevamente en unos minutos.";
    if (e.estado >= 500 && e.estado !== 503)
      detalle = detalle || MSG_ERROR_PERSISTENCIA;
    return { titulo, detalle, tipo: base[1], traceId: e.traceId };
  }

  function etiquetaFormulaConsultada(r, formulaId) {
    const nombre =
        r.nombreFormula ||
        r.formulaNombre ||
        r.tituloFormula ||
        (r.formula && (r.formula.nombre || r.formula.titulo));
    return nombre ? `${nombre} (${formulaId})` : formulaId;
  }

  /* ---------- Navegación ---------- */
  function mostrarLogin(mensaje) {
    $("vista-app").hidden = true;
    $("vista-login").hidden = false;
    $("form-login").reset();
    const aviso = $("login-aviso");
    if (mensaje) mostrarAviso(aviso, "info", mensaje);
    else aviso.hidden = true;
    $("login-usuario").focus();
  }

  function mostrarApp(sesion) {
    $("vista-login").hidden = true;
    $("vista-app").hidden = false;
    $("sesion-info").textContent = `${sesion.username} · ${sesion.role}`;

    // Mostrar/ocultar opciones según rol (el backend sigue autorizando)
    document.querySelectorAll(".nav-btn").forEach((b) => {
      const roles = b.dataset.roles;
      b.hidden = !!roles && !roles.split(",").includes(sesion.role);
    });
    programarExpiracion(sesion);
    const inicial = sesion.role === "ADMINISTRADOR" ? "busqueda" : "estado";
    irA(inicial);
  }

  function irA(vista) {
    $("aviso-global").hidden = true;
    for (const v of VISTAS) {
      const sec = $("pantalla-" + v);
      if (sec) sec.hidden = v !== vista;
    }
    document
        .querySelectorAll(".nav-btn")
        .forEach((b) => b.classList.toggle("activo", b.dataset.vista === vista));
    // Ruta de navegación: «Patentes > <opción elegida en el menú lateral>».
    const opcion = document.querySelector(`.nav-btn[data-vista="${vista}"]`);
    $("miga-actual").textContent = opcion ? opcion.textContent.trim() : "";
    if (vista === "conflictos") return abrirConflictos();
    if (vista === "busqueda") $("busqueda-formula").focus();
    else if (vista === "historial") $("historial-formula").focus();
    else if (vista === "estado") $("estado-formula").focus();
    else if (vista === "configuracion" && $("frec-valor"))
      $("frec-valor").focus();
  }

  function limpiarResultados() {
    for (const id of [
      "busqueda-estado",
      "busqueda-resultado",
      "historial-estado",
      "historial-resultado",
      "estado-estado",
      "estado-resultado",
      "cfg-estado",
      "cfg-resultado",
      "frec-estado",
      "frec-resultado",
    ]) {
      if ($(id)) $(id).replaceChildren();
    }
    for (const id of [
      "busqueda-error-campo",
      "historial-error-campo",
      "estado-error-campo",
      "cfg-error-campo",
    ]) {
      if ($(id)) $(id).hidden = true;
    }
    if ($("toast-contenedor")) $("toast-contenedor").replaceChildren();
    $("aviso-global").hidden = true;
  }

  /* ---------- Login ---------- */
  $("form-login").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const username = $("login-usuario").value.trim();
    const password = $("login-clave").value;
    const aviso = $("login-aviso");
    if (!username || !password) {
      return mostrarAviso(aviso, "error", "Ingrese usuario y contraseña.");
    }
    const boton = $("login-boton");
    boton.disabled = true;
    boton.textContent = "Ingresando…";
    aviso.hidden = true;
    try {
      const r = await llamar("/auth/login", {
        metodo: "POST",
        cuerpo: { username, password },
        conToken: false,
      });
      $("login-clave").value = "";
      mostrarApp(guardarSesion(r));
    } catch (e) {
      // 401 en login = credenciales incorrectas (no es sesión vencida)
      const d = describirError(e);
      mostrarAviso(
          aviso,
          "error",
          e.estado === 401 ? "Credenciales incorrectas" : d.titulo,
          e.estado === 401 ? "Verifique su usuario y contraseña." : d.detalle,
          d.traceId,
      );
    } finally {
      boton.disabled = false;
      boton.textContent = "Ingresar";
    }
  });

  $("btn-salir").addEventListener("click", () => cerrarSesion());
  document
      .querySelectorAll(".nav-btn")
      .forEach((b) => b.addEventListener("click", () => irA(b.dataset.vista)));

  /* ---------- Validación común del formulaId ---------- */
  function validarFormula(input, errorEl, mensaje = MSG_FORMATO) {
    const valor = input.value.trim();
    const ok = FORMATO_FORMULA.test(valor);
    input.setAttribute("aria-invalid", String(!ok));
    errorEl.hidden = ok;
    errorEl.textContent = ok ? "" : mensaje;
    return ok ? valor : null;
  }

  /* ---------- HU-02: Búsqueda manual ---------- */
  $("form-busqueda").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const formulaId = validarFormula(
        $("busqueda-formula"),
        $("busqueda-error-campo"),
    );
    const estado = $("busqueda-estado"),
        salida = $("busqueda-resultado"),
        boton = $("busqueda-boton");
    salida.replaceChildren();
    if (!formulaId) return;

    boton.disabled = true;
    cargando(estado, "Buscando conflictos…");
    try {
      const r = await llamar("/patentes/busqueda", {
        metodo: "POST",
        cuerpo: { formulaId },
      });
      estado.replaceChildren();
      pintarBusqueda(r, salida, formulaId);
    } catch (e) {
      if (e.estado === 401) return; // ya se redirigió al login
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    } finally {
      boton.disabled = false;
    }
  });

  /* Cada enlace abre la ficha de HU-08 en un modal (ver «HU-08: ficha técnica»). */
  function enlaceConflicto(conflictoId, texto) {
    return el(
        "a",
        { href: "#conflicto/" + conflictoId, class: "enlace-conflicto" },
        texto,
    );
  }

  function pintarBusqueda(r, salida, formulaId) {
    if (formulaId && (r.nombreFormula || r.formulaNombre || r.tituloFormula)) {
      salida.append(
          el(
              "p",
              { class: "resumen" },
              "Fórmula consultada: ",
              el("strong", {}, etiquetaFormulaConsultada(r, formulaId)),
          ),
      );
    }
    const lista = r.conflictos || [];
    if (lista.length === 0) {
      const caja = el("div");
      salida.append(caja);
      return mostrarAviso(
          caja,
          "info",
          "Sin conflictos",
          r.mensaje || "No se encontraron conflictos para la fórmula.",
      );
    }
    if (r.mensaje) salida.append(el("p", { class: "resumen" }, r.mensaje));
    const cols = [
      "conflictoId",
      "tituloPatente",
      "tipoProducto",
      "estadoPatente",
      "fechaConcesion",
    ];
    const tabla = el(
        "table",
        {},
        el(
            "thead",
            {},
            el("tr", {}, ...cols.map((c) => el("th", { scope: "col" }, c))),
        ),
        el(
            "tbody",
            {},
            ...lista.map((c) =>
                el(
                    "tr",
                    {},
                    el("td", {}, enlaceConflicto(c.conflictoId, c.conflictoId)),
                    el(
                        "td",
                        { class: "ancho" },
                        enlaceConflicto(c.conflictoId, c.tituloPatente),
                    ),
                    el("td", {}, c.tipoProducto),
                    el(
                        "td",
                        {},
                        insignia(
                            c.estadoPatente || "—",
                            ESTADOS_PATENTE[c.estadoPatente] || "neutro",
                        ),
                    ),
                    el("td", {}, fmtFecha(c.fechaConcesion)),
                ),
            ),
        ),
    );
    salida.append(el("div", { class: "tabla-wrap" }, tabla));
  }

  /* HU-04 (criterio 3.5): tabla de alertas activas; cada fila lleva al detalle del conflicto (HU-08). */
  function pintarAlertas(alertas, salida) {
    salida.append(el("h3", {}, "Alertas activas"));
    if (alertas.length === 0) {
      const caja = el("div");
      salida.append(caja);
      return mostrarAviso(
          caja,
          "info",
          "Sin alertas",
          "La fórmula no tiene alertas activas",
      );
    }
    const cols = ["conflictoId", "tituloPatente", "fechaDeteccion"];
    const tabla = el(
        "table",
        {},
        el(
            "thead",
            {},
            el("tr", {}, ...cols.map((c) => el("th", { scope: "col" }, c))),
        ),
        el(
            "tbody",
            {},
            ...alertas.map((a) =>
                el(
                    "tr",
                    {},
                    el("td", {}, enlaceConflicto(a.conflictoId, a.conflictoId)),
                    el(
                        "td",
                        { class: "ancho" },
                        enlaceConflicto(a.conflictoId, a.tituloPatente),
                    ),
                    el("td", {}, fmtFechaHora(a.fechaDeteccion)),
                ),
            ),
        ),
    );
    salida.append(el("div", { class: "tabla-wrap" }, tabla));
  }

  /* ---------- HU-05: Historial de auditoría ---------- */
  $("form-historial").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const formulaId = validarFormula(
        $("historial-formula"),
        $("historial-error-campo"),
        MSG_FORMATO_HISTORIAL,
    );
    $("historial-estado").replaceChildren();
    $("historial-resultado").replaceChildren();
    if (!formulaId) return;
    await cargarHistorial(formulaId, 1);
  });

  async function cargarHistorial(formulaId, pagina) {
    const estado = $("historial-estado"),
        salida = $("historial-resultado"),
        boton = $("historial-boton");
    boton.disabled = true;
    salida.replaceChildren();
    cargando(estado, "Consultando historial…");
    try {
      const r = await llamar(
          "/patentes/historial/" +
          encodeURIComponent(formulaId) +
          "?pagina=" +
          encodeURIComponent(pagina),
      );
      estado.replaceChildren();
      pintarHistorial(r, salida, formulaId);
    } catch (e) {
      if (e.estado === 401) return;
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    } finally {
      boton.disabled = false;
    }
  }

  function pintarHistorial(r, salida, formulaId) {
    const eventos = r.eventos || [];
    salida.replaceChildren();
    if (eventos.length === 0) {
      const caja = el("div");
      salida.append(caja);
      return mostrarAviso(
          caja,
          "info",
          "Sin registros",
          r.mensaje ||
          "No se encontraron registros de historial para esta fórmula",
      );
    }
    if (r.mensaje) salida.append(el("p", { class: "resumen" }, r.mensaje));
    const cols = ["Fecha", "Origen", "Resultado", "Usuario"];
    const tabla = el(
        "table",
        {},
        el(
            "thead",
            {},
            el("tr", {}, ...cols.map((c) => el("th", { scope: "col" }, c))),
        ),
        el(
            "tbody",
            {},
            ...eventos.map((evento) => {
              const [textoResultado, claseResultado] =
              RESULTADOS_HISTORIAL[evento.resultado] || [
                evento.resultado || "—",
                "neutro",
              ];
              return el(
                  "tr",
                  {},
                  el("td", {}, evento.fechaEvento || "—"),
                  el(
                      "td",
                      {},
                      ORIGENES_HISTORIAL[evento.tipoOrigen] || evento.tipoOrigen || "—",
                  ),
                  el("td", {}, insignia(textoResultado, claseResultado)),
                  el("td", {}, evento.usuarioResponsable || "SISTEMA"),
              );
            }),
        ),
    );
    salida.append(el("div", { class: "tabla-wrap" }, tabla));

    const paginacion = el(
        "div",
        { class: "paginacion" },
        el(
            "button",
            { type: "button", class: "secundario", "aria-label": "Página anterior" },
            "Anterior",
        ),
        el(
            "span",
            {},
            `Página ${r.pagina} de ${r.totalPaginas || 0} · ${r.totalEventos || 0} eventos`,
        ),
        el(
            "button",
            { type: "button", class: "secundario", "aria-label": "Página siguiente" },
            "Siguiente",
        ),
    );
    const [anterior, , siguiente] = paginacion.children;
    anterior.disabled = r.pagina <= 1;
    siguiente.disabled = r.pagina >= (r.totalPaginas || 0);
    anterior.addEventListener("click", () =>
        cargarHistorial(formulaId, r.pagina - 1),
    );
    siguiente.addEventListener("click", () =>
        cargarHistorial(formulaId, r.pagina + 1),
    );
    salida.append(paginacion);
  }

  /* ---------- HU-04: Estado de barrido ---------- */
  $("form-estado").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    const formulaId = validarFormula(
        $("estado-formula"),
        $("estado-error-campo"),
    );
    const estado = $("estado-estado"),
        salida = $("estado-resultado"),
        boton = $("estado-boton");
    salida.replaceChildren();
    if (!formulaId) return;

    boton.disabled = true;
    cargando(estado, "Consultando estado…");
    try {
      const r = await llamar(
          "/patentes/estado/" + encodeURIComponent(formulaId),
      );
      estado.replaceChildren();
      const [texto, clase] = ESTADOS_FORMULA[r.estado] || [
        r.estado || "—",
        "neutro",
      ];
      salida.append(
          el(
              "dl",
              { class: "detalle tarjeta" },
              el("dt", {}, "formulaId"),
              el("dd", {}, r.formulaId),
              el("dt", {}, "Nombre de la fórmula"),
              el("dd", {}, r.nombreFormula || "—"),
              el("dt", {}, "estado"),
              el("dd", {}, insignia(texto, clase)),
              el("dt", {}, "fechaUltimaRevision"),
              el("dd", {}, fmtFechaHora(r.fechaUltimaRevision)),
              el("dt", {}, "Explicación del estado"),
              el("dd", {}, r.explicacionEstado || "—"),
              el("dt", {}, "mensaje"),
              el("dd", {}, r.mensaje || "—"),
          ),
      );
      pintarAlertas(r.alertasActivas || [], salida);
    } catch (e) {
      if (e.estado === 401) return;
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    } finally {
      boton.disabled = false;
    }
  });

  /* ---------- HU-07: Gestión de conflictos ---------- */
  const MSG_FILTRO_FORMULA = "El identificador de la fórmula no es válido";
  let filtrosConflictos = {}; // filtros aplicados: la paginación los conserva
  const ORDEN_INICIAL = { ordenarPor: "fechaDeteccion", direccion: "desc" };
  let ordenConflictos = { ...ORDEN_INICIAL }; // columna y sentido; se cambia desde las cabeceras

  /* El filtro de fórmula es opcional: vacío es válido ("" ), un valor con formato incorrecto devuelve null. */
  function validarFiltroFormula(input, errorEl) {
    const valor = input.value.trim();
    const ok = valor === "" || FORMATO_FORMULA.test(valor);
    input.setAttribute("aria-invalid", String(!ok));
    errorEl.hidden = ok;
    errorEl.textContent = ok ? "" : MSG_FILTRO_FORMULA;
    return ok ? valor : null;
  }

  /* Criterio 1: al abrir el panel se consulta el listado sin filtros. */
  function abrirConflictos() {
    $("form-conflictos").reset();
    $("conflictos-error-campo").hidden = true;
    $("conflictos-filtro-formula").setAttribute("aria-invalid", "false");
    ordenConflictos = { ...ORDEN_INICIAL };
    cargarConflictos(1, {});
  }

  async function cargarConflictos(pagina, filtros) {
    const estado = $("conflictos-estado"),
      salida = $("conflictos-resultado"),
      boton = $("conflictos-boton");
    const params = new URLSearchParams();
    if (filtros.estadoConflicto)
      params.set("estadoConflicto", filtros.estadoConflicto);
    if (filtros.formulaId) params.set("formulaId", filtros.formulaId);
    const { ordenarPor, direccion } = ordenConflictos;
    if (
      ordenarPor !== ORDEN_INICIAL.ordenarPor ||
      direccion !== ORDEN_INICIAL.direccion
    ) {
      params.set("ordenarPor", ordenarPor);
      params.set("direccion", direccion);
    }
    if (pagina > 1 || params.size > 0) params.set("pagina", String(pagina));
    const consulta = params.toString();

    salida.replaceChildren();
    boton.disabled = true;
    cargando(estado, "Consultando conflictos…");
    try {
      const r = await llamar(
        "/patentes/conflictos" + (consulta ? "?" + consulta : ""),
      );
      estado.replaceChildren();
      filtrosConflictos = filtros;
      pintarConflictos(r, salida);
    } catch (e) {
      if (e.estado === 401) return;
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    } finally {
      boton.disabled = false;
    }
  }

  function limpiarFiltrosConflictos() {
    abrirConflictos();
    $("conflictos-filtro-estado").focus();
  }

  /* Cabecera de la tabla; si la columna ordena, es un botón que alterna descendente y ascendente. */
  function cabecera(titulo, campo) {
    if (!campo) return el("th", { scope: "col" }, titulo);
    const activa = ordenConflictos.ordenarPor === campo;
    const ascendente = activa && ordenConflictos.direccion === "asc";
    const boton = el(
      "button",
      { type: "button", class: "th-orden", title: "Ordenar por " + titulo },
      titulo + (activa ? (ascendente ? " ▲" : " ▼") : " ↕"),
    );
    boton.addEventListener("click", () => {
      const descendenteActiva = activa && ordenConflictos.direccion === "desc";
      ordenConflictos = {
        ordenarPor: campo,
        direccion: descendenteActiva ? "asc" : "desc",
      };
      cargarConflictos(1, filtrosConflictos);
    });
    return el(
      "th",
      {
        scope: "col",
        "aria-sort": activa ? (ascendente ? "ascending" : "descending") : null,
      },
      boton,
    );
  }

  /* Criterio 3.5: tabla Conflicto, Fórmula, Versión, Patente, Estado y Fecha; cada fila lleva al detalle (HU-08). */
  function pintarConflictos(r, salida) {
    const lista = r.conflictos || [];
    if (lista.length === 0) {
      const caja = el("div");
      salida.append(caja);
      mostrarAviso(
        caja,
        "info",
        "Sin conflictos",
        r.mensaje || "No se encontraron conflictos con los filtros aplicados",
      );
      const limpiar = el(
        "button",
        { type: "button", class: "secundario" },
        "Limpiar filtros",
      );
      limpiar.addEventListener("click", limpiarFiltrosConflictos);
      salida.append(limpiar);
      return;
    }
    salida.append(
      el(
        "p",
        { class: "resumen" },
        `${r.totalConflictos} conflicto(s) · página ${r.pagina} de ${r.totalPaginas}`,
      ),
    );
    // [título, columna de orden]; sin columna, la cabecera no ordena.
    const cols = [
      ["Conflicto", "conflictoId"],
      ["Fórmula"],
      ["Versión", "version"],
      ["Patente"],
      ["Estado"],
      ["Fecha de detección", "fechaDeteccion"],
    ];
    const filas = lista.map((c) => {
      const [texto, clase] = ESTADOS_CONFLICTO[c.estadoConflicto] || [
        c.estadoConflicto || "—",
        "neutro",
      ];
      const fila = el(
        "tr",
        { class: "fila-clic" },
        el("td", {}, enlaceConflicto(c.conflictoId, c.conflictoId)),
        el("td", {}, c.formulaId),
        el(
          "td",
          {},
          insignia(c.versionFormula || "—", c.esUltimaVersion ? "ok" : "gris"),
          c.esUltimaVersion
            ? el("span", { class: "nota-version" }, " (última revisión)")
            : "",
        ),
        el(
          "td",
          { class: "ancho" },
          el("div", {}, c.patenteId),
          el("small", { class: "suave" }, c.tituloPatente),
        ),
        el("td", {}, insignia(texto, clase)),
        el("td", {}, c.fechaDeteccion || "—"),
      );
      // HU-08 (detalle) aún no existe: el destino es provisional, igual que en HU-02 y HU-04.
      fila.addEventListener("click", () => {
        location.hash = "#conflicto/" + c.conflictoId;
      });
      return fila;
    });
    salida.append(
      el(
        "div",
        { class: "tabla-wrap" },
        el(
          "table",
          {},
          el(
            "thead",
            {},
            el("tr", {}, ...cols.map(([titulo, campo]) => cabecera(titulo, campo))),
          ),
          el("tbody", {}, ...filas),
        ),
      ),
    );

    const anterior = el("button", { type: "button", class: "secundario" }, "Anterior");
    const siguiente = el("button", { type: "button", class: "secundario" }, "Siguiente");
    anterior.disabled = r.pagina <= 1;
    siguiente.disabled = r.pagina >= r.totalPaginas;
    anterior.addEventListener("click", () =>
      cargarConflictos(r.pagina - 1, filtrosConflictos),
    );
    siguiente.addEventListener("click", () =>
      cargarConflictos(r.pagina + 1, filtrosConflictos),
    );
    salida.append(
      el(
        "div",
        { class: "paginacion" },
        anterior,
        el("span", {}, `Página ${r.pagina} de ${r.totalPaginas}`),
        siguiente,
      ),
    );
  }

  $("form-conflictos").addEventListener("submit", (ev) => {
    ev.preventDefault();
    const formulaId = validarFiltroFormula(
      $("conflictos-filtro-formula"),
      $("conflictos-error-campo"),
    );
    if (formulaId === null) return;
    cargarConflictos(1, {
      estadoConflicto: $("conflictos-filtro-estado").value,
      formulaId,
    });
  });
  $("conflictos-limpiar").addEventListener("click", limpiarFiltrosConflictos);

  /* ---------- HU-06: Configuración de Barrido > Frecuencia ---------- */
  /* Valida en el cliente con los mismos mensajes del PB; el servidor vuelve a validar (criterio 4). */
  function validarFrecuencia(rawValor, unidad) {
    if (!rawValor) return MSG_FRECUENCIA_OBLIGATORIA;
    const valor = Number(rawValor);
    if (!/^\d+$/.test(rawValor) || !Number.isInteger(valor) || valor <= 0)
      return MSG_FRECUENCIA_NO_ENTERA;
    if (!unidad) return MSG_UNIDAD_OBLIGATORIA;
    if (valor > MAXIMO_POR_UNIDAD[unidad]) return MSG_FRECUENCIA_FUERA_DE_RANGO;
    return null;
  }

  if ($("form-frecuencia")) {
    $("form-frecuencia").addEventListener("submit", async (ev) => {
      ev.preventDefault();
      const rawValor = $("frec-valor").value.trim();
      const unidad = $("frec-unidad").value;
      const error = validarFrecuencia(rawValor, unidad);
      $("frec-valor").toggleAttribute("aria-invalid", Boolean(error));
      if (error) {
        mostrarToastHu10("alerta", error);
        return;
      }

      const boton = $("frec-guardar-btn");
      const estado = $("frec-estado");
      const salida = $("frec-resultado");
      boton.disabled = true;
      cargando(estado, "Guardando la frecuencia del barrido…");
      try {
        const r = await llamar("/patentes/configuracion/frecuencia", {
          metodo: "PUT",
          cuerpo: { valorFrecuencia: Number(rawValor), unidadTiempo: unidad },
        });
        estado.replaceChildren();
        salida.replaceChildren(
            el(
                "dl",
                { class: "detalle tarjeta" },
                el("dt", {}, "Frecuencia"),
                el("dd", {}, `${r.valorFrecuencia} ${r.unidadTiempo}`),
                el("dt", {}, "Fecha de actualización"),
                el("dd", {}, r.fechaActualizacion || "—"),
            ),
        );
        mostrarToastHu10("ok", r.mensaje || MSG_FRECUENCIA_OK);
      } catch (e) {
        if (e.estado === 401) return;
        estado.replaceChildren();
        salida.replaceChildren();
        const msg = e.estado >= 500 ? MSG_ERROR_FRECUENCIA : e.message || MSG_FRECUENCIA_NO_ENTERA;
        mostrarToastHu10(e.estado >= 500 ? "error" : "alerta", msg);
        const d = describirError(e);
        if (d.traceId) {
          const caja = el("div");
          estado.replaceChildren(caja);
          mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
        }
      } finally {
        boton.disabled = false;
      }
    });
  }

  /* ---------- HU-10: Configuración de Barrido > Criterios de búsqueda ---------- */
  let clasificacionesCfg = [];

  function mostrarErrorCfg(mensaje) {
    const errEl = $("cfg-error-campo");
    if (!errEl) return;
    errEl.textContent = mensaje;
    errEl.hidden = false;
    $("cfg-clasificacion-input").setAttribute("aria-invalid", "true");
    mostrarToastHu10("alerta", mensaje);
  }

  function limpiarErrorCfg() {
    const errEl = $("cfg-error-campo");
    if (!errEl) return;
    errEl.textContent = "";
    errEl.hidden = true;
    $("cfg-clasificacion-input").setAttribute("aria-invalid", "false");
  }

  function renderizarClasificaciones() {
    const cont = $("cfg-lista-clasificaciones");
    if (!cont) return;
    cont.replaceChildren();
    for (const codigo of clasificacionesCfg) {
      const btnQuitar = el(
          "button",
          {
            type: "button",
            class: "chip-quitar",
            "aria-label": `Quitar clasificación ${codigo}`,
          },
          "×",
      );
      btnQuitar.addEventListener("click", () => {
        clasificacionesCfg = clasificacionesCfg.filter((c) => c !== codigo);
        limpiarErrorCfg();
        renderizarClasificaciones();
      });
      cont.append(el("span", { class: "chip-cfg" }, codigo, btnQuitar));
    }
    if ($("cfg-contador")) {
      $("cfg-contador").textContent = `${clasificacionesCfg.length} / 20 clasificaciones`;
    }
  }

  function agregarClasificacionDesdeInput() {
    const input = $("cfg-clasificacion-input");
    if (!input) return;
    const normalizada = input.value.trim().toUpperCase().replace(/\s+/g, " ");
    if (!normalizada) {
      mostrarErrorCfg(MSG_CLASIFICACIONES_VACIAS);
      return;
    }
    if (normalizada.length > 15 || clasificacionesCfg.includes(normalizada)) {
      mostrarErrorCfg(MSG_LONGITUD_O_REPETIDOS);
      return;
    }
    if (clasificacionesCfg.length >= 20) {
      mostrarErrorCfg(MSG_MAX_CLASIFICACIONES);
      return;
    }

    clasificacionesCfg.push(normalizada);
    input.value = "";
    limpiarErrorCfg();
    renderizarClasificaciones();
    input.focus();
  }

  if ($("form-configuracion")) {
    $("cfg-agregar-btn").addEventListener("click", agregarClasificacionDesdeInput);
    $("cfg-clasificacion-input").addEventListener("keydown", (ev) => {
      if (ev.key === "Enter") {
        ev.preventDefault();
        agregarClasificacionDesdeInput();
      }
    });

    $("cfg-usar-rango").addEventListener("change", (ev) => {
      const activo = ev.target.checked;
      $("cfg-campos-rango").hidden = !activo;
      if (!activo) {
        $("cfg-rango-cantidad").value = "";
        $("cfg-rango-unidad").value = "";
      }
    });

    $("cfg-limpiar-btn").addEventListener("click", () => {
      clasificacionesCfg = [];
      $("cfg-clasificacion-input").value = "";
      $("cfg-usar-rango").checked = false;
      $("cfg-campos-rango").hidden = true;
      $("cfg-rango-cantidad").value = "";
      $("cfg-rango-unidad").value = "";
      $("cfg-estado").replaceChildren();
      $("cfg-resultado").replaceChildren();
      limpiarErrorCfg();
      renderizarClasificaciones();
    });

    $("form-configuracion").addEventListener("submit", async (ev) => {
      ev.preventDefault();
      limpiarErrorCfg();

      if (clasificacionesCfg.length === 0) {
        mostrarErrorCfg(MSG_CLASIFICACIONES_VACIAS);
        return;
      }
      if (clasificacionesCfg.length > 20) {
        mostrarErrorCfg(MSG_MAX_CLASIFICACIONES);
        return;
      }
      const vistos = new Set();
      for (const c of clasificacionesCfg) {
        if (!c || c.length > 15 || vistos.has(c)) {
          mostrarErrorCfg(MSG_LONGITUD_O_REPETIDOS);
          return;
        }
        vistos.add(c);
      }

      let rangoFechaRelativo = null;
      if ($("cfg-usar-rango").checked) {
        const rawCant = $("cfg-rango-cantidad").value.trim();
        const cant = Number(rawCant);
        const unidad = $("cfg-rango-unidad").value.trim().toUpperCase();
        if (
            !rawCant ||
            !Number.isInteger(cant) ||
            cant <= 0 ||
            (unidad !== "MESES" && unidad !== "ANOS")
        ) {
          mostrarToastHu10("alerta", MSG_RANGO_INVALIDO);
          return;
        }
        rangoFechaRelativo = { cantidad: cant, unidad };
      }

      const boton = $("cfg-guardar-btn");
      const estado = $("cfg-estado");
      const salida = $("cfg-resultado");
      boton.disabled = true;
      cargando(estado, "Guardando criterios de búsqueda…");

      try {
        const r = await llamar("/patentes/configuracion/criterios-busqueda", {
          metodo: "PUT",
          cuerpo: {
            clasificaciones: [...clasificacionesCfg],
            rangoFechaRelativo,
          },
        });
        estado.replaceChildren();
        const rangoTexto = r.rangoFechaRelativo
            ? `${r.rangoFechaRelativo.cantidad} ${r.rangoFechaRelativo.unidad}`
            : "Sin límite de fecha";
        salida.replaceChildren(
            el(
                "dl",
                { class: "detalle tarjeta" },
                el("dt", {}, "clasificaciones"),
                el("dd", {}, (r.clasificaciones || []).join(", ") || "—"),
                el("dt", {}, "rangoFechaRelativo"),
                el("dd", {}, rangoTexto),
                el("dt", {}, "fechaVigencia"),
                el("dd", {}, r.fechaVigencia || "—"),
                el("dt", {}, "mensaje"),
                el(
                    "dd",
                    {},
                    r.mensaje ||
                    "Configuración de criterios de búsqueda actualizada correctamente",
                ),
            ),
        );
        mostrarToastHu10(
            "ok",
            r.mensaje ||
            "Configuración de criterios de búsqueda actualizada correctamente",
        );
      } catch (e) {
        if (e.estado === 401) return;
        estado.replaceChildren();
        const d = describirError(e);
        const msg =
            e.estado >= 500
                ? MSG_ERROR_PERSISTENCIA
                : e.message || MSG_RANGO_INVALIDO;
        mostrarToastHu10(e.estado >= 500 ? "error" : "alerta", msg);
        if (d.traceId) {
          const caja = el("div");
          estado.replaceChildren(caja);
          mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
        }
      } finally {
        boton.disabled = false;
      }
    });
  }

  renderizarClasificaciones();

  /* ---------- HU-09: descarte de un conflicto como falso positivo ---------- */
  const MOTIVO_MINIMO = 10;
  const MOTIVO_MAXIMO = 500;
  const MSG_MOTIVO_MINIMO =
      "El motivo de descarte es obligatorio y debe tener al menos 10 caracteres";
  const MSG_MOTIVO_MAXIMO =
      "El motivo de descarte no puede superar los 500 caracteres";

  let temporizadorToast = null;

  /* Toast verde de éxito (PB HU-09, 3.3); reutilizable por otras vistas. */
  function mostrarToast(mensaje) {
    const toast = $("toast");
    toast.textContent = mensaje;
    toast.className = "toast ok";
    toast.hidden = false;
    clearTimeout(temporizadorToast);
    temporizadorToast = setTimeout(() => (toast.hidden = true), 4000);
  }

  let descarteActual = null;

  function marcarErrorMotivo(mensaje) {
    const motivo = $("descarte-motivo");
    const error = $("descarte-error-campo");
    motivo.setAttribute("aria-invalid", mensaje ? "true" : "false");
    error.textContent = mensaje || "";
    error.hidden = !mensaje;
  }

  function validarMotivo(texto) {
    if (texto.length < MOTIVO_MINIMO) return MSG_MOTIVO_MINIMO;
    if (texto.length > MOTIVO_MAXIMO) return MSG_MOTIVO_MAXIMO;
    return null;
  }

  /**
   * Abre el modal de descarte (PB HU-09, 1). La ficha de HU-08 lo llama desde el botón «Descartar Conflicto»
   * cuando el conflicto está DETECTADO; alTerminar(respuesta) recibe el 200 para actualizar la ficha.
   */
  function abrirDescarte(conflictoId, alTerminar) {
    descarteActual = { conflictoId: String(conflictoId), alTerminar };
    $("descarte-conflicto").textContent = descarteActual.conflictoId;
    $("descarte-motivo").value = "";
    $("descarte-contador").textContent = "0 / " + MOTIVO_MAXIMO;
    $("descarte-estado").replaceChildren();
    $("descarte-confirmar").disabled = false;
    marcarErrorMotivo(null);
    $("descarte-dialogo").showModal();
    $("descarte-motivo").focus();
  }

  function cerrarDescarte() {
    descarteActual = null;
    $("descarte-dialogo").close();
  }

  $("descarte-motivo").addEventListener("input", (ev) => {
    $("descarte-contador").textContent =
        ev.target.value.length + " / " + MOTIVO_MAXIMO;
    if ($("descarte-motivo").getAttribute("aria-invalid") === "true")
      marcarErrorMotivo(validarMotivo(ev.target.value.trim()));
  });

  $("descarte-cancelar").addEventListener("click", cerrarDescarte);
  $("descarte-dialogo").addEventListener("close", () => (descarteActual = null));

  $("descarte-form").addEventListener("submit", async (ev) => {
    ev.preventDefault();
    if (!descarteActual) return;
    const motivo = $("descarte-motivo").value.trim();
    const invalido = validarMotivo(motivo);
    marcarErrorMotivo(invalido);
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
      const r = await llamar(
          "/patentes/conflictos/" + encodeURIComponent(conflictoId) + "/descarte",
          { metodo: "PATCH", cuerpo: { motivoDescarte: motivo } },
      );
      cerrarDescarte();
      mostrarToast(r.mensaje || "Conflicto descartado correctamente");
      if (typeof alTerminar === "function") alTerminar(r);
    } catch (e) {
      if (e.estado === 401) {
        cerrarDescarte();
        return;
      }
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
    } finally {
      boton.disabled = false;
    }
  });

  /* ---------- HU-08: ficha técnica de la patente en conflicto ---------- */
  const RUTA_FICHA = /^#conflicto\/(\d{6})$/;
  const ESTADOS_CONFLICTO_FICHA = {
    DETECTADO: ["Detectado", "error"],
    DESCARTADO: ["Descartado", "neutro"],
  };
  const VIGENCIA_PATENTE = {
    CONCEDIDA: ["Concedida", "ok"],
    EN_TRAMITE: ["En trámite", "alerta"],
    EXPIRADA: ["Expirada", "neutro"],
  };

  let fichaActual = null;

  function insigniaDe(catalogo, valor) {
    const [texto, clase] = catalogo[valor] || [valor || "—", "neutro"];
    return insignia(texto, clase);
  }

  function seccionFicha(titulo, filas) {
    const dl = el("dl", { class: "detalle" });
    for (const [etiqueta, valor] of filas)
      dl.append(el("dt", {}, etiqueta), el("dd", {}, valor ?? "—"));
    return el("section", { class: "ficha-seccion" }, el("h3", {}, titulo), dl);
  }

  /* PB HU-08, 3.6: datos de la patente, del conflicto y, si aplica, del descarte. */
  function pintarFicha(f) {
    const reivindicaciones = (f.reivindicaciones || []).length
      ? el("ul", { class: "reivindicaciones" }, ...f.reivindicaciones.map((r) => el("li", {}, r)))
      : "—";
    const secciones = [
      seccionFicha("Datos de la patente", [
        ["Patente", f.patenteId],
        ["Título", f.tituloPatente],
        ["Tipo de producto", f.tipoProducto],
        ["Estado de la patente", insigniaDe(VIGENCIA_PATENTE, f.estadoPatente)],
        ["Fecha de solicitud", fmtFecha(f.fechaSolicitud)],
        ["Fecha de concesión", fmtFecha(f.fechaConcesion)],
        ["Fecha de vencimiento", fmtFecha(f.fechaVencimiento)],
        ["Jurisdicción", f.jurisdiccion],
        ["Resumen", f.resumen],
        ["Reivindicaciones", reivindicaciones],
      ]),
      seccionFicha("Datos del conflicto", [
        ["Conflicto", f.conflictoId],
        ["Fórmula", f.formulaId],
        ["Estado", insigniaDe(ESTADOS_CONFLICTO_FICHA, f.estadoConflicto)],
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

    // PB HU-08, 3.6 y HU-09, 1: «Descartar Conflicto» solo si está DETECTADO (y solo un ADMINISTRADOR puede).
    const sesion = leerSesion();
    $("ficha-descartar").hidden = !(
      f.estadoConflicto === "DETECTADO" && sesion && sesion.role === "ADMINISTRADOR"
    );
  }

  async function cargarFicha(conflictoId) {
    const estado = $("ficha-estado");
    $("ficha-contenido").replaceChildren();
    $("ficha-descartar").hidden = true;
    $("ficha-volver").hidden = true;
    cargando(estado, "Cargando la ficha de la patente…");
    try {
      const f = await llamar("/patentes/conflictos/" + encodeURIComponent(conflictoId));
      if (fichaActual !== conflictoId) return; // se cerró o se abrió otra mientras cargaba
      estado.replaceChildren();
      pintarFicha(f);
    } catch (e) {
      if (e.estado === 401) {
        cerrarFicha();
        return;
      }
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle, d.traceId);
      // PB HU-08, 4.2: el 404 ofrece volver al listado de conflictos (HU-07).
      $("ficha-volver").hidden = e.estado !== 404;
    }
  }

  function abrirFicha(conflictoId) {
    if (!leerSesion()) return;
    fichaActual = conflictoId;
    const dialogo = $("ficha-dialogo");
    if (!dialogo.open) dialogo.showModal();
    cargarFicha(conflictoId);
  }

  function cerrarFicha() {
    const dialogo = $("ficha-dialogo");
    if (dialogo.open) dialogo.close();
  }

  /* Al cerrar se quita #conflicto/{id} de la URL, para que la misma fila se pueda volver a abrir. */
  $("ficha-dialogo").addEventListener("close", () => {
    fichaActual = null;
    if (RUTA_FICHA.test(location.hash))
      history.replaceState(null, "", location.pathname + location.search);
  });
  $("ficha-cerrar").addEventListener("click", cerrarFicha);
  $("ficha-volver").addEventListener("click", () => {
    cerrarFicha();
    if ($("pantalla-conflictos")) irA("conflictos");
  });
  $("ficha-descartar").addEventListener("click", () => {
    const conflictoId = fichaActual;
    if (conflictoId)
      abrirDescarte(conflictoId, () => {
        if (fichaActual === conflictoId) cargarFicha(conflictoId);
      });
  });

  function abrirFichaDesdeRuta() {
    const m = RUTA_FICHA.exec(location.hash);
    if (m) abrirFicha(m[1]);
  }
  window.addEventListener("hashchange", abrirFichaDesdeRuta);

  /* PB HU-08, 1: un clic en cualquier parte de la fila abre la ficha (las tablas de HU-02, HU-04 y HU-07 enlazan
     cada fila con #conflicto/{id}). */
  document.addEventListener("click", (ev) => {
    if (ev.target.closest("a, button")) return;
    const enlace = ev.target.closest("tr")?.querySelector("a.enlace-conflicto");
    if (enlace) location.hash = enlace.getAttribute("href");
  });

  /* Para probar los modales desde la consola: PatentSweep.abrirFicha("100001"), PatentSweep.abrirDescarte("100001"). */
  window.PatentSweep = Object.freeze({ abrirFicha, abrirDescarte });

  /* ---------- Arranque ---------- */
  const sesion = leerSesion();
  if (sesion) {
    mostrarApp(sesion);
    abrirFichaDesdeRuta();
  } else mostrarLogin();
})();
