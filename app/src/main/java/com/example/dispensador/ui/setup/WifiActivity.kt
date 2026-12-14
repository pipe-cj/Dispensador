package com.example.dispensador.ui.setup

import android.content.Intent
import android.os.Bundle
import android.widget.ArrayAdapter
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.example.dispensador.bluetooth.BluetoothDispensador
import com.example.dispensador.bluetooth.PermisosBluetooth
import com.example.dispensador.data.Prefs
import com.example.dispensador.databinding.ActivityWifiBinding
import com.example.dispensador.logica.ComandosBt
import com.example.dispensador.logica.Validaciones
import com.example.dispensador.ui.MainActivity
import com.example.dispensador.ui.Navegacion
import com.example.dispensador.ui.respetarBarras

/**
 * Enviar la red WiFi al ESP32 por Bluetooth (comando WIFI:red;clave).
 * Se usa al enlazar un dispensador nuevo y desde Ajustes para cambiar la red.
 * El ESP32 solo se conecta a redes de 2,4 GHz.
 * Autor: Luis (Bluetooth y envio del WiFi).
 */
class WifiActivity : AppCompatActivity() {
    private lateinit var b: ActivityWifiBinding
    private lateinit var dispensadorId: String
    private var equipos: List<BluetoothDispensador.Equipo> = emptyList()
    private var elegido: BluetoothDispensador.Equipo? = null

    private val pedirPermiso = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        cargarEquipos()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityWifiBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.scroll.respetarBarras()

        dispensadorId = intent.getStringExtra(EXTRA_DISPENSADOR) ?: return finish()
        val desdeEnlace = intent.getBooleanExtra(EXTRA_DESDE_ENLACE, false)
        b.txtTitulo.text = "WiFi para $dispensadorId"
        b.btnSaltar.isVisible = desdeEnlace
        b.btnSaltar.setOnClickListener { listo(desdeEnlace) }
        b.btnVolver.setOnClickListener { listo(desdeEnlace) }
        b.btnEnviar.setOnClickListener { enviar() }
        b.inEquipo.setOnItemClickListener { _, _, pos, _ -> elegido = equipos.getOrNull(pos) }

        if (PermisosBluetooth.concedidos(this)) cargarEquipos()
        else pedirPermiso.launch(PermisosBluetooth.necesarios)
    }

    private fun cargarEquipos() {
        if (!BluetoothDispensador.disponible(this)) return aviso("Este teléfono no tiene Bluetooth.", true)
        if (!PermisosBluetooth.concedidos(this)) return aviso("Sin el permiso de Bluetooth no podemos hablar con el dispensador.", true)
        if (!BluetoothDispensador.encendido(this)) return aviso("Enciende el Bluetooth del teléfono y vuelve a esta pantalla.", true)
        equipos = BluetoothDispensador.vinculados(this)
        if (equipos.isEmpty()) return aviso("Primero vincula el dispensador en Ajustes del teléfono > Bluetooth. Se llama como su código, por ejemplo DISP-01.", true)
        b.inEquipo.setAdapter(ArrayAdapter(this, android.R.layout.simple_list_item_1, equipos.map { it.nombre }))
        val guardada = Prefs.direccionBt(this, dispensadorId)
        elegido = equipos.firstOrNull { it.direccion == guardada }
            ?: equipos.firstOrNull { it.nombre.equals(dispensadorId, ignoreCase = true) }
            ?: equipos.first()
        b.inEquipo.setText(elegido?.nombre, false)
        aviso(null, false)
    }

    private fun enviar() {
        val red = b.inRed.text?.toString().orEmpty()
        val clave = b.inClaveWifi.text?.toString().orEmpty()
        b.tilRed.error = Validaciones.redWifi(red)
        b.tilClaveWifi.error = Validaciones.claveWifi(clave)
        val equipo = elegido
        if (equipo == null) b.tilEquipo.error = "Elige el dispensador" else b.tilEquipo.error = null
        if (b.tilRed.error != null || b.tilClaveWifi.error != null || equipo == null) return

        cargando(true, "Conectando por Bluetooth…")
        BluetoothDispensador.conectar(this, equipo.direccion) { error ->
            if (error != null) {
                cargando(false, null)
                return@conectar aviso(error, false)
            }
            Prefs.guardarDireccionBt(this, dispensadorId, equipo.direccion)
            cargando(true, "Enviando la red al dispensador…")
            BluetoothDispensador.preguntar(ComandosBt.configurarWifi(red, clave), esperaMs = 8000) { respuesta ->
                cargando(false, null)
                when (respuesta?.let { ComandosBt.clasificar(it) }) {
                    ComandosBt.Respuesta.OK -> aviso("Listo. El dispensador se está conectando a $red. En unos segundos aparecerá en línea.", false)
                    ComandosBt.Respuesta.ERROR -> aviso("El dispensador respondió con un error: $respuesta. Revisa la red y la clave.", false)
                    null -> aviso("Enviado, pero el dispensador no respondió. Si en un minuto no aparece en línea, revisa que la red sea de 2,4 GHz.", false)
                    else -> aviso("El dispensador respondió: $respuesta", false)
                }
                b.btnSaltar.text = "Continuar"
                b.btnSaltar.isVisible = true
            }
        }
    }

    private fun listo(desdeEnlace: Boolean) {
        if (desdeEnlace) Navegacion.abrir(this, Intent(this, MainActivity::class.java)) else finish()
    }

    private fun aviso(texto: String?, bloquea: Boolean) {
        b.txtAviso.isVisible = texto != null
        b.txtAviso.text = texto
        b.btnEnviar.isEnabled = !bloquea
    }

    private fun cargando(si: Boolean, texto: String?) {
        b.progreso.isVisible = si
        b.btnEnviar.isEnabled = !si
        if (texto != null) aviso(texto, false)
    }

    companion object {
        const val EXTRA_DISPENSADOR = "dispensador"
        const val EXTRA_DESDE_ENLACE = "desde_enlace"
    }
}
