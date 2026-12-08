package servicios

import modelo.Cliente
import modelo.EstadoPedido
import modelo.Pedido
import repositorios.ClienteRepository
import repositorios.PedidoRepository
import repositorios.ProductoRepository
import org.junit.Assert.*
import org.junit.Test

/** Verifica los contratos públicos, sin depender de métodos de las implementaciones. */
class ContratosRepositoriosTest {
    private val cliente = Cliente("Camila Torres", "Calle del Mar 123", "912345678", "camila@ejemplo.cl")
    private val pizza = CatalogoPizzas.margarita

    @Test fun clientesNormalizanIdentidadYConservanUltimoRegistro() {
        val repo: ClienteRepository = RegistroClientesService()
        assertTrue(repo.registrar(cliente))
        assertFalse(repo.registrar(Cliente(" CAMILA TORRES ", "Otra calle 123", "912345678", " CAMILA@EJEMPLO.CL ")))
        assertEquals(1, repo.cantidadRegistrada())
        assertEquals(cliente, repo.ultimoClienteRegistrado())
        val segundo = Cliente("Ana Torres", "Calle del Sol 123", "912345678")
        assertTrue(repo.registrar(segundo))
        assertEquals(segundo, repo.ultimoClienteRegistrado())
    }

    @Test fun clientesNoCompartenDatosEntreInstancias() {
        val primero: ClienteRepository = RegistroClientesService()
        val segundo: ClienteRepository = RegistroClientesService()
        primero.registrar(cliente)
        assertEquals(0, segundo.cantidadRegistrada())
        assertNull(segundo.ultimoClienteRegistrado())
    }

    @Test fun productosDescuentanIngredientesCompartidosDeUnLote() {
        val repo: ProductoRepository = InventarioService(10)
        val antes = repo.consultarExistencias()
        val resultado = repo.confirmarPedido(mapOf(pizza to 2, CatalogoPizzas.italiana to 3))
        assertTrue(resultado.confirmado)
        assertEquals(5L, resultado.requeridos.getValue("Masa"))
        assertEquals(5L, repo.consultarExistencias().getValue("Masa"))
        assertEquals(10L, antes.getValue("Masa"))
        assertEquals(antes, resultado.disponiblesAlEvaluar)
        assertTrue(resultado.faltantes.isEmpty())
    }

    @Test fun productosInformanFaltantesSinModificarStock() {
        val repo: ProductoRepository = InventarioService(1)
        val antes = repo.consultarExistencias()
        val resultado = repo.confirmarPedido(mapOf(pizza to 2))
        assertFalse(resultado.confirmado)
        assertEquals(1L, resultado.faltantes.getValue("Masa"))
        assertEquals(antes, repo.consultarExistencias())
    }

    @Test fun productosRechazanCantidadInvalidaSinModificarStock() {
        val repo: ProductoRepository = InventarioService(10)
        val antes = repo.consultarExistencias()
        assertThrows(IllegalArgumentException::class.java) { repo.confirmarPedido(mapOf(pizza to 0)) }
        assertEquals(antes, repo.consultarExistencias())
    }

    @Test fun pedidosConservanZonaYRechazanIdentificadoresDuplicados() {
        val repo: PedidoRepository = JornadaService()
        val pedido = Pedido(1001, cliente, mapOf(pizza to 1))
        repo.registrar(pedido, "Costa")
        assertSame(pedido, repo.buscar(1001))
        assertEquals("Costa", repo.zonaDePedido(1001))
        assertThrows(IllegalArgumentException::class.java) {
            repo.registrar(Pedido(1001, cliente, mapOf(pizza to 2)), "Norte")
        }
        assertEquals(1, repo.cantidadRegistrada())
        assertEquals("Costa", repo.zonaDePedido(1001))
    }

    @Test fun pedidosClasificanEstadosSinDuplicarRegistros() {
        val repo: PedidoRepository = JornadaService()
        val pendiente = Pedido(1001, cliente, mapOf(pizza to 1))
        val rechazado = Pedido(1002, cliente, mapOf(pizza to 1))
        rechazado.cambiarEstado(EstadoPedido.RECHAZADO)
        repo.registrar(pendiente)
        repo.registrar(rechazado)
        assertEquals(listOf(pendiente), repo.pendientes())
        assertEquals(listOf(rechazado), repo.rechazados())
        assertTrue(repo.completados().isEmpty())
        assertNull(repo.buscar(9999))
        assertEquals(2, repo.cantidadRegistrada())
    }

    @Test fun sesionUsaRepositoriosInyectadosMedianteSusContratos() {
        val clientes: ClienteRepository = object : ClienteRepository by RegistroClientesService() {}
        val productos: ProductoRepository = object : ProductoRepository by InventarioService(10) {}
        val pedidos: PedidoRepository = object : PedidoRepository by JornadaService() {}
        val sesion = SesionPizzeria(clientes, productos, pedidos)
        val resultado = sesion.confirmarPedido(SolicitudPedido(cliente.nombre, cliente.direccion,
            cliente.telefono, cliente.correo.orEmpty(), mapOf(pizza to 1), "", "Centro"))
        assertSame(resultado.pedido, pedidos.buscar(resultado.pedido.id))
        assertEquals(1, clientes.cantidadRegistrada())
        assertEquals(9L, productos.consultarExistencias().getValue("Masa"))
        assertEquals(ResumenJornada(1, 1, cliente.nombre), sesion.consultarResumen())
    }
    @Test fun ultimoClienteNoRetrocedeAlRepetirRegistroAnterior() {
        val repo: ClienteRepository = RegistroClientesService()
        val segundo = Cliente("Ana Torres", "Calle del Sol 123", "912345678")
        assertNull(repo.ultimoClienteRegistrado())
        assertTrue(repo.registrar(cliente))
        assertTrue(repo.registrar(segundo))
        assertFalse(repo.registrar(cliente))
        assertEquals(segundo, repo.ultimoClienteRegistrado())
        assertEquals(2, repo.cantidadRegistrada())
    }

    @Test fun indicePedidosConservaOrdenEIdentidadTrasMuchosRegistros() {
        val repo: PedidoRepository = JornadaService()
        val pedidos = (1001..1100).map { Pedido(it, cliente, mapOf(pizza to 1)) }
        pedidos.forEach { repo.registrar(it, "Centro") }
        assertEquals(pedidos, repo.pendientes())
        assertEquals(100, repo.cantidadRegistrada())
        pedidos.forEach { assertSame(it, repo.buscar(it.id)) }
        assertNull(repo.buscar(1101))
        pedidos[49].cambiarEstado(EstadoPedido.RECHAZADO)
        assertEquals(listOf(pedidos[49]), repo.rechazados())
        assertEquals(pedidos.filter { it.id != 1050 }, repo.pendientes())
    }
}
