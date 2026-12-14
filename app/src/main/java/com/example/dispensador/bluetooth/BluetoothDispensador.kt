package com.example.dispensador.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.example.dispensador.logica.ComandosBt
import java.io.IOException
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Conexion Bluetooth Classic (SPP) con el ESP32, compartida por toda la app.
 *
 * Diferencias con la v1, que se cerraba al conectar:
 *  - no llama a cancelDiscovery() (eso exigia BLUETOOTH_SCAN en Android 12+);
 *  - revisa el permiso antes de tocar el Bluetooth y atrapa SecurityException;
 *  - conecta en un hilo aparte y avisa en el hilo principal.
 * Autor: Luis (Bluetooth). Integracion con el firmware: Pipe.
 */
@SuppressLint("MissingPermission") // cada llamada revisa PermisosBluetooth.concedidos() antes
object BluetoothDispensador {

    enum class Estado { DESCONECTADO, CONECTANDO, CONECTADO }

    /** Un equipo vinculado, ya con su nombre leido (para no pedir permisos en cada lista). */
    data class Equipo(val nombre: String, val direccion: String) {
        val pareceDispensador: Boolean get() = nombre.startsWith("DISP", ignoreCase = true)
    }

    private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val main = Handler(Looper.getMainLooper())

    private val _estado = MutableLiveData(Estado.DESCONECTADO)
    val estado: LiveData<Estado> = _estado

    /** Ultima linea recibida del ESP32 (OK:M, PONG, ERR...). */
    private val _linea = MutableLiveData<String>()
    val linea: LiveData<String> = _linea

    @Volatile private var socket: BluetoothSocket? = null
    @Volatile var direccionConectada: String? = null
        private set

    val conectado: Boolean get() = socket?.isConnected == true && _estado.value == Estado.CONECTADO

    private fun adaptador(ctx: Context): BluetoothAdapter? =
        ctx.getSystemService(BluetoothManager::class.java)?.adapter

    fun disponible(ctx: Context): Boolean = adaptador(ctx) != null

    fun encendido(ctx: Context): Boolean = try {
        adaptador(ctx)?.isEnabled == true
    } catch (_: SecurityException) { false }

    /** Equipos ya vinculados en Ajustes del telefono, primero los que se llaman DISP-... */
    fun vinculados(ctx: Context): List<Equipo> {
        if (!PermisosBluetooth.concedidos(ctx)) return emptyList()
        return try {
            adaptador(ctx)?.bondedDevices.orEmpty()
                .map { Equipo(it.name ?: it.address, it.address) }
                .sortedWith(compareByDescending<Equipo> { it.pareceDispensador }.thenBy { it.nombre })
        } catch (_: SecurityException) { emptyList() }
    }

    /**
     * Conecta con el equipo [direccion]. [listo] recibe null si conecto, o el motivo si no.
     * Si ya esta conectado a ese mismo equipo, avisa enseguida.
     */
    fun conectar(ctx: Context, direccion: String, listo: (String?) -> Unit) {
        if (conectado && direccionConectada == direccion) return listo(null)
        if (!PermisosBluetooth.concedidos(ctx)) return listo("Falta el permiso de Bluetooth")
        val adapter = adaptador(ctx) ?: return listo("Este teléfono no tiene Bluetooth")
        if (!encendido(ctx)) return listo("Enciende el Bluetooth del teléfono")
        val equipo: BluetoothDevice = try {
            adapter.getRemoteDevice(direccion)
        } catch (_: IllegalArgumentException) {
            return listo("Ese equipo Bluetooth no es válido")
        }
        desconectar()
        _estado.value = Estado.CONECTANDO
        thread(name = "bt-conectar") {
            try {
                val s = equipo.createRfcommSocketToServiceRecord(SPP)
                s.connect()
                socket = s
                direccionConectada = direccion
                main.post { _estado.value = Estado.CONECTADO; listo(null) }
                escuchar(s)
            } catch (e: IOException) {
                cerrar()
                main.post { _estado.value = Estado.DESCONECTADO; listo("No se pudo conectar. ¿El dispensador está encendido y cerca?") }
            } catch (e: SecurityException) {
                cerrar()
                main.post { _estado.value = Estado.DESCONECTADO; listo("Falta el permiso de Bluetooth") }
            }
        }
    }

    private fun escuchar(s: BluetoothSocket) {
        try {
            val lector = s.inputStream.bufferedReader()
            while (true) {
                val l = lector.readLine() ?: break
                val limpia = l.trim()
                if (limpia.isNotEmpty()) main.post { _linea.value = limpia }
            }
        } catch (_: IOException) { }
        if (socket === s) {
            cerrar()
            main.post { _estado.value = Estado.DESCONECTADO }
        }
    }

    /** Envia un texto ya armado con [ComandosBt]. Devuelve false si no hay conexion. */
    fun enviar(texto: String, listo: (Boolean) -> Unit) {
        val s = socket ?: return listo(false)
        thread(name = "bt-enviar") {
            val ok = try {
                s.outputStream.write(texto.toByteArray(Charsets.UTF_8))
                s.outputStream.flush()
                true
            } catch (_: IOException) {
                cerrar()
                main.post { _estado.value = Estado.DESCONECTADO }
                false
            }
            main.post { listo(ok) }
        }
    }

    /**
     * Envia [texto] y espera la primera respuesta del ESP32 hasta [esperaMs].
     * [listo] recibe la linea, o null si no contesto a tiempo.
     */
    fun preguntar(texto: String, esperaMs: Long = 4000, listo: (String?) -> Unit) {
        var respondido = false
        val anterior = _linea.value
        val observador = object : androidx.lifecycle.Observer<String> {
            override fun onChanged(value: String) {
                if (respondido || value === anterior) return
                respondido = true
                _linea.removeObserver(this)
                listo(value)
            }
        }
        main.post { _linea.observeForever(observador) }
        enviar(texto) { ok ->
            if (!ok && !respondido) {
                respondido = true
                _linea.removeObserver(observador)
                listo(null)
            }
        }
        main.postDelayed({
            if (!respondido) {
                respondido = true
                _linea.removeObserver(observador)
                listo(null)
            }
        }, esperaMs)
    }

    fun desconectar() {
        cerrar()
        _estado.postValue(Estado.DESCONECTADO)
    }

    private fun cerrar() {
        val s = socket
        socket = null
        direccionConectada = null
        try { s?.close() } catch (_: IOException) { }
    }

    /** Atajo para mandar una porcion. */
    fun dispensar(porcion: com.example.dispensador.logica.Porcion, listo: (Boolean) -> Unit) =
        enviar(ComandosBt.dispensar(porcion), listo)
}
