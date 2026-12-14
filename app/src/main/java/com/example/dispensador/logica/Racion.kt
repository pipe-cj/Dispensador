package com.example.dispensador.logica

/** Desde donde llego la orden de una racion (regla: wifi|bluetooth|horario|serial). */
enum class Origen(val clave: String, val nombre: String) {
    WIFI("wifi", "WiFi"),
    BLUETOOTH("bluetooth", "Bluetooth"),
    HORARIO("horario", "Horario"),
    SERIAL("serial", "Cable USB");

    companion object {
        fun desdeClave(texto: String?): Origen = entries.firstOrNull { it.clave == texto } ?: WIFI
    }
}

/**
 * Una racion del historial (dispensadores/{id}/historial/{eId}). La escribe el ESP32.
 * [fecha] es milisegundos desde 1970 (hora del servidor de Firebase).
 * Autor: Luis (historial).
 */
data class Racion(
    val id: String,
    val fecha: Long,
    val porcion: Porcion,
    val origen: Origen,
    /** Quien mando la orden (vacio en las de horario). Sirve para mostrar "WiFi · Tomás". */
    val uid: String? = null,
) {
    companion object {
        fun desdeFirebase(id: String, fecha: Any?, porcion: Any?, origen: Any?): Racion? {
            val f = (fecha as? Number)?.toLong() ?: return null
            return Racion(
                id = id,
                fecha = f,
                porcion = Porcion.desdeClave(porcion as? String) ?: Porcion.PREDETERMINADA,
                origen = Origen.desdeClave(origen as? String),
            )
        }
    }
}
