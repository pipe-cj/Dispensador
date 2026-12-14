package com.example.dispensador.aviso

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.dispensador.R
import com.example.dispensador.data.Prefs
import com.example.dispensador.logica.AvisoRacion
import com.example.dispensador.logica.Racion
import com.example.dispensador.ui.MainActivity
import com.google.firebase.auth.FirebaseAuth

/**
 * Avisos en el telefono cuando el dispensador entrega una racion programada.
 * Todo es gratis: no hay servidor ni Cloud Functions. Un servicio de la app ([ServicioAvisos])
 * escucha el historial en Firebase y lanza la notificacion desde el mismo telefono.
 * Autor: Pipe (integracion).
 */
object Avisos {
    const val CANAL_RACIONES = "raciones_programadas"
    const val CANAL_SERVICIO = "servicio_avisos"
    const val ID_SERVICIO = 1

    /** Extras para abrir el Historial al tocar el aviso. */
    const val EXTRA_ABRIR = "abrir"
    const val ABRIR_HISTORIAL = "historial"
    const val EXTRA_DISPENSADOR = "dispensador"

    fun crearCanales(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL_RACIONES, "Raciones programadas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Aviso cada vez que el dispensador entrega una ración por horario"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_SERVICIO, "Vigilancia del dispensador", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Aviso fijo y silencioso mientras la app está atenta a las raciones"
                setShowBadge(false)
            }
        )
    }

    /** true si Android deja mostrar notificaciones (permiso de Android 13+ y no bloqueadas en Ajustes). */
    fun puedeNotificar(ctx: Context): Boolean {
        val permiso = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permiso && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    /** Enciende o apaga el servicio segun los ajustes, la sesion y el permiso. Se puede llamar muchas veces. */
    fun iniciarSiCorresponde(ctx: Context) {
        val app = ctx.applicationContext
        val haySesion = FirebaseAuth.getInstance().currentUser != null
        if (!Prefs.avisosActivos(app) || !haySesion || !puedeNotificar(app)) {
            detener(app)
            return
        }
        try {
            ContextCompat.startForegroundService(app, Intent(app, ServicioAvisos::class.java))
        } catch (e: Exception) {
            // Android no deja partir servicios desde segundo plano en algunos casos:
            // se vuelve a intentar la proxima vez que se abra la app.
        }
    }

    fun detener(ctx: Context) {
        ctx.applicationContext.stopService(Intent(ctx.applicationContext, ServicioAvisos::class.java))
    }

    /** Lo que se toca para abrir la app en el Historial de ese dispensador. */
    private fun abrirHistorial(ctx: Context, dispensadorId: String?, codigo: Int): PendingIntent {
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_ABRIR, ABRIR_HISTORIAL)
        if (dispensadorId != null) intent.putExtra(EXTRA_DISPENSADOR, dispensadorId)
        return PendingIntent.getActivity(ctx, codigo, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** El aviso fijo que Android exige mientras el servicio esta activo. */
    fun notificacionServicio(ctx: Context) =
        NotificationCompat.Builder(ctx, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle("Nutri Paws está atento")
            .setContentText("Te avisamos cuando salga una ración programada")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(abrirHistorial(ctx, null, 0))
            .build()

    /** Muestra el aviso de una racion programada. */
    fun mostrarRacion(ctx: Context, dispensadorId: String, mascota: String?, r: Racion) {
        if (!puedeNotificar(ctx)) return
        val id = AvisoRacion.idNotificacion(dispensadorId, r.id)
        val n = NotificationCompat.Builder(ctx, CANAL_RACIONES)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setColor(ctx.getColor(R.color.primario))
            .setContentTitle(AvisoRacion.titulo(mascota))
            .setContentText(AvisoRacion.texto(r))
            .setWhen(r.fecha)
            .setShowWhen(true)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(abrirHistorial(ctx, dispensadorId, id))
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (e: SecurityException) {
            // Se quito el permiso justo ahora: no hay nada que mostrar.
        }
    }
}
