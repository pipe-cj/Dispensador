package com.example.dispensador.ui.historial

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.dispensador.R
import com.example.dispensador.databinding.ItemHistorialEncabezadoBinding
import com.example.dispensador.databinding.ItemHistorialRacionBinding
import com.example.dispensador.logica.AgrupadorHistorial.Fila
import com.example.dispensador.logica.Origen

/**
 * Historial agrupado por dia, con un icono segun de donde vino la orden.
 * Autor: Luis (historial).
 */
class HistorialAdapter : ListAdapter<Fila, RecyclerView.ViewHolder>(Dif) {

    /** uid -> nombre, para mostrar quien mando cada orden ("WiFi · Tomás"). */
    var nombres: Map<String, String> = emptyMap()
        set(value) { field = value; notifyDataSetChanged() }
    var miUid: String? = null

    class Encabezado(val v: ItemHistorialEncabezadoBinding) : RecyclerView.ViewHolder(v.root)
    class Item(val v: ItemHistorialRacionBinding) : RecyclerView.ViewHolder(v.root)

    override fun getItemViewType(position: Int) = if (getItem(position) is Fila.Encabezado) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 0) Encabezado(ItemHistorialEncabezadoBinding.inflate(inf, parent, false))
        else Item(ItemHistorialRacionBinding.inflate(inf, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val f = getItem(position)) {
            is Fila.Encabezado -> (holder as Encabezado).v.apply {
                txtDia.text = f.titulo.uppercase()
                txtCantidad.text = if (f.cantidad == 1) "1 ración" else "${f.cantidad} raciones"
            }
            is Fila.Item -> (holder as Item).v.apply {
                val r = f.racion
                txtPorcion.text = "Porción ${r.porcion.nombre.lowercase()}"
                txtHora.text = f.hora
                val quien = r.uid?.let { if (it == miUid) "tú" else nombres[it] }
                txtOrigen.text = if (quien.isNullOrBlank() || r.origen == Origen.HORARIO) r.origen.nombre else "${r.origen.nombre} · $quien"
                val (icono, fondo, color) = when (r.origen) {
                    Origen.HORARIO -> Triple(R.drawable.ic_horarios, R.drawable.bg_icono_primario, R.color.primario_texto)
                    Origen.WIFI -> Triple(R.drawable.ic_wifi, R.drawable.bg_icono_en_linea, R.color.en_linea_texto)
                    Origen.BLUETOOTH -> Triple(R.drawable.ic_bluetooth, R.drawable.bg_icono_bluetooth, R.color.bluetooth)
                    Origen.SERIAL -> Triple(R.drawable.ic_usb, R.drawable.bg_icono_neutro, R.color.texto_suave)
                }
                imgOrigen.setImageResource(icono)
                imgOrigen.setBackgroundResource(fondo)
                imgOrigen.setColorFilter(root.context.getColor(color))
            }
        }
    }

    object Dif : DiffUtil.ItemCallback<Fila>() {
        override fun areItemsTheSame(a: Fila, b: Fila) = when {
            a is Fila.Item && b is Fila.Item -> a.racion.id == b.racion.id
            a is Fila.Encabezado && b is Fila.Encabezado -> a.titulo == b.titulo
            else -> false
        }
        override fun areContentsTheSame(a: Fila, b: Fila) = a == b
    }
}
