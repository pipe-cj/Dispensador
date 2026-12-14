package com.example.dispensador.ui.inicio

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.dispensador.R
import com.example.dispensador.bluetooth.BluetoothDispensador
import com.example.dispensador.bluetooth.PermisosBluetooth
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Prefs
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.FragmentInicioBinding
import com.example.dispensador.logica.Envio
import com.example.dispensador.logica.Porcion
import com.example.dispensador.logica.ProximaComida
import com.example.dispensador.ui.DispensadoresActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Inicio: saludo, nombre de la mascota, estado del dispensador, boton Dispensar,
 * tamaño de la porcion, proxima comida y ultima racion.
 * El usuario no elige WiFi o Bluetooth: si el celular esta conectado por Bluetooth se usa,
 * y si no la orden va por internet. Asi funciona igual de lejos y de cerca.
 * Autor: Jorge (pantalla de Inicio y diseño).
 */
class InicioFragment : Fragment() {
    private var _b: FragmentInicioBinding? = null
    private val b get() = _b!!
    private var porcion = Porcion.PREDETERMINADA
    private val main = Handler(Looper.getMainLooper())
    private var esperandoDesde = 0L
    private val reloj = object : Runnable {
        override fun run() {
            pintarTarjetas()
            pintarEstado() // si el ESP32 dejo de reportarse, el chip pasa a "sin conexion"
            main.postDelayed(this, 30_000)
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentInicioBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        b.chipDispensador.setOnClickListener { startActivity(Intent(requireContext(), DispensadoresActivity::class.java)) }
        b.chipDispensador.setOnCloseIconClickListener { startActivity(Intent(requireContext(), DispensadoresActivity::class.java)) }
        b.grupoPorcion.check(R.id.btnMedio)
        b.grupoPorcion.addOnButtonCheckedListener { _, id, marcado ->
            if (!marcado) return@addOnButtonCheckedListener
            porcion = when (id) {
                R.id.btnCorto -> Porcion.CORTO
                R.id.btnLargo -> Porcion.LARGO
                else -> Porcion.MEDIO
            }
            b.txtPorcionBoton.text = "Porción ${porcion.nombre.lowercase()}"
        }
        b.btnDispensar.setOnClickListener { dispensar() }

        EstadoApp.perfil.observe(viewLifecycleOwner) { p ->
            b.txtHola.text = if (p?.nombre.isNullOrBlank()) "Hola" else "Hola, ${p!!.nombre}"
            pintarMascota()
        }
        EstadoApp.mascota.observe(viewLifecycleOwner) { pintarMascota() }
        EstadoApp.actual.observe(viewLifecycleOwner) {
            pintarEstado()
            conectarBluetoothSiSePuede()
        }
        EstadoApp.estado.observe(viewLifecycleOwner) { e ->
            pintarEstado()
            pintarTarjetas()
            // Confirmacion de una orden por WiFi: el ESP32 actualiza ultimaRacion al soltar comida.
            if (esperandoDesde > 0 && e.ultimaRacion >= esperandoDesde - 5_000) {
                esperandoDesde = 0
                listo("¡Listo! Porción ${porcion.nombre.lowercase()} servida")
            }
        }
        EstadoApp.horarios.observe(viewLifecycleOwner) { pintarTarjetas() }
        BluetoothDispensador.estado.observe(viewLifecycleOwner) { pintarEstado() }
    }

    override fun onResume() {
        super.onResume()
        main.post(reloj)
        conectarBluetoothSiSePuede()
    }

    override fun onPause() {
        super.onPause()
        main.removeCallbacks(reloj)
    }

    override fun onDestroyView() {
        main.removeCallbacksAndMessages(null)
        _b = null
        super.onDestroyView()
    }

    private fun pintarMascota() {
        val nombre = EstadoApp.mascota.value ?: EstadoApp.perfil.value?.mascota
        b.txtTitulo.text = if (nombre.isNullOrBlank()) "Hora de comer" else "Hora de comer, $nombre"
    }

    private fun pintarEstado() {
        val id = EstadoApp.actual.value ?: return
        val enLinea = EstadoApp.estado.value?.enLineaA(EstadoApp.ahoraServidor()) == true || BluetoothDispensador.conectado
        b.chipDispensador.text = if (enLinea) "$id en línea" else "$id sin conexión"
        val ctx = requireContext()
        b.chipDispensador.setTextColor(ContextCompat.getColor(ctx, if (enLinea) R.color.en_linea_texto else R.color.texto_suave))
        b.chipDispensador.chipBackgroundColor = ContextCompat.getColorStateList(ctx, if (enLinea) R.color.en_linea_fondo else R.color.superficie_variante)
        b.chipDispensador.chipIconTint = ContextCompat.getColorStateList(ctx, if (enLinea) R.color.en_linea else R.color.inactivo)
    }

    private fun pintarTarjetas() {
        val b = _b ?: return
        val ahora = LocalDateTime.now(ZoneId.of("America/Santiago"))
        val prox = ProximaComida.calcular(EstadoApp.horarios.value.orEmpty(), ahora)
        if (prox == null) {
            b.txtProximaHora.text = "—"
            b.txtProximaDetalle.text = "Sin horarios activos"
        } else {
            b.txtProximaHora.text = prox.horario.hora
            b.txtProximaDetalle.text = "Porción ${prox.horario.porcion.nombre.lowercase()} · ${prox.diaRelativo(ahora)}"
        }
        val e = EstadoApp.estado.value
        if (e == null || e.ultimaRacion <= 0) {
            b.txtUltimaHora.text = "—"
            b.txtUltimaDetalle.text = "Todavía no hay raciones"
        } else {
            b.txtUltimaHora.text = Envio.haceCuanto(e.ultimaRacion, EstadoApp.ahoraServidor()).replaceFirstChar { it.uppercase() }
            b.txtUltimaDetalle.text = e.ultimaPorcion?.let { "Porción ${it.nombre.lowercase()}" } ?: "Porción servida"
        }
    }

    /** Si este celular ya tiene elegido el Bluetooth del dispensador, se conecta en silencio. */
    private fun conectarBluetoothSiSePuede() {
        val ctx = context ?: return
        val id = EstadoApp.actual.value ?: return
        val direccion = Prefs.direccionBt(ctx, id) ?: return
        if (BluetoothDispensador.conectado && BluetoothDispensador.direccionConectada == direccion) return
        if (BluetoothDispensador.estado.value == BluetoothDispensador.Estado.CONECTANDO) return
        if (!PermisosBluetooth.concedidos(ctx) || !BluetoothDispensador.encendido(ctx)) return
        if (BluetoothDispensador.conectado) BluetoothDispensador.desconectar()
        BluetoothDispensador.conectar(ctx, direccion) { /* si falla, se usa internet */ }
    }

    private fun dispensar() {
        val id = EstadoApp.actual.value ?: return aviso("Primero enlaza un dispensador")
        val btDeEste = BluetoothDispensador.conectado &&
            BluetoothDispensador.direccionConectada == Prefs.direccionBt(requireContext(), id)
        when (Envio.decidir(btDeEste, EstadoApp.estado.value?.enLineaA(EstadoApp.ahoraServidor()) == true)) {
            Envio.Decision.PorBluetooth -> porBluetooth(id)
            Envio.Decision.PorWifi -> porInternet(id)
            Envio.Decision.WifiSinConexion -> MaterialAlertDialogBuilder(requireContext())
                .setTitle("El dispensador aparece sin conexión")
                .setMessage("Podemos enviar la orden igual. El dispensador la cumple si vuelve a conectarse dentro de los próximos 5 minutos; después la descarta para no soltar comida a destiempo. ¿La enviamos?")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Enviar igual") { _, _ -> porInternet(id) }
                .show()
        }
    }

    private fun porBluetooth(id: String) {
        ocupado(true)
        BluetoothDispensador.dispensar(porcion) { ok ->
            if (ok) listo("¡Listo! Porción ${porcion.nombre.lowercase()} enviada")
            else porInternet(id) // se corto el Bluetooth: se intenta por internet
        }
    }

    private fun porInternet(id: String) {
        ocupado(true)
        Repo.dispensar(id, porcion) { error ->
            if (error != null) {
                ocupado(false)
                return@dispensar aviso(error)
            }
            b.txtPorcionBoton.text = "Enviando…"
            esperandoDesde = EstadoApp.ahoraServidor()
            main.postDelayed({
                if (esperandoDesde > 0 && _b != null) {
                    esperandoDesde = 0
                    ocupado(false)
                    aviso("Orden enviada. El dispensador todavía no confirma; revisa el Historial en un momento.")
                }
            }, 15_000)
        }
    }

    private fun listo(texto: String) {
        val b = _b ?: return
        b.txtDispensar.text = "¡Listo!"
        aviso(texto)
        main.postDelayed({ if (_b != null) ocupado(false) }, 2_500)
    }

    /** Evita que un doble toque suelte dos porciones. */
    private fun ocupado(si: Boolean) {
        val b = _b ?: return
        b.btnDispensar.isEnabled = !si
        b.btnDispensar.alpha = if (si) 0.85f else 1f
        if (!si) {
            b.txtDispensar.text = "Dispensar"
            b.txtPorcionBoton.text = "Porción ${porcion.nombre.lowercase()}"
        }
    }

    private fun aviso(texto: String) {
        val v = view ?: return
        Snackbar.make(v, texto, Snackbar.LENGTH_LONG).setAnchorView(requireActivity().findViewById(R.id.navegacion)).show()
    }
}
