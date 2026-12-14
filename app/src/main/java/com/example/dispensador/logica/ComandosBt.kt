package com.example.dispensador.logica

/**
 * Textos que la app manda al ESP32 por Bluetooth. Cada comando termina en salto de linea,
 * igual que al apretar Enter en el Monitor Serie o en Serial Bluetooth Terminal.
 * Comandos del firmware v2: C, M, L (porciones), P (ping), S (estado) y WIFI:red;clave.
 * Autor: Luis (Bluetooth).
 */
object ComandosBt {
    const val FIN = "\n"

    fun dispensar(porcion: Porcion): String = "${porcion.letraBt}$FIN"

    fun ping(): String = "P$FIN"

    fun estado(): String = "S$FIN"

    /** Arma WIFI:red;clave. Lanza IllegalArgumentException si la red o la clave no sirven. */
    fun configurarWifi(red: String, clave: String): String {
        require(Validaciones.redWifi(red) == null) { Validaciones.redWifi(red)!! }
        require(Validaciones.claveWifi(clave) == null) { Validaciones.claveWifi(clave)!! }
        return "WIFI:$red;$clave$FIN"
    }

    /** Tipos de respuesta que puede mandar el ESP32. */
    enum class Respuesta { OK, PONG, ERROR, OTRA }

    /**
     * Clasifica una linea recibida. No conocemos el texto exacto del firmware v2,
     * asi que se acepta lo habitual: "OK:M", "PONG", "ERR...", "ERROR...".
     */
    fun clasificar(linea: String): Respuesta {
        val t = linea.trim().uppercase()
        return when {
            t.startsWith("PONG") -> Respuesta.PONG
            t.startsWith("OK") -> Respuesta.OK
            t.startsWith("ERR") -> Respuesta.ERROR
            else -> Respuesta.OTRA
        }
    }
}
