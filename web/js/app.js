// Nutri Paws web: las mismas pantallas que la app Android, pensadas para el iPhone.
// Acceso (login, registro, recuperar), Enlazar, Inicio, Horarios, Historial, Ajustes y Mis dispensadores.
// Diferencia con Android: el iPhone no usa el Bluetooth clasico del ESP32, asi que todo va por internet.
import * as L from "./logica.js";
import { crearDatosDemo } from "./demo.js";

const raiz = document.getElementById("app");
const capa = document.getElementById("capa");
const zonaAviso = document.getElementById("aviso");

const params = new URLSearchParams(location.search);
const MODO_DEMO = params.has("demo");

let datos = null;
const vista = {
  pantalla: null,      // clave de la pantalla dibujada
  acceso: "login",     // login | registro
  sub: null,           // null | dispensadores | enlazar
  tab: params.get("tab") || "inicio",
  porcion: L.PORCION_PREDETERMINADA,
  ocupado: false,
  textoBoton: null,    // "Enviando…" / "¡Listo!"
  esperandoDesde: 0,
  esperaTimer: null,
  listaDisp: null,     // filas de Mis dispensadores
};

// ---------- Utilidades ----------

const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
const $ = (sel, el = document) => el.querySelector(sel);
const $$ = (sel, el = document) => [...el.querySelectorAll(sel)];

const ICONOS = {
  huella: '<svg viewBox="0 0 24 24" fill="currentColor"><ellipse cx="6.2" cy="10.2" rx="2.1" ry="2.7"/><ellipse cx="10" cy="6.3" rx="2.1" ry="2.8"/><ellipse cx="14.4" cy="6.3" rx="2.1" ry="2.8"/><ellipse cx="18.1" cy="10.2" rx="2.1" ry="2.7"/><path d="M12.2 11.4c-2.6 0-5.4 3.6-5.4 6 0 1.6 1.2 2.4 2.6 2.4 1.2 0 1.8-.6 2.8-.6s1.6.6 2.8.6c1.4 0 2.6-.8 2.6-2.4 0-2.4-2.8-6-5.4-6z"/></svg>',
  inicio: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z"/></svg>',
  horarios: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>',
  historial: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M8 6h13M8 12h13M8 18h13"/><circle cx="3.5" cy="6" r="1"/><circle cx="3.5" cy="12" r="1"/><circle cx="3.5" cy="18" r="1"/></svg>',
  ajustes: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/></svg>',
  wifi: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M2 8.8a15 15 0 0 1 20 0M5 12.4a10 10 0 0 1 14 0M8.5 15.9a5 5 0 0 1 7 0"/><circle cx="12" cy="19.5" r="1" fill="currentColor"/></svg>',
  bluetooth: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m7 7 10 10-5 5V2l5 5L7 17"/></svg>',
  usb: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2v15M8 6l4-4 4 4M7 11v2l5 3M17 9v3l-5 3"/><circle cx="12" cy="19.5" r="2"/></svg>',
  mas: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>',
  atras: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 18l-6-6 6-6"/></svg>',
  flecha: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18l6-6-6-6"/></svg>',
  basura: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"/></svg>',
  grupo: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="9" cy="8" r="3.2"/><path d="M3 20c0-3.3 2.7-5.5 6-5.5s6 2.2 6 5.5"/><circle cx="17" cy="9" r="2.4"/><path d="M16.5 14.6c2.6.2 4.5 2.2 4.5 5"/></svg>',
  candado: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg>',
  salir: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/></svg>',
  editar: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 20h9M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/></svg>',
  info: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/></svg>',
  compartir: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3v12M8 7l4-4 4 4M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7"/></svg>',
};

function aviso(texto, accion = null, ms = 4000) {
  zonaAviso.innerHTML = `<div class="tostada"><span>${esc(texto)}</span>${accion ? `<button>${esc(accion.texto)}</button>` : ""}</div>`;
  if (accion) $("button", zonaAviso).onclick = () => { zonaAviso.innerHTML = ""; accion.fn(); };
  clearTimeout(aviso.t);
  aviso.t = setTimeout(() => { zonaAviso.innerHTML = ""; }, accion ? 6000 : ms);
}

function cerrarCapa() { capa.innerHTML = ""; }

/**
 * Dialogo simple. campos: [{ id, etiqueta, tipo, valor }]. alAceptar(valores) devuelve
 * null (cerrar), un texto de error general, o { campo: error }.
 */
function dialogo({ titulo, mensaje = "", campos = [], aceptar = "Aceptar", cancelar = "Cancelar", estilo = "fuerte", alAceptar = null }) {
  capa.innerHTML = `
    <div class="fondo-capa medio">
      <div class="dialogo" role="dialog" aria-modal="true">
        <h3>${esc(titulo)}</h3>
        ${mensaje ? `<p>${esc(mensaje)}</p>` : ""}
        <form novalidate>
          ${campos.map((c) => campoHtml(c.id, c.etiqueta, c.tipo || "text", c.valor || "", c.extra || "")).join("")}
          <div class="error-hoja" hidden></div>
          <div class="acciones">
            ${cancelar ? `<button type="button" data-cancelar>${esc(cancelar)}</button>` : ""}
            <button type="submit" class="${estilo}">${esc(aceptar)}</button>
          </div>
        </form>
      </div>
    </div>`;
  const form = $("form", capa);
  const fondo = $(".fondo-capa", capa);
  fondo.addEventListener("click", (e) => { if (e.target === fondo) cerrarCapa(); });
  const btnCancelar = $("[data-cancelar]", capa);
  if (btnCancelar) btnCancelar.onclick = cerrarCapa;
  form.onsubmit = async (e) => {
    e.preventDefault();
    if (!alAceptar) return cerrarCapa();
    const valores = Object.fromEntries(campos.map((c) => [c.id, $(`#${c.id}`, form).value]));
    $$(".campo", form).forEach((el) => { el.classList.remove("con-error"); $(".error", el).textContent = ""; });
    const enviar = $('button[type="submit"]', form);
    enviar.disabled = true;
    const r = await alAceptar(valores);
    enviar.disabled = false;
    if (!r) return cerrarCapa();
    if (typeof r === "string") {
      const g = $(".error-hoja", form);
      g.hidden = false;
      g.textContent = r;
      return;
    }
    for (const [id, err] of Object.entries(r)) if (err) marcarError(form, id, err);
  };
  const primero = $("input", form);
  if (primero) setTimeout(() => primero.focus(), 50);
}

