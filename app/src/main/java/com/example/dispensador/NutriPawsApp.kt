package com.example.dispensador

import android.app.Application
import com.google.firebase.database.FirebaseDatabase

/**
 * Punto de partida de la app.
 * No activamos la persistencia offline de Firebase a proposito: si quedara una orden de
 * dispensar guardada sin internet, el dispensador podria soltar comida horas despues.
 * Autor: Pipe (integracion).
 */
class NutriPawsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseDatabase.getInstance().setPersistenceEnabled(false)
    }
}
