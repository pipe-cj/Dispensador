package com.example.dispensador.ui.auth

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.example.dispensador.R
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.ActivityRegistroBinding
import com.example.dispensador.logica.Validaciones
import com.example.dispensador.ui.Navegacion
import com.example.dispensador.ui.respetarBarras
import com.example.dispensador.ui.setup.EnlazarActivity
import com.google.android.material.snackbar.Snackbar

/**
 * Crear cuenta: nombre del dueño, nombre de la mascota, correo y contraseña.
 * El nombre de la mascota se usa en Inicio ("Hora de comer, Firu").
 * Autor: Tomas (acceso y seguridad).
 */
class RegistroActivity : AppCompatActivity() {
    private lateinit var b: ActivityRegistroBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityRegistroBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.scroll.respetarBarras()

        b.btnVolver.setOnClickListener { finish() }
        b.txtEntrar.setOnClickListener { finish() }
        b.inClave.doAfterTextChanged { mostrarFuerza(it?.toString().orEmpty()) }
        mostrarFuerza("")
        b.btnCrear.setOnClickListener { crear() }
    }

    private fun mostrarFuerza(clave: String) {
        val nivel = Validaciones.fuerzaClave(clave)
        b.barraFuerza.progress = nivel
        b.txtFuerza.isVisible = clave.isNotEmpty()
        b.txtFuerza.text = Validaciones.textoFuerza(nivel)
        val color = ContextCompat.getColor(this, if (nivel >= 3) R.color.en_linea else if (nivel == 2) R.color.primario_claro else R.color.error)
        b.barraFuerza.setIndicatorColor(color)
        b.txtFuerza.setTextColor(color)
    }

    private fun crear() {
        val nombre = b.inNombre.text?.toString().orEmpty()
        val mascota = b.inMascota.text?.toString().orEmpty()
        val correo = b.inCorreo.text?.toString().orEmpty()
        val clave = b.inClave.text?.toString().orEmpty()
        val repetida = b.inRepetir.text?.toString().orEmpty()

        b.tilNombre.error = Validaciones.nombre(nombre)
        b.tilMascota.error = Validaciones.mascota(mascota)
        b.tilCorreo.error = Validaciones.correo(correo)
        b.tilClave.error = Validaciones.claveNueva(clave)
        b.tilRepetir.error = Validaciones.confirmacion(clave, repetida)
        if (listOf(b.tilNombre, b.tilMascota, b.tilCorreo, b.tilClave, b.tilRepetir).any { it.error != null }) return

        b.btnCrear.isEnabled = false
        b.progreso.isVisible = true
        Repo.registrar(nombre, mascota, correo, clave) { error ->
            b.btnCrear.isEnabled = true
            b.progreso.isVisible = false
            if (error == null) {
                Navegacion.abrir(this, Intent(this, EnlazarActivity::class.java).putExtra(EnlazarActivity.EXTRA_PRIMERA, true))
            } else {
                Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show()
            }
        }
    }
}
