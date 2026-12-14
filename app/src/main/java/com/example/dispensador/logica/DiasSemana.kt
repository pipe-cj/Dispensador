package com.example.dispensador.logica

/**
 * Los dias de un horario se guardan como 7 caracteres '0'/'1' (regla de Firebase: ^[01]{7}$).
 *
 * ORDEN: posicion 0 = lunes ... posicion 6 = domingo ("1111100" = lunes a viernes).
 * Si el firmware del ESP32 usa otro orden (por ejemplo domingo primero, como tm_wday en C),
 * basta con cambiar [LUNES_PRIMERO] a false: toda la app usa esta clase para leer y escribir.
 * Autor: Luis (horarios).
 */
object DiasSemana {

    /** true = "LMMJVSD" (lunes primero). false = "DLMMJVS" (domingo primero). */
    const val LUNES_PRIMERO = true

    const val TODOS = "1111111"

    /** Letras para mostrar, siempre de lunes a domingo. */
    val LETRAS = listOf("L", "M", "M", "J", "V", "S", "D")
    val NOMBRES = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

    /**
     * Convierte el texto de Firebase en 7 booleanos ordenados de lunes (0) a domingo (6).
     * Un texto invalido se lee como "todos los dias" para no perder el horario.
     */
    fun leer(texto: String?): List<Boolean> {
        if (texto == null || !esValido(texto)) return List(7) { true }
        val bits = texto.map { it == '1' }
        return if (LUNES_PRIMERO) bits else bits.drop(1) + bits.first()
    }

    /** Convierte 7 booleanos (lunes..domingo) al texto que se guarda en Firebase. */
    fun escribir(lunesADomingo: List<Boolean>): String {
        require(lunesADomingo.size == 7) { "Se necesitan 7 dias" }
        val ordenados = if (LUNES_PRIMERO) lunesADomingo
        else listOf(lunesADomingo.last()) + lunesADomingo.dropLast(1)
        return ordenados.joinToString("") { if (it) "1" else "0" }
    }

    fun esValido(texto: String): Boolean = texto.length == 7 && texto.all { it == '0' || it == '1' }

    /**
     * Indice lunes=0..domingo=6 a partir de java.time.DayOfWeek.getValue() (lunes=1..domingo=7).
     */
    fun indiceDesdeIso(diaIso: Int): Int = (diaIso - 1).mod(7)

    /** Texto corto para la tarjeta: "Todos los días", "Lunes a viernes", "Fin de semana" o "L, M, V". */
    fun resumen(lunesADomingo: List<Boolean>): String {
        val activos = lunesADomingo.count { it }
        return when {
            activos == 7 -> "Todos los días"
            activos == 0 -> "Ningún día"
            lunesADomingo == listOf(true, true, true, true, true, false, false) -> "Lunes a viernes"
            lunesADomingo == listOf(false, false, false, false, false, true, true) -> "Fin de semana"
            else -> lunesADomingo.mapIndexedNotNull { i, on -> if (on) NOMBRES[i].take(3) else null }
                .joinToString(", ")
        }
    }
}
