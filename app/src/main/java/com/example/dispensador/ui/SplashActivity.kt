package com.example.dispensador.ui

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.example.dispensador.databinding.ActivitySplashBinding

/** Logo mientras se revisa la sesion. Autor: Tomas. */
class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContentView(ActivitySplashBinding.inflate(layoutInflater).root)
        window.decorView.postDelayed({ if (!isFinishing) Navegacion.irSegunSesion(this) }, 600)
    }
}