function confirmar(titulo, mensaje, aceptar, estilo = "fuerte") {
  return new Promise((ok) => {
    dialogo({ titulo, mensaje, aceptar, estilo, alAceptar: () => { ok(true); return null; } });
    const cancelarBtn = $("[data-cancelar]", capa);
    cancelarBtn.onclick = () => { cerrarCapa(); ok(false); };
  });
}

function campoHtml(id, etiqueta, tipo = "text", valor = "", extra = "") {
  return `<div class="campo" data-campo="${id}">
    <label for="${id}">${esc(etiqueta)}</label>
    <input id="${id}" type="${tipo}" value="${esc(valor)}" ${extra}>
    <div class="error"></div>
  </div>`;
}

function marcarError(form, id, err) {
  const el = $(`[data-campo="${id}"]`, form);
  if (!el) return;
  el.classList.toggle("con-error", !!err);
  $(".error", el).textContent = err || "";
}

function cargandoBoton(btn, si, texto) {
  btn.disabled = si;
  btn.innerHTML = si ? '<div class="giro"></div>' : esc(texto);
}

const esIOS = /iP(hone|ad|od)/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
const esStandalone = window.navigator.standalone === true || matchMedia("(display-mode: standalone)").matches;

// ---------- Que pantalla toca ----------

function pantallaQueToca(e) {
  if (!e.listo) return "cargando";
  if (!e.usuario) return vista.acceso;
  if (!e.perfilCargado) return "cargando";
  if (!e.perfil || e.perfil.dispensadores.length === 0) return "enlazar-primera";
  if (vista.sub === "enlazar") return "enlazar";
  if (vista.sub === "dispensadores") return "dispensadores";
  return "principal";
}

function pintar() {
  const e = datos.estado;
  const toca = pantallaQueToca(e);
  if (toca !== vista.pantalla) {
    vista.pantalla = toca;
    document.body.classList.toggle("sin-barra", toca !== "principal");
    window.scrollTo(0, 0);
    ({
      cargando: pintarCargando,
      login: pintarLogin,
      registro: pintarRegistro,
      "enlazar-primera": () => pintarEnlazar(true),
      enlazar: () => pintarEnlazar(false),
      dispensadores: pintarDispensadores,
      principal: pintarPrincipal,
    })[toca]();
    return;
  }
  // Misma pantalla: solo se refresca lo que muestra datos en vivo (los formularios no se tocan).
  if (toca === "principal") pintarPestana();
  if (toca === "dispensadores") pintarListaDisp();
}

function pintarCargando() {
  raiz.innerHTML = '<div class="cargando"><div class="giro"></div></div>';
}

// ---------- Acceso ----------

function cintaDemo() {
  return datos.demo ? '<div class="cinta demo">Modo de prueba: los datos son inventados y no se mueve ningún dispensador.</div>' : "";
}

function pintarLogin() {
  raiz.innerHTML = `
    <main class="acceso">
      ${cintaDemo()}
      <div class="logo">${ICONOS.huella}</div>
      <h1>Nutri Paws</h1>
      <p class="bajada">Comida a la hora, estés donde estés.</p>
      <form novalidate>
        ${campoHtml("correo", "Correo", "email", "", 'autocomplete="email" inputmode="email" autocapitalize="off"')}
        ${campoHtml("clave", "Contraseña", "password", "", 'autocomplete="current-password"')}
        <button class="boton" type="submit">Entrar</button>
      </form>
      <p class="centro"><button class="enlace" data-olvide>¿Olvidaste tu contraseña?</button></p>
      <p class="pie-acceso">¿No tienes cuenta? <button class="enlace" data-registro>Crear cuenta</button></p>
    </main>`;
  const form = $("form", raiz);
  $("[data-registro]", raiz).onclick = () => { vista.acceso = "registro"; pintar(); };
  $("[data-olvide]", raiz).onclick = () => recuperarClave($("#correo", form).value);
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    const correo = $("#correo", form).value;
    const clave = $("#clave", form).value;
    const eCorreo = datos.demo ? null : L.validar.correo(correo);
    const eClave = datos.demo ? null : L.validar.claveLogin(clave);
    marcarError(form, "correo", eCorreo);
    marcarError(form, "clave", eClave);
    if (eCorreo || eClave) return;
    const btn = $("button[type=submit]", form);
    cargandoBoton(btn, true);
    const error = await datos.entrar(correo, clave);
    if (error) { cargandoBoton(btn, false, "Entrar"); aviso(error); }
  };
}

