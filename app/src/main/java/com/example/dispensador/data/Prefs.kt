package com.example.dispensador.data

import android.content.Context

/**
 * Datos que se guardan solo en este celular: que equipo Bluetooth corresponde a cada dispensador.
 * Autor: Luis (Bluetooth).
 */
object Prefs {
    private const val ARCHIVO = "nutripaws"

    fun direccionBt(ctx: Context, dispensadorId: String): String? =
        ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE).getString("bt_$dispensadorId", null)

    fun guardarDireccionBt(ctx: Context, dispensadorId: String, direccion: String) {
        ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE).edit()
            .putString("bt_$dispensadorId", direccion).apply()
    }
}
