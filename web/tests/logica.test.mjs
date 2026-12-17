// Pruebas de la logica de la version web. Ejecutar desde la raiz del repo: node --test web/tests/
// Son las mismas ideas que app/src/test (Kotlin), mas las reglas de firebase/database.rules.json.
import test from "node:test";
import assert from "node:assert/strict";
import * as L from "../js/logica.js";

const reglaDias = /^[01]{7}$/;
const reglaHora = /^([01][0-9]|2[0-3]):[0-5][0-9]$/;
const reglaPorcion = /^(corto|medio|largo)$/;
const reglaCodigo = /^DISP-[0-9]{1,4}$/;

// Hora de pared de Chile armada a mano (campos UTC = hora local).
const pared = (y, m, d, h = 0, mi = 0) => new Date(Date.UTC(y, m - 1, d, h, mi));

test("dias ida y vuelta, lunes primero", () => {
  const lv = [true, true, true, true, true, false, false];
  const texto = L.escribirDias(lv);
  assert.equal(texto, "1111100");
  assert.match(texto, reglaDias);
  assert.deepEqual(L.leerDias(texto), lv);
});

test("dias invalidos se leen como todos", () => {
  assert.deepEqual(L.leerDias("abc"), Array(7).fill(true));
  assert.deepEqual(L.leerDias(null), Array(7).fill(true));
});

test("resumen de dias", () => {
  assert.equal(L.resumenDias(Array(7).fill(true)), "Todos los días");
  assert.equal(L.resumenDias([true, true, true, true, true, false, false]), "Lunes a viernes");
  assert.equal(L.resumenDias([false, false, false, false, false, true, true]), "Fin de semana");
  assert.equal(L.resumenDias([true, false, true, false, false, false, false]), "Lun, Mié");
});

test("el mapa del horario cumple las reglas de Firebase", () => {
  const m = L.horarioAMapa({ id: "x", hora: "08:05", porcion: "medio", dias: Array(7).fill(true), activo: true });
  assert.deepEqual(Object.keys(m).sort(), ["activo", "dias", "hora", "porcion"]);
  assert.match(m.hora, reglaHora);
  assert.match(m.porcion, reglaPorcion);
  assert.match(m.dias, reglaDias);
  assert.equal(m.activo, true);
});

test("un horario roto no hace caer la lista", () => {
  assert.equal(L.horarioDesdeFirebase("x", { hora: "25:00", porcion: "medio", dias: "1111111", activo: true }), null);
  assert.equal(L.horarioDesdeFirebase("x", { porcion: "medio" }), null);
  const h = L.horarioDesdeFirebase("x", { hora: "07:30", porcion: "gigante" });
  assert.equal(h.porcion, "medio");
  assert.equal(h.activo, true);
  const lista = L.horariosDesdeFirebase({ b: { hora: "20:00" }, a: { hora: "07:00" }, roto: { hora: "99:99" }, c: { hora: "12:00" } });
  assert.deepEqual(lista.map((x) => x.id), ["a", "c", "b"]);
});

test("porcion desde texto", () => {
  assert.equal(L.porcionDesdeClave("corto"), "corto");
  assert.equal(L.porcionDesdeClave(" LARGO "), "largo");
  assert.equal(L.porcionDesdeClave("gigante"), null);
  for (const p of L.PORCIONES) assert.match(p.clave, reglaPorcion);
});

