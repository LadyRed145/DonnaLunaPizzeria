package remoto

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class PortalDonnaTest {
    private val id = UUID.randomUUID()
    private val cliente = BorradorCliente("Cliente Prueba","+56 912345678","prueba@example.org","Calle de prueba 10","")
    private val pedido = BorradorPedido(id,"Costa","Calle de prueba 10","",mapOf(id to 1))
    @Test fun cliente_valido() { assertTrue(ValidacionPortal.cliente(cliente)) }
    @Test fun campos_cliente() {
        assertFalse(ValidacionPortal.cliente(cliente.copy(nombre="A")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(correo="a@")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(telefono="abc123456")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(direccion="")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(preferencias="x".repeat(301))))
    }
    @Test fun pedido_valido() { assertTrue(ValidacionPortal.pedido(pedido)) }
    @Test fun cantidades_y_zonas() {
        assertFalse(ValidacionPortal.pedido(pedido.copy(zona="Otra")))
        assertFalse(ValidacionPortal.pedido(pedido.copy(lineas=emptyMap())))
        assertFalse(ValidacionPortal.pedido(pedido.copy(lineas=mapOf(id to 0))))
        assertFalse(ValidacionPortal.pedido(pedido.copy(lineas=mapOf(id to 60,UUID.randomUUID() to 41))))
    }
    @Test fun cliente_no_cambia_estado() { assertTrue(ValidacionPortal.estados(RolDonna.CLIENTE,"LISTO").isEmpty()) }
    @Test fun repartidor_solo_ruta_y_entrega() {
        assertTrue(ValidacionPortal.estados(RolDonna.REPARTIDOR,"EN_PREPARACION").isEmpty())
        assertEquals(listOf("EN_CAMINO"),ValidacionPortal.estados(RolDonna.REPARTIDOR,"LISTO"))
        assertEquals(listOf("ENTREGADO"),ValidacionPortal.estados(RolDonna.REPARTIDOR,"EN_CAMINO"))
    }
    @Test fun personal_y_finales() {
        assertEquals(listOf("LISTO","RECHAZADO"),ValidacionPortal.estados(RolDonna.ADMIN,"EN_PREPARACION"))
        assertTrue(ValidacionPortal.estados(RolDonna.PERSONAL,"ENTREGADO").isEmpty())
    }
    @Test fun nombres_y_direcciones_no_numericos() {
        assertFalse(ValidacionPortal.cliente(cliente.copy(nombre="12345")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(direccion="12345")))
        assertFalse(ValidacionPortal.pedido(pedido.copy(direccion="12345")))
        assertTrue(ValidacionPortal.cliente(cliente.copy(nombre="María O’Connor")))
    }
    @Test fun telefonos_con_formato_sin_falsos_positivos() {
        assertFalse(ValidacionPortal.cliente(cliente.copy(telefono="-------")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(telefono="+56 12")))
        assertTrue(ValidacionPortal.cliente(cliente.copy(telefono="+56 (9) 1234-5678")))
        assertTrue(ValidacionPortal.cliente(cliente.copy(telefono="")))
    }
    @Test fun controles_invisibles_y_notas() {
        assertFalse(ValidacionPortal.cliente(cliente.copy(nombre="Ana\u200B")))
        assertFalse(ValidacionPortal.cliente(cliente.copy(preferencias="x\u0001")))
        assertFalse(ValidacionPortal.pedido(pedido.copy(notas="x\u2028")))
        assertTrue(ValidacionPortal.pedido(pedido.copy(notas="Sin cebolla\nGracias")))
    }
    @Test fun fechas_postgres_y_eta_invalido() {
        assertTrue(ValidacionPortal.pedido(pedido.copy(entrega="2026-12-20T19:00:00+00:00")))
        assertFalse(ValidacionPortal.pedido(pedido.copy(entrega="INVALIDA")))
    }
    @Test fun total_extremo_no_desborda_ni_se_acepta() {
        assertFalse(ValidacionPortal.pedido(pedido.copy(lineas=mapOf(id to Int.MAX_VALUE, UUID.randomUUID() to Int.MAX_VALUE))))
        assertTrue(ValidacionPortal.pedido(pedido.copy(lineas=mapOf(id to 99, UUID.randomUUID() to 1))))
    }
    @Test fun dos_estimaciones_mismo_reloj() {
        val ahora = java.time.Instant.parse("2026-12-20T20:00:00Z")
        val t = FechasPortalDonna.estimar("20","30","","",ahora)
        assertEquals("2026-12-20T20:20:00Z",t.preparacion)
        assertEquals("2026-12-20T20:30:00Z",t.entrega)
        assertTrue(ValidacionPortal.pedido(pedido.copy(preparacion=t.preparacion,entrega=t.entrega)))
    }
    @Test fun entrega_no_puede_ser_antes_de_preparacion() {
        val ahora = java.time.Instant.parse("2026-12-20T20:00:00Z")
        val t = FechasPortalDonna.estimar("45","20","","",ahora)
        assertFalse(ValidacionPortal.pedido(pedido.copy(preparacion=t.preparacion,entrega=t.entrega)))
        assertFalse(ValidacionPortal.pedido(pedido.copy(preparacion="INVALIDA")))
        assertFalse(FechasPortalDonna.tiemposValidos("2026-12-20T20:30:00Z","INVALIDA"))
    }
    @Test fun estimaciones_existentes_se_conservan_con_campo_vacio() {
        val p = "2026-12-20T20:20:00Z"; val e = "2026-12-20T20:30:00Z"
        val t = FechasPortalDonna.estimar("","",p,e)
        assertEquals(p,t.preparacion); assertEquals(e,t.entrega)
        assertTrue(FechasPortalDonna.tiemposValidos(p,e))
        assertTrue(FechasPortalDonna.tiemposValidos("",""))
    }
}
