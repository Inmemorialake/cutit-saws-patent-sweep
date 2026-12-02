/*
 * Tema de color (claro, oscuro o el del sistema). Se carga en el <head>, antes de pintar, para que la página no
 * aparezca un instante con el tema equivocado. Es un archivo aparte porque la CSP no permite scripts en línea.
 * La elección se guarda en localStorage (no es un dato sensible); «Sistema» sigue a prefers-color-scheme en vivo.
 */
(() => {
  "use strict";
  const CLAVE = "ps.tema";
  const OPCIONES = ["claro", "oscuro", "sistema"];
  const sistemaOscuro = window.matchMedia("(prefers-color-scheme: dark)");

  function preferencia() {
    try {
      const valor = localStorage.getItem(CLAVE);
      return OPCIONES.includes(valor) ? valor : "sistema";
    } catch (_) {
      return "sistema"; // almacenamiento bloqueado: se usa el del sistema
    }
  }

  function aplicar() {
    const elegida = preferencia();
    const raiz = document.documentElement;
    raiz.dataset.tema = elegida === "sistema" ? (sistemaOscuro.matches ? "oscuro" : "claro") : elegida;
    raiz.dataset.preferenciaTema = elegida;
    document.dispatchEvent(new CustomEvent("tema-cambiado", { detail: elegida }));
  }

  function elegir(opcion) {
    if (!OPCIONES.includes(opcion)) return;
    try {
      if (opcion === "sistema") localStorage.removeItem(CLAVE);
      else localStorage.setItem(CLAVE, opcion);
    } catch (_) {
      /* sin almacenamiento: el cambio vale solo para esta página */
    }
    aplicar();
  }

  aplicar();
  sistemaOscuro.addEventListener("change", aplicar);
  window.PatentSweepTema = Object.freeze({ preferencia, elegir });
})();
