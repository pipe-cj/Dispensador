package com.example.dispensador.aviso

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Vuelve a encender los avisos cuando el telefono se reinicia o cuando se instala
 * una version nueva de la app, sin tener que abrirla.
 * Autor: Pipe (integracion).
 */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Avisos.iniciarSiCorresponde(context)
        }
    }
}
