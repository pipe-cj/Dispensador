package com.example.dispensador.data

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.dispensador.logica.EstadoDispensador
import com.example.dispensador.logica.Horario
import com.example.dispensador.logica.Perfil
import com.example.dispensador.logica.Racion
import com.example.dispensador.logica.RutasFirebase
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener

/**
 * Datos en vivo del dispensador que se esta viendo. Cada pantalla los observa.
 * Como todo viene de listeners de Realtime Database, si el otro dueño (u otro celular con
 * la misma cuenta) cambia algo, aqui llega al instante y las pantallas se actualizan solas.
 * Autor: Pipe (integracion).
 */
object EstadoApp {

    private val _perfil = MutableLiveData<Perfil?>()
    val perfil: LiveData<Perfil?> = _perfil

    /** Codigo del dispensador que se esta viendo (null = la cuenta no tiene ninguno). */
    private val _actual = MutableLiveData<String?>()
    val actual: LiveData<String?> = _actual

    private val _estado = MutableLiveData(EstadoDispensador())
    val estado: LiveData<EstadoDispensador> = _estado

    private val _mascota = MutableLiveData<String?>()
    val mascota: LiveData<String?> = _mascota

    private val _horarios = MutableLiveData<List<Horario>>(emptyList())
    val horarios: LiveData<List<Horario>> = _horarios

    private val _historial = MutableLiveData<List<Racion>>(emptyList())
    val historial: LiveData<List<Racion>> = _historial

    /** uid -> nombre de cada persona con acceso al dispensador actual. */
    private val _miembros = MutableLiveData<Map<String, String>>(emptyMap())
    val miembros: LiveData<Map<String, String>> = _miembros

    /** Diferencia entre el reloj del celular y el de Firebase, para "hace 2 min". */
    @Volatile var desfaseServidor = 0L
        private set

    private val db get() = FirebaseDatabase.getInstance().reference
    private var uid: String? = null
    private val activos = mutableListOf<Pair<Query, ValueEventListener>>()
    private var refPerfil: Pair<DatabaseReference, ValueEventListener>? = null

    fun ahoraServidor(): Long = System.currentTimeMillis() + desfaseServidor

    fun iniciar(nuevoUid: String) {
        if (uid == nuevoUid && refPerfil != null) return
        detener()
        uid = nuevoUid
        val ref = db.child(RutasFirebase.usuario(nuevoUid))
        val l = escuchar { snap ->
            val p = Perfil.desdeFirebase(snap.value)
            _perfil.value = p
            val visible = p?.dispensadorVisible
            if (visible != _actual.value) cambiarDispensador(visible)
        }
        ref.addValueEventListener(l)
        refPerfil = ref to l
        FirebaseDatabase.getInstance().getReference(".info/serverTimeOffset")
            .addListenerForSingleValueEvent(escuchar { desfaseServidor = (it.value as? Number)?.toLong() ?: 0L })
    }

    private fun cambiarDispensador(id: String?) {
        quitarListenersDispensador()
        _actual.value = id
        _estado.value = EstadoDispensador()
        _mascota.value = null
        _horarios.value = emptyList()
        _historial.value = emptyList()
        _miembros.value = emptyMap()
        if (id == null) return

        agregar(db.child(RutasFirebase.estado(id))) { _estado.value = EstadoDispensador.desdeFirebase(it.value) }
        agregar(db.child(RutasFirebase.info(id)).child("mascota")) { _mascota.value = it.getValue(String::class.java) }
        agregar(db.child(RutasFirebase.horarios(id))) { snap ->
            val lista = snap.children.mapNotNull { h ->
                Horario.desdeFirebase(
                    h.key ?: return@mapNotNull null,
                    h.child("hora").value, h.child("porcion").value,
                    h.child("dias").value, h.child("activo").value,
                )
            }
            _horarios.value = Horario.ordenar(lista)
        }
        agregar(db.child(RutasFirebase.historial(id)).orderByChild("fecha").limitToLast(100)) { snap ->
            _historial.value = snap.children.mapNotNull { r ->
                Racion.desdeFirebase(r.key ?: return@mapNotNull null, r.child("fecha").value, r.child("porcion").value, r.child("origen").value)
                    ?.copy(uid = r.child("uid").getValue(String::class.java))
            }
        }
        agregar(db.child(RutasFirebase.miembros(id))) { snap ->
            _miembros.value = snap.children.associate { (it.key ?: "") to (it.child("nombre").getValue(String::class.java) ?: "") }
        }
    }

    private fun agregar(q: Query, alCambiar: (DataSnapshot) -> Unit) {
        val l = escuchar(alCambiar)
        q.addValueEventListener(l)
        activos += q to l
    }

    private fun quitarListenersDispensador() {
        activos.forEach { (q, l) -> q.removeEventListener(l) }
        activos.clear()
    }

    fun detener() {
        quitarListenersDispensador()
        refPerfil?.let { (r, l) -> r.removeEventListener(l) }
        refPerfil = null
        uid = null
        _perfil.value = null
        _actual.value = null
    }

    private fun escuchar(alCambiar: (DataSnapshot) -> Unit) = object : ValueEventListener {
        override fun onDataChange(snapshot: DataSnapshot) = alCambiar(snapshot)
        override fun onCancelled(error: DatabaseError) {
            // Sin permiso o sesion vencida: se deja el ultimo dato conocido.
        }
    }
}
