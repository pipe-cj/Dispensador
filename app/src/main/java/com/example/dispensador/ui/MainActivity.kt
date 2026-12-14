package com.example.dispensador.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.example.dispensador.R
import com.example.dispensador.aviso.Avisos
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Prefs
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.ActivityMainBinding
import com.example.dispensador.ui.ajustes.AjustesFragment
import com.example.dispensador.ui.historial.HistorialFragment
import com.example.dispensador.ui.horarios.HorariosFragment
import com.example.dispensador.ui.inicio.InicioFragment
import com.example.dispensador.ui.setup.EnlazarActivity

/**
 * Pantalla principal con la barra de abajo: Inicio, Horarios, Historial y Ajustes.
 * Los cuatro fragments se crean una vez y se muestran u ocultan, asi no se pierde nada al cambiar.
 * Al abrirse enciende los avisos de raciones programadas (pide el permiso una vez en Android 13+)
 * y, si se abrio tocando un aviso, muestra el Historial.
 * Autor: Pipe (integracion y navegacion).
 */
class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding

    private val pedirPermisoAvisos = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Avisos.iniciarSiCorresponde(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val uid = Repo.uid() ?: return Navegacion.irSegunSesion(this)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.contenedor.respetarBarras(arriba = true, abajo = false)
        b.navegacion.respetarBarras(arriba = false, abajo = true)

        EstadoApp.iniciar(uid)
        // Si la cuenta se queda sin dispensadores (por ejemplo, lo quito desde otro celular), se pide enlazar uno.
        EstadoApp.perfil.observe(this) { p ->
            if (p != null && p.dispensadores.isEmpty()) {
                Navegacion.abrir(this, Intent(this, EnlazarActivity::class.java).putExtra(EnlazarActivity.EXTRA_PRIMERA, true))
            }
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .add(R.id.contenedor, InicioFragment(), TAG_INICIO)
                .add(R.id.contenedor, HorariosFragment(), TAG_HORARIOS)
                .add(R.id.contenedor, HistorialFragment(), TAG_HISTORIAL)
                .add(R.id.contenedor, AjustesFragment(), TAG_AJUSTES)
                .commitNow()
        }
        b.navegacion.setOnItemSelectedListener { item ->
            mostrar(when (item.itemId) {
                R.id.nav_horarios -> TAG_HORARIOS
                R.id.nav_historial -> TAG_HISTORIAL
                R.id.nav_ajustes -> TAG_AJUSTES
                else -> TAG_INICIO
            })
            true
        }
        mostrar(tagDe(b.navegacion.selectedItemId))

        if (savedInstanceState == null) abrirDesdeAviso(intent)
        encenderAvisos()
    }

    /** Si se toco un aviso de racion: cambia a ese dispensador y muestra el Historial. */
    private fun abrirDesdeAviso(i: Intent?) {
        if (i?.getStringExtra(Avisos.EXTRA_ABRIR) != Avisos.ABRIR_HISTORIAL) return
        val id = i.getStringExtra(Avisos.EXTRA_DISPENSADOR)
        if (id != null && id != EstadoApp.perfil.value?.dispensadorVisible) Repo.elegirDispensador(id)
        b.navegacion.selectedItemId = R.id.nav_historial
        i.removeExtra(Avisos.EXTRA_ABRIR)
    }

    private fun encenderAvisos() {
        val falta = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Avisos.puedeNotificar(this)
        if (falta && Prefs.avisosActivos(this) && !Prefs.permisoAvisosPedido(this)) {
            Prefs.marcarPermisoAvisosPedido(this)
            pedirPermisoAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Avisos.iniciarSiCorresponde(this)
        }
    }

    private fun tagDe(itemId: Int) = when (itemId) {
        R.id.nav_horarios -> TAG_HORARIOS
        R.id.nav_historial -> TAG_HISTORIAL
        R.id.nav_ajustes -> TAG_AJUSTES
        else -> TAG_INICIO
    }

    private fun mostrar(tag: String) {
        val t = supportFragmentManager.beginTransaction()
        listOf(TAG_INICIO, TAG_HORARIOS, TAG_HISTORIAL, TAG_AJUSTES).forEach { otro ->
            val f: Fragment = supportFragmentManager.findFragmentByTag(otro) ?: return@forEach
            if (otro == tag) t.show(f) else t.hide(f)
        }
        t.commit()
    }

    companion object {
        private const val TAG_INICIO = "inicio"
        private const val TAG_HORARIOS = "horarios"
        private const val TAG_HISTORIAL = "historial"
        private const val TAG_AJUSTES = "ajustes"
    }
}
