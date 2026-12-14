package com.example.dispensador.ui.setup

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.ActivityEnlazarBinding
import com.example.dispensador.logica.EstadoDispensador
import com.example.dispensador.logica.Perfil
import com.example.dispensador.logica.RutasFirebase
import com.example.dispensador.logica.Validaciones
import com.example.dispensador.ui.MainActivity
import com.example.dispensador.ui.Navegacion
import com.example.dispensador.ui.respetarBarras
import com.google.android.material.snackbar.Snackbar

/**
 * Enlazar la cuenta con un dispensador usando el codigo (DISP-01) y el PIN de su etiqueta.
 * Varias cuentas pueden enlazar el mismo dispensador (dos dueños) y una cuenta puede tener
 * varios dispensadores. El PIN lo revisan las reglas de Firebase, la app nunca lo ve guardado.
 * Autores: Pipe (vinculo con el dispositivo) y Tomas (reglas y seguridad).
 */
class EnlazarActivity : AppCompatActivity() {
    private lateinit var b: ActivityEnlazarBinding
    private var primera = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityEnlazarBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.scroll.respetarBarras()

        primera = intent.getBooleanExtra(EXTRA_PRIMERA, false)
        b.btnVolver.isVisible = !primera
        b.btnVolver.setOnClickListener { finish() }
        b.btnSalir.isVisible = primera
        b.btnSalir.setOnClickListener {
            Repo.salir()
            Navegacion.irSegunSesion(this)
        }
        b.btnEnlazar.setOnClickListener { enlazar() }
    }

    private fun enlazar() {
        val codigo = Validaciones.normalizarCodigo(b.inCodigo.text?.toString().orEmpty())
        val pin = b.inPin.text?.toString().orEmpty().trim()
        b.tilCodigo.error = if (codigo == null) Validaciones.codigoDispensador("") else null
        b.tilPin.error = Validaciones.pin(pin)
        if (codigo == null || b.tilPin.error != null) return
        val uid = Repo.uid() ?: return Navegacion.irSegunSesion(this)

        cargando(true)
        // Primero el perfil, para guardar el nombre del dueño junto al dispensador.
        Repo.db.child(RutasFirebase.usuario(uid)).get()
            .addOnSuccessListener { snap ->
                val perfil = Perfil.desdeFirebase(snap.value)
                val nombre = perfil?.nombre?.takeIf { it.length >= 2 }
                    ?: Repo.auth.currentUser?.displayName?.takeIf { it.length >= 2 } ?: "Dueño"
                if (perfil != null && codigo in perfil.dispensadores) {
                    cargando(false)
                    Repo.elegirDispensador(codigo)
                    return@addOnSuccessListener terminar(codigo)
                }
                Repo.enlazar(codigo, pin, nombre, perfil?.mascota.orEmpty()) { error ->
                    cargando(false)
                    if (error == null) terminar(codigo)
                    else Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show()
                }
            }
            .addOnFailureListener {
                cargando(false)
                Snackbar.make(b.root, Repo.mensaje(it), Snackbar.LENGTH_LONG).show()
            }
    }

    /**
     * Si el dispensador ya esta en linea (otro dueño lo configuro) se va directo a Inicio.
     * Si no, se ofrece mandarle el WiFi por Bluetooth, con opcion de saltarlo.
     */
    private fun terminar(codigo: String) {
        Repo.db.child(RutasFirebase.estado(codigo)).get()
            .addOnSuccessListener { snap ->
                val estado = EstadoDispensador.desdeFirebase(snap.value)
                if (estado.enLineaA(EstadoApp.ahoraServidor())) irAInicio()
                else irAWifi(codigo)
            }
            .addOnFailureListener { irAWifi(codigo) }
    }

    private fun irAInicio() {
        if (primera) Navegacion.abrir(this, Intent(this, MainActivity::class.java)) else finish()
    }

    private fun irAWifi(codigo: String) {
        val i = Intent(this, WifiActivity::class.java)
            .putExtra(WifiActivity.EXTRA_DISPENSADOR, codigo)
            .putExtra(WifiActivity.EXTRA_DESDE_ENLACE, true)
        if (primera) Navegacion.abrir(this, i) else { startActivity(i); finish() }
    }

    private fun cargando(si: Boolean) {
        b.btnEnlazar.isEnabled = !si
        b.progreso.isVisible = si
    }

    companion object {
        const val EXTRA_PRIMERA = "primera"
    }
}
