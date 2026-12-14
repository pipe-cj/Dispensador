package com.example.dispensador.ui.horarios

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.dispensador.R
import com.example.dispensador.databinding.ItemHorarioBinding
import com.example.dispensador.logica.DiasSemana
import com.example.dispensador.logica.Horario

/**
 * Tarjetas de horario: hora, porcion, interruptor y los 7 dias.
 * Autor: Luis (horarios).
 */
class HorariosAdapter(
    private val alTocar: (Horario) -> Unit,
    private val alActivar: (Horario, Boolean) -> Unit,
) : ListAdapter<Horario, HorariosAdapter.VH>(Dif) {

    class VH(val v: ItemHorarioBinding) : RecyclerView.ViewHolder(v.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemHorarioBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(h: VH, pos: Int) {
        val horario = getItem(pos)
        h.v.txtHora.text = horario.hora
        h.v.txtPorcion.text = horario.porcion.nombre
        h.v.txtResumen.text = DiasSemana.resumen(horario.dias)
        h.v.swActivo.setOnCheckedChangeListener(null)
        h.v.swActivo.isChecked = horario.activo
        h.v.swActivo.setOnCheckedChangeListener { _, marcado -> alActivar(horario, marcado) }
        h.v.root.alpha = if (horario.activo) 1f else 0.55f
        val circulos: List<TextView> = listOf(h.v.dia0, h.v.dia1, h.v.dia2, h.v.dia3, h.v.dia4, h.v.dia5, h.v.dia6)
        circulos.forEachIndexed { i, t ->
            t.text = DiasSemana.LETRAS[i]
            val on = horario.dias[i]
            t.setBackgroundResource(if (on) R.drawable.bg_dia_activo else R.drawable.bg_dia_inactivo)
            t.setTextColor(t.context.getColor(if (on) R.color.blanco else R.color.texto_suave))
        }
        h.v.root.setOnClickListener { alTocar(horario) }
    }

    object Dif : DiffUtil.ItemCallback<Horario>() {
        override fun areItemsTheSame(a: Horario, b: Horario) = a.id == b.id
        override fun areContentsTheSame(a: Horario, b: Horario) = a == b
    }
}
