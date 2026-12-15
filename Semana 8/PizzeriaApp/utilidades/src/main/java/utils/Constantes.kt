package utils

import java.math.BigDecimal
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Reglas compartidas; precios del catálogo e IVA incluido se mantienen. */
object Constantes {
    const val STOCK_INICIAL_INGREDIENTE = 20
    const val ID_INICIAL_PEDIDOS = 1001
    const val ID_INICIAL_COMBINADOS = 9001
    const val UMBRAL_DESCUENTO_VOLUMEN = 3
    const val PORCENTAJE_DESCUENTO_VOLUMEN = 10
    const val PORCENTAJE_PROMOCION_SEMANA = 15
    const val PORCENTAJE_PROMOCION_FIN_SEMANA = 18
    const val PORCENTAJE_IVA = 19
    const val CANTIDAD_MINIMA = 1
    const val CANTIDAD_MAXIMA = 100
    const val FORMATO_FECHA_TEXTO = "AAAA-MM-DD"
    // uuuu + STRICT evita aceptar fechas imposibles, como 2026-02-30.
    val FORMATEADOR_FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd")
        .withResolverStyle(ResolverStyle.STRICT)

    val MENSAJE_CORREO_INVALIDO = "Correo inválido: usa nombre@dominio.extensión; el dominio no puede comenzar ni terminar con guion y la extensión debe contener solo letras."
    val MENSAJE_CANTIDAD_PRODUCTO = "Cada cantidad debe estar entre $CANTIDAD_MINIMA y $CANTIDAD_MAXIMA."
    val MENSAJE_CANTIDAD_TOTAL = "El pedido debe tener entre $CANTIDAD_MINIMA y $CANTIDAD_MAXIMA productos en total."

    val CIEN: BigDecimal = BigDecimal("100")
    val FACTOR_IVA: BigDecimal = BigDecimal.ONE.add(BigDecimal.valueOf(PORCENTAJE_IVA.toLong()).divide(CIEN))
}
