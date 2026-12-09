import { spawn } from "node:child_process";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
const [envPath, salida] = process.argv.slice(2);
const env = Object.fromEntries(readFileSync(envPath, "utf8").split("\n").filter((l) => /^[A-Z_]+=/.test(l)).map((l) => [l.split("=")[0], l.slice(l.indexOf("=") + 1)]));
const chrome = spawn("google-chrome-stable", ["--headless=new", "--remote-debugging-port=9335", `--user-data-dir=${mkdtempSync(join(tmpdir(), "cdp-"))}`, "--window-size=1366,900", "about:blank"], { stdio: "ignore" });
const esperar = (ms) => new Promise((r) => setTimeout(r, ms));
let ws; for (let i = 0; i < 40 && !ws; i++) { try { ws = (await (await fetch("http://127.0.0.1:9335/json")).json()).find((x) => x.type === "page").webSocketDebuggerUrl; } catch { await esperar(250); } }
const sock = new WebSocket(ws); await new Promise((r) => (sock.onopen = r));
let n = 0; const pend = new Map(); const errores = [];
sock.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d); pend.delete(d.id); }
  if (d.method === "Runtime.exceptionThrown") errores.push(d.params.exceptionDetails.exception?.description); };
const cdp = (method, params = {}) => new Promise((r) => { const k = ++n; pend.set(k, r); sock.send(JSON.stringify({ id: k, method, params })); });
const js = async (e) => { const r = await cdp("Runtime.evaluate", { expression: e, awaitPromise: true, returnByValue: true }); if (r.result.exceptionDetails) throw new Error(e.slice(0, 60) + " → " + r.result.exceptionDetails.exception?.description); return r.result.result.value; };
const tecla = async (key, code, kc) => { for (const type of ["keyDown", "keyUp"]) await cdp("Input.dispatchKeyEvent", { type, key, code, windowsVirtualKeyCode: kc }); };
const res = {}; const ok = (k, v) => (res[k] = v);
await cdp("Runtime.enable"); await cdp("Page.enable");
await cdp("Page.navigate", { url: "http://localhost:8085/" }); await esperar(1200);
// Enlace de salto en el login
await tecla("Tab", "Tab", 9); await tecla("Enter", "Enter", 13); await esperar(200);
ok("saltarEnLogin", await js(`document.activeElement.id + " hash=" + location.hash`));
await js(`document.getElementById("login-usuario").value=${JSON.stringify(env.ADMIN_USUARIO)}; document.getElementById("login-clave").value=${JSON.stringify(env.ADMIN_CLAVE)}; document.getElementById("login-boton").click()`);
await esperar(1500);
ok("trasLogin", await js(`location.hash + " " + document.title`));
// Enlace de salto en la app
await js(`document.activeElement.blur()`); await js(`document.querySelector(".saltar").focus()`); await tecla("Enter", "Enter", 13); await esperar(200);
ok("saltarEnApp", await js(`document.activeElement.id + " hash=" + location.hash + " vista=" + document.title`));
// FORM-001 en mayúsculas
await js(`document.getElementById("busqueda-formula").value=" FORM-001 "; document.getElementById("busqueda-boton").click()`); await esperar(2500);
ok("formulaMayusculas", await js(`document.getElementById("busqueda-formula").value + " | filas=" + document.querySelectorAll("#busqueda-resultado tbody tr").length + " | anuncio=" + document.getElementById("busqueda-estado").innerText + " | error=" + !document.getElementById("busqueda-error-campo").hidden`));
// Navegación: estado -> conflictos -> filtro -> ficha -> atrás
await js(`document.querySelector('.nav-btn[data-vista="estado"]').click()`); await esperar(500);
await js(`document.querySelector('.nav-btn[data-vista="conflictos"]').click()`); await esperar(1200);
await js(`document.getElementById("conflictos-filtro-formula").value="form-001"; document.getElementById("conflictos-boton").click()`); await esperar(1200);
const filasFiltradas = await js(`document.querySelectorAll("#conflictos-resultado tbody tr").length`);
await js(`document.querySelector("#conflictos-resultado tbody tr td:nth-child(2)").click()`); await esperar(1300);
ok("fichaPorFila", await js(`document.getElementById("ficha-dialogo").open + " " + location.hash + " " + document.title`));
await js(`history.back()`); await esperar(900);
ok("atrasCierraFicha", await js(`"abierta=" + document.getElementById("ficha-dialogo").open + " hash=" + location.hash + " filtro=" + document.getElementById("conflictos-filtro-formula").value + " filas=" + document.querySelectorAll("#conflictos-resultado tbody tr").length + " (antes " + ${filasFiltradas} + ")"`));
await js(`history.back()`); await esperar(900);
ok("atrasVuelveAEstado", await js(`location.hash + " " + document.title`));
await js(`history.forward()`); await esperar(1200);
ok("adelante", await js(`location.hash + " " + document.title`));
// Orden: el foco vuelve al encabezado
await js(`document.querySelector('button.th-orden[data-campo="conflictoId"]').click()`); await esperar(1200);
ok("focoTrasOrdenar", await js(`(document.activeElement.dataset.campo || document.activeElement.tagName) + " aria-sort=" + document.activeElement.closest("th")?.getAttribute("aria-sort")`));
// Recargar conserva la vista
await cdp("Page.reload"); await esperar(1800);
ok("recargarConservaVista", await js(`location.hash + " " + document.title + " visible=" + !document.getElementById("pantalla-conflictos").hidden`));
// HU-06: guardar y restaurar
await js(`location.hash="#/configuracion"`); await esperar(700);
await js(`document.getElementById("frec-valor").value="800"; document.getElementById("frec-unidad").value="HORAS"; document.getElementById("frec-guardar-btn").click()`); await esperar(400);
ok("hu06FueraDeRango", await js(`document.getElementById("frec-error-campo").innerText + " | describedby=" + document.getElementById("frec-valor").getAttribute("aria-describedby") + " | foco=" + document.activeElement.id`));
await js(`document.getElementById("frec-valor").value="1"; document.getElementById("frec-unidad").value="DIAS"; document.getElementById("frec-guardar-btn").click()`); await esperar(1200);
ok("hu06Guardar", await js(`document.getElementById("frec-resultado").innerText.replace(/\\n/g," · ") + " | errorOculto=" + document.getElementById("frec-error-campo").hidden + " | toast=" + document.querySelector("#toast-contenedor .toast")?.innerText.split("\\n")[0]`));
// HU-10: rango inválido y guardado de los valores de producción
await js(`for (const c of ["B27B 17/00"]) { document.getElementById("cfg-clasificacion-input").value=c; document.getElementById("cfg-agregar-btn").click(); }
  document.getElementById("cfg-usar-rango").click(); document.getElementById("cfg-rango-cantidad").value="0"; document.getElementById("cfg-guardar-btn").click()`); await esperar(400);
