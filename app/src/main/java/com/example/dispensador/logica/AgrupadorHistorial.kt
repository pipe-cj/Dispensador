package com.example.dispensador.logica

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Agrupa las raciones por dia ("Hoy", "Ayer", "lunes 8 de diciembre") para la pantalla Historial.
 * Autor: Luis (historial).
 */
object AgrupadorHistorial {

    sealed class Fila {
        data class Encabezado(val titulo: String, val cantidad: Int) : Fila()
        data class Item(val racion: Racion, val hora: String) : Fila()
    }

    val ZONA_CHILE: ZoneId = ZoneId.of("America/Santiago")
    private val ES = Locale.forLanguageTag("es-CL")
    private val FORMATO_DIA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)
    private val FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm", ES)

    fun tituloDia(dia: LocalDate, hoy: LocalDate): String = when (dia) {
        hoy -> "Hoy"
        hoy.minusDays(1) -> "Ayer"
        else -> FORMATO_DIA.format(dia).replaceFirstChar { it.uppercase(ES) }
    }

    fun horaDe(fechaMs: Long, zona: ZoneId = ZONA_CHILE): String =
        FORMATO_HORA.format(Instant.ofEpochMilli(fechaMs).atZone(zona))

    /** Raciones mas nuevas primero, con un encabezado por dia. */
    fun agrupar(raciones: List<Racion>, hoy: LocalDate, zona: ZoneId = ZONA_CHILE): List<Fila> {
        val filas = mutableListOf<Fila>()
        raciones.sortedByDescending { it.fecha }
            .groupBy { Instant.ofEpochMilli(it.fecha).atZone(zona).toLocalDate() }
            .forEach { (dia, lista) ->
                filas += Fila.Encabezado(tituloDia(dia, hoy), lista.size)
                lista.forEach { filas += Fila.Item(it, horaDe(it.fecha, zona)) }
            }
        return filas
    }
}
