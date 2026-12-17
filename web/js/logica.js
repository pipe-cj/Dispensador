// Logica de Nutri Paws para la version web (iPhone).
// Es la misma que app/src/main/java/com/example/dispensador/logica/ de la app Android,
// pasada a JavaScript: mismas rutas de Firebase, mismos textos y mismas reglas.
// No depende del navegador ni de Firebase, asi se puede probar con `node --test web/tests`.

export const ZONA = "America/Santiago";

// ---------- Porciones (Porcion.kt) ----------

export const PORCIONES = [
  { clave: "corto", nombre: "Corto", detalle: "Un poquito" },
  { clave: "medio", nombre: "Medio", detalle: "Normal" },
  { clave: "largo", nombre: "Largo", detalle: "Abundante" },
];
export const PORCION_PREDETERMINADA = "medio";

export function porcionDesdeClave(texto) {
  const t = typeof texto === "string" ? texto.trim().toLowerCase() : "";
  return PORCIONES.find((p) => p.clave === t) ? t : null;
}

export function nombrePorcion(clave) {
  return (PORCIONES.find((p) => p.clave === clave) || PORCIONES[1]).nombre;
}

/** "Porción corta", "Porción media", "Porción larga". */
export function textoPorcion(clave) {
  return `Porción ${{ corto: "corta", medio: "media", largo: "larga" }[clave] || "media"}`;
}

// ---------- Origen de una racion (Racion.kt) ----------

const ORIGENES = { wifi: "WiFi", bluetooth: "Bluetooth", horario: "Horario", serial: "Cable USB" };

export function origenDesdeClave(texto) {
  return Object.prototype.hasOwnProperty.call(ORIGENES, texto) ? texto : "wifi";
}

export function nombreOrigen(clave) {
  return ORIGENES[clave] || ORIGENES.wifi;
}

// ---------- Dias de la semana (DiasSemana.kt) ----------
// En Firebase: 7 caracteres '0'/'1', posicion 0 = lunes ... 6 = domingo.

export const LUNES_PRIMERO = true;
export const LETRAS = ["L", "M", "M", "J", "V", "S", "D"];
export const NOMBRES_DIAS = ["Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"];

export function diasValidos(texto) {
  return typeof texto === "string" && /^[01]{7}$/.test(texto);
}

export function leerDias(texto) {
  if (!diasValidos(texto)) return Array(7).fill(true);
  const bits = [...texto].map((c) => c === "1");
  return LUNES_PRIMERO ? bits : [...bits.slice(1), bits[0]];
}

export function escribirDias(lunesADomingo) {
  if (!Array.isArray(lunesADomingo) || lunesADomingo.length !== 7) throw new Error("Se necesitan 7 dias");
  const ordenados = LUNES_PRIMERO ? lunesADomingo : [lunesADomingo[6], ...lunesADomingo.slice(0, 6)];
  return ordenados.map((d) => (d ? "1" : "0")).join("");
}

export function resumenDias(d) {
  const activos = d.filter(Boolean).length;
  const igual = (patron) => patron.every((v, i) => v === d[i]);
  if (activos === 7) return "Todos los días";
  if (activos === 0) return "Ningún día";
  if (igual([true, true, true, true, true, false, false])) return "Lunes a viernes";
  if (igual([false, false, false, false, false, true, true])) return "Fin de semana";
  return d.map((on, i) => (on ? NOMBRES_DIAS[i].slice(0, 3) : null)).filter(Boolean).join(", ");
}

/** getUTCDay()/getDay() (domingo=0) -> indice lunes=0..domingo=6 */
export function indiceDia(diaJs) {
  return (diaJs + 6) % 7;
}

// ---------- Horarios (Horario.kt) ----------

const FORMATO_HORA = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;

export function horaValida(hora) {
  return typeof hora === "string" && FORMATO_HORA.test(hora);
}

export function horarioDesdeFirebase(id, valor) {
  const v = valor && typeof valor === "object" ? valor : {};
  if (!horaValida(v.hora)) return null;
  return {
    id,
    hora: v.hora,
    porcion: porcionDesdeClave(v.porcion) || PORCION_PREDETERMINADA,
    dias: leerDias(v.dias),
    activo: typeof v.activo === "boolean" ? v.activo : true,
  };
}

/** Solo los 4 campos que aceptan las reglas de Firebase. */
export function horarioAMapa(h) {
  return { hora: h.hora, porcion: h.porcion, dias: escribirDias(h.dias), activo: !!h.activo };
}

