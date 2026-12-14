package com.example.dispensador.logica

/**
 * Las tres porciones que entiende el firmware v2.
 * - [clave]: el texto que se guarda en Firebase (las reglas solo aceptan corto|medio|largo).
 * - [letraBt]: la letra que se manda por Bluetooth al ESP32 (C, M o L).
 * Autor: Jorge (selector de porcion en Inicio).
 */
enum class Porcion(val clave: String, val letraBt: Char, val nombre: String, val detalle: String) {
    CORTO("corto", 'C', "Corto", "Un poquito"),
    MEDIO("medio", 'M', "Medio", "Normal"),
    LARGO("largo", 'L', "Largo", "Abundante");

    companion object {
        /** Convierte el texto de Firebase en una porcion. Si viene algo raro, devuelve null. */
        fun desdeClave(texto: String?): Porcion? =
            entries.firstOrNull { it.clave == texto?.trim()?.lowercase() }

        val PREDETERMINADA = MEDIO
    }
}
