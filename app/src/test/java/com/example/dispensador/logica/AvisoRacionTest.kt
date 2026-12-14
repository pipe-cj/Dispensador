package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** Pruebas del aviso de raciones programadas. Autor: Pipe. */
class AvisoRacionTest {

    private val zona = ZoneId.of("America/Santiago")
    private fun ms(h: Int, m: Int) = LocalDateTime.of(2026, 12, 14, h, m).atZone(zona).toInstant().toEpochMilli()

    private fun racion(id: String, h: Int, m: Int, origen: Origen = Origen.HORARIO, porcion: Porcion = Porcion.MEDIO) =
        Racion(id = id, fecha = ms(h, m), porcion = porcion, origen = origen)

    @Test fun soloAvisaLasDeHorario() {
        val lista = listOf(racion("a", 8, 0), racion("b", 8, 1, Origen.WIFI), racion("c", 8, 2, Origen.BLUETOOTH))
        val nuevas = AvisoRacion.nuevas(lista, ultimaAvisada = 0L, ahora = ms(8, 5))
        assertEquals(listOf("a"), nuevas.map { it.id })
    }

    @Test fun noRepiteLasYaAvisadas() {
        val lista = listOf(racion("a", 8, 0), racion("b", 8, 10))
        val nuevas = AvisoRacion.nuevas(lista, ultimaAvisada = ms(8, 0), ahora = ms(8, 11))
        assertEquals(listOf("b"), nuevas.map { it.id })
    }

    @Test fun ignoraLasViejas() {
        // El telefono estuvo apagado: la racion de las 8 ya no se avisa a las 9.
        val lista = listOf(racion("a", 8, 0), racion("b", 8, 45))
        val nuevas = AvisoRacion.nuevas(lista, ultimaAvisada = 0L, ahora = ms(9, 0))
        assertEquals(listOf("b"), nuevas.map { it.id })
    }

    @Test fun ordenaDeLaMasAntigua() {
        val lista = listOf(racion("tarde", 8, 20), racion("temprano", 8, 10))
        assertEquals(listOf("temprano", "tarde"), AvisoRacion.nuevas(lista, 0L, ms(8, 21)).map { it.id })
    }

    @Test fun marcaNoRetrocedeNiCuentaManuales() {
        val lista = listOf(racion("a", 8, 0), racion("b", 9, 0, Origen.WIFI))
        assertEquals(ms(8, 0), AvisoRacion.nuevaMarca(lista, 0L))
        assertEquals(ms(10, 0), AvisoRacion.nuevaMarca(lista, ms(10, 0)))
        assertEquals(0L, AvisoRacion.nuevaMarca(emptyList(), 0L))
    }

    @Test fun textoDelAviso() {
        assertEquals("Comida servida a Firulais", AvisoRacion.titulo(" Firulais "))
        assertEquals("Comida servida", AvisoRacion.titulo(null))
        assertEquals(
            "Ración programada de las 08:05 · porción Largo",
            AvisoRacion.texto(racion("a", 8, 5, porcion = Porcion.LARGO), zona),
        )
    }

    @Test fun idDeNotificacionEstableYPositivo() {
        val id = AvisoRacion.idNotificacion("DISP-01", "-Nabc")
        assertEquals(id, AvisoRacion.idNotificacion("DISP-01", "-Nabc"))
        assertTrue(id >= 100)
        assertTrue(id != AvisoRacion.idNotificacion("DISP-02", "-Nabc"))
    }
}