test("proxima comida: hoy, mañana y otro dia", () => {
  const todos = Array(7).fill(true);
  const hs = [
    { id: "a", hora: "08:00", porcion: "medio", dias: todos, activo: true },
    { id: "b", hora: "20:00", porcion: "largo", dias: todos, activo: true },
  ];
  // Jueves 17 de diciembre de 2026, 12:00
  const ahora = pared(2026, 12, 17, 12, 0);
  let r = L.proximaComida(hs, ahora);
  assert.equal(r.horario.id, "b");
  assert.equal(L.diaRelativo(r.cuando, ahora), "hoy");
  r = L.proximaComida(hs, pared(2026, 12, 17, 21, 0));
  assert.equal(r.horario.id, "a");
  assert.equal(L.diaRelativo(r.cuando, pared(2026, 12, 17, 21, 0)), "mañana");
  // Solo sabados: desde el jueves
  const sab = [{ id: "s", hora: "09:00", porcion: "corto", dias: [false, false, false, false, false, true, false], activo: true }];
  r = L.proximaComida(sab, ahora);
  assert.equal(r.cuando.getUTCDate(), 19);
  assert.equal(L.diaRelativo(r.cuando, ahora), "sábado");
  // Pausados o sin dias: no hay proxima
  assert.equal(L.proximaComida([{ ...hs[0], activo: false }], ahora), null);
  // Misma hora exacta: pasa al dia siguiente
  r = L.proximaComida([hs[0]], pared(2026, 12, 17, 8, 0));
  assert.equal(L.diaRelativo(r.cuando, pared(2026, 12, 17, 8, 0)), "mañana");
});

test("en linea solo si se reporto hace menos de 90 s", () => {
  const ahora = 1_000_000_000;
  const e = L.estadoDesdeFirebase({ enLinea: true, ultimaConexion: ahora - 30_000, ultimaPorcion: "largo", rssi: -65 });
  assert.equal(L.enLineaA(e, ahora), true);
  assert.equal(L.enLineaA({ ...e, ultimaConexion: ahora - 120_000 }, ahora), false);
  assert.equal(L.enLineaA({ ...e, enLinea: false }, ahora), false);
  assert.equal(L.enLineaA(L.estadoDesdeFirebase(null), ahora), false);
  assert.equal(e.ultimaPorcion, "largo");
  assert.equal(L.senal(-65), "señal regular");
});

test("hace cuanto", () => {
  assert.equal(L.haceCuanto(0, 30_000), "hace un momento");
  assert.equal(L.haceCuanto(0, 5 * 60_000), "hace 5 min");
  assert.equal(L.haceCuanto(0, 3 * 3600_000), "hace 3 h");
  assert.equal(L.haceCuanto(0, 86_400_000), "hace 1 día");
  assert.equal(L.haceCuanto(0, 3 * 86_400_000), "hace 3 días");
  assert.equal(L.haceCuanto(10_000, 0), "hace un momento");
});

test("historial agrupado por dia en hora de Chile", () => {
  // 17 dic 2026 15:00 en Chile (UTC-3) = 18:00 UTC
  const ahora = Date.UTC(2026, 11, 17, 18, 0);
  const raciones = [
    { id: "1", fecha: Date.UTC(2026, 11, 17, 11, 0), porcion: "medio", origen: "horario", uid: null }, // hoy 08:00
    { id: "2", fecha: Date.UTC(2026, 11, 17, 2, 30), porcion: "corto", origen: "wifi", uid: "u1" },   // ayer 23:30 en Chile
    { id: "3", fecha: Date.UTC(2026, 11, 15, 12, 0), porcion: "largo", origen: "bluetooth", uid: "yo" }, // martes 15
  ];
  const g = L.agruparHistorial(raciones, ahora);
  assert.deepEqual(g.map((x) => x.titulo), ["Hoy", "Ayer", "Martes 15 de diciembre"]);
  assert.equal(g[0].items[0].hora, "08:00");
  assert.equal(g[1].items[0].hora, "23:30");
  assert.equal(L.textoOrigen(raciones[1], "yo", { u1: "Tomás" }), "WiFi · Tomás");
  assert.equal(L.textoOrigen(raciones[2], "yo", {}), "Bluetooth · tú");
  assert.equal(L.textoOrigen(raciones[0], "yo", {}), "Horario");
});

