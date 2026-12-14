package com.example.dispensador.data

import android.content.Context

/**
 * Datos que se guardan solo en este celular: que equipo Bluetooth corresponde a cada dispensador
 * y la configuracion de los avisos de raciones programadas.
 * Autor: Luis (Bluetooth). Avisos: Pipe.
 */
object Prefs {
    private const val ARCHIVO = "nutripaws"

    fun direccionBt(ctx: Context, dispensadorId: String): String? =
        ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE).getString("bt_$dispensadorId", null)

    fun guardarDireccionBt(ctx: Context, dispensadorId: String, direccion: String) {
        ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE).edit()
            .putString("bt_$dispensadorId", direccion).apply()
    }

    // ---------- Avisos de raciones programadas (Pipe) ----------

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    /** Si este telefono quiere avisos. Vienen encendidos de fabrica. */
    fun avisosActivos(ctx: Context): Boolean = prefs(ctx).getBoolean("avisos_activos", true)

    fun guardarAvisosActivos(ctx: Context, activos: Boolean) {
        prefs(ctx).edit().putBoolean("avisos_activos", activos).apply()
    }

    /** Fecha (ms) de la ultima racion programada ya avisada para ese dispensador. */
    fun ultimaAvisada(ctx: Context, dispensadorId: String): Long =
        prefs(ctx).getLong("avisada_$dispensadorId", 0L)

    fun guardarUltimaAvisada(ctx: Context, dispensadorId: String, fecha: Long) {
        prefs(ctx).edit().putLong("avisada_$dispensadorId", fecha).apply()
    }

    /** Para pedir el permiso de notificaciones solo una vez sin que el usuario lo busque. */
    fun permisoAvisosPedido(ctx: Context): Boolean = prefs(ctx).getBoolean("permiso_avisos_pedido", false)

    fun marcarPermisoAvisosPedido(ctx: Context) {
        prefs(ctx).edit().putBoolean("permiso_avisos_pedido", true).apply()
    }
}