function recuperarClave(correoActual) {
  dialogo({
    titulo: "Recuperar contraseña",
    mensaje: "Te enviaremos un correo con un enlace para crear una contraseña nueva.",
    campos: [{ id: "correoRec", etiqueta: "Tu correo", tipo: "email", valor: correoActual, extra: 'autocapitalize="off"' }],
    aceptar: "Enviar",
    alAceptar: async ({ correoRec }) => {
      const err = L.validar.correo(correoRec);
      if (err) return { correoRec: err };
      const e = await datos.recuperarClave(correoRec);
      // Mismo mensaje exista o no la cuenta, para no revelar que correos estan registrados.
      aviso(!e || e.startsWith("No hay una cuenta") ? "Si el correo tiene una cuenta, te llegará el enlace en unos minutos." : e);
      return null;
    },
  });
}

function pintarRegistro() {
  raiz.innerHTML = `
    <main class="acceso">
      <button class="volver" data-volver aria-label="Volver">${ICONOS.atras}</button>
      <h1>Crear cuenta</h1>
      <p class="bajada">Con esta cuenta controlas el dispensador desde cualquier teléfono.</p>
      <form novalidate>
        ${campoHtml("nombre", "Tu nombre", "text", "", 'autocomplete="given-name" autocapitalize="words"')}
        ${campoHtml("mascota", "Nombre de tu mascota", "text", "", 'autocapitalize="words"')}
        ${campoHtml("correo", "Correo", "email", "", 'autocomplete="email" inputmode="email" autocapitalize="off"')}
        <div class="campo" data-campo="clave">
          <label for="clave">Contraseña</label>
          <input id="clave" type="password" autocomplete="new-password">
          <div class="fuerza"><div></div></div>
          <div class="ayuda" data-fuerza>Al menos 8 caracteres, con letras y números.</div>
          <div class="error"></div>
        </div>
        ${campoHtml("repetir", "Repite la contraseña", "password", "", 'autocomplete="new-password"')}
        <button class="boton" type="submit">Crear cuenta</button>
      </form>
      <p class="pie-acceso">¿Ya tienes cuenta? <button class="enlace" data-volver>Entrar</button></p>
    </main>`;
  const form = $("form", raiz);
  $$("[data-volver]", raiz).forEach((b) => { b.onclick = () => { vista.acceso = "login"; pintar(); }; });
  const barra = $(".fuerza > div", form);
  const textoF = $("[data-fuerza]", form);
  $("#clave", form).oninput = (ev) => {
    const v = ev.target.value;
    const n = L.fuerzaClave(v);
    const color = n >= 3 ? "var(--en-linea)" : n === 2 ? "var(--primario-claro)" : "var(--error)";
    barra.style.width = `${(n / 4) * 100}%`;
    barra.style.background = color;
    textoF.textContent = v ? `Contraseña ${L.textoFuerza(n).toLowerCase()}` : "Al menos 8 caracteres, con letras y números.";
  };
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    const v = (id) => $(`#${id}`, form).value;
    const errores = {
      nombre: L.validar.nombre(v("nombre")),
      mascota: L.validar.mascota(v("mascota")),
      correo: L.validar.correo(v("correo")),
      clave: L.validar.claveNueva(v("clave")),
      repetir: L.validar.confirmacion(v("clave"), v("repetir")),
    };
    Object.entries(errores).forEach(([id, e]) => marcarError(form, id, e));
    if (Object.values(errores).some(Boolean)) return;
    const btn = $("button[type=submit]", form);
    cargandoBoton(btn, true);
    const error = await datos.registrar(v("nombre"), v("mascota"), v("correo"), v("clave"));
    if (error) { cargandoBoton(btn, false, "Crear cuenta"); aviso(error); }
  };
}

// ---------- Enlazar ----------

function pintarEnlazar(primera) {
  raiz.innerHTML = `
    <main class="acceso">
      ${cintaDemo()}
      ${primera ? "" : `<button class="volver" data-volver aria-label="Volver">${ICONOS.atras}</button>`}
      <div class="logo">${ICONOS.huella}</div>
      <h1>Enlaza tu dispensador</h1>
      <p class="bajada">Escribe el código y el PIN de la etiqueta pegada al dispensador. Si otra persona de la casa ya lo usa, son los mismos.</p>
      <form novalidate>
        ${campoHtml("codigo", "Código del dispensador", "text", "", 'placeholder="DISP-01" autocapitalize="characters" autocomplete="off"')}
        ${campoHtml("pin", "PIN de 6 números", "text", "", 'inputmode="numeric" maxlength="6" autocomplete="one-time-code" pattern="[0-9]*"')}
        <button class="boton" type="submit">Enlazar</button>
      </form>
      ${primera ? '<p class="pie-acceso"><button class="enlace" data-salir>Cerrar sesión</button></p>' : ""}
    </main>`;
  const form = $("form", raiz);
  const volver = $("[data-volver]", raiz);
  if (volver) volver.onclick = () => { vista.sub = null; pintar(); };
  const salir = $("[data-salir]", raiz);
  if (salir) salir.onclick = () => datos.salir();
  form.onsubmit = async (ev) => {
    ev.preventDefault();
    const codigo = L.normalizarCodigo($("#codigo", form).value);
    const pin = $("#pin", form).value.trim();
    marcarError(form, "codigo", codigo ? null : L.validar.codigo(""));
    marcarError(form, "pin", L.validar.pin(pin));
    if (!codigo || L.validar.pin(pin)) return;
    const btn = $("button[type=submit]", form);
    cargandoBoton(btn, true);
    const error = await datos.enlazar(codigo, pin);
    if (error) { cargandoBoton(btn, false, "Enlazar"); aviso(error); return; }
    vista.sub = null;
    vista.tab = "inicio";
    pintar();
    const d = await datos.leerDispensador(codigo);
    if (!L.enLineaA(d.estado, datos.ahoraServidor())) {
      aviso(`${codigo} quedó enlazado, pero aparece sin conexión. Para darle WiFi se usa la app Android por Bluetooth.`, null, 7000);
    } else {
      aviso(`${codigo} enlazado`);
    }
  };
}

