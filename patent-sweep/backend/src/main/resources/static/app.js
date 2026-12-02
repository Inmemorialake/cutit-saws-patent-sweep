(() => {
  "use strict";

  /* ---------- Configuración ---------- */
  const API = "/api/v1";
  const CLAVE_SESION = "ps.sesion";
  const FORMATO_FORMULA = /^form-\d{3}$/;
  const MSG_FORMATO =
      "El código de la fórmula es obligatorio y debe tener el formato form-NNN";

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

  const ESTADOS_FORMULA = {
    LIBRE: ["Libre", "ok"],
    CONFLICTO_DETECTADO: ["Conflicto detectado", "error"],
    PENDIENTE_REVISION: ["Pendiente de revisión", "alerta"],
    NO_PROCESADO: ["No procesado", "neutro"],
  };
  const ESTADOS_PATENTE = { CONCEDIDA: "ok", SOLICITADA: "alerta" };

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

  /* ---------- Cliente HTTP (sin exponer PB al presentar) ---------- */
  class ErrorApi extends Error {
    constructor(estado, titulo, detalle) {
      super(detalle || titulo);
      this.estado = estado;
      this.titulo = titulo;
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
    const err = new ErrorApi(resp.status, p.title, p.detail);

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

  function mostrarToast(tipo, mensaje) {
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

  function mostrarAviso(contenedor, tipo, titulo, detalle) {
    contenedor.className = "aviso " + tipo;
    contenedor.replaceChildren(el("strong", {}, titulo));
    if (detalle) contenedor.append(detalle);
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

  function describirError(e) {
    const base = {
      400: ["Solicitud inválida", "alerta"],
      401: ["No autenticado", "error"],
      403: ["Acceso denegado", "error"],
      404: ["Recurso no encontrado", "alerta"],
      409: ["Operación no permitida", "alerta"],
      503: ["Servicio no disponible", "error"],
    }[e.estado] || ["Error", "error"];
    const titulo = base[0];
    let detalle = e.message;
    if (e.estado === 400 && !detalle) detalle = MSG_RANGO_INVALIDO;
    if (e.estado === 403 && (!detalle || detalle === e.titulo))
      detalle = "No tiene permisos para realizar esta operación.";
    if (e.estado === 503 && !detalle)
      detalle =
          "Un servicio externo no respondió. Intente nuevamente en unos minutos.";
    if (e.estado >= 500 && e.estado !== 503)
      detalle = MSG_ERROR_PERSISTENCIA;
    return { titulo, detalle, tipo: base[1] };
  }

  function etiquetaFormulaConsultada(r, formulaId) {
    const nombre =
        r.nombreFormula ||
        r.formulaNombre ||
        r.tituloFormula ||
        (r.formula && (r.formula.nombre || r.formula.titulo));
    return nombre ? `${nombre} (${formulaId})` : formulaId;
  }

  function aspectoConflicto(item) {
    if (item.aspectoConflicto || item.motivo || item.razon) {
      return item.aspectoConflicto || item.motivo || item.razon;
    }
    const partes = [];
    if (item.tipoProducto) partes.push(item.tipoProducto);
    if (item.estadoPatente) partes.push(item.estadoPatente);
    if (item.versionFormula) partes.push(`v${item.versionFormula}`);
    return partes.length > 0 ? partes.join(" · ") : "—";
  }

  /* ---------- Navegación ---------- */
  const VISTAS = ["busqueda", "estado", "configuracion"];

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

    if (vista === "busqueda") $("busqueda-formula").focus();
    else if (vista === "estado") $("estado-formula").focus();
    else if (vista === "configuracion" && $("cfg-clasificacion-input"))
      $("cfg-clasificacion-input").focus();
  }

  function limpiarResultados() {
    for (const id of [
      "busqueda-estado",
      "busqueda-resultado",
      "estado-estado",
      "estado-resultado",
      "cfg-estado",
      "cfg-resultado",
    ]) {
      if ($(id)) $(id).replaceChildren();
    }
    for (const id of [
      "busqueda-error-campo",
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
      const d = describirError(e);
      mostrarAviso(
          aviso,
          "error",
          e.estado === 401 ? "Credenciales incorrectas" : d.titulo,
          e.estado === 401 ? "Verifique su usuario y contraseña." : d.detalle,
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
  function validarFormula(input, errorEl) {
    const valor = input.value.trim();
    const ok = FORMATO_FORMULA.test(valor);
    input.setAttribute("aria-invalid", String(!ok));
    errorEl.hidden = ok;
    errorEl.textContent = ok ? "" : MSG_FORMATO;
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
      if (e.estado === 401) return;
      const d = describirError(e);
      const caja = el("div");
      estado.replaceChildren(caja);
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle);
    } finally {
      boton.disabled = false;
    }
  });

  function enlaceConflicto(conflictoId, texto) {
    return el(
        "a",
        { href: "#conflicto/" + conflictoId, class: "enlace-conflicto" },
        texto,
    );
  }

  function pintarBusqueda(r, salida, formulaId) {
    salida.append(
        el(
            "p",
            { class: "resumen" },
            "Fórmula consultada: ",
            el("strong", {}, etiquetaFormulaConsultada(r, formulaId)),
        ),
    );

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
      "aspectoConflicto",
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
                    el("td", { class: "ancho" }, aspectoConflicto(c)),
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
    const cols = [
      "conflictoId",
      "tituloPatente",
      "aspectoConflicto",
      "fechaDeteccion",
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
                    el("td", { class: "ancho" }, aspectoConflicto(a)),
                    el("td", {}, fmtFechaHora(a.fechaDeteccion)),
                ),
            ),
        ),
    );
    salida.append(el("div", { class: "tabla-wrap" }, tabla));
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
              el("dt", {}, "formulaConsultada"),
              el("dd", {}, etiquetaFormulaConsultada(r, r.formulaId || formulaId)),
              el("dt", {}, "estado"),
              el("dd", {}, insignia(texto, clase)),
              el("dt", {}, "fechaUltimaRevision"),
              el("dd", {}, fmtFechaHora(r.fechaUltimaRevision)),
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
      mostrarAviso(caja, d.tipo, d.titulo, d.detalle);
    } finally {
      boton.disabled = false;
    }
  });

  /* ---------- HU-10: Configuración de Barrido > Criterios de búsqueda ---------- */
  let clasificacionesCfg = [];

  function mostrarErrorCfg(mensaje) {
    const errEl = $("cfg-error-campo");
    if (!errEl) return;
    errEl.textContent = mensaje;
    errEl.hidden = false;
    $("cfg-clasificacion-input").setAttribute("aria-invalid", "true");
    mostrarToast("alerta", mensaje);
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
          mostrarToast("alerta", MSG_RANGO_INVALIDO);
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
        mostrarToast(
            "ok",
            r.mensaje ||
            "Configuración de criterios de búsqueda actualizada correctamente",
        );
      } catch (e) {
        if (e.estado === 401) return;
        estado.replaceChildren();
        const msg =
            e.estado >= 500
                ? MSG_ERROR_PERSISTENCIA
                : e.message || MSG_RANGO_INVALIDO;
        mostrarToast(e.estado >= 500 ? "error" : "alerta", msg);
      } finally {
        boton.disabled = false;
      }
    });
  }

  renderizarClasificaciones();

  /* ---------- Arranque ---------- */
  const sesion = leerSesion();
  if (sesion) mostrarApp(sesion);
  else mostrarLogin();
})();
