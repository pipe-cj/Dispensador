package com.example.dispensador.ui.ajustes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.example.dispensador.R
import com.example.dispensador.aviso.Avisos
import com.example.dispensador.bluetooth.BluetoothDispensador
import com.example.dispensador.bluetooth.PermisosBluetooth
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Prefs
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.DialogoCampoBinding
import com.example.dispensador.databinding.DialogoClaveBinding
import com.example.dispensador.databinding.FilaAjusteBinding
import com.example.dispensador.databinding.FragmentAjustesBinding
import com.example.dispensador.logica.ComandosBt
import com.example.dispensador.logica.Validaciones
import com.example.dispensador.ui.DispensadoresActivity
import com.example.dispensador.ui.Navegacion
import com.example.dispensador.ui.setup.WifiActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * Ajustes: perfil (nombre y contraseña), nombre de la mascota, dispensadores enlazados,
 * personas con acceso, WiFi del dispensador, prueba de Bluetooth, avisos de raciones y cerrar sesion.
 * Autor: Luis (ajustes y Bluetooth). Cambio de contraseña: Tomas. Avisos: Pipe.
 */
class AjustesFragment : Fragment() {
    private var _b: FragmentAjustesBinding? = null
    private val b get() = _b!!

    private val pedirPermiso = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (PermisosBluetooth.concedidos(requireContext())) probarBluetooth()
        else aviso("Sin el permiso de Bluetooth no podemos probar la conexión")
    }

    private val pedirPermisoAvisos = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) avisoPermisoAvisos()
        actualizarAvisos()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentAjustesBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        fila(b.filaMascota, R.drawable.ic_huella, R.drawable.bg_icono_primario, R.color.primario_texto, "Nombre de la mascota")
        fila(b.filaDispensadores, R.drawable.ic_info, R.drawable.bg_icono_en_linea, R.color.en_linea_texto, "Mis dispensadores")
        fila(b.filaPersonas, R.drawable.ic_grupo, R.drawable.bg_icono_neutro, R.color.texto_suave, "Personas con acceso")
        fila(b.filaWifi, R.drawable.ic_wifi, R.drawable.bg_icono_en_linea, R.color.en_linea_texto, "WiFi del dispensador", "Cambiar la red por Bluetooth")
        fila(b.filaBluetooth, R.drawable.ic_bluetooth, R.drawable.bg_icono_bluetooth, R.color.bluetooth, "Probar Bluetooth", "Revisa que el dispensador responda")
        fila(b.filaAvisos, R.drawable.ic_campana, R.drawable.bg_icono_primario, R.color.primario_texto, "Avisos de raciones programadas")
        b.filaAvisos.imgFlecha.isVisible = false
        b.filaAvisos.swActivo.isVisible = true
        fila(b.filaClave, R.drawable.ic_candado, R.drawable.bg_icono_neutro, R.color.texto_suave, "Cambiar contraseña")
        fila(b.filaSalir, R.drawable.ic_salir, R.drawable.bg_icono_peligro, R.color.peligro, "Cerrar sesión")
        b.filaSalir.txtTitulo.setTextColor(requireContext().getColor(R.color.peligro))
        b.filaSalir.imgFlecha.isVisible = false

        b.btnEditarPerfil.setOnClickListener { editarNombre() }
        b.filaMascota.root.setOnClickListener { editarMascota() }
        b.filaDispensadores.root.setOnClickListener { startActivity(Intent(requireContext(), DispensadoresActivity::class.java)) }
        b.filaPersonas.root.setOnClickListener { verPersonas() }
        b.filaWifi.root.setOnClickListener {
            val id = EstadoApp.actual.value ?: return@setOnClickListener
            startActivity(Intent(requireContext(), WifiActivity::class.java).putExtra(WifiActivity.EXTRA_DISPENSADOR, id))
        }
        b.filaBluetooth.root.setOnClickListener {
            if (PermisosBluetooth.concedidos(requireContext())) probarBluetooth()
            else pedirPermiso.launch(PermisosBluetooth.necesarios)
        }
        b.filaAvisos.root.setOnClickListener { cambiarAvisos() }
        b.filaClave.root.setOnClickListener { cambiarClave() }
        b.filaSalir.root.setOnClickListener { salir() }

        EstadoApp.perfil.observe(viewLifecycleOwner) { p ->
            b.txtNombre.text = p?.nombre.orEmpty()
            b.txtCorreo.text = p?.correo ?: Repo.auth.currentUser?.email.orEmpty()
            b.txtInicial.text = p?.inicial ?: "?"
            val n = p?.dispensadores?.size ?: 0
            b.filaDispensadores.txtDetalle.text = when (n) {
                0 -> "Ninguno enlazado"
                1 -> "1 enlazado · viendo ${EstadoApp.actual.value.orEmpty()}"
                else -> "$n enlazados · viendo ${EstadoApp.actual.value.orEmpty()}"
            }
        }
        EstadoApp.mascota.observe(viewLifecycleOwner) { b.filaMascota.txtDetalle.text = it ?: EstadoApp.perfil.value?.mascota.orEmpty() }
        EstadoApp.miembros.observe(viewLifecycleOwner) { m ->
            val yo = Repo.uid()
            val nombres = m.entries.sortedBy { it.key != yo }.map { if (it.key == yo) "${it.value} (tú)" else it.value }
            b.filaPersonas.txtDetalle.text = if (nombres.isEmpty()) "Solo tú" else nombres.joinToString(", ")
        }
        b.txtVersion.text = "Nutri Paws 2.0 · Pipe, Tomás, Jorge y Luis · INACAP"
    }

    override fun onResume() {
        super.onResume()
        // Puede volver de Ajustes del telefono con el permiso recien dado.
        actualizarAvisos()
    }

    // ---------- Avisos de raciones programadas (Pipe) ----------

    private fun cambiarAvisos() {
        val ctx = requireContext()
        val encender = !(Prefs.avisosActivos(ctx) && Avisos.puedeNotificar(ctx))
        Prefs.guardarAvisosActivos(ctx, encender)
        if (encender && !Avisos.puedeNotificar(ctx)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                (!Prefs.permisoAvisosPedido(ctx) || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))
            ) {
                Prefs.marcarPermisoAvisosPedido(ctx)
                pedirPermisoAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
            avisoPermisoAvisos()
        }
        actualizarAvisos()
        if (encender && Avisos.puedeNotificar(ctx)) aviso("Listo. Te avisaremos cuando salga una ración programada.")
        if (!encender) aviso("Avisos apagados en este teléfono")
    }

    /** Muestra el estado real del interruptor y enciende o apaga el servicio. */
    private fun actualizarAvisos() {
        val ctx = context ?: return
        val b = _b ?: return
        val activos = Prefs.avisosActivos(ctx)
        val permiso = Avisos.puedeNotificar(ctx)
        b.filaAvisos.swActivo.isChecked = activos && permiso
        b.filaAvisos.txtDetalle.text = when {
            !activos -> "Apagados en este teléfono"
            !permiso -> "Falta permitir notificaciones"
            else -> "Te avisamos al instante, aunque la app esté cerrada"
        }
        Avisos.iniciarSiCorresponde(ctx)
    }

    /** Android ya no muestra la pregunta: el permiso se da a mano en Ajustes del telefono. */
    private fun avisoPermisoAvisos() {
        val v = view ?: return
        Snackbar.make(v, "Permite las notificaciones de Nutri Paws para recibir los avisos", Snackbar.LENGTH_LONG)
            .setAnchorView(requireActivity().findViewById(R.id.navegacion))
            .setAction("Abrir") {
                startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, requireContext().packageName)
                )
            }
            .show()
    }

    private fun fila(f: FilaAjusteBinding, icono: Int, fondo: Int, color: Int, titulo: String, detalle: String? = null) {
        f.imgIcono.setImageResource(icono)
        f.imgIcono.setBackgroundResource(fondo)
        f.imgIcono.setColorFilter(requireContext().getColor(color))
        f.txtTitulo.text = titulo
        f.txtDetalle.text = detalle
    }

    private fun campo(titulo: String, actual: String, tipo: Int, alGuardar: (String, DialogoCampoBinding) -> String?) {
        val d = DialogoCampoBinding.inflate(layoutInflater)
        d.til.hint = titulo
        d.input.inputType = tipo
        d.input.setText(actual)
        val dialogo = MaterialAlertDialogBuilder(requireContext())
            .setTitle(titulo)
            .setView(d.root)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .show()
        // Se maneja el clic a mano para que el dialogo no se cierre si hay un error.
        dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val error = alGuardar(d.input.text?.toString().orEmpty(), d)
            if (error == null) dialogo.dismiss() else d.til.error = error
        }
    }

    private fun editarNombre() {
        val p = EstadoApp.perfil.value ?: return
        campo("Tu nombre", p.nombre, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { texto, _ ->
            Validaciones.nombre(texto) ?: run {
                Repo.cambiarNombre(texto, p.dispensadores) { e -> aviso(e ?: "Nombre actualizado") }
                null
            }
        }
    }

    private fun editarMascota() {
        val id = EstadoApp.actual.value ?: return
        val actual = EstadoApp.mascota.value ?: EstadoApp.perfil.value?.mascota.orEmpty()
        campo("Nombre de la mascota", actual, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS) { texto, _ ->
            Validaciones.mascota(texto) ?: run {
                Repo.cambiarMascota(id, texto) { e -> aviso(e ?: "Listo. Todos los dueños verán el nombre nuevo.") }
                null
            }
        }
    }

    private fun verPersonas() {
        val m = EstadoApp.miembros.value.orEmpty()
        val yo = Repo.uid()
        val lista = m.entries.sortedBy { it.key != yo }.map { if (it.key == yo) "${it.value} (tú)" else it.value }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Personas con acceso a ${EstadoApp.actual.value.orEmpty()}")
            .setMessage(
                lista.joinToString("\n") { "• $it" } +
                    "\n\nPara sumar a alguien, comparte el código y el PIN de la etiqueta del dispensador. " +
                    "Esa persona lo enlaza desde Mis dispensadores y verá lo mismo que tú."
            )
            .setPositiveButton("Entendido", null)
            .show()
    }

    private fun cambiarClave() {
        val d = DialogoClaveBinding.inflate(layoutInflater)
        val dialogo = MaterialAlertDialogBuilder(requireContext())
            .setTitle("Cambiar contraseña")
            .setView(d.root)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Cambiar", null)
            .show()
        dialogo.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val actual = d.inActual.text?.toString().orEmpty()
            val nueva = d.inNueva.text?.toString().orEmpty()
            d.tilActual.error = Validaciones.claveLogin(actual)
            d.tilNueva.error = Validaciones.claveNueva(nueva)
            d.tilRepetir.error = Validaciones.confirmacion(nueva, d.inRepetir.text?.toString().orEmpty())
            if (d.tilActual.error != null || d.tilNueva.error != null || d.tilRepetir.error != null) return@setOnClickListener
            it.isEnabled = false
            Repo.cambiarClave(actual, nueva) { e ->
                it.isEnabled = true
                if (e == null) {
                    dialogo.dismiss()
                    aviso("Contraseña cambiada")
                } else {
                    d.tilActual.error = e
                }
            }
        }
    }

    private fun probarBluetooth() {
        val ctx = requireContext()
        val id = EstadoApp.actual.value ?: return
        val equipos = BluetoothDispensador.vinculados(ctx)
        if (!BluetoothDispensador.encendido(ctx)) return aviso("Enciende el Bluetooth del teléfono")
        if (equipos.isEmpty()) return aviso("Vincula el dispensador en Ajustes del teléfono > Bluetooth")
        val guardada = Prefs.direccionBt(ctx, id)
        val marcado = equipos.indexOfFirst { it.direccion == guardada }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(ctx)
            .setTitle("¿Cuál es el dispensador $id?")
            .setSingleChoiceItems(equipos.map { it.nombre }.toTypedArray(), marcado) { dialogo, i ->
                dialogo.dismiss()
                val equipo = equipos[i]
                aviso("Conectando con ${equipo.nombre}…")
                BluetoothDispensador.conectar(ctx, equipo.direccion) { error ->
                    if (error != null) return@conectar aviso(error)
                    Prefs.guardarDireccionBt(ctx, id, equipo.direccion)
                    BluetoothDispensador.preguntar(ComandosBt.ping()) { r ->
                        aviso(
                            if (r != null && ComandosBt.clasificar(r) == ComandosBt.Respuesta.PONG) "El dispensador respondió. Bluetooth funcionando."
                            else if (r != null) "Conectado. El dispensador respondió: $r"
                            else "Conectado, pero el dispensador no respondió al ping"
                        )
                    }
                }
            }
            .show()
    }

    private fun salir() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("¿Cerrar sesión?")
            .setMessage("Los horarios siguen funcionando en el dispensador aunque cierres sesión.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Cerrar sesión") { _, _ ->
                BluetoothDispensador.desconectar()
                Repo.salir()
                Navegacion.irSegunSesion(requireActivity())
            }
            .show()
    }

    private fun aviso(texto: String) {
        val v = view ?: return
        Snackbar.make(v, texto, Snackbar.LENGTH_LONG).setAnchorView(requireActivity().findViewById(R.id.navegacion)).show()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