// ---------- Pantalla principal ----------

function pintarPrincipal() {
  raiz.innerHTML = `
    <div class="principal">
      <main class="contenido" id="pestana"></main>
      <nav class="barra">
        ${[["inicio", "Inicio"], ["horarios", "Horarios"], ["historial", "Historial"], ["ajustes", "Ajustes"]]
          .map(([id, nombre]) => `<button data-tab="${id}"><div class="icono">${ICONOS[id]}</div>${nombre}</button>`).join("")}
      </nav>
      <div id="flotante"></div>
    </div>`;
  $$("[data-tab]", raiz).forEach((b) => {
    b.onclick = () => { vista.tab = b.dataset.tab; window.scrollTo(0, 0); pintarPestana(); };
  });
  pintarPestana();
}

function pintarPestana() {
  $$("[data-tab]", raiz).forEach((b) => b.classList.toggle("activa", b.dataset.tab === vista.tab));
  const cont = $("#pestana", raiz);
  const flotante = $("#flotante", raiz);
  flotante.innerHTML = "";
  ({ inicio: pintarInicio, horarios: pintarHorarios, historial: pintarHistorial, ajustes: pintarAjustes })[vista.tab](cont, flotante);
}

function enLinea() {
  return L.enLineaA(datos.estado.estado, datos.ahoraServidor());
}

// ---------- Inicio ----------

function pintarInicio(cont) {
  const e = datos.estado;
  const nombre = e.perfil && e.perfil.nombre;
  const mascota = e.mascota || (e.perfil && e.perfil.mascota);
  const on = enLinea();
  const sen = on ? L.senal(e.estado.rssi) : null;
  const ahora = L.paredChile(datos.ahoraServidor());
  const prox = L.proximaComida(e.horarios, ahora);
    const verConsejo = !datos.demo && esIOS && !esStandalone && !localStorage.getItem("np-consejo-visto");

  cont.innerHTML = `
    ${cintaDemo()}
    <p class="hola">${esc(nombre ? `Hola, ${nombre}` : "Hola")}</p>
    <h1 class="titulo">${esc(mascota ? `Hora de comer, ${mascota}` : "Hora de comer")}</h1>
    <button class="chip ${on ? "en-linea" : ""}" data-disp>
      <span class="punto"></span>${esc(e.actual)} ${on ? "en línea" : "sin conexión"}${sen ? ` · ${sen}` : ""}
    </button>

    <div class="zona-boton">
      <div class="anillo">
        <button class="dispensar ${vista.textoBoton === "¡Listo!" ? "listo" : ""}" data-dispensar ${vista.ocupado ? "disabled" : ""}>
          ${ICONOS.huella}
          <span class="grande">${esc(vista.textoBoton === "¡Listo!" ? "¡Listo!" : "Dispensar")}</span>
          <span class="chico">${esc(vista.textoBoton === "Enviando…" ? "Enviando…" : L.textoPorcion(vista.porcion))}</span>
        </button>
      </div>
    </div>

    <p class="etiqueta">PORCIÓN</p>
    <div class="porciones">
      ${L.PORCIONES.map((p) => `<button class="porcion ${p.clave === vista.porcion ? "activa" : ""}" data-porcion="${p.clave}"><b>${p.nombre}</b><span>${p.detalle}</span></button>`).join("")}
    </div>

    <div class="tarjetas">
      <div class="tarjeta">
        <p class="etiqueta">PRÓXIMA COMIDA</p>
        <div class="valor">${prox ? esc(prox.horario.hora) : "—"}</div>
        <div class="detalle">${prox ? esc(`${L.textoPorcion(prox.horario.porcion)} · ${L.diaRelativo(prox.cuando, ahora)}`) : "Sin horarios activos"}</div>
      </div>
      <div class="tarjeta">
        <p class="etiqueta">ÚLTIMA RACIÓN</p>
        <div class="valor">${e.estado.ultimaRacion > 0 ? esc(L.mayuscula(L.haceCuanto(e.estado.ultimaRacion, datos.ahoraServidor()))) : "—"}</div>
        <div class="detalle">${e.estado.ultimaRacion > 0 ? esc(e.estado.ultimaPorcion ? L.textoPorcion(e.estado.ultimaPorcion) : "Porción servida") : "Todavía no hay raciones"}</div>
      </div>
    </div>

    ${verConsejo ? `
    <div class="consejo">
      <div class="icono-redondo i-primario">${ICONOS.compartir}</div>
      <div><b>Déjala como app.</b> En Safari toca Compartir y luego “Agregar a inicio”. Se abre a pantalla completa, con su ícono.</div>
      <button class="cerrar" data-cerrar-consejo aria-label="Cerrar">×</button>
    </div>` : ""}`;

  $("[data-disp]", cont).onclick = abrirDispensadores;
  $$("[data-porcion]", cont).forEach((b) => {
    b.onclick = () => { if (!vista.ocupado) { vista.porcion = b.dataset.porcion; pintarPestana(); } };
  });
  $("[data-dispensar]", cont).onclick = dispensar;
  const cerrar = $("[data-cerrar-consejo]", cont);
  if (cerrar) cerrar.onclick = () => { localStorage.setItem("np-consejo-visto", "1"); pintarPestana(); };
}

