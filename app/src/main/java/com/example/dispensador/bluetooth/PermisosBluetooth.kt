package com.example.dispensador.bluetooth

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Permisos de Bluetooth que pide la app.
 * Desde Android 12 solo BLUETOOTH_CONNECT: usamos equipos ya vinculados en Ajustes del telefono
 * y nunca buscamos equipos nuevos, asi que no hace falta BLUETOOTH_SCAN ni ubicacion.
 * Hasta Android 11 los permisos BLUETOOTH y BLUETOOTH_ADMIN se dan solos al instalar.
 * Autor: Luis (Bluetooth).
 */
object PermisosBluetooth {
    val necesarios: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        else emptyArray()

    fun concedidos(ctx: Context): Boolean = necesarios.all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }
}
