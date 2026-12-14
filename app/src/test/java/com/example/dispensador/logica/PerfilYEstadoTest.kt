package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfilYEstadoTest {

    @Test fun perfilConDosDispensadores() {
        val p = Perfil.desdeFirebase(mapOf(
            "nombre" to "Pipe", "correo" to "p@x.cl", "mascota" to "Firu", "actual" to "DISP-02",
            "dispensadores" to mapOf("DISP-02" to true, "DISP-01" to true, "basura" to true),
        ))!!
        assertEquals(listOf("DISP-01", "DISP-02"), p.dispensadores)
        assertEquals("DISP-02", p.dispensadorVisible)
        assertEquals("P", p.inicial)
    }

    @Test fun perfilSinDispensadores() {
        val p = Perfil.desdeFirebase(mapOf("nombre" to "Tomás", "correo" to "t@x.cl"))!!
        assertTrue(p.dispensadores.isEmpty())
        assertNull(p.dispensadorVisible)
        assertNull(Perfil.desdeFirebase(null))
    }

    @Test fun estadoDelEsp32() {
        // Firebase entrega los numeros como Long y a veces como Double
        val e = EstadoDispensador.desdeFirebase(mapOf(
            "enLinea" to true, "ultimaConexion" to 1_765_500_000_000L, "ultimaRacion" to 1.7655E12,
            "ultimaPorcion" to "largo", "rssi" to -58L, "version" to "2.0",
        ))
        assertTrue(e.enLinea)
        assertEquals(Porcion.LARGO, e.ultimaPorcion)
        assertEquals(-58, e.rssi)
        assertEquals("señal buena", e.senal)
        assertEquals(1_765_500_000_000L, e.ultimaRacion)
    }

    @Test fun estadoVacioNoSeCae() {
        val e = EstadoDispensador.desdeFirebase(null)
        assertFalse(e.enLinea)
        assertNull(e.senal)
        assertEquals("señal débil", EstadoDispensador(rssi = -80).senal)
    }

    @Test fun enLineaSoloSiReportoHacePoco() {
        val ahora = 1_765_500_000_000L
        assertTrue(EstadoDispensador(enLinea = true, ultimaConexion = ahora - 30_000).enLineaA(ahora))
        // el ESP32 se apago de golpe: dice enLinea pero no escribe hace 2 minutos
        assertFalse(EstadoDispensador(enLinea = true, ultimaConexion = ahora - 120_000).enLineaA(ahora))
        assertFalse(EstadoDispensador(enLinea = false, ultimaConexion = ahora).enLineaA(ahora))
        assertFalse(EstadoDispensador(enLinea = true, ultimaConexion = 0).enLineaA(ahora))
    }
}
