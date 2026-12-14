package com.example.dispensador.data

import com.example.dispensador.logica.Horario
import com.example.dispensador.logica.Porcion
import com.example.dispensador.logica.RutasFirebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue

/**
 * Todo lo que la app lee o escribe en Firebase pasa por aqui.
 * Cada funcion avisa con [Listo]: null si salio bien, o un mensaje para mostrar.
 * Autores: Tomas (cuenta y seguridad), Luis (horarios) y Jorge (dispensar).
 */
typealias Listo = (String?) -> Unit

object Repo {
    val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    val db: DatabaseReference get() = FirebaseDatabase.getInstance().reference

    fun uid(): String? = auth.currentUser?.uid

    // ---------- Cuenta (Tomas) ----------

    fun entrar(correo: String, clave: String, listo: Listo) {
        auth.signInWithEmailAndPassword(correo.trim(), clave)
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    fun registrar(nombre: String, mascota: String, correo: String, clave: String, listo: Listo) {
        auth.createUserWithEmailAndPassword(correo.trim(), clave)
            .addOnSuccessListener { r ->
                val user = r.user ?: return@addOnSuccessListener listo("No se pudo crear la cuenta")
                user.updateProfile(userProfileChangeRequest { displayName = nombre.trim() })
                db.child(RutasFirebase.usuario(user.uid))
                    .setValue(RutasFirebase.perfilNuevo(nombre, user.email ?: correo, mascota))
                    .addOnSuccessListener { listo(null) }
                    .addOnFailureListener { listo(mensaje(it)) }
            }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    fun recuperarClave(correo: String, listo: Listo) {
        auth.sendPasswordResetEmail(correo.trim())
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    /** Firebase pide la contraseña actual antes de cambiarla (reautenticar). */
    fun cambiarClave(actual: String, nueva: String, listo: Listo) {
        val user = auth.currentUser ?: return listo("Vuelve a iniciar sesión")
        val correo = user.email ?: return listo("Vuelve a iniciar sesión")
        user.reauthenticate(EmailAuthProvider.getCredential(correo, actual))
            .addOnSuccessListener {
                user.updatePassword(nueva)
                    .addOnSuccessListener { listo(null) }
                    .addOnFailureListener { listo(mensaje(it)) }
            }
            .addOnFailureListener { listo("La contraseña actual no es correcta") }
    }

    fun cambiarNombre(nombre: String, dispensadores: Collection<String>, listo: Listo) {
        val uid = uid() ?: return listo("Vuelve a iniciar sesión")
        auth.currentUser?.updateProfile(userProfileChangeRequest { displayName = nombre.trim() })
        db.updateChildren(RutasFirebase.cambioNombre(uid, nombre, dispensadores))
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    fun salir() {
        EstadoApp.detener()
        auth.signOut()
    }

    // ---------- Dispensadores enlazados (Pipe y Tomas) ----------

    /**
     * Enlaza la cuenta con un dispensador usando el codigo y el PIN de su etiqueta.
     * Si el dispensador todavia no tiene nombre de mascota, le pone el del registro.
     */
    fun enlazar(id: String, pin: String, nombre: String, mascotaRegistro: String, listo: Listo) {
        val uid = uid() ?: return listo("Vuelve a iniciar sesión")
        db.updateChildren(RutasFirebase.enlace(uid, id, nombre, pin, ServerValue.TIMESTAMP))
            .addOnSuccessListener {
                val ref = db.child(RutasFirebase.info(id)).child("mascota")
                ref.get()
                    .addOnSuccessListener { snap ->
                        if (!snap.exists() && mascotaRegistro.isNotBlank()) ref.setValue(mascotaRegistro.trim())
                        listo(null)
                    }
                    .addOnFailureListener { listo(null) }
            }
            .addOnFailureListener {
                listo(if (esPermisoDenegado(it)) "El código o el PIN no coinciden. Revisa la etiqueta del dispensador." else mensaje(it))
            }
    }

    fun desenlazar(id: String, nuevoActual: String?, listo: Listo) {
        val uid = uid() ?: return listo("Vuelve a iniciar sesión")
        db.updateChildren(RutasFirebase.desenlace(uid, id, nuevoActual))
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    fun elegirDispensador(id: String) {
        val uid = uid() ?: return
        db.child(RutasFirebase.usuario(uid)).child("actual").setValue(id)
    }

    fun cambiarMascota(id: String, mascota: String, listo: Listo) {
        db.child(RutasFirebase.info(id)).child("mascota").setValue(mascota.trim())
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    // ---------- Dispensar por WiFi (Jorge) ----------

    fun dispensar(id: String, porcion: Porcion, listo: Listo) {
        val uid = uid() ?: return listo("Vuelve a iniciar sesión")
        db.child(RutasFirebase.comando(id))
            .setValue(RutasFirebase.comando(porcion, uid, ServerValue.TIMESTAMP))
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    // ---------- Horarios (Luis) ----------

    fun guardarHorario(id: String, horario: Horario, listo: Listo) {
        val lista = db.child(RutasFirebase.horarios(id))
        val ref = if (horario.id.isBlank()) lista.push() else lista.child(horario.id)
        ref.setValue(horario.aMapa())
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    fun activarHorario(id: String, horarioId: String, activo: Boolean) {
        db.child(RutasFirebase.horarios(id)).child(horarioId).child("activo").setValue(activo)
    }

    fun borrarHorario(id: String, horarioId: String, listo: Listo) {
        db.child(RutasFirebase.horarios(id)).child(horarioId).removeValue()
            .addOnSuccessListener { listo(null) }
            .addOnFailureListener { listo(mensaje(it)) }
    }

    // ---------- Mensajes de error en español (Tomas) ----------

    private fun esPermisoDenegado(e: Exception): Boolean =
        e.message?.contains("Permission denied", ignoreCase = true) == true

    fun mensaje(e: Exception): String = when (e) {
        is FirebaseAuthWeakPasswordException -> "La contraseña es muy débil"
        is FirebaseAuthUserCollisionException -> "Ya existe una cuenta con ese correo"
        is FirebaseAuthInvalidUserException -> "No hay una cuenta con ese correo"
        is FirebaseAuthInvalidCredentialsException -> "El correo o la contraseña no son correctos"
        is FirebaseNetworkException -> "No hay internet. Revisa tu conexión."
        is FirebaseTooManyRequestsException -> "Demasiados intentos. Espera un momento."
        else -> if (esPermisoDenegado(e)) "No tienes permiso para hacer eso en este dispensador"
        else "Algo salió mal. Inténtalo de nuevo."
    }
}
