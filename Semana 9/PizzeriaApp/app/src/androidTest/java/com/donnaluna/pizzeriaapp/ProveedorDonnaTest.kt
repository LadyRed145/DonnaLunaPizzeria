package com.donnaluna.pizzeriaapp

import android.content.ContentValues
import android.content.pm.PermissionInfo
import android.database.ContentObserver
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import modelo.EstadoPedido
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import persistencia.AlmacenSesionRoom
import persistencia.DonnaBaseDatos
import persistencia.JornadaOperativa
import persistencia.JornadaRoom
import servicios.CatalogoPizzas
import servicios.SolicitudPedido
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Comprueba permisos, proyecciones admitidas y rechazo de mutaciones externas. */
@RunWith(AndroidJUnit4::class)
class ProveedorDonnaTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as DonnaLunaApplication
    private val resolver get() = app.contentResolver

    private fun conJornada(bloque: (JornadaOperativa) -> Unit) {
        val nombre = "prueba_provider_${UUID.randomUUID()}.db"
        val base = DonnaBaseDatos.abrir(app, nombre)
        val anterior = app.operativaPrueba
        try {
            val jornada = runBlocking { JornadaOperativa.abrir(JornadaRoom(AlmacenSesionRoom(base.sesionDao())),
                alGuardar = { ContratoPedidos.notificar(app) }) }
            app.operativaPrueba = jornada
            bloque(jornada)
        } finally {
            app.operativaPrueba = anterior
            base.close()
            app.deleteDatabase(nombre)
        }
    }

    @Test fun consulta_refleja_commit_y_no_expone_cliente() = conJornada { jornada ->
        val aviso = CountDownLatch(1)
        val observador = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { aviso.countDown() }
        }
        resolver.registerContentObserver(ContratoPedidos.URI, true, observador)
        try {
            val id = runBlocking { jornada.confirmar(SolicitudPedido("Cliente Privado", "Calle Test 123", "", "",
                mapOf(CatalogoPizzas.margarita to 1), "", "Centro")).pedido.id }
            assertTrue(aviso.await(5, TimeUnit.SECONDS))
            resolver.query(ContratoPedidos.URI, null, null, null, null)!!.use {
                assertArrayEquals(arrayOf("_id", "estado"), it.columnNames)
                assertEquals(1, it.count)
                assertTrue(it.moveToFirst())
                assertEquals(id, it.getInt(0))
                assertEquals(EstadoPedido.EN_PREPARACION.name, it.getString(1))
            }
            runBlocking { jornada.avanzar(id) }
            resolver.query(ContratoPedidos.pedido(id), arrayOf("estado"), null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals(EstadoPedido.LISTO.name, it.getString(0))
            }
            resolver.query(ContratoPedidos.pedido(id + 999), null, null, null, null)!!.use { assertEquals(0, it.count) }
        } finally { resolver.unregisterContentObserver(observador) }
    }

    @Test fun rechaza_sql_columnas_privadas_y_escrituras() = conJornada { _ ->
        val uri = ContratoPedidos.URI
        assertThrows(IllegalArgumentException::class.java) { resolver.query(uri, arrayOf("cliente"), null, null, null)?.close() }
        assertThrows(IllegalArgumentException::class.java) { resolver.query(uri, null, "1=1", null, null)?.close() }
        assertThrows(IllegalArgumentException::class.java) { resolver.query(Uri.withAppendedPath(uri, "secreto"), null, null, null, null)?.close() }
        assertThrows(UnsupportedOperationException::class.java) { resolver.insert(uri, ContentValues()) }
        assertThrows(UnsupportedOperationException::class.java) { resolver.update(uri, ContentValues(), null, null) }
        assertThrows(UnsupportedOperationException::class.java) { resolver.delete(uri, null, null) }
    }

    @Suppress("DEPRECATION")
    @Test fun contrato_manifest_exige_firma_y_sin_concesiones() {
        val info = requireNotNull(app.packageManager.resolveContentProvider(ContratoPedidos.AUTORIDAD, 0))
        assertTrue(info.exported)
        assertFalse(info.grantUriPermissions)
        assertEquals(ContratoPedidos.PERMISO, info.readPermission)
        assertEquals(ContratoPedidos.PERMISO, info.writePermission)
        val permiso = app.packageManager.getPermissionInfo(ContratoPedidos.PERMISO, 0)
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE, permiso.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE)
        assertTrue(resolver.getType(ContratoPedidos.URI)!!.startsWith("vnd.android.cursor.dir/"))
        assertTrue(resolver.getType(ContratoPedidos.pedido(1))!!.startsWith("vnd.android.cursor.item/"))
    }
}
