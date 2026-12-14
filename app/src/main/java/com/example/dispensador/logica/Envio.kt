package com.example.dispensador.logica

/**
 * Camino de la orden de dispensar y textos de tiempo.
 * Autores: Jorge (Inicio) y Luis (Bluetooth).
 */
object Envio {
    /** Por donde mandar la orden, o por que conviene preguntar antes. */
    sealed class Decision {
        data object PorBluetooth : Decision()
        data object PorWifi : Decision()
        /** Sin Bluetooth y el ESP32 aparece desconectado de internet: se pregunta antes de mandar. */
        data object WifiSinConexion : Decision()
    }

    /**
     * El usuario no elige el camino: si el telefono tiene Bluetooth conectado al ESP32 se usa
     * (responde al instante, sirve aunque se caiga el WiFi); si no, la orden va por internet.
     */
    fun decidir(btConectado: Boolean, dispensadorEnLinea: Boolean): Decision = when {
        btConectado -> Decision.PorBluetooth
        dispensadorEnLinea -> Decision.PorWifi
        else -> Decision.WifiSinConexion
    }

    /**
     * "hace 2 min", "hace 3 h", "hace 2 días". [ahoraMs] debe venir corregido con la hora del servidor.
     */
    fun haceCuanto(desdeMs: Long, ahoraMs: Long): String {
        val seg = ((ahoraMs - desdeMs) / 1000).coerceAtLeast(0)
        return when {
            seg < 60 -> "hace un momento"
            seg < 3600 -> "hace ${seg / 60} min"
            seg < 86400 -> "hace ${seg / 3600} h"
            else -> {
                val d = seg / 86400
                if (d == 1L) "hace 1 día" else "hace $d días"
            }
        }
    }
}
