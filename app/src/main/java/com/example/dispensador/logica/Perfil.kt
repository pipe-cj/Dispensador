package com.example.dispensador.logica

/**
 * Perfil de la cuenta (usuarios/{uid}) ya leido desde Firebase.
 * Autor: Tomas (cuentas).
 */
data class Perfil(
    val nombre: String,
    val correo: String,
    val mascota: String,
    val actual: String?,
    val dispensadores: List<String>,
) {
    /** El dispensador que se muestra: el guardado si sigue enlazado, si no el primero. */
    val dispensadorVisible: String? get() = RutasFirebase.elegirActual(actual, dispensadores)

    val inicial: String get() = nombre.trim().firstOrNull()?.uppercase() ?: "?"

    companion object {
        /** [valor] es DataSnapshot.getValue(): un Map con los campos, o null si no existe. */
        fun desdeFirebase(valor: Any?): Perfil? {
            val m = valor as? Map<*, *> ?: return null
            val lista = (m["dispensadores"] as? Map<*, *>)
                ?.filter { it.value == true }
                ?.keys?.mapNotNull { it as? String }
                ?.filter { Validaciones.normalizarCodigo(it) == it }
                ?.sorted()
                ?: emptyList()
            return Perfil(
                nombre = m["nombre"] as? String ?: "",
                correo = m["correo"] as? String ?: "",
                mascota = m["mascota"] as? String ?: "",
                actual = m["actual"] as? String,
                dispensadores = lista,
            )
        }
    }
}
