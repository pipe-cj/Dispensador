package com.example.dispensador.logica

/**
 * Rutas y datos de Realtime Database, alineados con firebase/database.rules.json (v3).
 *
 * Modelo:
 *  - usuarios/{uid}: nombre, correo, mascota (la del registro), actual (dispensador que se esta viendo)
 *    y dispensadores/{id}: true (la lista de dispensadores enlazados a la cuenta).
 *  - dispensadores/{id}/miembros/{uid}: quienes pueden ver y controlar ese dispensador (dos dueños = dos miembros).
 *  - dispensadores/{id}/info/mascota: nombre de la mascota de ese dispensador, igual para todos los dueños.
 *  - claves/{id}/pin: PIN de la etiqueta. Lo crea el equipo en la consola; la app no puede leerlo,
 *    solo las reglas lo comparan al enlazar.
 * Autores: Tomas (reglas y usuarios) y Pipe (estructura del dispensador).
 */
object RutasFirebase {
    fun usuario(uid: String) = "usuarios/$uid"
    fun misDispensadores(uid: String) = "usuarios/$uid/dispensadores"
    fun dispensador(id: String) = "dispensadores/$id"
    fun miembros(id: String) = "dispensadores/$id/miembros"
    fun info(id: String) = "dispensadores/$id/info"
    fun estado(id: String) = "dispensadores/$id/estado"
    fun comando(id: String) = "dispensadores/$id/comando"
    fun horarios(id: String) = "dispensadores/$id/horarios"
    fun historial(id: String) = "dispensadores/$id/historial"

    /** Perfil nuevo del registro. Las reglas exigen nombre y correo; el correo debe ser el de la cuenta. */
    fun perfilNuevo(nombre: String, correo: String, mascota: String): Map<String, Any> =
        mapOf("nombre" to nombre.trim(), "correo" to correo.trim(), "mascota" to mascota.trim())

    /**
     * Enlazar la cuenta con un dispensador, en una sola escritura (updateChildren sobre la raiz).
     * Si el PIN no coincide con claves/{id}/pin, Firebase rechaza todo y no queda nada a medias.
     * [marcaServidor] debe ser ServerValue.TIMESTAMP.
     */
    fun enlace(uid: String, id: String, nombre: String, pin: String, marcaServidor: Any): Map<String, Any> = mapOf(
        "dispensadores/$id/miembros/$uid" to mapOf("nombre" to nombre.trim(), "pin" to pin, "desde" to marcaServidor),
        "usuarios/$uid/dispensadores/$id" to true,
        "usuarios/$uid/actual" to id,
    )

    /** Quitar un dispensador de la cuenta. El otro dueño lo sigue viendo. */
    fun desenlace(uid: String, id: String, nuevoActual: String?): Map<String, Any?> = mapOf(
        "dispensadores/$id/miembros/$uid" to null,
        "usuarios/$uid/dispensadores/$id" to null,
        "usuarios/$uid/actual" to nuevoActual,
    )

    /** Cambiar el nombre del dueño: en el perfil y en cada dispensador, para que el otro dueño lo vea. */
    fun cambioNombre(uid: String, nombre: String, dispensadores: Collection<String>): Map<String, Any> {
        val limpio = nombre.trim()
        val mapa = mutableMapOf<String, Any>("usuarios/$uid/nombre" to limpio)
        dispensadores.forEach { mapa["dispensadores/$it/miembros/$uid/nombre"] = limpio }
        return mapa
    }

    /**
     * Orden de dispensar por WiFi. [marcaServidor] debe ser ServerValue.TIMESTAMP:
     * la regla exige timestamp === now, asi nadie puede repetir una orden vieja.
     */
    fun comando(porcion: Porcion, uid: String, marcaServidor: Any): Map<String, Any> =
        mapOf("porcion" to porcion.clave, "uid" to uid, "timestamp" to marcaServidor)

    /**
     * Elige que dispensador mostrar: el guardado en "actual" si sigue enlazado; si no, el primero.
     */
    fun elegirActual(guardado: String?, enlazados: List<String>): String? =
        if (guardado != null && guardado in enlazados) guardado else enlazados.sorted().firstOrNull()
}
