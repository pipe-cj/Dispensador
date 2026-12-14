package com.example.dispensador.logica

/**
 * Lo que el ESP32 publica en dispensadores/{id}/estado.
 * Autor: Pipe (firmware) y Jorge (lo muestra en Inicio).
 */
data class EstadoDispensador(
    val enLinea: Boolean = false,
    val ultimaConexion: Long = 0,
    val ultimaRacion: Long = 0,
    val ultimaPorcion: Porcion? = null,
    val rssi: Int? = null,
    val version: String? = null,
) {
    /**
     * En línea de verdad: el ESP32 dice enLinea y escribió su estado hace menos de [VIGENCIA_MS].
     * Si el ESP32 se apaga de golpe no alcanza a poner enLinea en false; por eso se mira la hora.
     * [ahora] es la hora del servidor (EstadoApp.ahoraServidor()).
     */
    fun enLineaA(ahora: Long): Boolean =
        enLinea && ultimaConexion > 0 && kotlin.math.abs(ahora - ultimaConexion) < VIGENCIA_MS

    /** Texto corto de la señal WiFi a partir del RSSI en dBm. */
    val senal: String? get() = rssi?.let {
        when {
            it >= -60 -> "señal buena"
            it >= -72 -> "señal regular"
            else -> "señal débil"
        }
    }

    companion object {
        /** El firmware escribe su estado cada 30 s; con 90 s se toleran dos avisos perdidos. */
        const val VIGENCIA_MS = 90_000L

        fun desdeFirebase(valor: Any?): EstadoDispensador {
            val m = valor as? Map<*, *> ?: return EstadoDispensador()
            return EstadoDispensador(
                enLinea = m["enLinea"] as? Boolean ?: false,
                ultimaConexion = (m["ultimaConexion"] as? Number)?.toLong() ?: 0,
                ultimaRacion = (m["ultimaRacion"] as? Number)?.toLong() ?: 0,
                ultimaPorcion = Porcion.desdeClave(m["ultimaPorcion"] as? String),
                rssi = (m["rssi"] as? Number)?.toInt(),
                version = m["version"] as? String,
            )
        }
    }
}
