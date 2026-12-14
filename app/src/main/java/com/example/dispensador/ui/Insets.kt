package com.example.dispensador.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Con targetSdk 35+ Android dibuja la app detras de la barra de estado y la de navegacion.
 * Esto agrega el espacio justo arriba y abajo para que nada quede tapado.
 * El teclado tambien cuenta, asi los formularios suben al escribir.
 * Autor: Jorge (sistema de diseño).
 */
fun View.respetarBarras(arriba: Boolean = true, abajo: Boolean = true) {
    val inicioArriba = paddingTop
    val inicioAbajo = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val barras = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
        v.updatePadding(
            top = if (arriba) inicioArriba + barras.top else inicioArriba,
            bottom = if (abajo) inicioAbajo + barras.bottom else inicioAbajo,
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