async function dispensar() {
  if (vista.ocupado) return;
  if (!datos.estado.actual) return aviso("Primero enlaza un dispensador");
  if (!enLinea()) {
    const ok = await confirmar(
      "El dispensador aparece sin conexión",
      "Podemos enviar la orden igual. El dispensador la cumple si vuelve a conectarse dentro de los próximos 5 minutos; después la descarta para no soltar comida a destiempo. ¿La enviamos?",
      "Enviar igual",
    );
    if (!ok) return;
  }
  ocupado(true);
  const error = await datos.dispensar(vista.porcion);
  if (error) { ocupado(false); return aviso(error); }
  vista.textoBoton = "Enviando…";
  vista.esperandoDesde = datos.ahoraServidor();
  refrescarInicio();
  clearTimeout(vista.esperaTimer);
  vista.esperaTimer = setTimeout(() => {
    if (vista.esperandoDesde > 0) {
      vista.esperandoDesde = 0;
      ocupado(false);
      aviso("Orden enviada. El dispensador todavía no confirma; revisa el Historial en un momento.", null, 6000);
    }
  }, 15_000);
}

/** El ESP32 actualiza estado/ultimaRacion al soltar la comida: esa es la confirmacion. */
function revisarConfirmacion() {
  if (vista.esperandoDesde > 0 && datos.estado.estado.ultimaRacion >= vista.esperandoDesde - 5000) {
    vista.esperandoDesde = 0;
    clearTimeout(vista.esperaTimer);
    vista.textoBoton = "¡Listo!";
    aviso(`¡Listo! ${L.textoPorcion(vista.porcion)} servida`);
    if (navigator.vibrate) navigator.vibrate(30);
    refrescarInicio();
    setTimeout(() => ocupado(false), 2500);
  }
}

function ocupado(si) {
  vista.ocupado = si;
  if (!si) vista.textoBoton = null;
  refrescarInicio();
}

function refrescarInicio() {
  if (vista.pantalla === "principal" && vista.tab === "inicio") pintarPestana();
}

// ---------- Horarios ----------

function pintarHorarios(cont, flotante) {
  const lista = datos.estado.horarios;
  cont.innerHTML = `
    ${cintaDemo()}
    <h1 class="titulo">Horarios</h1>
    <p class="subtitulo">El dispensador los cumple solo, aunque los teléfonos estén apagados.</p>
    ${lista.length === 0 ? `
      <div class="vacio">
        <div class="circulo">${ICONOS.horarios}</div>
        <b>Sin horarios todavía</b>
        Toca + para programar la primera comida.
      </div>` : `
      <div class="lista">
        ${lista.map((h) => `
          <div class="horario ${h.activo ? "" : "pausado"}" data-h="${esc(h.id)}" role="button" tabindex="0">
            <div class="fila">
              <div class="hora">${esc(h.hora)}</div>
              <div class="info"><b>${esc(L.textoPorcion(h.porcion))}</b><span>${esc(L.resumenDias(h.dias))}${h.activo ? "" : " · en pausa"}</span></div>
              <label class="interruptor" data-sw aria-label="Activar horario"><input type="checkbox" ${h.activo ? "checked" : ""}><span></span></label>
            </div>
            <div class="dias">${h.dias.map((on, i) => `<div class="dia ${on ? "on" : ""}">${L.LETRAS[i]}</div>`).join("")}</div>
          </div>`).join("")}
      </div>`}
    <div style="height:70px"></div>`;
  flotante.innerHTML = `<button class="flotante" aria-label="Nuevo horario">${ICONOS.mas}</button>`;
  $(".flotante", flotante).onclick = () => hojaHorario(null);
  $$("[data-h]", cont).forEach((el) => {
    const h = lista.find((x) => x.id === el.dataset.h);
    el.onclick = (ev) => { if (!ev.target.closest("[data-sw]")) hojaHorario(h); };
    const sw = $("[data-sw] input", el);
    sw.onchange = async () => {
      const e = await datos.activarHorario(h.id, sw.checked);
      if (e) { aviso(e); sw.checked = !sw.checked; }
    };
  });
}

