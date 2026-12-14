package com.example.dispensador.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidacionesTest {

    @Test fun correoValidoYNoValido() {
        assertNull(Validaciones.correo("pipe@inacap.cl"))
        assertNull(Validaciones.correo("  tomas.r@gmail.com "))
        assertNotNull(Validaciones.correo(""))
        assertNotNull(Validaciones.correo("pipe@"))
        assertNotNull(Validaciones.correo("sin-arroba.cl"))
    }

    @Test fun claveNuevaExigeLargoLetrasYNumeros() {
        assertNotNull(Validaciones.claveNueva("abc12"))
        assertNotNull(Validaciones.claveNueva("solamenteletras"))
        assertNotNull(Validaciones.claveNueva("12345678"))
        assertNull(Validaciones.claveNueva("perro2026"))
    }

    @Test fun confirmacionDeClave() {
        assertNull(Validaciones.confirmacion("perro2026", "perro2026"))
        assertNotNull(Validaciones.confirmacion("perro2026", "perro2025"))
    }

    @Test fun nombreYMascotaRespetanLasReglasDeFirebase() {
        assertNotNull(Validaciones.nombre("P"))
        assertNull(Validaciones.nombre("Pipe"))
        assertNotNull(Validaciones.nombre("x".repeat(41)))
        assertNull(Validaciones.mascota("Firu"))
        assertNotNull(Validaciones.mascota(""))
        assertNotNull(Validaciones.mascota("x".repeat(31)))
    }

    @Test fun codigoDelDispensadorSeNormaliza() {
        assertEquals("DISP-01", Validaciones.normalizarCodigo(" disp-01 "))
        assertEquals("DISP-1", Validaciones.normalizarCodigo("DISP-1"))
        assertNull(Validaciones.normalizarCodigo("DISP-12345"))
        assertNull(Validaciones.normalizarCodigo("DISP01"))
        // Debe calzar con la regla ^DISP-[0-9]{1,4}$
        val regla = Regex("^DISP-[0-9]{1,4}$")
        assertTrue(regla.matches(Validaciones.normalizarCodigo("disp-9999")!!))
    }

    @Test fun redWifiNoAdmitePuntoYComa() {
        assertNull(Validaciones.redWifi("Casa_2.4G"))
        assertNotNull(Validaciones.redWifi("mi;red"))
        assertNotNull(Validaciones.redWifi(""))
        assertNull(Validaciones.claveWifi(""))          // red abierta
        assertNotNull(Validaciones.claveWifi("corta"))
        assertNull(Validaciones.claveWifi("clave;con;puntoycoma")) // la clave va al final, se permite
    }

    @Test fun pinDeSeisNumeros() {
        assertNull(Validaciones.pin("482915"))
        assertNotNull(Validaciones.pin("4829"))
        assertNotNull(Validaciones.pin("48a915"))
    }

    @Test fun fuerzaDeClaveSube() {
        assertEquals(0, Validaciones.fuerzaClave(""))
        assertTrue(Validaciones.fuerzaClave("abc") < Validaciones.fuerzaClave("Perro2026!"))
        assertEquals(4, Validaciones.fuerzaClave("Perro2026!Firu"))
    }
}
