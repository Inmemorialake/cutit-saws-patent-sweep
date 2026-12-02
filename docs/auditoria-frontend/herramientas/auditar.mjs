// Auditoría de la GUI de Patent Sweep con Chrome headless (CDP) + axe-core. Lee la clave del .env sin imprimirla.
import { spawn } from "node:child_process";
import { readFileSync, writeFileSync, mkdtempSync, mkdirSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const [envPath, salida, axePath] = process.argv.slice(2);
mkdirSync(join(salida, "capturas"), { recursive: true });
const AXE = readFileSync(axePath, "utf8");
const env = Object.fromEntries(readFileSync(envPath, "utf8").split("\n").filter((l) => /^[A-Z_]+=/.test(l))
  .map((l) => [l.split("=")[0], l.slice(l.indexOf("=") + 1).replace(/^["']|["']$/g, "")]));
const BASE = "http://localhost:8085/";
const perfil = mkdtempSync(join(tmpdir(), "cdp-"));
const chrome = spawn("google-chrome-stable", ["--headless=new", "--remote-debugging-port=9334", `--user-data-dir=${perfil}`,
  "--no-first-run", "--window-size=1366,900", "about:blank"], { stdio: "ignore" });
const esperar = (ms) => new Promise((r) => setTimeout(r, ms));
let ws;
for (let i = 0; i < 40 && !ws; i++) {
  try { ws = (await (await fetch("http://127.0.0.1:9334/json")).json()).find((x) => x.type === "page").webSocketDebuggerUrl; }
  catch { await esperar(250); }
}
const sock = new WebSocket(ws); await new Promise((r) => (sock.onopen = r));
let n = 0; const pend = new Map(); const consola = [];
sock.onmessage = (m) => { const d = JSON.parse(m.data);
  if (d.id && pend.has(d.id)) { pend.get(d.id)(d); pend.delete(d.id); }
  if (d.method === "Runtime.exceptionThrown") consola.push("EXCEPCIÓN: " + (d.params.exceptionDetails.exception?.description || d.params.exceptionDetails.text));
  if (d.method === "Runtime.consoleAPICalled" && ["error", "warning"].includes(d.params.type)) consola.push(d.params.type + ": " + d.params.args.map((a) => a.value ?? a.description).join(" "));
  if (d.method === "Log.entryAdded" && ["error", "warning"].includes(d.params.entry.level)) consola.push("log " + d.params.entry.level + ": " + d.params.entry.text + " " + (d.params.entry.url || ""));
};
const cdp = (method, params = {}) => new Promise((r) => { const k = ++n; pend.set(k, r); sock.send(JSON.stringify({ id: k, method, params })); });
const js = async (expr) => { const r = await cdp("Runtime.evaluate", { expression: expr, awaitPromise: true, returnByValue: true });
  if (r.result.exceptionDetails) throw new Error(expr.slice(0, 80) + " → " + r.result.exceptionDetails.exception?.description); return r.result.result.value; };
const foto = async (nombre, completa = false) => {
  const p = { format: "png" };
  if (completa) { const m = await cdp("Page.getLayoutMetrics"); p.clip = { x: 0, y: 0, width: m.result.cssContentSize.width, height: Math.min(m.result.cssContentSize.height, 4000), scale: 1 }; p.captureBeyondViewport = true; }
  writeFileSync(join(salida, "capturas", nombre + ".png"), Buffer.from((await cdp("Page.captureScreenshot", p)).result.data, "base64"));
};
const viewport = (w, h) => cdp("Emulation.setDeviceMetricsOverride", { width: w, height: h, deviceScaleFactor: 1, mobile: w < 600 });
const tecla = async (key, code, keyCode, shift = false) => {
  const mod = shift ? 8 : 0;
  await cdp("Input.dispatchKeyEvent", { type: "keyDown", key, code, windowsVirtualKeyCode: keyCode, modifiers: mod });
  await cdp("Input.dispatchKeyEvent", { type: "keyUp", key, code, windowsVirtualKeyCode: keyCode, modifiers: mod });
};
const informe = { axe: {}, consola, comprobaciones: {} };
const axe = async (estado, opciones = {}) => {
  if (!(await js("typeof axe !== 'undefined'"))) await js(AXE);
  const r = await js(`axe.run(document, { runOnly: { type: "tag", values: ["wcag2a","wcag2aa","wcag21a","wcag21aa","wcag22aa","best-practice"] }, resultTypes: ["violations","incomplete"] ${opciones.extra || ""} })
    .then(r => ({ violations: r.violations.map(v => ({ id: v.id, impact: v.impact, tags: v.tags.filter(t => /wcag\\d|best/.test(t)), help: v.help, nodos: v.nodes.length,
      ejemplos: v.nodes.slice(0, 4).map(x => ({ target: x.target.join(" "), resumen: x.failureSummary.split("\\n").slice(0,3).join(" ") })) })),
      incompletos: r.incomplete.map(v => ({ id: v.id, nodos: v.nodes.length, ejemplos: v.nodes.slice(0,3).map(x => x.target.join(" ")) })) }))`);
  informe.axe[estado] = r;
};
const ir = async (vista) => { await js(`document.querySelector('.nav-btn[data-vista="${vista}"]').click()`); await esperar(900); };

await cdp("Runtime.enable"); await cdp("Page.enable"); await cdp("Log.enable");
// Registra las violaciones de la Content-Security-Policy desde antes de cargar la página.
await cdp("Page.addScriptToEvaluateOnNewDocument", { source: "window.__csp = []; document.addEventListener('securitypolicyviolation', (e) => window.__csp.push(e.violatedDirective + ' ' + e.blockedURI));" });
await viewport(1366, 900);
await cdp("Page.navigate", { url: BASE }); await esperar(1500);

// ---------- Login ----------
await axe("login");
await foto("01-login");
informe.comprobaciones.login = await js(`({ titulo: document.title, h1: document.querySelectorAll("h1").length,
  saltoAlContenido: !!document.querySelector('a[href^="#"]:first-child'), favicon: !!document.querySelector('link[rel~="icon"]') })`);
await js(`document.getElementById("login-usuario").value="x"; document.getElementById("login-clave").value="incorrecta"; document.getElementById("login-boton").click()`);
await esperar(1200);
informe.comprobaciones.loginFallido = await js(`({ aviso: document.getElementById("login-aviso").innerText, foco: document.activeElement.id,
  claveConservada: document.getElementById("login-clave").value.length > 0 })`);
await axe("login-error"); await foto("02-login-error");
await js(`document.getElementById("login-usuario").value=${JSON.stringify(env.ADMIN_USUARIO)}; document.getElementById("login-clave").value=${JSON.stringify(env.ADMIN_CLAVE)}; document.getElementById("login-boton").click()`);
await esperar(1800);

// ---------- Estructura general ----------
informe.comprobaciones.estructura = await js(`({
  titulo: document.title, mainsVisibles: [...document.querySelectorAll("main")].filter(m => m.offsetParent || m.getClientRects().length).length,
  mainsTotales: document.querySelectorAll("main").length, h1Visibles: [...document.querySelectorAll("h1")].filter(h => h.getClientRects().length).length,
  landmarks: [...document.querySelectorAll("main,nav,aside,header,footer,[role=region]")].filter(e => e.getClientRects().length).map(e => e.tagName.toLowerCase() + (e.getAttribute("aria-label") ? "[" + e.getAttribute("aria-label") + "]" : "")),
  navActivoAriaCurrent: [...document.querySelectorAll(".nav-btn[aria-current]")].map(b => b.innerText + "=" + b.getAttribute("aria-current")),
  focoInicial: document.activeElement.id, sesionInfo: document.getElementById("sesion-info").innerText })`);

// ---------- HU-02 ----------
await axe("busqueda-vacia"); await foto("03-busqueda");
await js(`document.getElementById("busqueda-formula").value="abc"; document.getElementById("busqueda-boton").click()`); await esperar(400);
informe.comprobaciones.errorCampo = await js(`(() => { const i = document.getElementById("busqueda-formula"); return { ariaInvalid: i.getAttribute("aria-invalid"),
  describedby: i.getAttribute("aria-describedby"), errorVisible: !document.getElementById("busqueda-error-campo").hidden, foco: document.activeElement.id,
  errorAlineacion: getComputedStyle(document.getElementById("busqueda-error-campo")).textAlign }; })()`);
await axe("busqueda-error-campo");
await js(`document.getElementById("busqueda-formula").value="form-001"; document.getElementById("busqueda-boton").click()`); await esperar(2500);
await axe("busqueda-resultado"); await foto("04-busqueda-resultado", true);
informe.comprobaciones.tablaBusqueda = await js(`({ cabeceras: [...document.querySelectorAll("#busqueda-resultado th")].map(t => t.innerText),
  caption: !!document.querySelector("#busqueda-resultado caption"), focoTrasBuscar: document.activeElement.id,
  aviso: document.getElementById("busqueda-resultado").innerText.slice(0, 200) })`);

// ---------- HU-05 ----------
await ir("historial");
await js(`document.getElementById("historial-formula").value="form-001"; document.getElementById("historial-boton").click()`); await esperar(1800);
await axe("historial-resultado"); await foto("05-historial", true);
informe.comprobaciones.historial = await js(`({ cabeceras: [...document.querySelectorAll("#historial-resultado th")].map(t => t.innerText),
  paginacion: document.querySelector("#historial-resultado .paginacion")?.innerText, primeraFecha: document.querySelector("#historial-resultado td")?.innerText })`);

// ---------- HU-04 ----------
await ir("estado");
await js(`document.getElementById("estado-formula").value="form-002"; document.getElementById("estado-boton").click()`); await esperar(1800);
await axe("estado-resultado"); await foto("06-estado", true);
informe.comprobaciones.estado = await js(`({ etiquetas: [...document.querySelectorAll("#estado-resultado dt")].map(t => t.innerText),
  valores: [...document.querySelectorAll("#estado-resultado dd")].map(t => t.innerText), titulo: document.title, anuncio: document.getElementById("estado-estado").innerText,
  h3: [...document.querySelectorAll("#estado-resultado h3")].map(h => h.innerText) })`);

// ---------- HU-07 ----------
await ir("conflictos"); await esperar(800);
await axe("conflictos"); await foto("07-conflictos", true);
informe.comprobaciones.conflictos = await js(`(() => { const fila = document.querySelector("#conflictos-resultado tr.fila-clic");
  return { filas: document.querySelectorAll("#conflictos-resultado tbody tr").length, cursorFila: fila && getComputedStyle(fila).cursor,
  filaTabindex: fila && fila.getAttribute("tabindex"), cabeceraOrden: document.querySelector("button.th-orden") && getComputedStyle(document.querySelector("button.th-orden")).backgroundColor,
  ariaSort: [...document.querySelectorAll("#conflictos-resultado th[aria-sort]")].map(t => t.innerText + "=" + t.getAttribute("aria-sort")),
  paginacionBotonesSinNombre: [...document.querySelectorAll("#conflictos-resultado .paginacion button")].map(b => b.getAttribute("aria-label")),
  focoTrasCargar: document.activeElement.id || document.activeElement.tagName }; })()`);

// ---------- Teclado en la vista de conflictos ----------
await js(`document.activeElement.blur(); window.scrollTo(0,0)`);
await js(`document.body.focus()`);
const recorrido = [];
for (let i = 0; i < 30; i++) {
  await tecla("Tab", "Tab", 9);
  recorrido.push(await js(`(() => { const e = document.activeElement; const cs = getComputedStyle(e);
    return (e.id ? "#" + e.id : e.tagName.toLowerCase() + (e.className ? "." + String(e.className).split(" ")[0] : "")) + " «" + (e.innerText || e.value || e.getAttribute("aria-label") || "").trim().slice(0, 30) + "» foco=" + (cs.outlineStyle !== "none" && cs.outlineWidth !== "0px" ? "visible" : (cs.boxShadow !== "none" ? "sombra" : "NO VISIBLE")); })()`));
}
informe.comprobaciones.recorridoTeclado = recorrido;

// ---------- Ficha (HU-08) y descarte (HU-09) ----------
const id = await js(`document.querySelector("#conflictos-resultado a.enlace-conflicto")?.getAttribute("href")`);
informe.comprobaciones.fichaId = id;
if (id) {
  await js(`document.querySelector("#conflictos-resultado a.enlace-conflicto").focus()`);
  await js(`document.querySelector("#conflictos-resultado a.enlace-conflicto").click()`); await esperar(1500);
  await axe("ficha"); await foto("08-ficha");
  informe.comprobaciones.ficha = await js(`(() => { const d = document.getElementById("ficha-dialogo"); const r = d.getBoundingClientRect();
    return { abierto: d.open, ancho: Math.round(r.width), alto: Math.round(r.height), maxHeight: getComputedStyle(d).maxHeight, anchoCssEsperado: "min(48rem, 100vw-2rem)",
      foco: document.activeElement.id || document.activeElement.tagName, scrollInterno: d.scrollHeight > d.clientHeight,
      h3: [...d.querySelectorAll("h3")].map(h => getComputedStyle(h).color + " " + getComputedStyle(h).fontSize) }; })()`);
  await tecla("Escape", "Escape", 27); await esperar(400);
  informe.comprobaciones.fichaEscape = await js(`({ abierto: document.getElementById("ficha-dialogo").open, focoTrasCerrar: document.activeElement.className || document.activeElement.tagName, hash: location.hash })`);
  // Abrir el descarte sin confirmarlo
  await js(`location.hash = ${JSON.stringify(id)}`); await esperar(1500);
  const puedeDescartar = await js(`!document.getElementById("ficha-descartar").hidden`);
  informe.comprobaciones.descarteDisponible = puedeDescartar;
  await js(`PatentSweep.abrirDescarte("999999")`); await esperar(500);
  await js(`document.getElementById("descarte-confirmar").click()`); await esperar(300);
  await axe("descarte-error"); await foto("09-descarte");
  informe.comprobaciones.descarte = await js(`({ foco: document.activeElement.id, ariaInvalid: document.getElementById("descarte-motivo").getAttribute("aria-invalid"),
    error: document.getElementById("descarte-error-campo").innerText, dosModalesAbiertos: document.getElementById("ficha-dialogo").open && document.getElementById("descarte-dialogo").open })`);
  await js(`document.getElementById("descarte-cancelar").click()`); await esperar(200);
  await js(`document.getElementById("ficha-cerrar").click()`); await esperar(300);
}

// ---------- Configuración + toasts ----------
await ir("configuracion");
await axe("configuracion");
await js(`document.getElementById("frec-guardar-btn").click()`); await esperar(300);
informe.comprobaciones.toastFrecuencia = await js(`(() => { const t = document.querySelector("#toast-contenedor .toast"); return t && { role: t.getAttribute("role"),
  texto: t.innerText, contenedorLive: document.getElementById("toast-contenedor").getAttribute("aria-live"), foco: document.activeElement.id,
  errorJuntoAlCampo: !!document.querySelector("#form-frecuencia .error-campo:not([hidden])"), ariaInvalid: document.getElementById("frec-valor").getAttribute("aria-invalid") }; })()`);
await axe("configuracion-toast"); await foto("10-configuracion", true);
await js(`document.getElementById("cfg-clasificacion-input").value="B27B 17/00"; document.getElementById("cfg-agregar-btn").click()`); await esperar(200);
informe.comprobaciones.chips = await js(`[...document.querySelectorAll(".chip-quitar")].map(b => { const r = b.getBoundingClientRect(); return { label: b.getAttribute("aria-label"), w: Math.round(r.width), h: Math.round(r.height) }; })`);

// ---------- Tamaño de objetivos (WCAG 2.5.8, mínimo 24×24) ----------
informe.comprobaciones.objetivosChicos = await js(`[...document.querySelectorAll("button,a,input,select,textarea")].filter(e => e.getClientRects().length)
  .map(e => { const r = e.getBoundingClientRect(); return { e: (e.id ? "#" + e.id : e.tagName.toLowerCase() + "." + e.className), w: Math.round(r.width), h: Math.round(r.height) }; })
  .filter(x => x.w < 24 || x.h < 24)`);

// ---------- CSS: reglas que quedaron dentro del bloque sin cerrar ----------
informe.comprobaciones.css = await js(`(() => { const hoja = [...document.styleSheets].find(s => (s.href || "").includes("estilos.css"));
  const top = [...hoja.cssRules].map(r => r.selectorText || r.cssText.slice(0, 40));
  const ultima = [...hoja.cssRules].at(-1);
  return { reglasDeNivelSuperior: hoja.cssRules.length, ultimaRegla: ultima.selectorText,
    anidadasEnUltima: ultima.cssRules ? [...ultima.cssRules].map(r => r.selectorText || r.cssText.slice(0, 50)) : [] }; })()`);

// ---------- Responsive ----------
const anchos = [320, 375, 768, 1024];
informe.comprobaciones.responsive = {};
for (const w of anchos) {
  await viewport(w, 800); await ir("conflictos"); await esperar(600);
  informe.comprobaciones.responsive[w] = await js(`({ desbordeHorizontal: document.documentElement.scrollWidth - window.innerWidth,
    columnasApp: getComputedStyle(document.querySelector(".app")).gridTemplateColumns, menuDireccion: getComputedStyle(document.querySelector(".menu")).flexDirection,
    lateralAlto: Math.round(document.querySelector(".lateral").getBoundingClientRect().height), barraAlto: Math.round(document.querySelector(".barra").getBoundingClientRect().height) })`);
  await foto(`11-conflictos-${w}px`, true);
}
await viewport(375, 800); await ir("configuracion"); await foto("12-configuracion-375px", true);
await viewport(1366, 900);

// ---------- Modo oscuro ----------
await cdp("Emulation.setEmulatedMedia", { features: [{ name: "prefers-color-scheme", value: "dark" }] });
await ir("conflictos"); await esperar(500);
await axe("oscuro-conflictos"); await foto("13-oscuro-conflictos", true);
await js(`document.getElementById("frec-valor") && document.querySelector('.nav-btn[data-vista="configuracion"]').click()`); await esperar(500);
await js(`document.getElementById("frec-guardar-btn").click()`); await esperar(300);
await axe("oscuro-configuracion-toast"); await foto("14-oscuro-configuracion");
await cdp("Emulation.setEmulatedMedia", { features: [{ name: "prefers-color-scheme", value: "light" }] });

// ---------- Movimiento reducido ----------
await cdp("Emulation.setEmulatedMedia", { features: [{ name: "prefers-reduced-motion", value: "reduce" }] });
informe.comprobaciones.movimientoReducido = await js(`(() => { const s = document.createElement("span"); s.className = "spinner"; document.body.append(s);
  const d = getComputedStyle(s).animationDuration; s.remove(); return d; })()`);

// ---------- CSP y títulos ----------
informe.comprobaciones.cspViolaciones = await js("window.__csp || []");
informe.comprobaciones.titulos = {};
for (const v of ["busqueda", "historial", "estado", "conflictos", "configuracion"]) { await ir(v); informe.comprobaciones.titulos[v] = await js("document.title + ' | foco=' + (document.activeElement.id || document.activeElement.tagName) + ' | hash=' + location.hash"); }

// ---------- Sesión ----------
informe.comprobaciones.sesion = await js(`({ almacenamiento: Object.keys(sessionStorage), localStorage: Object.keys(localStorage),
  globalExpuesto: typeof window.PatentSweep, cookies: document.cookie })`);

writeFileSync(join(salida, "informe.json"), JSON.stringify(informe, null, 2));
console.log("listo:", Object.keys(informe.axe).length, "estados auditados con axe");
sock.close(); chrome.kill();