function hojaHorario(original) {
  const h = original ? { ...original, dias: [...original.dias] } : { id: "", hora: "08:00", porcion: L.PORCION_PREDETERMINADA, dias: Array(7).fill(true), activo: true };
  capa.innerHTML = `
    <div class="fondo-capa">
      <div class="hoja" role="dialog" aria-modal="true">
        <div class="asa"></div>
        <h3>${original ? "Editar horario" : "Nuevo horario"}</h3>
        <p class="etiqueta">HORA</p>
        <input class="hora-grande" type="time" value="${esc(h.hora)}" required>
        <p class="etiqueta">PORCIÓN</p>
        <div class="porciones">
          ${L.PORCIONES.map((p) => `<button class="porcion" data-porcion="${p.clave}"><b>${p.nombre}</b><span>${p.detalle}</span></button>`).join("")}
        </div>
        <p class="etiqueta">DÍAS</p>
        <div class="chips-dias">${L.LETRAS.map((l, i) => `<button class="chip-dia" data-dia="${i}" aria-label="${L.NOMBRES_DIAS[i]}">${l}</button>`).join("")}</div>
        <div class="atajos">
          <button data-atajo="todos">Todos los días</button>
          <button data-atajo="semana">Lunes a viernes</button>
          <button data-atajo="finde">Fin de semana</button>
        </div>
        <div class="error-hoja" hidden></div>
        <button class="boton" data-guardar>Guardar</button>
        ${original ? `<div style="height:10px"></div><button class="boton secundario" data-borrar>Borrar horario</button>` : ""}
      </div>
    </div>`;
  const hoja = $(".hoja", capa);
  const fondo = $(".fondo-capa", capa);
  fondo.addEventListener("click", (e) => { if (e.target === fondo) cerrarCapa(); });
  const pintarSel = () => {
    $$("[data-porcion]", hoja).forEach((b) => b.classList.toggle("activa", b.dataset.porcion === h.porcion));
    $$("[data-dia]", hoja).forEach((b) => b.classList.toggle("on", h.dias[Number(b.dataset.dia)]));
  };
  pintarSel();
  $$("[data-porcion]", hoja).forEach((b) => { b.onclick = () => { h.porcion = b.dataset.porcion; pintarSel(); }; });
  $$("[data-dia]", hoja).forEach((b) => { b.onclick = () => { const i = Number(b.dataset.dia); h.dias[i] = !h.dias[i]; pintarSel(); }; });
  const atajos = { todos: Array(7).fill(true), semana: [true, true, true, true, true, false, false], finde: [false, false, false, false, false, true, true] };
  $$("[data-atajo]", hoja).forEach((b) => { b.onclick = () => { h.dias = [...atajos[b.dataset.atajo]]; pintarSel(); }; });

  const error = $(".error-hoja", hoja);
  $("[data-guardar]", hoja).onclick = async (ev) => {
    const hora = $(".hora-grande", hoja).value;
    const fallo = !L.horaValida(hora) ? "Elige la hora de la comida" : !h.dias.some(Boolean) ? "Elige al menos un día" : null;
    if (fallo) { error.hidden = false; error.textContent = fallo; return; }
    const btn = ev.currentTarget;
    cargandoBoton(btn, true);
    const e = await datos.guardarHorario({ ...h, hora });
    if (e) { cargandoBoton(btn, false, "Guardar"); aviso(e); return; }
    cerrarCapa();
    aviso(original ? "Horario actualizado" : `Horario de las ${hora} guardado`);
  };
  const borrar = $("[data-borrar]", hoja);
  if (borrar) {
    borrar.onclick = async () => {
      const e = await datos.borrarHorario(original.id);
      cerrarCapa();
      if (e) return aviso(e);
      aviso(`Horario de las ${original.hora} borrado`, { texto: "Deshacer", fn: () => datos.guardarHorario(original) });
    };
  }
}

// ---------- Historial ----------

function pintarHistorial(cont) {
  const e = datos.estado;
  const grupos = L.agruparHistorial(e.historial, datos.ahoraServidor());
  const miUid = e.usuario && e.usuario.uid;
  const estilo = {
    horario: ["horarios", "i-primario"], wifi: ["wifi", "i-linea"], bluetooth: ["bluetooth", "i-bt"], serial: ["usb", "i-neutro"],
  };
  cont.innerHTML = `
    ${cintaDemo()}
    <h1 class="titulo">Historial</h1>
    <p class="subtitulo">Las últimas raciones que soltó el dispensador.</p>
    ${grupos.length === 0 ? `
      <div class="vacio">
        <div class="circulo">${ICONOS.historial}</div>
        <b>Todavía no hay raciones</b>
        Aquí verás cada porción, a qué hora salió y quién la pidió.
      </div>` : grupos.map((g) => `
      <section class="grupo">
        <div class="grupo-titulo"><span>${esc(g.titulo.toUpperCase())}</span><span>${g.cantidad === 1 ? "1 ración" : `${g.cantidad} raciones`}</span></div>
        <div class="grupo-items">
          ${g.items.map(({ racion: r, hora }) => {
            const [icono, clase] = estilo[r.origen] || estilo.wifi;
            return `<div class="racion">
              <div class="icono-redondo ${clase}">${ICONOS[icono]}</div>
              <div class="info"><b>${esc(L.textoPorcion(r.porcion))}</b><span>${esc(L.textoOrigen(r, miUid, e.miembros))}</span></div>
              <div class="hora">${esc(hora)}</div>
            </div>`;
          }).join("")}
        </div>
      </section>`).join("")}`;
}

// ---------- Ajustes ----------

function fila(id, icono, clase, titulo, detalle = "", extra = "") {
  return `<button class="fila-ajuste ${extra}" data-fila="${id}">
    <div class="icono-redondo ${clase}">${ICONOS[icono]}</div>
    <div class="info"><b>${esc(titulo)}</b>${detalle ? `<span>${esc(detalle)}</span>` : ""}</div>
    ${extra === "peligro" ? "" : `<div class="flecha">${ICONOS.flecha}</div>`}
  </button>`;
}

function nombresMiembros() {
  const yo = datos.estado.usuario && datos.estado.usuario.uid;
  return Object.entries(datos.estado.miembros)
    .sort(([a], [b]) => (a === yo ? -1 : b === yo ? 1 : 0))
    .map(([uid, n]) => (uid === yo ? `${n} (tú)` : n));
}