export function minutosDelDia(hora) {
  const [h, m] = hora.split(":").map(Number);
  return h * 60 + m;
}

export function ordenarHorarios(lista) {
  return [...lista].sort((a, b) => minutosDelDia(a.hora) - minutosDelDia(b.hora));
}

export function horariosDesdeFirebase(valor) {
  if (!valor || typeof valor !== "object") return [];
  return ordenarHorarios(
    Object.entries(valor).map(([id, v]) => horarioDesdeFirebase(id, v)).filter(Boolean),
  );
}

// ---------- Hora de Chile ----------
// Se trabaja con "hora de pared": un Date cuyos campos UTC son la hora de Chile.

const partesChile = new Intl.DateTimeFormat("en-US", {
  timeZone: ZONA, year: "numeric", month: "numeric", day: "numeric",
  hour: "numeric", minute: "numeric", second: "numeric", hourCycle: "h23",
});

export function paredChile(ms) {
  const p = {};
  for (const { type, value } of partesChile.formatToParts(new Date(ms))) p[type] = Number(value);
  return new Date(Date.UTC(p.year, p.month - 1, p.day, p.hour, p.minute, p.second));
}

function mismoDia(a, b) {
  return a.getUTCFullYear() === b.getUTCFullYear() && a.getUTCMonth() === b.getUTCMonth() && a.getUTCDate() === b.getUTCDate();
}

function diasEntre(a, b) {
  const da = Date.UTC(a.getUTCFullYear(), a.getUTCMonth(), a.getUTCDate());
  const db = Date.UTC(b.getUTCFullYear(), b.getUTCMonth(), b.getUTCDate());
  return Math.round((db - da) / 86400000);
}

export function dosDigitos(n) {
  return String(n).padStart(2, "0");
}

// ---------- Proxima comida (ProximaComida.kt) ----------

/** [ahora] es hora de pared de Chile (paredChile). Devuelve { horario, cuando } o null. */
export function proximaComida(horarios, ahora) {
  const activos = horarios.filter((h) => h.activo && h.dias.some(Boolean));
  if (activos.length === 0) return null;
  let mejor = null;
  for (let offset = 0; offset <= 7; offset++) {
    const fecha = new Date(Date.UTC(ahora.getUTCFullYear(), ahora.getUTCMonth(), ahora.getUTCDate() + offset));
    const indice = indiceDia(fecha.getUTCDay());
    for (const h of activos) {
      if (!h.dias[indice]) continue;
      const [hh, mm] = h.hora.split(":").map(Number);
      const cuando = new Date(Date.UTC(fecha.getUTCFullYear(), fecha.getUTCMonth(), fecha.getUTCDate(), hh, mm));
      if (cuando <= ahora) continue;
      if (!mejor || cuando < mejor.cuando) mejor = { horario: h, cuando };
    }
    if (mejor) return mejor;
  }
  return mejor;
}

export function diaRelativo(cuando, ahora) {
  const d = diasEntre(ahora, cuando);
  if (d === 0) return "hoy";
  if (d === 1) return "mañana";
  return NOMBRES_DIAS[indiceDia(cuando.getUTCDay())].toLowerCase();
}

// ---------- Estado del dispensador (EstadoDispensador.kt) ----------

export const VIGENCIA_MS = 90_000;

export function estadoDesdeFirebase(valor) {
  const m = valor && typeof valor === "object" ? valor : {};
  const num = (x) => (typeof x === "number" ? x : 0);
  return {
    enLinea: m.enLinea === true,
    ultimaConexion: num(m.ultimaConexion),
    ultimaRacion: num(m.ultimaRacion),
    ultimaPorcion: porcionDesdeClave(m.ultimaPorcion),
    rssi: typeof m.rssi === "number" ? m.rssi : null,
    version: typeof m.version === "string" ? m.version : null,
  };
}

/** En linea de verdad: dice enLinea y se reporto hace menos de 90 s (hora del servidor). */
export function enLineaA(estado, ahora) {
  return !!estado && estado.enLinea && estado.ultimaConexion > 0 && Math.abs(ahora - estado.ultimaConexion) < VIGENCIA_MS;
}

export function senal(rssi) {
  if (typeof rssi !== "number") return null;
  if (rssi >= -60) return "señal buena";
  if (rssi >= -72) return "señal regular";
  return "señal débil";
}

// ---------- Textos de tiempo (Envio.kt) ----------

