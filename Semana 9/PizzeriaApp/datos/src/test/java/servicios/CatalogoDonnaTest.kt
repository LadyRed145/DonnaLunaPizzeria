package servicios

import modelo.CategoriaProducto
import modelo.Cliente
import modelo.Pedido
import org.junit.Assert.*
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

/** Contratos del catálogo ampliado, descuentos exclusivos de pizzas e inventario compartido. */
class CatalogoDonnaTest {
    private val cliente = Cliente("Camila", "Calle Central 123", "987654321", "camila@ejemplo.cl")
    private val espresso = CatalogoDonna.cafes.first()
    private val donna = CatalogoDonna.donnas.first()
    private val pizza = CatalogoPizzas.margarita

    @Test fun catalogoCompletoSinDuplicados() {
        assertEquals(23, CatalogoDonna.menu.size)
        assertEquals(23, CatalogoDonna.menu.toSet().size)
        assertEquals(mapOf(CategoriaProducto.PIZZA to 5, CategoriaProducto.CAFE to 2,
            CategoriaProducto.GASEOSA to 4, CategoriaProducto.BATIDO to 4,
            CategoriaProducto.JUGO to 4, CategoriaProducto.DONNA to 4),
            CatalogoDonna.menu.groupingBy { it.categoria }.eachCount())
    }

    @Test fun conservaPizzasOriginalesYRecetasValidas() {
        assertEquals(CatalogoPizzas.menu, CatalogoDonna.menu.take(5))
        assertTrue(CatalogoDonna.menu.all { it.precio.signum() > 0 &&
            it.ingredientes.isNotEmpty() && it.ingredientes.values.all { cantidad -> cantidad > 0 } })
    }

    @Test fun bebidasYDonnasNoActivanDescuentoDePizzas() {
        val p = Pedido(1001, cliente, mapOf(pizza to 1, espresso to 3, donna to 2))
        assertEquals(1L, p.cantidadPizzas)
        assertEquals(6L, p.cantidadProductos)
        assertEquals(0, p.porcentajeDescuento())
        assertEquals(0, BigDecimal("16500").compareTo(p.calcularTotal()))
    }

    @Test fun volumenSoloReduceSubtotalDePizzas() {
        val p = Pedido(1001, cliente, mapOf(pizza to 4, espresso to 2))
        assertEquals(4L, p.cantidadPizzas)
        assertEquals(10, p.porcentajeDescuento())
        assertEquals(0, BigDecimal("3000").compareTo(p.detalleImportes().descuentoVolumen))
        assertEquals(0, BigDecimal("30600").compareTo(p.calcularTotal()))
    }

    @Test fun promocionSemanalConVolumenNoReduceComplementos() {
        val promo = requireNotNull(PromocionesService.obtenerPromocion(LocalDate.of(2026, 12, 7)))
        val p = Pedido(1001, cliente, mapOf(pizza to 4, espresso to 1, donna to 1), promocion = promo)
        assertEquals(0, BigDecimal("4050").compareTo(p.detalleImportes().descuentoPromocion))
        assertEquals(0, BigDecimal("26550").compareTo(p.calcularTotal()))
    }

    @Test fun pedidoSoloDeComplementosEsValidoEnDominio() {
        val p = Pedido(1001, cliente, mapOf(espresso to 1, donna to 2))
        assertEquals(0L, p.cantidadPizzas)
        assertEquals(3L, p.cantidadProductos)
        assertEquals(0, BigDecimal("5400").compareTo(p.calcularTotal()))
    }

    @Test fun stockCompartidoDescuentaTodasLasPorciones() {
        val i = InventarioService(20, CatalogoDonna.menu)
        val r = i.confirmarPedido(mapOf(espresso to 2, CatalogoDonna.cafes[1] to 1, donna to 1))
        assertTrue(r.confirmado)
        assertEquals(17L, i.consultarExistencias().getValue("Café en grano"))
        assertEquals(19L, i.consultarExistencias().getValue("Leche"))
        assertEquals(19L, i.consultarExistencias().getValue("Donna base"))
    }

    @Test fun faltanteDeComplementosNoDescuentaNingunProducto() {
        val i = InventarioService(1, CatalogoDonna.menu)
        val antes = i.consultarExistencias()
        val r = i.confirmarPedido(mapOf(pizza to 1, espresso to 2))
        assertFalse(r.confirmado)
        assertEquals(1L, r.faltantes.getValue("Café en grano"))
        assertEquals(antes, i.consultarExistencias())
    }

    @Test fun cantidadesMixtasRespetanLimiteTotal() {
        try {
            Pedido(1001, cliente, mapOf(pizza to 99, espresso to 2))
            fail("El total de 101 productos no puede aceptarse")
        } catch (_: IllegalArgumentException) { }
    }
}
