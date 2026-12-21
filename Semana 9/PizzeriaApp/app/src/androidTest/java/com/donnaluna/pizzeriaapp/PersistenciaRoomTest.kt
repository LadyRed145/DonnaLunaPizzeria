package com.donnaluna.pizzeriaapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import modelo.EstadoPedido
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom
import servicios.CatalogoDonna
import servicios.CatalogoPizzas
import servicios.SesionPizzeria
import servicios.SolicitudPedido
import java.time.LocalDate
import java.util.UUID

/** Usa una base real y exclusiva por caso: nunca toca los datos de producción. */
@RunWith(AndroidJUnit4::class)
class PersistenciaRoomTest {
    private val contexto = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun jornada_sobrevive_al_cierre_y_reapertura_de_sqlite() = runBlocking<Unit> {
        val nombre = "prueba_donna_${UUID.randomUUID()}.db"
        val contenido = """{"pedidos":[1001],"stock":{"Masa":99},"repartidores":["Carlos"]}"""
        try {
            conBase(nombre) { db ->
                val almacen = AlmacenSesionRoom(db.sesionDao())
                assertNull(almacen.cargar())
                assertTrue(almacen.guardar(null, 1, contenido))
            }
            conBase(nombre) { db ->
                val recuperado = requireNotNull(AlmacenSesionRoom(db.sesionDao()).cargar())
                assertEquals(1L, recuperado.revision)
                assertEquals(1, recuperado.versionFormato)
                assertEquals(contenido, recuperado.contenido)
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
    }

    @Test
    fun no_sobrescribe_una_revision_mas_reciente() = runBlocking<Unit> {
        conAlmacen { almacen ->
            assertTrue(almacen.guardar(null, 1, "inicial"))
            assertFalse(almacen.guardar(null, 1, "duplicado"))
            assertTrue(almacen.guardar(1L, 1, "actualizado"))
            assertFalse(almacen.guardar(1L, 1, "obsoleto"))
            val fila = requireNotNull(almacen.cargar())
            assertEquals(2L, fila.revision)
            assertEquals("actualizado", fila.contenido)
        }
    }

    @Test
    fun escritores_concurrentes_no_pierden_actualizaciones_silenciosamente() = runBlocking<Unit> {
        conAlmacen { almacen ->
            assertTrue(almacen.guardar(null, 1, "inicial"))
            val resultados = (1..8).map { numero ->
                async(Dispatchers.IO) { almacen.guardar(1L, 1, "escritor-$numero") }
            }.awaitAll()
            assertEquals(1, resultados.count { it })
            val fila = requireNotNull(almacen.cargar())
            assertEquals(2L, fila.revision)
            assertTrue(fila.contenido.startsWith("escritor-"))
        }
    }

    @Test
    fun entradas_invalidas_no_alteran_el_almacen() = runBlocking<Unit> {
        conAlmacen { almacen ->
            assertTrue(almacen.guardar(null, 1, "valido"))
            val antes = almacen.cargar()
            assertTrue(runCatching { almacen.guardar(1L, 0, "invalido") }
                .exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { almacen.guardar(1L, 1, " ") }
                .exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching { almacen.guardar(0L, 1, "invalido") }
                .exceptionOrNull() is IllegalArgumentException)
            assertEquals(antes, almacen.cargar())
        }
    }

    @Test
    fun operativa_guarda_y_recupera_automaticamente() = runBlocking<Unit> {
        val nombre = "prueba_operativa_${UUID.randomUUID()}.db"
        try {
            var id = 0
            var uuid: UUID? = null
            conBase(nombre) { db ->
                val operativa = JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(db.sesionDao())))
                val pedido = operativa.confirmar(solicitud).pedido
                id = pedido.id
                uuid = pedido.identificadorPersistente
                operativa.avanzar(id)
                assertEquals(EstadoPedido.LISTO, operativa.sesion.buscarPedido(id)?.estado)
            }
            conBase(nombre) { db ->
                val operativa = JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(db.sesionDao())))
                assertEquals(uuid, operativa.sesion.buscarPedido(id)?.identificadorPersistente)
                assertEquals(EstadoPedido.LISTO, operativa.sesion.buscarPedido(id)?.estado)
                assertEquals(id + 1, operativa.confirmar(solicitud).pedido.id)
            }
        } finally { contexto.deleteDatabase(nombre) }
    }

    @Test
    fun operativa_conflicto_no_publica_ni_descuenta_stock() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen)
            val operativa = JornadaOperativa.abrir(room)
            val inicial = operativa.sesion.estado.value
            val externa = JornadaOperativa.abrir(room)
            val confirmado = externa.confirmar(solicitud).pedido
            assertTrue(runCatching { operativa.confirmar(solicitud) }.isFailure)
            assertEquals(inicial, operativa.sesion.estado.value)
            assertEquals(confirmado.identificadorPersistente,
                room.cargar().sesion.buscarPedido(confirmado.id)?.identificadorPersistente)
        }
    }

    @Test
    fun operativa_serializa_confirmaciones_y_no_pierde_pedidos() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen)
            val operativa = JornadaOperativa.abrir(room)
            val resultados = (1..4).map {
                async { operativa.confirmar(solicitud).pedido.id }
            }.awaitAll()
            assertEquals(4, resultados.distinct().size)
            val guardada = room.cargar()
            assertEquals(4L, guardada.revision)
            assertEquals(operativa.sesion.estado.value, guardada.sesion.estado.value)
        }
    }

    @Test
    fun operativa_invalida_o_terminal_no_genera_revision() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen)
            val operativa = JornadaOperativa.abrir(room)
            assertTrue(runCatching { operativa.confirmar(solicitud.copy(nombre = "123")) }.isFailure)
            assertNull(almacen.cargar())
            val id = operativa.confirmar(solicitud).pedido.id
            repeat(3) { operativa.avanzar(id) }
            val antes = almacen.cargar()
            assertEquals(servicios.ResultadoAvance.TERMINAL, operativa.avanzar(id).resultado)
            assertEquals(antes, almacen.cargar())
            assertTrue(runCatching { operativa.sesion.confirmarPedido(solicitud) }.isFailure)
        }
    }

    private val solicitud = SolicitudPedido("Camila Torres", "Calle del Mar 123", "912345678",
        "camila@ejemplo.cl", mapOf(CatalogoPizzas.margarita to 2), "Sin corte", "Centro",
        LocalDate.of(2026, 12, 14))

    @Test
    fun pedido_real_conserva_datos_importes_uuid_y_secuencia() = runBlocking<Unit> {
        val nombre = "prueba_donna_${UUID.randomUUID()}.db"
        try {
            val sesion = SesionPizzeria()
            val pedido = sesion.confirmarPedido(solicitud).pedido
            sesion.avanzarEstado(pedido.id)
            conBase(nombre) { db ->
                assertEquals(1L, JornadaRoom(AlmacenSesionRoom(db.sesionDao())).guardar(sesion, null))
            }
            conBase(nombre) { db ->
                val room = JornadaRoom(AlmacenSesionRoom(db.sesionDao()))
                val recuperada = room.cargar()
                assertEquals(1L, recuperada.revision)
                assertEquals(sesion.estado.value, recuperada.sesion.estado.value)
                val p = requireNotNull(recuperada.sesion.pedidos.buscar(pedido.id))
                assertEquals(pedido.identificadorPersistente, p.identificadorPersistente)
                assertEquals(pedido.detalleImportes(), p.detalleImportes())
                assertEquals(pedido.promocion, p.promocion)
                assertEquals(pedido.cliente.direccion, p.cliente.direccion)
                assertEquals(pedido.cliente.telefono, p.cliente.telefono)
                assertEquals(pedido.notas, p.notas)
                assertEquals(pedido.id + 1, recuperada.sesion.confirmarPedido(solicitud).pedido.id)
                assertEquals(2L, room.guardar(recuperada.sesion, recuperada.revision))
            }
        } finally { contexto.deleteDatabase(nombre) }
    }

    @Test
    fun restaura_repartidor_historico_y_reserva_vigente_sin_conflicto() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val sesion = SesionPizzeria()
            val primero = sesion.confirmarPedido(solicitud).pedido
            repeat(3) { sesion.avanzarEstado(primero.id) }
            val segundo = sesion.confirmarPedido(solicitud).pedido
            repeat(2) { sesion.avanzarEstado(segundo.id) }
            val rechazado = sesion.confirmarPedido(solicitud.copy(
                cantidades = mapOf(CatalogoPizzas.margarita to 21))).pedido
            val room = JornadaRoom(almacen)
            room.guardar(sesion, null)
            val nueva = room.cargar().sesion
            assertEquals(sesion.estado.value, nueva.estado.value)
            assertEquals(EstadoPedido.RECHAZADO, nueva.pedidos.buscar(rechazado.id)?.estado)
            assertEquals(1, nueva.consultarResumen().totalClientes)
            assertEquals(nueva.pedidos.buscar(primero.id)?.repartidor,
                nueva.pedidos.buscar(segundo.id)?.repartidor)
            nueva.avanzarEstado(segundo.id)
            assertTrue(nueva.estado.value.repartidores.all { it.disponible })
        }
    }

    @Test
    fun formato_desconocido_o_contenido_invalido_no_reinicia_jornada() = runBlocking<Unit> {
        conAlmacen { almacen ->
            assertTrue(almacen.guardar(null, 99, "{}"))
            val room = JornadaRoom(almacen)
            assertTrue(runCatching { room.cargar() }.isFailure)
            assertEquals(99, almacen.cargar()?.versionFormato)
            assertTrue(almacen.guardar(1L, 1, "{}"))
            assertTrue(runCatching { room.cargar() }.isFailure)
            assertEquals(2L, almacen.cargar()?.revision)
        }
    }

    @Test
    fun conflicto_de_jornada_real_no_pisa_pedidos_confirmados() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen)
            val inicial = room.cargar()
            val atrasada = room.cargar()
            val pedido = inicial.sesion.confirmarPedido(solicitud).pedido
            room.guardar(inicial.sesion, inicial.revision)
            atrasada.sesion.confirmarPedido(solicitud.copy(nombre = "Otro Cliente"))
            assertTrue(runCatching { room.guardar(atrasada.sesion, atrasada.revision) }.isFailure)
            val final = room.cargar()
            assertEquals(1L, final.revision)
            assertEquals(pedido.identificadorPersistente,
                final.sesion.pedidos.buscar(pedido.id)?.identificadorPersistente)
        }
    }

    @Test
    fun migracion_catalogo_conserva_pedido_y_existencias_sin_reponer_pina() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val vieja = JornadaOperativa.abrir(JornadaRoom(almacen))
            val pedido = vieja.confirmar(solicitud.copy(cantidades = mapOf(CatalogoPizzas.hawaiana to 2))).pedido
            val antes = vieja.sesion.productos.consultarExistencias()
            val room = JornadaRoom(almacen, ampliarCatalogo = true)
            val nueva = room.cargar()
            assertEquals(2L, nueva.revision)
            assertEquals(23, nueva.sesion.productos.menu.size)
            val despues = nueva.sesion.productos.consultarExistencias()
            antes.forEach { (clave, valor) -> assertEquals(valor, despues.getValue(clave)) }
            assertEquals(nueva.sesion.productos.stockInicial.toLong(), despues.getValue("Donna base"))
            assertEquals(pedido.identificadorPersistente, nueva.sesion.buscarPedido(pedido.id)?.identificadorPersistente)
            assertEquals(pedido.calcularTotal(), nueva.sesion.buscarPedido(pedido.id)?.calcularTotal())
            val reabierta = room.cargar()
            assertEquals(2L, reabierta.revision)
            assertEquals(despues, reabierta.sesion.productos.consultarExistencias())
            val operativa = JornadaOperativa.abrir(room)
            val mixto = operativa.confirmar(solicitud.copy(cantidades = mapOf(
                CatalogoDonna.jugos[1] to 1, CatalogoDonna.donnas[0] to 1))).pedido
            assertEquals(0L, mixto.cantidadPizzas)
            val final = room.cargar()
            assertEquals(3L, final.revision)
            assertEquals(despues.getValue("Piña") - 1, final.sesion.productos.consultarExistencias().getValue("Piña"))
            assertEquals(mixto.identificadorPersistente, final.sesion.buscarPedido(mixto.id)?.identificadorPersistente)
        }
    }

    @Test
    fun catalogo_ampliado_en_instalacion_nueva() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen, ampliarCatalogo = true)
            val nueva = JornadaOperativa.abrir(room)
            assertEquals(23, nueva.sesion.productos.menu.size)
            assertNull(almacen.cargar())
            val pedido = nueva.confirmar(solicitud.copy(cantidades = mapOf(CatalogoDonna.cafes[0] to 1))).pedido
            assertEquals(1L, pedido.cantidadProductos)
            assertEquals(1L, room.cargar().revision)
            assertEquals(23, room.cargar().sesion.productos.menu.size)
        }
    }

    private suspend fun <T> conBase(nombre: String, bloque: suspend (DonnaBaseDatos) -> T): T {
        val db = DonnaBaseDatos.abrir(contexto, nombre)
        try {
            return bloque(db)
        } finally {
            db.close()
        }
    }

    private suspend fun conAlmacen(prueba: suspend (AlmacenSesionRoom) -> Unit) {
        val nombre = "prueba_donna_${UUID.randomUUID()}.db"
        try {
            conBase(nombre) { db ->
                prueba(AlmacenSesionRoom(db.sesionDao()))
            }
        } finally {
            contexto.deleteDatabase(nombre)
        }
    }

    @Test
    fun entrega_invalida_no_escribe_sqlite_ni_reserva_stock() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val operativa = JornadaOperativa.abrir(JornadaRoom(almacen))
            val antes = operativa.sesion.estado.value
            val filaAntes = almacen.cargar()
            listOf(solicitud.copy(zona = "Otra"), solicitud.copy(notas = "x".repeat(301)),
                solicitud.copy(notas = "Nota\u0000")).forEach { entrada ->
                assertTrue(runCatching { operativa.confirmar(entrada) }.exceptionOrNull() is IllegalArgumentException)
                assertEquals(antes, operativa.sesion.estado.value)
                assertEquals(filaAntes, almacen.cargar())
            }
            val pedido = operativa.confirmar(solicitud.copy(notas = "Sin cortar")).pedido
            assertEquals(1001, pedido.id)
            assertEquals(1L, requireNotNull(almacen.cargar()).revision)
        }
    }
    @Test
    fun confirmaciones_concurrentes_con_misma_clave_solo_escriben_una_vez() = runBlocking<Unit> {
        conAlmacen { almacen ->
            val room = JornadaRoom(almacen)
            val operativa = JornadaOperativa.abrir(room)
            val entrada = solicitud.copy(identificadorConfirmacion = UUID.randomUUID())
            val antes = operativa.sesion.estado.value.existencias
            val resultados = (1..4).map {
                async(Dispatchers.IO) { runCatching { operativa.confirmar(entrada) } }
            }.awaitAll()
            assertEquals(1, resultados.count { it.isSuccess })
            assertEquals(3, resultados.count { it.exceptionOrNull() is IllegalArgumentException })
            val guardada = room.cargar()
            assertEquals(1L, guardada.revision)
            assertEquals(1, guardada.sesion.consultarResumen().totalPedidos)
            assertEquals(antes.getValue("Masa") - 2L, guardada.sesion.estado.value.existencias.getValue("Masa"))
            assertEquals(entrada.identificadorConfirmacion, guardada.sesion.buscarPedido(1001)?.identificadorPersistente)
        }
    }

    @Test
    fun clave_repetida_tras_reabrir_sqlite_no_genera_revision_y_otra_compra_si() = runBlocking<Unit> {
        val nombre = "prueba_donna_${UUID.randomUUID()}.db"
        val entrada = solicitud.copy(identificadorConfirmacion = UUID.randomUUID())
        try {
            conBase(nombre) { db ->
                val operativa = JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(db.sesionDao())))
                assertEquals(1001, operativa.confirmar(entrada).pedido.id)
            }
            conBase(nombre) { db ->
                val almacen = AlmacenSesionRoom(db.sesionDao())
                val room = JornadaRoom(almacen)
                val operativa = JornadaOperativa.abrir(room)
                val antes = almacen.cargar()
                assertTrue(runCatching { operativa.confirmar(entrada) }.exceptionOrNull() is IllegalArgumentException)
                assertEquals(antes, almacen.cargar())
                val nuevo = operativa.confirmar(entrada.copy(identificadorConfirmacion = UUID.randomUUID())).pedido
                assertEquals(1002, nuevo.id)
                assertEquals(2L, room.cargar().revision)
            }
        } finally { contexto.deleteDatabase(nombre) }
    }

}
