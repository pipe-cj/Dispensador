package com.example.dispensador.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.ActivityLoginBinding
import com.example.dispensador.databinding.DialogoCampoBinding
import com.example.dispensador.logica.Validaciones
import com.example.dispensador.ui.Navegacion
import com.example.dispensador.ui.respetarBarras
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * Inicio de sesion con correo y contraseña (Firebase Auth) y recuperar contraseña.
 * Autor: Tomas (acceso y seguridad).
 */
class LoginActivity : AppCompatActivity() {
    private lateinit var b: ActivityLoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.scroll.respetarBarras()

        b.btnEntrar.setOnClickListener { entrar() }
        b.txtCrearCuenta.setOnClickListener { startActivity(Intent(this, RegistroActivity::class.java)) }
        b.txtOlvide.setOnClickListener { recuperar() }
    }

    private fun entrar() {
        val correo = b.inCorreo.text?.toString().orEmpty()
        val clave = b.inClave.text?.toString().orEmpty()
        b.tilCorreo.error = Validaciones.correo(correo)
        b.tilClave.error = Validaciones.claveLogin(clave)
        if (b.tilCorreo.error != null || b.tilClave.error != null) return

        cargando(true)
        Repo.entrar(correo, clave) { error ->
            cargando(false)
            if (error == null) Navegacion.irSegunSesion(this)
            else Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun recuperar() {
        val d = DialogoCampoBinding.inflate(LayoutInflater.from(this))
        d.til.hint = "Tu correo"
        d.input.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        d.input.setText(b.inCorreo.text)
        MaterialAlertDialogBuilder(this)
            .setTitle("Recuperar contraseña")
            .setMessage("Te enviaremos un correo con un enlace para crear una contraseña nueva.")
            .setView(d.root)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Enviar") { _, _ ->
                val correo = d.input.text?.toString().orEmpty()
                val error = Validaciones.correo(correo)
                if (error != null) {
                    Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                Repo.recuperarClave(correo) { e ->
                    // Mismo mensaje exista o no la cuenta, para no revelar que correos estan registrados.
                    val texto = if (e == null || e.startsWith("No hay una cuenta")) "Si el correo tiene una cuenta, te llegará el enlace en unos minutos." else e
                    Snackbar.make(b.root, texto, Snackbar.LENGTH_LONG).show()
                }
            }
            .show()
    }

    private fun cargando(si: Boolean) {
        b.btnEntrar.isEnabled = !si
        b.progreso.isVisible = si
    }
}