export function haceCuanto(desdeMs, ahoraMs) {
  const seg = Math.max(0, Math.floor((ahoraMs - desdeMs) / 1000));
  if (seg < 60) return "hace un momento";
  if (seg < 3600) return `hace ${Math.floor(seg / 60)} min`;
  if (seg < 86400) return `hace ${Math.floor(seg / 3600)} h`;
  const d = Math.floor(seg / 86400);
  return d === 1 ? "hace 1 día" : `hace ${d} días`;
}

export function mayuscula(texto) {
  return texto ? texto.charAt(0).toUpperCase() + texto.slice(1) : texto;
}

// ---------- Historial (AgrupadorHistorial.kt) ----------

const MESES = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];

export function tituloDia(dia, hoy) {
  const d = diasEntre(dia, hoy);
  if (d === 0) return "Hoy";
  if (d === 1) return "Ayer";
  const nombre = NOMBRES_DIAS[indiceDia(dia.getUTCDay())];
  return `${nombre} ${dia.getUTCDate()} de ${MESES[dia.getUTCMonth()]}`;
}

export function horaDe(fechaMs) {
  const p = paredChile(fechaMs);
  return `${dosDigitos(p.getUTCHours())}:${dosDigitos(p.getUTCMinutes())}`;
}

export function racionDesdeFirebase(id, v) {
  if (!v || typeof v.fecha !== "number") return null;
  return {
    id,
    fecha: v.fecha,
    porcion: porcionDesdeClave(v.porcion) || PORCION_PREDETERMINADA,
    origen: origenDesdeClave(v.origen),
    uid: typeof v.uid === "string" ? v.uid : null,
  };
}

/** Raciones mas nuevas primero, agrupadas por dia: [{ titulo, cantidad, items: [{ racion, hora }] }] */
export function agruparHistorial(raciones, ahoraMs) {
  const hoy = paredChile(ahoraMs);
  const grupos = [];
  for (const r of [...raciones].sort((a, b) => b.fecha - a.fecha)) {
    const dia = paredChile(r.fecha);
    let g = grupos[grupos.length - 1];
    if (!g || !mismoDia(g.dia, dia)) {
      g = { dia, titulo: tituloDia(dia, hoy), items: [] };
      grupos.push(g);
    }
    g.items.push({ racion: r, hora: horaDe(r.fecha) });
  }
  return grupos.map((g) => ({ titulo: g.titulo, cantidad: g.items.length, items: g.items }));
}

/** "WiFi · tú", "WiFi · Tomás" o "Horario". */
export function textoOrigen(r, miUid, nombres) {
  const quien = r.uid ? (r.uid === miUid ? "tú" : nombres[r.uid]) : null;
  if (!quien || r.origen === "horario") return nombreOrigen(r.origen);
  return `${nombreOrigen(r.origen)} · ${quien}`;
}

// ---------- Validaciones (Validaciones.kt) ----------

const CORREO = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
const CODIGO = /^DISP-[0-9]{1,4}$/;
export const MIN_CLAVE = 8;

export const validar = {
  correo(t) {
    if (!t || !t.trim()) return "Escribe tu correo";
    return CORREO.test(t.trim()) ? null : "Ese correo no parece válido";
  },
  claveLogin(t) {
    return t ? null : "Escribe tu contraseña";
  },
  claveNueva(t) {
    if ((t || "").length < MIN_CLAVE) return `Usa al menos ${MIN_CLAVE} caracteres`;
    if (!/\p{L}/u.test(t) || !/[0-9]/.test(t)) return "Combina letras y números";
    return null;
  },
  confirmacion(clave, repetida) {
    return clave === repetida ? null : "Las contraseñas no coinciden";
  },
  nombre(t) {
    const s = (t || "").trim();
    if (s.length < 2) return "Escribe tu nombre";
    if (s.length > 40) return "Máximo 40 caracteres";
    return null;
  },
  mascota(t) {
    const s = (t || "").trim();
    if (!s) return "¿Cómo se llama tu mascota?";
    if (s.length > 30) return "Máximo 30 caracteres";
    return null;
  },
  codigo(t) {
    return normalizarCodigo(t) ? null : "El código se ve así: DISP-01";
  },
  pin(t) {
    return /^[0-9]{6}$/.test((t || "").trim()) ? null : "El PIN tiene 6 números";
  },
};

export function normalizarCodigo(texto) {
  const t = (texto || "").trim().toUpperCase().replace(/ /g, "");
  return CODIGO.test(t) ? t : null;
}

