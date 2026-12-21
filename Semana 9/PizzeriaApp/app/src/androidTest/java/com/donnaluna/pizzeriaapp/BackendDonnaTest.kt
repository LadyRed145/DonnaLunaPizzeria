package com.donnaluna.pizzeriaapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import remoto.ClienteSupabaseDonna
import remoto.OperacionRemotaLocal
import remoto.OperacionesRemotasRoom
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class BackendDonnaTest {
    @Test fun gateway_https_disponible_y_pedidos_no_publicos() = runBlocking {
        val resultado = ClienteSupabaseDonna().diagnosticar()
        println("DONNA BACKEND: salud=${resultado.saludHttp}; anónimo=${resultado.accesoAnonimoHttp}")
        assertTrue("Gateway o política anónima no validada: ${resultado.saludHttp}/${resultado.accesoAnonimoHttp}", resultado.proteccionConfirmada)
    }

    @Test fun intencion_room_sobrevive_reapertura_y_no_duplica_clave() = runBlocking {
        val contexto = InstrumentationRegistry.getInstrumentation().targetContext
        val nombre = "donna_operaciones_prueba_${UUID.randomUUID()}.db"
        val clave = UUID.randomUUID().toString()
        val usuario = UUID.randomUUID().toString()
        val fila = OperacionRemotaLocal(clave, usuario, "PEDIDO_ESTADO", """{"revision":1}""", 1L)
        try {
            val dbInicial = OperacionesRemotasRoom.abrir(contexto, nombre)
            try {
                assertNotEquals(-1L, dbInicial.operaciones().insertar(fila))
                assertEquals(-1L, dbInicial.operaciones().insertar(fila))
            } finally { dbInicial.close() }
            val db = OperacionesRemotasRoom.abrir(contexto, nombre)
            try {
                assertEquals(fila, db.operaciones().buscar(clave))
                assertEquals(1, db.operaciones().pendientes(usuario).size)
                assertEquals(1, db.operaciones().completar(clave, usuario, """{"revision":2}"""))
                assertEquals(0, db.operaciones().completar(clave, usuario, """{"revision":3}"""))
                assertEquals("""{"revision":2}""", db.operaciones().buscar(clave)?.resultadoJson)
                assertTrue(db.operaciones().pendientes(usuario).isEmpty())
            } finally { db.close() }
        } finally { contexto.deleteDatabase(nombre) }
    }
}
