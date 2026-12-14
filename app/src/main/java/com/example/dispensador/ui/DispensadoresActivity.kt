package com.example.dispensador.ui

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.dispensador.R
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.ActivityDispensadoresBinding
import com.example.dispensador.databinding.ItemDispensadorBinding
import com.example.dispensador.logica.Envio
import com.example.dispensador.logica.EstadoDispensador
import com.example.dispensador.logica.RutasFirebase
import com.example.dispensador.ui.setup.EnlazarActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar

/**
 * "Mis dispensadores": los que tiene enlazados la cuenta, cual se esta viendo,
 * enlazar otro y quitar uno. Pensado para tener uno, dos o mas dispensadores.
 * Autor: Pipe (vinculo con el dispositivo).
 */
class DispensadoresActivity : AppCompatActivity() {
    private lateinit var b: ActivityDispensadoresBinding
    private val adaptador = Adaptador()

    data class Fila(val id: String, val mascota: String?, val estado: EstadoDispensador, val personas: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        b = ActivityDispensadoresBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.raiz.respetarBarras()

        b.btnVolver.setOnClickListener { finish() }
        b.btnEnlazar.setOnClickListener { startActivity(Intent(this, EnlazarActivity::class.java)) }
        b.lista.layoutManager = LinearLayoutManager(this)
        b.lista.adapter = adaptador

        Repo.uid()?.let { EstadoApp.iniciar(it) }
        EstadoApp.perfil.observe(this) { p -> cargar(p?.dispensadores.orEmpty()) }
    }

    /** Lee una vez el nombre de la mascota, el estado y las personas de cada dispensador. */
    private fun cargar(ids: List<String>) {
        b.txtVacio.isVisible = ids.isEmpty()
        val filas = ids.associateWith { Fila(it, null, EstadoDispensador(), 0) }.toMutableMap()
        adaptador.actualizar(filas.values.toList())
        ids.forEach { id ->
            Repo.db.child(RutasFirebase.dispensador(id)).get().addOnSuccessListener { snap ->
                filas[id] = Fila(
                    id = id,
                    mascota = snap.child("info").child("mascota").getValue(String::class.java),
                    estado = EstadoDispensador.desdeFirebase(snap.child("estado").value),
                    personas = snap.child("miembros").childrenCount.toInt(),
                )
                adaptador.actualizar(ids.mapNotNull { filas[it] })
            }
        }
    }

    private fun elegir(id: String) {
        Repo.elegirDispensador(id)
        finish()
    }

    private fun quitar(fila: Fila) {
        MaterialAlertDialogBuilder(this)
            .setTitle("¿Quitar ${fila.id} de tu cuenta?")
            .setMessage("Dejarás de verlo en este celular. Las otras personas con acceso lo seguirán viendo, y puedes volver a enlazarlo con su código y PIN.")
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Quitar") { _, _ ->
                val resto = EstadoApp.perfil.value?.dispensadores.orEmpty() - fila.id
                Repo.desenlazar(fila.id, resto.firstOrNull()) { error ->
                    if (error != null) Snackbar.make(b.root, error, Snackbar.LENGTH_LONG).show()
                    else if (resto.isEmpty()) Navegacion.irSegunSesion(this)
                }
            }
            .show()
    }

    inner class Adaptador : RecyclerView.Adapter<Adaptador.VH>() {
        private var filas: List<Fila> = emptyList()

        fun actualizar(nuevas: List<Fila>) {
            filas = nuevas
            notifyDataSetChanged()
        }

        inner class VH(val v: ItemDispensadorBinding) : RecyclerView.ViewHolder(v.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(ItemDispensadorBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = filas.size

        override fun onBindViewHolder(h: VH, pos: Int) {
            val f = filas[pos]
            val ctx = h.itemView.context
            val viendo = f.id == EstadoApp.actual.value
            h.v.txtMascota.text = f.mascota ?: f.id
            h.v.txtCodigo.text = when {
                f.personas >= 2 -> "${f.id} · ${f.personas} personas con acceso"
                else -> "${f.id} · solo tú"
            }
            val enLinea = f.estado.enLineaA(EstadoApp.ahoraServidor())
            h.v.txtEstado.text = when {
                enLinea -> "En línea"
                f.estado.ultimaConexion > 0 -> "Sin conexión, " + Envio.haceCuanto(f.estado.ultimaConexion, EstadoApp.ahoraServidor())
                else -> "Sin conexión"
            }
            h.v.txtEstado.setTextColor(ContextCompat.getColor(ctx, if (enLinea) R.color.en_linea_texto else R.color.texto_suave))
            h.v.txtEstado.setBackgroundResource(if (enLinea) R.drawable.bg_chip_en_linea else R.drawable.bg_chip_neutro)
            h.v.txtViendo.isVisible = viendo
            h.v.tarjeta.strokeColor = ContextCompat.getColor(ctx, if (viendo) R.color.primario else R.color.borde)
            h.v.tarjeta.strokeWidth = ctx.resources.getDimensionPixelSize(if (viendo) R.dimen.borde_grueso else R.dimen.borde_fino)
            h.v.root.setOnClickListener { elegir(f.id) }
            h.v.btnQuitar.setOnClickListener { quitar(f) }
        }
    }
}