ok("hu10RangoInvalido", await js(`document.getElementById("cfg-rango-error").innerText + " | foco=" + document.activeElement.id + " | expanded=" + document.getElementById("cfg-usar-rango").getAttribute("aria-expanded")`));
await js(`document.getElementById("cfg-usar-rango").click(); document.getElementById("cfg-guardar-btn").click()`); await esperar(1200);
ok("hu10Guardar", await js(`document.getElementById("cfg-resultado").innerText.replace(/\\n/g," · ")`));
// Quitar un chip: el foco no se pierde
await js(`document.querySelector(".chip-quitar").click()`); await esperar(200);
ok("focoTrasQuitarChip", await js(`document.activeElement.id + " | contador=" + document.getElementById("cfg-contador").innerText`));
// Aviso de sesión: se fuerza un vencimiento a 2 min + 3 s y se recarga
await js(`const s = JSON.parse(sessionStorage.getItem("ps.sesion")); s.expiraEn = Date.now() + 123000; sessionStorage.setItem("ps.sesion", JSON.stringify(s))`);
await cdp("Page.reload"); await esperar(4500);
ok("avisoSesion", await js(`[...document.querySelectorAll("#toast-contenedor .toast")].map(t => t.className + ": " + t.innerText.split("\\n")[0]).join(" / ")`));
// Pausa del toast al pasar el mouse
const toastPausado = await js(`(() => { const t = document.querySelector("#toast-contenedor .toast"); t?.dispatchEvent(new MouseEvent("mouseenter")); return !!t; })()`);
await esperar(9500);
ok("toastSigueConMouseEncima", toastPausado && await js(`!!document.querySelector("#toast-contenedor .toast")`));
writeFileSync(join(salida, "funcional.json"), JSON.stringify({ res, errores }, null, 2));
console.log(JSON.stringify({ res, errores }, null, 2));
sock.close(); chrome.kill();
