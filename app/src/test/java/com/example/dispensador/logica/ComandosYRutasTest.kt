package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComandosYRutasTest {

    @Test fun letrasDeLasPorciones() {
        assertEquals("C\n", ComandosBt.dispensar(Porcion.CORTO))
        assertEquals("M\n", ComandosBt.dispensar(Porcion.MEDIO))
        assertEquals("L\n", ComandosBt.dispensar(Porcion.LARGO))
        assertEquals("P\n", ComandosBt.ping())
    }

    @Test fun comandoWifi() {
        assertEquals("WIFI:Casa;perro2026\n", ComandosBt.configurarWifi("Casa", "perro2026"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun comandoWifiRechazaRedConPuntoYComa() {
        ComandosBt.configurarWifi("mi;red", "perro2026")
    }

    @Test fun respuestasDelEsp32() {
        assertEquals(ComandosBt.Respuesta.OK, ComandosBt.clasificar("OK:M"))
        assertEquals(ComandosBt.Respuesta.PONG, ComandosBt.clasificar("pong\r"))
        assertEquals(ComandosBt.Respuesta.ERROR, ComandosBt.clasificar("ERR:ocupado"))
        assertEquals(ComandosBt.Respuesta.OTRA, ComandosBt.clasificar("DISPENSANDO:medio"))
    }

    @Test fun comandoFirebaseTieneSoloLosCamposPermitidos() {
        val marca = Any()
        val m = RutasFirebase.comando(Porcion.MEDIO, "uid123", marca)
        assertEquals(setOf("porcion", "uid", "timestamp"), m.keys)
        assertEquals("medio", m["porcion"])
        assertTrue(m["timestamp"] === marca)
    }

    @Test fun perfilDelRegistroTraeLaMascota() {
        val p = RutasFirebase.perfilNuevo(" Pipe ", "p@x.cl", " Firu ")
        assertEquals(setOf("nombre", "correo", "mascota"), p.keys)
        assertEquals("Pipe", p["nombre"])
        assertEquals("Firu", p["mascota"])
    }

    @Test fun enlaceEscribeMiembroYListaDeLaCuenta() {
        val marca = Any()
        val m = RutasFirebase.enlace("u1", "DISP-01", "Pipe", "482915", marca)
        assertEquals(setOf("dispensadores/DISP-01/miembros/u1", "usuarios/u1/dispensadores/DISP-01", "usuarios/u1/actual"), m.keys)
        @Suppress("UNCHECKED_CAST")
        val miembro = m["dispensadores/DISP-01/miembros/u1"] as Map<String, Any>
        assertEquals(setOf("nombre", "pin", "desde"), miembro.keys)
        assertEquals("482915", miembro["pin"])
        assertTrue(miembro["desde"] === marca)
        assertEquals(true, m["usuarios/u1/dispensadores/DISP-01"])
    }

    @Test fun desenlaceBorraSoloLoDeEstaCuenta() {
        val m = RutasFirebase.desenlace("u1", "DISP-01", "DISP-02")
        assertEquals(null, m["dispensadores/DISP-01/miembros/u1"])
        assertEquals(null, m["usuarios/u1/dispensadores/DISP-01"])
        assertEquals("DISP-02", m["usuarios/u1/actual"])
        assertTrue(m.keys.none { it.contains("u2") })
    }

    @Test fun cambioDeNombreLlegaATodosLosDispensadores() {
        val m = RutasFirebase.cambioNombre("u1", " Felipe ", listOf("DISP-01", "DISP-02"))
        assertEquals("Felipe", m["usuarios/u1/nombre"])
        assertEquals("Felipe", m["dispensadores/DISP-01/miembros/u1/nombre"])
        assertEquals("Felipe", m["dispensadores/DISP-02/miembros/u1/nombre"])
    }

    @Test fun dispensadorActual() {
        assertEquals("DISP-02", RutasFirebase.elegirActual("DISP-02", listOf("DISP-01", "DISP-02")))
        assertEquals("DISP-01", RutasFirebase.elegirActual("DISP-09", listOf("DISP-02", "DISP-01")))
        assertEquals(null, RutasFirebase.elegirActual(null, emptyList()))
        assertEquals("dispensadores/DISP-01/comando", RutasFirebase.comando("DISP-01"))
    }
}
