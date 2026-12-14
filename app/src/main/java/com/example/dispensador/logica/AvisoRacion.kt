package com.example.dispensador.logica

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Reglas del aviso "salio una racion programada" (sin Android, para poder probarlas).
 * El ESP32 ya anota cada racion de horario en el historial con origen = "horario";
 * la app solo tiene que decidir cuales son nuevas y armar el texto.
 * Autor: Pipe (integracion).
 */
object AvisoRacion {

    /** No se avisa de raciones mas viejas que esto (por ejemplo, despues de tener el telefono apagado). */
    const val VENTANA_MS = 30 * 60 * 1000L

    private val formatoHora = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Raciones de horario que todavia no se avisaron, de la mas antigua a la mas nueva.
     * - [ultimaAvisada]: fecha (ms) de la ultima racion avisada en este telefono (0 = ninguna).
     * - [ahora]: hora actual en ms. Las raciones de hace mas de [VENTANA_MS] se ignoran.
     */
    fun nuevas(raciones: List<Racion>, ultimaAvisada: Long, ahora: Long): List<Racion> =
        raciones
            .filter { it.origen == Origen.HORARIO }
            .filter { it.fecha > ultimaAvisada && it.fecha >= ahora - VENTANA_MS }
            .sortedBy { it.fecha }

    /** Hasta donde quedan avisadas despues de revisar [raciones] (nunca retrocede). */
    fun nuevaMarca(raciones: List<Racion>, ultimaAvisada: Long): Long =
        maxOf(ultimaAvisada, raciones.filter { it.origen == Origen.HORARIO }.maxOfOrNull { it.fecha } ?: 0L)

    fun titulo(mascota: String?): String {
        val nombre = mascota?.trim().orEmpty()
        return if (nombre.isEmpty()) "Comida servida" else "Comida servida a $nombre"
    }

    fun texto(r: Racion, zona: ZoneId = ZoneId.systemDefault()): String =
        "Ración programada de las ${hora(r.fecha, zona)} · porción ${r.porcion.nombre}"

    fun hora(fecha: Long, zona: ZoneId = ZoneId.systemDefault()): String =
        formatoHora.format(Instant.ofEpochMilli(fecha).atZone(zona))

    /** Numero de notificacion estable por racion, para no duplicar si llega dos veces. */
    fun idNotificacion(dispensadorId: String, racionId: String): Int =
        ("$dispensadorId/$racionId".hashCode() and 0x7FFFFFFF).coerceAtLeast(100)
}
