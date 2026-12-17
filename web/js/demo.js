// Modo de prueba (abre la app con ?demo): datos inventados, sin Firebase ni dispensador.
// Sirve para ver el diseño y practicar. Nada de lo que se toca aqui llega al ESP32.
import * as L from "./logica.js";

export function crearDatosDemo({ conSesion = true } = {}) {
  const ahora = () => Date.now();
  const yo = "demo-pipe";
  const min = 60_000;
  const hora = 60 * min;
  const dia = 24 * hora;

  const estado = {
    listo: true,
    perfilCargado: true,
    usuario: conSesion ? { uid: yo, email: "pipe@ejemplo.cl", displayName: "Pipe" } : null,
    perfil: null,
    actual: null,
    estado: null,
    mascota: "Michi",
    horarios: [
      { id: "h1", hora: "08:00", porcion: "medio", dias: Array(7).fill(true), activo: true },
      { id: "h2", hora: "13:30", porcion: "corto", dias: [true, true, true, true, true, false, false], activo: true },
      { id: "h3", hora: "20:00", porcion: "largo", dias: Array(7).fill(true), activo: true },
      { id: "h4", hora: "11:00", porcion: "medio", dias: [false, false, false, false, false, true, true], activo: false },
    ],
    historial: [],
    miembros: { [yo]: "Pipe", "demo-mama": "Mamá" },
  };
  const otros = { "DISP-02": { mascota: "Pelusa", personas: 1, enLinea: false } };

  function armarPerfil(actual, lista) {
    estado.perfil = L.perfilDesdeFirebase({
      nombre: "Pipe", correo: "pipe@ejemplo.cl", mascota: "Michi", actual,
      dispensadores: Object.fromEntries(lista.map((id) => [id, true])),
    });
    estado.actual = estado.perfil.visible;
  }
  armarPerfil("DISP-01", ["DISP-01", "DISP-02"]);

  const t = ahora();
  estado.estado = { enLinea: true, ultimaConexion: t - 10_000, ultimaRacion: t - 2 * hora, ultimaPorcion: "medio", rssi: -58, version: "2.1" };
  const raciones = [
    [t - 2 * hora, "medio", "horario", null],
    [t - 5 * hora, "corto", "wifi", "demo-mama"],
    [t - 9 * hora, "medio", "horario", null],
    [t - dia - 3 * hora, "largo", "horario", null],
    [t - dia - 6 * hora, "corto", "wifi", yo],
    [t - dia - 10 * hora, "medio", "horario", null],
    [t - 2 * dia - 4 * hora, "medio", "bluetooth", yo],
  ];
  estado.historial = raciones.map(([fecha, porcion, origen, uid], i) => ({ id: `r${i}`, fecha, porcion, origen, uid }));

  const oyentes = new Set();
  const emitir = () => oyentes.forEach((fn) => fn(estado));
  const listo = (ms = 350) => new Promise((ok) => setTimeout(() => { emitir(); ok(null); }, ms));

  // Mantiene el estado "en linea" vivo, como el ESP32 que avisa cada 30 s.
  setInterval(() => {
    if (estado.actual === "DISP-01") { estado.estado.ultimaConexion = ahora(); emitir(); }
  }, 20_000);

  return {
    demo: true,
    estado,
    suscribir(fn) { oyentes.add(fn); fn(estado); return () => oyentes.delete(fn); },
    ahoraServidor: ahora,

    async entrar() { estado.usuario = { uid: yo, email: "pipe@ejemplo.cl", displayName: "Pipe" }; return listo(600); },
    async registrar() { return this.entrar(); },
    async recuperarClave() { return listo(); },
    async cambiarClave() { return listo(); },
    async cambiarNombre(nombre) { estado.perfil.nombre = nombre.trim(); estado.perfil.inicial = nombre.trim()[0].toUpperCase(); estado.miembros[yo] = nombre.trim(); return listo(); },
    async salir() { estado.usuario = null; emitir(); },

    async enlazar(codigo, pin) {
      await listo(700);
      if (pin !== "123456") return "El código o el PIN no coinciden. Revisa la etiqueta del dispensador. (En la prueba el PIN es 123456)";
      estado.perfil.dispensadores = [...new Set([...estado.perfil.dispensadores, codigo])];
      this.elegirDispensador(codigo);
      return null;
    },
    async desenlazar(codigo, nuevoActual) {
      estado.perfil.dispensadores = estado.perfil.dispensadores.filter((d) => d !== codigo);
      if (nuevoActual) this.elegirDispensador(nuevoActual); else armarPerfil(null, []);
      return listo();
    },
    elegirDispensador(codigo) {
      armarPerfil(codigo, estado.perfil.dispensadores);
      if (codigo === "DISP-01") {
        estado.mascota = "Michi";
        estado.estado = { ...estado.estado, enLinea: true, ultimaConexion: ahora() };
      } else {
        const o = otros[codigo] || { mascota: null };
        estado.mascota = o.mascota;
        estado.estado = { enLinea: false, ultimaConexion: ahora() - 3 * hora, ultimaRacion: 0, ultimaPorcion: null, rssi: null, version: null };
      }
      emitir();
    },
    async cambiarMascota(m) { estado.mascota = m.trim(); return listo(); },
    async leerDispensador(codigo) {
      if (codigo === "DISP-01") return { id: codigo, mascota: estado.actual === codigo ? estado.mascota : "Michi", estado: { ...estado.estado, enLinea: true, ultimaConexion: ahora() }, personas: 2 };
      const o = otros[codigo] || { mascota: null, personas: 1 };
      return { id: codigo, mascota: o.mascota, estado: { enLinea: false, ultimaConexion: ahora() - 3 * hora, ultimaRacion: 0 }, personas: o.personas };
    },

    async dispensar(porcion) {
      await listo(400);
      // El "ESP32" de prueba suelta la comida 2 segundos despues.
      setTimeout(() => {
        const f = ahora();
        estado.estado = { ...estado.estado, ultimaRacion: f, ultimaPorcion: porcion };
        estado.historial = [...estado.historial, { id: `r${f}`, fecha: f, porcion, origen: "wifi", uid: yo }];
        emitir();
      }, 2000);
      return null;
    },

    async guardarHorario(h) {
      const nuevo = { ...h, id: h.id || `h${Date.now()}` };
      estado.horarios = L.ordenarHorarios([...estado.horarios.filter((x) => x.id !== nuevo.id), nuevo]);
      return listo(250);
    },
    async activarHorario(hid, activo) {
      estado.horarios = estado.horarios.map((x) => (x.id === hid ? { ...x, activo } : x));
      return listo(100);
    },
    async borrarHorario(hid) {
      estado.horarios = estado.horarios.filter((x) => x.id !== hid);
      return listo(150);
    },
  };
}
