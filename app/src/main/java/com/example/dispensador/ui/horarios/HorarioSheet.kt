package com.example.dispensador.ui.horarios

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.example.dispensador.R
import com.example.dispensador.data.EstadoApp
import com.example.dispensador.data.Repo
import com.example.dispensador.databinding.SheetHorarioBinding
import com.example.dispensador.logica.Horario
import com.example.dispensador.logica.Porcion
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import android.widget.Toast

/**
 * Hoja de abajo para crear o editar un horario: hora, porcion y dias.
 * Autor: Luis (horarios).
 */
class HorarioSheet : BottomSheetDialogFragment() {
    private var _b: SheetHorarioBinding? = null
    private val b get() = _b!!
    private var horario = Horario()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = SheetHorarioBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onViewCreated(view: View, s: Bundle?) {
        val args = requireArguments()
        horario = Horario(
            id = args.getString(ARG_ID).orEmpty(),
            hora = args.getString(ARG_HORA) ?: "08:00",
            porcion = Porcion.desdeClave(args.getString(ARG_PORCION)) ?: Porcion.PREDETERMINADA,
            dias = args.getBooleanArray(ARG_DIAS)?.toList() ?: List(7) { true },
            activo = args.getBoolean(ARG_ACTIVO, true),
        )
        b.txtTitulo.text = if (horario.id.isBlank()) "Nuevo horario" else "Editar horario"
        b.btnHora.text = horario.hora
        b.btnHora.setOnClickListener { elegirHora() }
        b.grupoPorcion.check(when (horario.porcion) {
            Porcion.CORTO -> R.id.btnCorto
            Porcion.MEDIO -> R.id.btnMedio
            Porcion.LARGO -> R.id.btnLargo
        })
        chips().forEachIndexed { i, c -> c.isChecked = horario.dias[i] }
        b.btnGuardar.setOnClickListener { guardar() }
    }

    private fun chips(): List<Chip> = listOf(b.chipL, b.chipM, b.chipX, b.chipJ, b.chipV, b.chipS, b.chipD)

    private fun elegirHora() {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(horario.horas)
            .setMinute(horario.minutos)
            .setTitleText("Hora de la comida")
            .build()
        picker.addOnPositiveButtonClickListener {
            horario = horario.copy(hora = Horario.formatearHora(picker.hour, picker.minute))
            b.btnHora.text = horario.hora
        }
        picker.show(childFragmentManager, "hora")
    }

    private fun guardar() {
        val id = EstadoApp.actual.value ?: return dismiss()
        val dias = chips().map { it.isChecked }
        if (dias.none { it }) {
            b.txtError.isVisible = true
            b.txtError.text = "Elige al menos un día"
            return
        }
        val porcion = when (b.grupoPorcion.checkedButtonId) {
            R.id.btnCorto -> Porcion.CORTO
            R.id.btnLargo -> Porcion.LARGO
            else -> Porcion.MEDIO
        }
        val nuevo = horario.copy(porcion = porcion, dias = dias)
        b.btnGuardar.isEnabled = false
        val app = requireContext().applicationContext
        Repo.guardarHorario(id, nuevo) { error ->
            if (error != null) Toast.makeText(app, error, Toast.LENGTH_LONG).show()
            if (_b != null) dismissAllowingStateLoss()
        }
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ID = "id"
        private const val ARG_HORA = "hora"
        private const val ARG_PORCION = "porcion"
        private const val ARG_DIAS = "dias"
        private const val ARG_ACTIVO = "activo"

        fun nuevo(h: Horario = Horario()) = HorarioSheet().apply {
            arguments = Bundle().apply {
                putString(ARG_ID, h.id)
                putString(ARG_HORA, h.hora)
                putString(ARG_PORCION, h.porcion.clave)
                putBooleanArray(ARG_DIAS, h.dias.toBooleanArray())
                putBoolean(ARG_ACTIVO, h.activo)
            }
        }
    }
}
