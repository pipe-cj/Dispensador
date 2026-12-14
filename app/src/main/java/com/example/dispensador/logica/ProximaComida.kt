package com.example.dispensador.logica

import java.time.LocalDateTime

/**
 * Calcula la proxima comida programada para la tarjeta de Inicio.
 * Autor: Jorge (pantalla de Inicio).
 */
object ProximaComida {

    data class Resultado(val horario: Horario, val cuando: LocalDateTime) {
        /** "hoy", "mañana" o el nombre del dia. */
        fun diaRelativo(ahora: LocalDateTime): String {
            val dias = java.time.temporal.ChronoUnit.DAYS.between(ahora.toLocalDate(), cuando.toLocalDate())
            return when (dias) {
                0L -> "hoy"
                1L -> "mañana"
                else -> DiasSemana.NOMBRES[DiasSemana.indiceDesdeIso(cuando.dayOfWeek.value)].lowercase()
            }
        }
    }

    /**
     * Busca, desde [ahora] (exclusivo), el horario activo mas cercano en los proximos 7 dias.
     * Devuelve null si no hay horarios activos con algun dia marcado.
     */
    fun calcular(horarios: List<Horario>, ahora: LocalDateTime): Resultado? {
        val activos = horarios.filter { it.activo && it.dias.any { d -> d } }
        if (activos.isEmpty()) return null
        var mejor: Resultado? = null
        for (offset in 0..7) {
            val fecha = ahora.toLocalDate().plusDays(offset.toLong())
            val indice = DiasSemana.indiceDesdeIso(fecha.dayOfWeek.value)
            for (h in activos) {
                if (!h.dias[indice]) continue
                val cuando = fecha.atTime(h.horas, h.minutos)
                if (!cuando.isAfter(ahora)) continue
                if (mejor == null || cuando.isBefore(mejor.cuando)) mejor = Resultado(h, cuando)
            }
            if (mejor != null) return mejor
        }
        return mejor
    }
}
