// Todo lo que la version web lee o escribe en Firebase pasa por aqui (como Repo.kt + EstadoApp.kt).
// Usa el SDK web de Firebase desde su CDN oficial. Las rutas y los datos son los mismos que la
// app Android, asi que las reglas v3 de firebase/database.rules.json sirven sin cambios.
import * as L from "./logica.js";

const VERSION_SDK = "11.10.0";
const CDN = `https://www.gstatic.com/firebasejs/${VERSION_SDK}`;

export async function crearDatosFirebase(config) {
  const [{ initializeApp }, A, D] = await Promise.all([
    import(`${CDN}/firebase-app.js`),
    import(`${CDN}/firebase-auth.js`),
    import(`${CDN}/firebase-database.js`),
  ]);

  const app = initializeApp(config);
  const auth = A.getAuth(app);
  const db = D.getDatabase(app);
  const r = (ruta) => (ruta ? D.ref(db, ruta) : D.ref(db));

  const estado = vacio();
  const oyentes = new Set();
  let desfase = 0;
  let quitarPerfil = null;
  let quitarDispensador = [];

  function vacio() {
    return {
      listo: false, usuario: null, perfil: null, actual: null,
      estado: L.estadoDesdeFirebase(null), mascota: null,
      horarios: [], historial: [], miembros: {},
    };
  }

  function emitir() {
    for (const fn of oyentes) fn(estado);
  }

  function escuchar(ruta, alCambiar, q = null) {
    return D.onValue(q || r(ruta), (snap) => { alCambiar(snap.val()); emitir(); }, () => {
      // Sin permiso o sesion vencida: se deja el ultimo dato conocido.
    });
  }

  function cambiarDispensador(id) {
    quitarDispensador.forEach((q) => q());
    quitarDispensador = [];
    Object.assign(estado, {
      actual: id, estado: L.estadoDesdeFirebase(null), mascota: null,
      horarios: [], historial: [], miembros: {},
    });
    if (!id) return;
    quitarDispensador.push(
      escuchar(L.rutas.estado(id), (v) => { estado.estado = L.estadoDesdeFirebase(v); }),
      escuchar(`${L.rutas.info(id)}/mascota`, (v) => { estado.mascota = typeof v === "string" ? v : null; }),
      escuchar(L.rutas.horarios(id), (v) => { estado.horarios = L.horariosDesdeFirebase(v); }),
      escuchar(null, (v) => {
        estado.historial = Object.entries(v || {}).map(([k, x]) => L.racionDesdeFirebase(k, x)).filter(Boolean);
      }, D.query(r(L.rutas.historial(id)), D.orderByChild("fecha"), D.limitToLast(100))),
      escuchar(L.rutas.miembros(id), (v) => {
        estado.miembros = Object.fromEntries(Object.entries(v || {}).map(([uid, m]) => [uid, (m && m.nombre) || ""]));
      }),
    );
  }

  function detener() {
    quitarDispensador.forEach((q) => q());
    quitarDispensador = [];
    if (quitarPerfil) quitarPerfil();
    quitarPerfil = null;
  }

  D.onValue(r(".info/serverTimeOffset"), (s) => { desfase = Number(s.val()) || 0; });

  A.onAuthStateChanged(auth, (u) => {
    detener();
    Object.assign(estado, vacio(), { listo: true });
    if (u) {
      estado.usuario = { uid: u.uid, email: u.email, displayName: u.displayName };
      // El perfil puede tardar un momento; mientras, la app muestra "cargando".
      estado.perfilCargado = false;
      quitarPerfil = escuchar(L.rutas.usuario(u.uid), (v) => {
        estado.perfil = L.perfilDesdeFirebase(v);
        estado.perfilCargado = true;
        const visible = estado.perfil ? estado.perfil.visible : null;
        if (visible !== estado.actual) cambiarDispensador(visible);
      });
    }
    emitir();
  });

  const uid = () => auth.currentUser && auth.currentUser.uid;
  const intentar = async (fn) => {
    try { await fn(); return null; } catch (e) { return L.mensajeError(e); }
  };

  return {
    demo: false,
    estado,
    suscribir(fn) { oyentes.add(fn); fn(estado); return () => oyentes.delete(fn); },
    ahoraServidor: () => Date.now() + desfase,

    // ---------- Cuenta ----------
    entrar: (correo, clave) => intentar(() => A.signInWithEmailAndPassword(auth, correo.trim(), clave)),

    registrar: (nombre, mascota, correo, clave) => intentar(async () => {
      const cred = await A.createUserWithEmailAndPassword(auth, correo.trim(), clave);
      A.updateProfile(cred.user, { displayName: nombre.trim() }).catch(() => {});
      await D.set(r(L.rutas.usuario(cred.user.uid)), L.perfilNuevo(nombre, cred.user.email || correo, mascota));
    }),

    recuperarClave: (correo) => intentar(() => A.sendPasswordResetEmail(auth, correo.trim())),

    async cambiarClave(actual, nueva) {
      const u = auth.currentUser;
      if (!u || !u.email) return "Vuelve a iniciar sesión";
      try {
        await A.reauthenticateWithCredential(u, A.EmailAuthProvider.credential(u.email, actual));
      } catch {
        return "La contraseña actual no es correcta";
      }
      return intentar(() => A.updatePassword(u, nueva));
    },

    cambiarNombre(nombre) {
      const id = uid();
      if (!id) return Promise.resolve("Vuelve a iniciar sesión");
      if (auth.currentUser) A.updateProfile(auth.currentUser, { displayName: nombre.trim() }).catch(() => {});
      const lista = estado.perfil ? estado.perfil.dispensadores : [];
      return intentar(() => D.update(r(""), L.cambioNombre(id, nombre, lista)));
    },

    salir: () => A.signOut(auth),

    // ---------- Dispensadores ----------
    async enlazar(codigo, pin) {
      const id = uid();
      if (!id) return "Vuelve a iniciar sesión";
      try {
        const snap = await D.get(r(L.rutas.usuario(id)));
        const perfil = L.perfilDesdeFirebase(snap.val());
        if (perfil && perfil.dispensadores.includes(codigo)) {
          await D.set(r(`${L.rutas.usuario(id)}/actual`), codigo);
          return null;
        }
        const nombre = (perfil && perfil.nombre.length >= 2 && perfil.nombre)
          || (auth.currentUser.displayName && auth.currentUser.displayName.length >= 2 && auth.currentUser.displayName)
          || "Dueño";
        try {
          await D.update(r(""), L.enlace(id, codigo, nombre, pin, D.serverTimestamp()));
        } catch (e) {
          return L.esPermisoDenegado(e) ? "El código o el PIN no coinciden. Revisa la etiqueta del dispensador." : L.mensajeError(e);
        }
        // Si el dispensador todavia no tiene nombre de mascota, se pone el del registro.
        try {
          const m = await D.get(r(`${L.rutas.info(codigo)}/mascota`));
          if (!m.exists() && perfil && perfil.mascota) await D.set(r(`${L.rutas.info(codigo)}/mascota`), perfil.mascota.trim());
        } catch { /* no es importante */ }
        return null;
      } catch (e) {
        return L.mensajeError(e);
      }
    },

    desenlazar(codigo, nuevoActual) {
      const id = uid();
      if (!id) return Promise.resolve("Vuelve a iniciar sesión");
      return intentar(() => D.update(r(""), L.desenlace(id, codigo, nuevoActual)));
    },

    elegirDispensador(codigo) {
      const id = uid();
      if (id) D.set(r(`${L.rutas.usuario(id)}/actual`), codigo).catch(() => {});
    },

    cambiarMascota: (mascota) =>
      intentar(() => D.set(r(`${L.rutas.info(estado.actual)}/mascota`), mascota.trim())),

    async leerDispensador(codigo) {
      try {
        const s = (await D.get(r(L.rutas.dispensador(codigo)))).val() || {};
        return {
          id: codigo,
          mascota: s.info && typeof s.info.mascota === "string" ? s.info.mascota : null,
          estado: L.estadoDesdeFirebase(s.estado),
          personas: Object.keys(s.miembros || {}).length,
        };
      } catch {
        return { id: codigo, mascota: null, estado: L.estadoDesdeFirebase(null), personas: 0 };
      }
    },

    // ---------- Dispensar por internet ----------
    dispensar(porcion) {
      const id = uid();
      if (!id) return Promise.resolve("Vuelve a iniciar sesión");
      return intentar(() => D.set(r(L.rutas.comando(estado.actual)), L.comando(porcion, id, D.serverTimestamp())));
    },

    // ---------- Horarios ----------
    guardarHorario(h) {
      const lista = r(L.rutas.horarios(estado.actual));
      const destino = h.id ? D.child(lista, h.id) : D.push(lista);
      return intentar(() => D.set(destino, L.horarioAMapa(h)));
    },

    activarHorario: (hid, activo) =>
      intentar(() => D.set(r(`${L.rutas.horarios(estado.actual)}/${hid}/activo`), activo)),

    borrarHorario: (hid) => intentar(() => D.remove(r(`${L.rutas.horarios(estado.actual)}/${hid}`))),
  };
}
