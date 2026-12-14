package com.example.dispensador.aviso

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.dispensador.data.Prefs
import com.example.dispensador.logica.AvisoRacion
import com.example.dispensador.logica.Racion
import com.example.dispensador.logica.RutasFirebase
import com.example.dispensador.logica.Validaciones
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener

/**
 * Servicio en primer plano que sigue escuchando a Firebase con la app cerrada.
 * Por cada dispensador enlazado mira las ultimas raciones del historial y, si aparece una
 * nueva con origen "horario", lanza el aviso. Android exige mostrar un aviso fijo mientras corre.
 * Autor: Pipe (integracion).
 */
class ServicioAvisos : Service() {

    private val db get() = FirebaseDatabase.getInstance().reference
    private val auth = FirebaseAuth.getInstance()

    private var uid: String? = null
    private var escuchaPerfil: Pair<Query, ValueEventListener>? = null
    /** dispensadorId -> listeners de su historial y del nombre de la mascota. */
    private val escuchas = mutableMapOf<String, List<Pair<Query, ValueEventListener>>>()
    private val mascotas = mutableMapOf<String, String?>()
    @Volatile private var desfaseServidor = 0L

    private val alCambiarSesion = FirebaseAuth.AuthStateListener { a ->
        val nuevo = a.currentUser?.uid
        if (nuevo == null) {
            stopSelf()               // cerro sesion: no hay a quien avisar
        } else if (nuevo != uid) {
            escucharCuenta(nuevo)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Avisos.crearCanales(this)
        val n = Avisos.notificacionServicio(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(Avisos.ID_SERVICIO, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Avisos.ID_SERVICIO, n)
        }
        FirebaseDatabase.getInstance().getReference(".info/serverTimeOffset")
            .addListenerForSingleValueEvent(escuchar { desfaseServidor = (it.value as? Number)?.toLong() ?: 0L })
        auth.addAuthStateListener(alCambiarSesion)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Prefs.avisosActivos(this) || auth.currentUser == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        // Si Android cierra el servicio por falta de memoria, lo vuelve a abrir solo.
        return START_STICKY
    }

    override fun onDestroy() {
        auth.removeAuthStateListener(alCambiarSesion)
        quitarTodo()
        super.onDestroy()
    }

    private fun escucharCuenta(nuevoUid: String) {
        quitarTodo()
        uid = nuevoUid
        val q = db.child(RutasFirebase.usuario(nuevoUid)).child("dispensadores")
        val l = escuchar { snap ->
            val ids = snap.children
                .filter { it.value == true }
                .mapNotNull { it.key }
                .filter { Validaciones.normalizarCodigo(it) == it }
                .toSet()
            (escuchas.keys - ids).forEach { quitarDispensador(it) }
            (ids - escuchas.keys).forEach { escucharDispensador(it) }
        }
        q.addValueEventListener(l)
        escuchaPerfil = q to l
    }

    private fun escucharDispensador(id: String) {
        val qMascota = db.child(RutasFirebase.info(id)).child("mascota")
        val lMascota = escuchar { mascotas[id] = it.getValue(String::class.java) }

        // Las ultimas 10 bastan: el ESP32 no entrega mas de unas pocas raciones por minuto.
        val qHistorial = db.child(RutasFirebase.historial(id)).orderByChild("fecha").limitToLast(10)
        val lHistorial = escuchar { snap ->
            val raciones = snap.children.mapNotNull { r ->
                Racion.desdeFirebase(r.key ?: return@mapNotNull null, r.child("fecha").value, r.child("porcion").value, r.child("origen").value)
            }
            revisar(id, raciones)
        }
        qMascota.addValueEventListener(lMascota)
        qHistorial.addValueEventListener(lHistorial)
        escuchas[id] = listOf(qMascota to lMascota, qHistorial to lHistorial)
    }

    private fun revisar(id: String, raciones: List<Racion>) {
        val marca = Prefs.ultimaAvisada(this, id)
        val ahora = System.currentTimeMillis() + desfaseServidor
        AvisoRacion.nuevas(raciones, marca, ahora).forEach { r ->
            Avisos.mostrarRacion(this, id, mascotas[id], r)
        }
        Prefs.guardarUltimaAvisada(this, id, AvisoRacion.nuevaMarca(raciones, marca))
    }

    private fun quitarDispensador(id: String) {
        escuchas.remove(id)?.forEach { (q, l) -> q.removeEventListener(l) }
        mascotas.remove(id)
    }

    private fun quitarTodo() {
        escuchas.keys.toList().forEach { quitarDispensador(it) }
        escuchaPerfil?.let { (q, l) -> q.removeEventListener(l) }
        escuchaPerfil = null
        uid = null
    }

    private fun escuchar(alCambiar: (DataSnapshot) -> Unit) = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) = alCambiar(snapshot)
        override fun onCancelled(error: DatabaseError) {
            // Sin permiso (por ejemplo, se desenlazo el dispensador): simplemente no se avisa.
        }
    }
}
