package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiasYHorariosTest {

    private val reglaDias = Regex("^[01]{7}$")
    private val reglaHora = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
    private val reglaPorcion = Regex("^(corto|medio|largo)$")

    @Test fun diasIdaYVuelta() {
        val lunesAViernes = listOf(true, true, true, true, true, false, false)
        val texto = DiasSemana.escribir(lunesAViernes)
        assertTrue(reglaDias.matches(texto))
        assertEquals(lunesAViernes, DiasSemana.leer(texto))
    }

    @Test fun diasInvalidosSeLeenComoTodos() {
        assertEquals(List(7) { true }, DiasSemana.leer("abc"))
        assertEquals(List(7) { true }, DiasSemana.leer(null))
    }

    @Test fun resumenDeDias() {
        assertEquals("Todos los días", DiasSemana.resumen(List(7) { true }))
        assertEquals("Lunes a viernes", DiasSemana.resumen(listOf(true, true, true, true, true, false, false)))
        assertEquals("Fin de semana", DiasSemana.resumen(listOf(false, false, false, false, false, true, true)))
        assertEquals("Lun, Mié", DiasSemana.resumen(listOf(true, false, true, false, false, false, false)))
    }

    @Test fun mapaDelHorarioCumpleLasReglas() {
        val h = Horario(hora = Horario.formatearHora(8, 5), porcion = Porcion.LARGO)
        val m = h.aMapa()
        assertEquals(setOf("hora", "porcion", "dias", "activo"), m.keys)
        assertTrue(reglaHora.matches(m["hora"] as String))
        assertTrue(reglaPorcion.matches(m["porcion"] as String))
        assertTrue(reglaDias.matches(m["dias"] as String))
        assertEquals(true, m["activo"])
        assertEquals("08:05", m["hora"])
    }

    @Test fun horarioRotoNoSeCae() {
        assertNull(Horario.desdeFirebase("x", "25:00", "medio", "1111111", true))
        assertNull(Horario.desdeFirebase("x", null, "medio", "1111111", true))
        val h = Horario.desdeFirebase("x", "07:30", "gigante", "1010101", null)!!
        assertEquals(Porcion.MEDIO, h.porcion)
        assertTrue(h.activo)
    }

    @Test fun ordenarPorHora() {
        val lista = listOf(Horario(id = "b", hora = "20:00"), Horario(id = "a", hora = "07:15"), Horario(id = "c", hora = "13:30"))
        assertEquals(listOf("a", "c", "b"), Horario.ordenar(lista).map { it.id })
    }

    @Test fun porcionDesdeTexto() {
        assertEquals(Porcion.CORTO, Porcion.desdeClave("corto"))
        assertEquals(Porcion.LARGO, Porcion.desdeClave(" LARGO "))
        assertNull(Porcion.desdeClave("gigante"))
        assertFalse(Porcion.entries.any { !reglaPorcion.matches(it.clave) })
    }
}
