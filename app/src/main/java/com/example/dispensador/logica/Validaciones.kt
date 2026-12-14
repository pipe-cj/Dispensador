package com.example.dispensador.logica

/**
 * Reglas de los formularios. Son las mismas que exigen las reglas de Firebase,
 * asi el usuario ve el error en pantalla antes de que el servidor lo rechace.
 * Autor: Tomas (acceso y seguridad).
 */
object Validaciones {

    private val CORREO = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val CODIGO_DISPENSADOR = Regex("^DISP-[0-9]{1,4}$")

    const val MIN_CLAVE = 8

    /** null = valido. Si no, el mensaje de error para mostrar debajo del campo. */
    fun correo(texto: String): String? = when {
        texto.isBlank() -> "Escribe tu correo"
        !CORREO.matches(texto.trim()) -> "Ese correo no parece válido"
        else -> null
    }

    fun claveLogin(texto: String): String? = if (texto.isEmpty()) "Escribe tu contraseña" else null

    fun claveNueva(texto: String): String? = when {
        texto.length < MIN_CLAVE -> "Usa al menos $MIN_CLAVE caracteres"
        !texto.any { it.isLetter() } || !texto.any { it.isDigit() } -> "Combina letras y números"
        else -> null
    }

    fun confirmacion(clave: String, repetida: String): String? =
        if (clave != repetida) "Las contraseñas no coinciden" else null

    /** Reglas: nombre de 2 a 40 caracteres. */
    fun nombre(texto: String): String? {
        val t = texto.trim()
        return when {
            t.length < 2 -> "Escribe tu nombre"
            t.length > 40 -> "Máximo 40 caracteres"
            else -> null
        }
    }

    /** Reglas: mascota de hasta 30 caracteres. */
    fun mascota(texto: String): String? {
        val t = texto.trim()
        return when {
            t.isEmpty() -> "¿Cómo se llama tu mascota?"
            t.length > 30 -> "Máximo 30 caracteres"
            else -> null
        }
    }

    /** "disp-1", " DISP-01 " -> "DISP-1" / "DISP-01". Devuelve null si no se puede normalizar. */
    fun normalizarCodigo(texto: String): String? {
        val t = texto.trim().uppercase().replace(" ", "")
        return if (CODIGO_DISPENSADOR.matches(t)) t else null
    }

    fun codigoDispensador(texto: String): String? =
        if (normalizarCodigo(texto) == null) "El código se ve así: DISP-01" else null

    /** PIN de la etiqueta del dispensador: 6 numeros. */
    fun pin(texto: String): String? =
        if (Regex("^[0-9]{6}$").matches(texto.trim())) null else "El PIN tiene 6 números"

    /** Red WiFi para el ESP32: el comando WIFI:red;clave no admite ';' ni saltos de linea. */
    fun redWifi(texto: String): String? = when {
        texto.isEmpty() -> "Escribe el nombre de la red"
        texto.length > 32 -> "El nombre de la red tiene máximo 32 caracteres"
        texto.any { it == ';' || it == '\n' || it == '\r' } -> "El nombre no puede tener ; ni saltos de línea"
        else -> null
    }

    fun claveWifi(texto: String): String? = when {
        texto.isNotEmpty() && texto.length < 8 -> "Las claves WiFi tienen al menos 8 caracteres"
        texto.length > 63 -> "Máximo 63 caracteres"
        texto.any { it == '\n' || it == '\r' } -> "La clave no puede tener saltos de línea"
        else -> null
    }

    /** Fuerza de la contrasena de 0 (muy debil) a 4 (fuerte), para la barra del registro. */
    fun fuerzaClave(texto: String): Int {
        if (texto.isEmpty()) return 0
        var puntos = 0
        if (texto.length >= MIN_CLAVE) puntos++
        if (texto.length >= 12) puntos++
        if (texto.any { it.isLowerCase() } && texto.any { it.isUpperCase() }) puntos++
        if (texto.any { it.isDigit() }) puntos++
        if (texto.any { !it.isLetterOrDigit() }) puntos++
        return puntos.coerceAtMost(4)
    }

    fun textoFuerza(nivel: Int): String = when (nivel) {
        0, 1 -> "Débil"
        2 -> "Regular"
        3 -> "Buena"
        else -> "Fuerte"
    }
}
