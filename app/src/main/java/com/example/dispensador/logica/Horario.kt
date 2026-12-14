package com.example.dispensador.logica

/**
 * Un horario de comida, tal como lo guarda Firebase en dispensadores/{id}/horarios/{hId}.
 * Las reglas exigen exactamente estos 4 campos: hora, porcion, dias y activo.
 * Autor: Luis (horarios).
 */
data class Horario(
    val id: String = "",
    val hora: String = "08:00",
    val porcion: Porcion = Porcion.PREDETERMINADA,
    val dias: List<Boolean> = List(7) { true },
    val activo: Boolean = true,
) {
    val horas: Int get() = hora.substringBefore(':').toIntOrNull() ?: 0
    val minutos: Int get() = hora.substringAfter(':').toIntOrNull() ?: 0

    /** Mapa listo para setValue(): solo los campos que aceptan las reglas. */
    fun aMapa(): Map<String, Any> = mapOf(
        "hora" to hora,
        "porcion" to porcion.clave,
        "dias" to DiasSemana.escribir(dias),
        "activo" to activo,
    )

    companion object {
        private val FORMATO_HORA = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")

        fun horaValida(hora: String): Boolean = FORMATO_HORA.matches(hora)

        /** "8" y "5" -> "08:05" */
        fun formatearHora(horas: Int, minutos: Int): String {
            require(horas in 0..23 && minutos in 0..59) { "Hora fuera de rango" }
            return "%02d:%02d".format(horas, minutos)
        }

        /**
         * Lee un horario desde los valores crudos de Firebase. Devuelve null si la hora no es valida,
         * para que un dato roto no haga caer la lista.
         */
        fun desdeFirebase(id: String, hora: Any?, porcion: Any?, dias: Any?, activo: Any?): Horario? {
            val h = hora as? String ?: return null
            if (!horaValida(h)) return null
            return Horario(
                id = id,
                hora = h,
                porcion = Porcion.desdeClave(porcion as? String) ?: Porcion.PREDETERMINADA,
                dias = DiasSemana.leer(dias as? String),
                activo = activo as? Boolean ?: true,
            )
        }

        /** Ordena por hora del dia (00:00 primero). */
        fun ordenar(lista: List<Horario>): List<Horario> = lista.sortedBy { it.horas * 60 + it.minutos }
    }
}
