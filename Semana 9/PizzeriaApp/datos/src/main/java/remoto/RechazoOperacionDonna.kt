package remoto

/** Sólo descartar cuando PostgreSQL informa que la transacción no pudo confirmar.
 *  Autorización, timeout, gateway y respuestas desconocidas conservan la clave.
 */
internal object RechazoOperacionDonna {
    private val validaciones = setOf("REVISION_DESACTUALIZADA", "STOCK_INSUFICIENTE",
        "PEDIDO_NO_EDITABLE", "PEDIDO_NO_ASIGNABLE", "REPARTIDOR_NO_DISPONIBLE",
        "CLIENTE_CON_PEDIDOS_ACTIVOS", "PEDIDO_EN_PROCESO_NO_ARCHIVABLE", "SIN_REPARTIDOR",
        "CLIENTE_NO_EXISTE", "PEDIDO_NO_EXISTE", "PRODUCTO_O_RECETA_NO_DISPONIBLE",
        "LINEAS_INVALIDAS", "CANTIDAD_INVALIDA", "VARIANTE_DUPLICADA", "CANTIDAD_TOTAL_INVALIDA")
    fun esDefinitivo(e: FalloServidorDonna): Boolean =
        (e.codigoHttp == 400 && e.codigoNegocio in validaciones) ||
        (e.codigoHttp in listOf(400,409) &&
            (e.codigoSql == "P0001" || e.codigoSql in setOf("23502","23503","23505","23514","22001","22007","22P02")))
}