test("validaciones iguales a la app Android", () => {
  assert.equal(L.validar.correo(""), "Escribe tu correo");
  assert.equal(L.validar.correo("pipe@"), "Ese correo no parece válido");
  assert.equal(L.validar.correo(" pipe@inacap.cl "), null);
  assert.equal(L.validar.claveNueva("abc"), "Usa al menos 8 caracteres");
  assert.equal(L.validar.claveNueva("abcdefgh"), "Combina letras y números");
  assert.equal(L.validar.claveNueva("gatito2026"), null);
  assert.equal(L.validar.pin("12345"), "El PIN tiene 6 números");
  assert.equal(L.validar.pin("482915"), null);
  assert.equal(L.validar.nombre("P"), "Escribe tu nombre");
  assert.equal(L.validar.mascota(""), "¿Cómo se llama tu mascota?");
  assert.equal(L.normalizarCodigo(" disp-01 "), "DISP-01");
  assert.equal(L.normalizarCodigo("disp- 1"), "DISP-1");
  assert.equal(L.normalizarCodigo("DISP-12345"), null);
  assert.equal(L.fuerzaClave(""), 0);
  assert.equal(L.fuerzaClave("Gatito2026!"), 4);
});

test("perfil y dispensador visible", () => {
  const p = L.perfilDesdeFirebase({
    nombre: "Pipe", correo: "p@x.cl", mascota: "Michi", actual: "DISP-09",
    dispensadores: { "DISP-02": true, "DISP-01": true, "malo": true, "DISP-03": false },
  });
  assert.deepEqual(p.dispensadores, ["DISP-01", "DISP-02"]);
  assert.equal(p.visible, "DISP-01"); // el guardado ya no esta enlazado: se usa el primero
  assert.equal(p.inicial, "P");
  assert.equal(L.perfilDesdeFirebase(null), null);
  assert.equal(L.elegirActual("DISP-02", ["DISP-01", "DISP-02"]), "DISP-02");
  assert.equal(L.elegirActual(null, []), null);
});

test("rutas y escrituras iguales a RutasFirebase.kt", () => {
  const TS = { ".sv": "timestamp" };
  const e = L.enlace("uid1", "DISP-01", " Pipe ", "482915", TS);
  assert.deepEqual(e, {
    "dispensadores/DISP-01/miembros/uid1": { nombre: "Pipe", pin: "482915", desde: TS },
    "usuarios/uid1/dispensadores/DISP-01": true,
    "usuarios/uid1/actual": "DISP-01",
  });
  assert.deepEqual(L.desenlace("uid1", "DISP-01", null), {
    "dispensadores/DISP-01/miembros/uid1": null,
    "usuarios/uid1/dispensadores/DISP-01": null,
    "usuarios/uid1/actual": null,
  });
  assert.deepEqual(L.comando("largo", "uid1", TS), { porcion: "largo", uid: "uid1", timestamp: TS });
  assert.deepEqual(L.cambioNombre("u", " Ana ", ["DISP-01"]), { "usuarios/u/nombre": "Ana", "dispensadores/DISP-01/miembros/u/nombre": "Ana" });
  assert.equal(L.rutas.comando("DISP-01"), "dispensadores/DISP-01/comando");
  assert.match("DISP-01", reglaCodigo);
  assert.deepEqual(L.perfilNuevo(" Pipe ", "p@x.cl", " Michi "), { nombre: "Pipe", correo: "p@x.cl", mascota: "Michi" });
});

test("mensajes de error en español", () => {
  assert.equal(L.mensajeError({ code: "auth/invalid-credential" }), "El correo o la contraseña no son correctos");
  assert.equal(L.mensajeError({ code: "auth/email-already-in-use" }), "Ya existe una cuenta con ese correo");
  assert.equal(L.mensajeError({ code: "PERMISSION_DENIED", message: "PERMISSION_DENIED: Permission denied" }), "No tienes permiso para hacer eso en este dispensador");
  assert.equal(L.esPermisoDenegado(new Error("set at /x failed: permission_denied")), true);
  assert.equal(L.mensajeError(new Error("otra cosa")), "Algo salió mal. Inténtalo de nuevo.");
});

test("texto de la porcion en femenino", () => {
  assert.equal(L.textoPorcion("corto"), "Porción corta");
  assert.equal(L.textoPorcion("medio"), "Porción media");
  assert.equal(L.textoPorcion("largo"), "Porción larga");
});
