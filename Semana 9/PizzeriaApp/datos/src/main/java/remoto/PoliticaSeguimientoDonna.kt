package remoto

/** Realtime invalida la vista; REST sigue siendo la fuente autorizada. */
object PoliticaSeguimientoDonna {
    fun tablas(vista: String): Set<String> = when (vista) {
        "Pedidos" -> setOf("pedidos", "pedido_eventos")
        "Avisos" -> setOf("notificaciones")
        else -> emptySet()
    }
    fun intervalo(vivo: Boolean, fallos: Int = 0): Long {
        if (fallos > 0) return (5_000L * (1L shl fallos.coerceIn(0, 3))).coerceAtMost(40_000L)
        return if (vivo) 30_000L else 5_000L
    }
    fun reconexion(fallos: Int): Long = (2_000L * (1L shl fallos.coerceIn(0, 4))).coerceAtMost(30_000L)
    fun mensaje(vivo: Boolean, error: Boolean, avisos: Boolean): String = when {
        error -> "Sin actualización: se conservan los datos anteriores."
        vivo -> if (avisos) "Avisos en tiempo real" else "Seguimiento en tiempo real"
        else -> "Sincronización automática · conexión alternativa"
    }
}