export function fuerzaClave(t) {
  if (!t) return 0;
  let p = 0;
  if (t.length >= MIN_CLAVE) p++;
  if (t.length >= 12) p++;
  if (/\p{Ll}/u.test(t) && /\p{Lu}/u.test(t)) p++;
  if (/[0-9]/.test(t)) p++;
  if (/[^\p{L}\p{N}]/u.test(t)) p++;
  return Math.min(p, 4);
}

export function textoFuerza(n) {
  return n <= 1 ? "Débil" : n === 2 ? "Regular" : n === 3 ? "Buena" : "Fuerte";
}

// ---------- Perfil y rutas (Perfil.kt, RutasFirebase.kt) ----------

export function elegirActual(guardado, enlazados) {
  if (guardado && enlazados.includes(guardado)) return guardado;
  return [...enlazados].sort()[0] || null;
}

export function perfilDesdeFirebase(valor) {
  if (!valor || typeof valor !== "object") return null;
  const lista = Object.entries(valor.dispensadores || {})
    .filter(([id, v]) => v === true && normalizarCodigo(id) === id)
    .map(([id]) => id)
    .sort();
  const p = {
    nombre: typeof valor.nombre === "string" ? valor.nombre : "",
    correo: typeof valor.correo === "string" ? valor.correo : "",
    mascota: typeof valor.mascota === "string" ? valor.mascota : "",
    actual: typeof valor.actual === "string" ? valor.actual : null,
    dispensadores: lista,
  };
  p.visible = elegirActual(p.actual, lista);
  p.inicial = (p.nombre.trim()[0] || "?").toUpperCase();
  return p;
}

export const rutas = {
  usuario: (uid) => `usuarios/${uid}`,
  dispensador: (id) => `dispensadores/${id}`,
  miembros: (id) => `dispensadores/${id}/miembros`,
  info: (id) => `dispensadores/${id}/info`,
  estado: (id) => `dispensadores/${id}/estado`,
  comando: (id) => `dispensadores/${id}/comando`,
  horarios: (id) => `dispensadores/${id}/horarios`,
  historial: (id) => `dispensadores/${id}/historial`,
};

export function perfilNuevo(nombre, correo, mascota) {
  return { nombre: nombre.trim(), correo: correo.trim(), mascota: mascota.trim() };
}

/** Enlazar en una sola escritura: si el PIN no coincide, Firebase rechaza todo. */
export function enlace(uid, id, nombre, pin, marcaServidor) {
  return {
    [`dispensadores/${id}/miembros/${uid}`]: { nombre: nombre.trim(), pin, desde: marcaServidor },
    [`usuarios/${uid}/dispensadores/${id}`]: true,
    [`usuarios/${uid}/actual`]: id,
  };
}

export function desenlace(uid, id, nuevoActual) {
  return {
    [`dispensadores/${id}/miembros/${uid}`]: null,
    [`usuarios/${uid}/dispensadores/${id}`]: null,
    [`usuarios/${uid}/actual`]: nuevoActual || null,
  };
}

export function cambioNombre(uid, nombre, dispensadores) {
  const limpio = nombre.trim();
  const mapa = { [`usuarios/${uid}/nombre`]: limpio };
  for (const id of dispensadores) mapa[`dispensadores/${id}/miembros/${uid}/nombre`] = limpio;
  return mapa;
}

/** Orden de dispensar. [marcaServidor] = serverTimestamp(): la regla exige timestamp === now. */
export function comando(porcion, uid, marcaServidor) {
  return { porcion, uid, timestamp: marcaServidor };
}

// ---------- Mensajes de error en español (Repo.kt) ----------

export function mensajeError(e) {
  const codigo = (e && e.code) || "";
  const texto = String((e && e.message) || "");
  switch (codigo) {
    case "auth/weak-password": return "La contraseña es muy débil";
    case "auth/email-already-in-use": return "Ya existe una cuenta con ese correo";
    case "auth/user-not-found": return "No hay una cuenta con ese correo";
    case "auth/invalid-credential":
    case "auth/invalid-login-credentials":
    case "auth/wrong-password":
    case "auth/invalid-email": return "El correo o la contraseña no son correctos";
    case "auth/network-request-failed": return "No hay internet. Revisa tu conexión.";
    case "auth/too-many-requests": return "Demasiados intentos. Espera un momento.";
    default: break;
  }
  if (esPermisoDenegado(e)) return "No tienes permiso para hacer eso en este dispensador";
  return "Algo salió mal. Inténtalo de nuevo.";
}

export function esPermisoDenegado(e) {
  const t = `${(e && e.code) || ""} ${(e && e.message) || ""}`.toLowerCase();
  return t.includes("permission_denied") || t.includes("permission denied");
}
