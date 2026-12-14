package com.example.dispensador.ui.horarios

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.dispensador.R
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.FragmentHorariosBinding
import com.google.android.material.snackbar.Snackbar

/**
 * Lista de horarios del dispensador. El ESP32 los cumple solo, aunque el celular este apagado.
 * Tocar = editar, interruptor = pausar, deslizar = borrar (con Deshacer).
 * Autor: Luis (horarios).
 */
class HorariosFragment : Fragment() {
    private var _b: FragmentHorariosBinding? = null
    private val b get() = _b!!

    private val adaptador = HorariosAdapter(
        alTocar = { HorarioSheet.nuevo(it).show(childFragmentManager, "horario") },
        alActivar = { h, activo -> EstadoApp.actual.value?.let { Repo.activarHorario(it, h.id, activo) } },
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHorariosBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        b.lista.layoutManager = LinearLayoutManager(requireContext())
        b.lista.adapter = adaptador
        b.fabAgregar.setOnClickListener { HorarioSheet.nuevo().show(childFragmentManager, "horario") }

        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(rv: RecyclerView, a: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, direccion: Int) {
                val pos = vh.bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return
                val h = adaptador.currentList[pos]
                val id = EstadoApp.actual.value ?: return
                Repo.borrarHorario(id, h.id) { error ->
                    val v = view ?: return@borrarHorario
                    if (error != null) {
                        adaptador.notifyItemChanged(pos)
                        Snackbar.make(v, error, Snackbar.LENGTH_LONG).show()
                    } else {
                        Snackbar.make(v, "Horario de las ${h.hora} borrado", Snackbar.LENGTH_LONG)
                            .setAnchorView(b.fabAgregar)
                            .setAction("Deshacer") { Repo.guardarHorario(id, h) {} }
                            .show()
                    }
                }
            }
        }).attachToRecyclerView(b.lista)

        EstadoApp.horarios.observe(viewLifecycleOwner) { lista ->
            adaptador.submitList(lista)
            b.vacio.isVisible = lista.isEmpty()
        }
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
