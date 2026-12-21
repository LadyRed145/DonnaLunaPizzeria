package remoto

import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class FiltrosPortalDonnaTest {
    private val id=UUID.randomUUID()
    private val cliente=ClientePortal(id,1,"Mónica","1234567","qa@example.org","Costa 12","Margarita")
    private val otro=ClientePortal(UUID.randomUUID(),1,"Ana","","","Centro 34","")
    private fun pedido(n:Long,estado:String,zona:String)=PedidoPortal(UUID.randomUUID(),1,n,id,estado,zona,"Calle QA","", "1000",null,"")
    @Test fun cliente_busqueda_acentos_y_preferencias() {
        assertEquals(listOf(cliente),FiltrosPortalDonna.clientes(listOf(otro,cliente),"monica",true))
        assertEquals(listOf(cliente),FiltrosPortalDonna.clientes(listOf(otro,cliente),"margarita",true))
    }
    @Test fun clientes_orden_y_sin_resultado() {
        assertEquals(listOf(otro,cliente),FiltrosPortalDonna.clientes(listOf(cliente,otro),"",true))
        assertEquals(listOf(cliente,otro),FiltrosPortalDonna.clientes(listOf(otro,cliente),"",false))
        assertTrue(FiltrosPortalDonna.clientes(listOf(cliente),"no-existe",true).isEmpty())
    }
    @Test fun filtro_combinado_pedidos_y_orden() {
        val a=pedido(1001,"LISTO","Costa");val b=pedido(1002,"LISTO","Norte");val c=pedido(1003,"EN_CAMINO","Costa")
        val lista=listOf(a,b,c)
        assertEquals(listOf(a),FiltrosPortalDonna.pedidos(lista,mapOf(id to cliente.nombre),"MONICA","LISTO","Costa",false))
        assertEquals(listOf(c,b,a),FiltrosPortalDonna.pedidos(lista,emptyMap(),"",null,null,false))
        assertEquals(listOf(b),FiltrosPortalDonna.pedidos(lista,emptyMap(),"#1002",null,null,true))
    }
    @Test fun historial_tipo_y_cronologia() {
        val a=EventoPortal("ESTADO","LISTO","2026-12-20T12:00:00Z")
        val b=EventoPortal("CREACION","EN_PREPARACION","2026-12-20T11:00:00Z")
        val c=EventoPortal("ESTADO","EN_CAMINO","2026-12-20T13:00:00Z")
        assertEquals(listOf(c,a),FiltrosPortalDonna.eventos(listOf(a,b,c),"ESTADO",true))
        assertEquals(listOf(b,a,c),FiltrosPortalDonna.eventos(listOf(c,a,b),null,false))
    }
}
