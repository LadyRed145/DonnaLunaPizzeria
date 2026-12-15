package com.donnaluna.pizzeriaapp

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/** Contrato de interoperabilidad: no incluye datos personales ni expone SQL. */
object ContratoPedidos {
    const val AUTORIDAD = "com.donnaluna.pizzeriaapp.pedidos"
    const val PERMISO = "com.donnaluna.pizzeriaapp.permission.LEER_PEDIDOS"
    val URI: Uri = Uri.parse("content://$AUTORIDAD/pedidos")
    const val ID = "_id"
    const val ESTADO = "estado"
    val columnas: List<String> get() = listOf(ID, ESTADO)
    fun pedido(id: Int): Uri = ContentUris.withAppendedId(URI, id.toLong())

    internal fun notificar(context: Context) {
        try { context.contentResolver.notifyChange(URI, null, 0) }
        catch (e: RuntimeException) { Log.w("DonnaProvider", "No se pudo avisar el cambio", e) }
    }
}

/** Acceso de lectura por permiso de firma; solo proyecciones explícitamente permitidas. */
class PedidosProvider : ContentProvider() {
    private val matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
        addURI(ContratoPedidos.AUTORIDAD, "pedidos", 1)
        addURI(ContratoPedidos.AUTORIDAD, "pedidos/#", 2)
    }
    override fun onCreate(): Boolean = true

    private fun ruta(uri: Uri): Int {
        require(uri.scheme == "content" && uri.authority == ContratoPedidos.AUTORIDAD &&
            uri.query == null && uri.fragment == null) { "URI no admitida" }
        return matcher.match(uri).also { require(it == 1 || it == 2) { "URI no admitida" } }
    }

    override fun getType(uri: Uri): String = when (ruta(uri)) {
        1 -> "vnd.android.cursor.dir/vnd.donnaluna.pedido"
        else -> "vnd.android.cursor.item/vnd.donnaluna.pedido"
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val tipo = ruta(uri)
        require(selection == null && selectionArgs.isNullOrEmpty() && sortOrder == null) {
            "Usa la URI de un pedido; no se admite SQL externo"
        }
        val columnas = projection?.toList() ?: ContratoPedidos.columnas
        require(columnas.isNotEmpty() && columnas.distinct().size == columnas.size &&
            columnas.all { it in ContratoPedidos.columnas }) { "Proyección no permitida" }
        val id = if (tipo == 2) uri.lastPathSegment?.toIntOrNull()?.also { require(it > 0) }
            ?: throw IllegalArgumentException("Identificador inválido") else null
        // ContentResolver es síncrono; el consumidor local debe consultar fuera del hilo UI.
        check(Looper.myLooper() != Looper.getMainLooper()) { "Consultar en un hilo secundario" }
        val app = requireNotNull(context).applicationContext as DonnaLunaApplication
        val pedidos = runBlocking(Dispatchers.IO) { app.obtenerJornada().sesion.estado.value.pedidos }
        val cursor = MatrixCursor(columnas.toTypedArray())
        pedidos.asSequence().filter { id == null || it.id == id }.sortedBy { it.id }.forEach { pedido ->
            cursor.addRow(columnas.map { if (it == ContratoPedidos.ID) pedido.id else pedido.estado.name })
        }
        cursor.setNotificationUri(app.contentResolver, ContratoPedidos.URI)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Proveedor de solo lectura")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Proveedor de solo lectura")
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Proveedor de solo lectura")
    override fun call(method: String, arg: String?, extras: android.os.Bundle?): android.os.Bundle? =
        throw UnsupportedOperationException("Método no admitido")
}