function pintarAjustes(cont) {
  const e = datos.estado;
  const p = e.perfil || { nombre: "", correo: "", inicial: "?", dispensadores: [] };
  const n = p.dispensadores.length;
  const personas = nombresMiembros();
  cont.innerHTML = `
    ${cintaDemo()}
    <h1 class="titulo">Ajustes</h1>
    <div class="perfil">
      <div class="avatar">${esc(p.inicial)}</div>
      <div class="info"><b>${esc(p.nombre)}</b><span>${esc(p.correo || (e.usuario && e.usuario.email) || "")}</span></div>
      <button data-fila="nombre" aria-label="Cambiar tu nombre">${ICONOS.editar}</button>
    </div>
    <p class="etiqueta">DISPENSADOR</p>
    <div class="filas">
      ${fila("mascota", "huella", "i-primario", "Nombre de la mascota", e.mascota || p.mascota || "")}
      ${fila("dispensadores", "info", "i-linea", "Mis dispensadores", n === 1 ? `1 enlazado · viendo ${e.actual}` : `${n} enlazados · viendo ${e.actual}`)}
      ${fila("personas", "grupo", "i-neutro", "Personas con acceso", personas.length ? personas.join(", ") : "Solo tú")}
      ${fila("wifi", "wifi", "i-linea", "WiFi del dispensador", "Se cambia desde la app Android")}
    </div>
    <p class="etiqueta">CUENTA</p>
    <div class="filas">
      ${fila("clave", "candado", "i-neutro", "Cambiar contraseña")}
      ${fila("salir", "salir", "i-peligro", "Cerrar sesión", "", "peligro")}
    </div>
    <p class="version">Nutri Paws web 2.0 · Pipe, Tomás, Jorge y Luis · INACAP</p>`;

  const acciones = {
    nombre: editarNombre,
    mascota: editarMascota,
    dispensadores: abrirDispensadores,
    personas: verPersonas,
    wifi: () => dialogo({
      titulo: "WiFi del dispensador",
      mensaje: "El ESP32 recibe la red WiFi por Bluetooth clásico, y el iPhone no puede usar ese tipo de Bluetooth.\n\nPara cambiar la red, usa una vez la app Android (Ajustes → WiFi del dispensador). Después, desde el iPhone todo funciona por internet.",
      cancelar: null,
      aceptar: "Entendido",
    }),
    clave: cambiarClave,
    salir: async () => {
      if (await confirmar("¿Cerrar sesión?", "Los horarios siguen funcionando en el dispensador aunque cierres sesión.", "Cerrar sesión", "peligro")) {
        vista.tab = "inicio";
        datos.salir();
      }
    },
  };
  $$("[data-fila]", cont).forEach((b) => { b.onclick = acciones[b.dataset.fila]; });
}

function editarNombre() {
  const p = datos.estado.perfil;
  dialogo({
    titulo: "Tu nombre",
    campos: [{ id: "nuevoNombre", etiqueta: "Tu nombre", valor: p.nombre, extra: 'autocapitalize="words"' }],
    aceptar: "Guardar",
    alAceptar: async ({ nuevoNombre }) => {
      const err = L.validar.nombre(nuevoNombre);
      if (err) return { nuevoNombre: err };
      const e = await datos.cambiarNombre(nuevoNombre);
      aviso(e || "Nombre actualizado");
      return null;
    },
  });
}

function editarMascota() {
  const e = datos.estado;
  dialogo({
    titulo: "Nombre de la mascota",
    campos: [{ id: "nuevaMascota", etiqueta: "Nombre de la mascota", valor: e.mascota || (e.perfil && e.perfil.mascota) || "", extra: 'autocapitalize="words"' }],
    aceptar: "Guardar",
    alAceptar: async ({ nuevaMascota }) => {
      const err = L.validar.mascota(nuevaMascota);
      if (err) return { nuevaMascota: err };
      const r = await datos.cambiarMascota(nuevaMascota);
      aviso(r || "Listo. Todos los dueños verán el nombre nuevo.");
      return null;
    },
  });
}

function verPersonas() {
  const lista = nombresMiembros();
  dialogo({
    titulo: `Personas con acceso a ${datos.estado.actual}`,
    mensaje: `${lista.map((n) => `• ${n}`).join("\n")}\n\nPara sumar a alguien, comparte el código y el PIN de la etiqueta del dispensador. Esa persona lo enlaza desde Mis dispensadores y verá lo mismo que tú.`,
    cancelar: null,
    aceptar: "Entendido",
  });
}

function cambiarClave() {
  dialogo({
    titulo: "Cambiar contraseña",
    campos: [
      { id: "claveActual", etiqueta: "Contraseña actual", tipo: "password", extra: 'autocomplete="current-password"' },
      { id: "claveNueva", etiqueta: "Contraseña nueva", tipo: "password", extra: 'autocomplete="new-password"' },
      { id: "claveRepetir", etiqueta: "Repite la nueva", tipo: "password", extra: 'autocomplete="new-password"' },
    ],
    aceptar: "Cambiar",
    alAceptar: async ({ claveActual, claveNueva, claveRepetir }) => {
      const errores = {
        claveActual: L.validar.claveLogin(claveActual),
        claveNueva: L.validar.claveNueva(claveNueva),
        claveRepetir: L.validar.confirmacion(claveNueva, claveRepetir),
      };
      if (Object.values(errores).some(Boolean)) return errores;
      const e = await datos.cambiarClave(claveActual, claveNueva);
      if (e) return { claveActual: e };
      aviso("Contraseña cambiada");
      return null;
    },
  });
}

// ---------- Mis dispensadores ----------

function abrirDispensadores() {
  vista.sub = "dispensadores";
  vista.listaDisp = null;
  pintar();
}

