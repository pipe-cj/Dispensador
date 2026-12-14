package com.example.dispensador.ui

import android.app.Activity
import android.content.Intent
import com.example.dispensador.data.Repo
import com.example.dispensador.logica.Perfil
import com.example.dispensador.logica.RutasFirebase
import com.example.dispensador.ui.auth.LoginActivity
import com.example.dispensador.ui.setup.EnlazarActivity

/**
 * Decide a que pantalla ir despues de abrir la app o de iniciar sesion:
 * sin sesion -> Login; sesion sin dispensadores -> Enlazar; con dispensador -> Inicio.
 * Autor: Tomas (acceso).
 */
object Navegacion {
    fun irSegunSesion(a: Activity) {
        val uid = Repo.uid()
        if (uid == null) {
            abrir(a, Intent(a, LoginActivity::class.java))
            return
        }
        Repo.db.child(RutasFirebase.usuario(uid)).get()
            .addOnSuccessListener { snap ->
                val p = Perfil.desdeFirebase(snap.value)
                if (p == null || p.dispensadores.isEmpty()) {
                    abrir(a, Intent(a, EnlazarActivity::class.java).putExtra(EnlazarActivity.EXTRA_PRIMERA, true))
                } else {
                    abrir(a, Intent(a, MainActivity::class.java))
                }
            }
            // Sin internet: igual se entra; Inicio mostrara los datos cuando vuelva la conexion.
            .addOnFailureListener { abrir(a, Intent(a, MainActivity::class.java)) }
    }

    /** Abre la pantalla y borra las anteriores, para que "atras" no vuelva al login. */
    fun abrir(a: Activity, intent: Intent) {
        a.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        a.finish()
    }
}
