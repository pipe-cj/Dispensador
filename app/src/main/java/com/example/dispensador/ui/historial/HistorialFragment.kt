package com.example.dispensador.ui.historial

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.dispensador.R
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.FragmentHistorialBinding
import com.example.dispensador.logica.AgrupadorHistorial
import com.example.dispensador.logica.Origen
import java.time.LocalDate

/**
 * Historial: todo lo que comio la mascota, de cualquier celular y de los horarios.
 * Filtros: Todo, Horarios y A mano (WiFi, Bluetooth o cable).
 * Autor: Luis (historial).
 */
class HistorialFragment : Fragment() {
    private var _b: FragmentHistorialBinding? = null
    private val b get() = _b!!
    private val adaptador = HistorialAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHistorialBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        adaptador.miUid = Repo.uid()
        b.lista.layoutManager = LinearLayoutManager(requireContext())
        b.lista.adapter = adaptador
        b.grupoFiltro.setOnCheckedStateChangeListener { _, _ -> pintar() }
        EstadoApp.historial.observe(viewLifecycleOwner) { pintar() }
        EstadoApp.miembros.observe(viewLifecycleOwner) { adaptador.nombres = it }
        EstadoApp.mascota.observe(viewLifecycleOwner) { m ->
            b.txtSubtitulo.text = if (m.isNullOrBlank()) "Todas las raciones, vengan de quien vengan." else "Todo lo que comió $m, venga de quien venga."
        }
    }

    private fun pintar() {
        val b = _b ?: return
        val todas = EstadoApp.historial.value.orEmpty()
        val filtradas = when (b.grupoFiltro.checkedChipId) {
            R.id.chipHorarios -> todas.filter { it.origen == Origen.HORARIO }
            R.id.chipAMano -> todas.filter { it.origen != Origen.HORARIO }
            else -> todas
        }
        val hoy = LocalDate.now(AgrupadorHistorial.ZONA_CHILE)
        adaptador.submitList(AgrupadorHistorial.agrupar(filtradas, hoy))
        b.vacio.isVisible = filtradas.isEmpty()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