function pintarDispensadores() {
  raiz.innerHTML = `
    <main class="contenido" style="padding-bottom: calc(var(--abajo) + 24px)">
      <div class="cabecera">
        <button class="volver" data-volver aria-label="Volver">${ICONOS.atras}</button>
        <h2>Mis dispensadores</h2>
      </div>
      <p class="subtitulo" style="margin-top:0">Toca uno para verlo en Inicio.</p>
      <div class="lista" id="listaDisp"></div>
      <div style="height:16px"></div>
      <button class="boton secundario" data-enlazar>${ICONOS.mas.replace("<svg", '<svg width="20" height="20"')} Enlazar otro dispensador</button>
    </main>`;
  $("[data-volver]", raiz).onclick = () => { vista.sub = null; pintar(); };
  $("[data-enlazar]", raiz).onclick = () => { vista.sub = "enlazar"; pintar(); };
  cargarListaDisp();
}

async function cargarListaDisp() {
  const ids = datos.estado.perfil ? datos.estado.perfil.dispensadores : [];
  vista.listaDisp = ids.map((id) => ({ id, mascota: null, estado: L.estadoDesdeFirebase(null), personas: 0 }));
  pintarListaDisp();
  const filas = await Promise.all(ids.map((id) => datos.leerDispensador(id)));
  vista.listaDisp = filas;
  pintarListaDisp();
}

function pintarListaDisp() {
  const cont = $("#listaDisp", raiz);
  if (!cont || !vista.listaDisp) return;
  const ahora = datos.ahoraServidor();
  cont.innerHTML = vista.listaDisp.length === 0 ? '<div class="vacio">No tienes dispensadores enlazados.</div>' : vista.listaDisp.map((f) => {
    const viendo = f.id === datos.estado.actual;
    const on = L.enLineaA(f.estado, ahora);
    const texto = on ? "En línea" : f.estado.ultimaConexion > 0 ? `Sin conexión, ${L.haceCuanto(f.estado.ultimaConexion, ahora)}` : "Sin conexión";
    return `<div class="disp ${viendo ? "viendo" : ""}" data-id="${esc(f.id)}" role="button" tabindex="0">
      <div class="icono-redondo i-primario">${ICONOS.huella}</div>
      <div class="info">
        <b>${esc(f.mascota || f.id)}${viendo ? '<span class="viendo-tag">VIENDO</span>' : ""}</b>
        <span>${esc(f.personas >= 2 ? `${f.id} · ${f.personas} personas con acceso` : `${f.id} · solo tú`)}</span>
        <span class="estado-mini ${on ? "on" : ""}">${esc(texto)}</span>
      </div>
      <button class="quitar" data-quitar aria-label="Quitar ${esc(f.id)}">${ICONOS.basura}</button>
    </div>`;
  }).join("");
  $$("[data-id]", cont).forEach((el) => {
    const f = vista.listaDisp.find((x) => x.id === el.dataset.id);
    el.onclick = (ev) => {
      if (ev.target.closest("[data-quitar]")) return quitarDisp(f);
      datos.elegirDispensador(f.id);
      vista.sub = null;
      vista.tab = "inicio";
      pintar();
    };
  });
}

async function quitarDisp(f) {
  const ok = await confirmar(
    `¿Quitar ${f.id} de tu cuenta?`,
    "Dejarás de verlo en este teléfono. Las otras personas con acceso lo seguirán viendo, y puedes volver a enlazarlo con su código y PIN.",
    "Quitar",
    "peligro",
  );
  if (!ok) return;
  const resto = datos.estado.perfil.dispensadores.filter((d) => d !== f.id);
  const e = await datos.desenlazar(f.id, resto[0] || null);
  if (e) return aviso(e);
  aviso(`${f.id} quitado`);
  if (resto.length) cargarListaDisp();
}

// ---------- Arranque ----------

async function cargarConfig() {
  try {
    const m = await import("../firebase-config.js");
    return m.default || m.firebaseConfig;
  } catch {
    return null;
  }
}

function pintarSinConfig() {
  raiz.innerHTML = `
    <main class="acceso">
      <div class="logo">${ICONOS.huella}</div>
      <h1>Falta un paso</h1>
      <p class="bajada">Esta copia de Nutri Paws no tiene el archivo <b>firebase-config.js</b> con los datos del proyecto de Firebase. Las instrucciones están en <b>web/README.md</b>.</p>
      <a class="boton" href="?demo" style="text-decoration:none">Ver el modo de prueba</a>
    </main>`;
}

async function iniciar() {
  if (MODO_DEMO) {
    datos = crearDatosDemo({ conSesion: params.get("demo") !== "login" });
  } else {
    const config = await cargarConfig();
    if (!config || !config.apiKey || String(config.apiKey).includes("PEGA")) return pintarSinConfig();
    try {
      const { crearDatosFirebase } = await import("./datos.js");
      datos = await crearDatosFirebase(config);
    } catch (e) {
      raiz.innerHTML = `<main class="acceso"><div class="logo">${ICONOS.huella}</div><h1>Sin conexión</h1><p class="bajada">No se pudo cargar Firebase. Revisa tu internet y vuelve a abrir la app.</p><button class="boton" onclick="location.reload()">Reintentar</button></main>`;
      return;
    }
  }
  if (params.get("sub") === "dispensadores") vista.sub = "dispensadores";
  if (params.get("acceso") === "registro") vista.acceso = "registro";
  datos.suscribir(() => { pintar(); revisarConfirmacion(); });
  // Cada 30 s: "hace 2 min", proxima comida y si el ESP32 dejo de reportarse.
  setInterval(() => { if (vista.pantalla === "principal" && (vista.tab === "inicio" || vista.tab === "historial")) pintarPestana(); }, 30_000);
  // Al volver a la app desde el fondo, se refresca la hora relativa.
  document.addEventListener("visibilitychange", () => { if (!document.hidden && datos) pintar(); });
}

iniciar();
