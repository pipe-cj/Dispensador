package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class InicioYHistorialTest {

    // Viernes 11 de diciembre de 2026, 10:00
    private val viernes10 = LocalDateTime.of(2026, 12, 11, 10, 0)

    @Test fun proximaComidaHoy() {
        val hs = listOf(Horario(id = "a", hora = "08:00"), Horario(id = "b", hora = "13:30"))
        val r = ProximaComida.calcular(hs, viernes10)!!
        assertEquals("b", r.horario.id)
        assertEquals("hoy", r.diaRelativo(viernes10))
    }

    @Test fun proximaComidaManana() {
        val hs = listOf(Horario(id = "a", hora = "08:00"))
        val r = ProximaComida.calcular(hs, viernes10)!!
        assertEquals(LocalDateTime.of(2026, 12, 12, 8, 0), r.cuando)
        assertEquals("mañana", r.diaRelativo(viernes10))
    }

    @Test fun proximaComidaRespetaDiasYPausados() {
        val soloLunes = listOf(true, false, false, false, false, false, false)
        val hs = listOf(
            Horario(id = "lunes", hora = "09:00", dias = soloLunes),
            Horario(id = "pausado", hora = "11:00", activo = false),
        )
        val r = ProximaComida.calcular(hs, viernes10)!!
        assertEquals("lunes", r.horario.id)
        assertEquals(LocalDateTime.of(2026, 12, 14, 9, 0), r.cuando)
        assertEquals("lunes", r.diaRelativo(viernes10))
    }

    @Test fun sinHorariosActivos() {
        assertNull(ProximaComida.calcular(emptyList(), viernes10))
        assertNull(ProximaComida.calcular(listOf(Horario(activo = false)), viernes10))
    }

    @Test fun laAppEligeElCaminoSola() {
        assertEquals(Envio.Decision.PorBluetooth, Envio.decidir(btConectado = true, dispensadorEnLinea = true))
        assertEquals(Envio.Decision.PorBluetooth, Envio.decidir(btConectado = true, dispensadorEnLinea = false))
        assertEquals(Envio.Decision.PorWifi, Envio.decidir(btConectado = false, dispensadorEnLinea = true))
        assertEquals(Envio.Decision.WifiSinConexion, Envio.decidir(btConectado = false, dispensadorEnLinea = false))
    }

    @Test fun haceCuanto() {
        assertEquals("hace un momento", Envio.haceCuanto(0, 30_000))
        assertEquals("hace 5 min", Envio.haceCuanto(0, 5 * 60_000L))
        assertEquals("hace 2 h", Envio.haceCuanto(0, 2 * 3_600_000L))
        assertEquals("hace 1 día", Envio.haceCuanto(0, 86_400_000L))
    }

    @Test fun historialAgrupadoPorDia() {
        val zona = ZoneId.of("America/Santiago")
        val hoy = LocalDate.of(2026, 12, 11)
        fun ms(d: Int, h: Int) = LocalDateTime.of(2026, 12, d, h, 0).atZone(zona).toInstant().toEpochMilli()
        val raciones = listOf(
            Racion("1", ms(11, 8), Porcion.MEDIO, Origen.HORARIO),
            Racion("2", ms(11, 13), Porcion.CORTO, Origen.WIFI),
            Racion("3", ms(10, 20), Porcion.LARGO, Origen.BLUETOOTH),
            Racion("4", ms(8, 9), Porcion.MEDIO, Origen.HORARIO),
        )
        val filas = AgrupadorHistorial.agrupar(raciones, hoy, zona)
        val encabezados = filas.filterIsInstance<AgrupadorHistorial.Fila.Encabezado>()
        assertEquals(listOf("Hoy", "Ayer"), encabezados.take(2).map { it.titulo })
        assertTrue(encabezados[2].titulo.startsWith("Martes"))
        // La mas nueva va primero
        val primera = filas[1] as AgrupadorHistorial.Fila.Item
        assertEquals("2", primera.racion.id)
        assertEquals("13:00", primera.hora)
    }

    @Test fun racionDesdeFirebase() {
        val r = Racion.desdeFirebase("k", 1_700_000_000_000L, "largo", "bluetooth")!!
        assertEquals(Porcion.LARGO, r.porcion)
        assertEquals(Origen.BLUETOOTH, r.origen)
        assertNull(Racion.desdeFirebase("k", null, "largo", "wifi"))
    }
}
