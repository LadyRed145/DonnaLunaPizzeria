package com.donnaluna.pizzeriaapp.ui.componentes

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import modelo.Producto

/** Las cinco fotografías drawable-nodpi son fijas y no dependen del tema. */
private object CacheFotosDonna {
    private val imagenes = LruCache<Int, ImageBitmap>(5)
    private val carga = Mutex()

    fun obtener(id: Int): ImageBitmap? = imagenes.get(id)

    suspend fun cargar(recursos: Resources, id: Int): ImageBitmap? {
        // La caché es segura entre hilos: un acierto no necesita cambiar de dispatcher.
        imagenes.get(id)?.let { return it }
        return withContext(Dispatchers.IO) {
            carga.withLock {
                imagenes.get(id) ?: BitmapFactory.decodeResource(
                    recursos, id, BitmapFactory.Options().apply { inScaled = false }
                )?.asImageBitmap()?.also { imagenes.put(id, it) }
            }
        }
    }
}

/** Precarga después de la entrada inicial, sin bloquear el hilo de interfaz. */
@Composable
internal fun PrecargarFotosPizzaDonna(menu: List<Producto>) {
    val recursos = LocalResources.current
    LaunchedEffect(recursos, menu) {
        // Permite dibujar la entrada antes de precargar; sin una espera fija de 1,2 s.
        repeat(2) { withFrameNanos { } }
        menu.forEach { CacheFotosDonna.cargar(recursos, imagenPizza(it.nombre)) }
    }
}

/** Estado de carga de una fotografía: imagen disponible y finalización. */
private data class FotoDonna(val bitmap: ImageBitmap?, val terminada: Boolean)

@Composable
internal fun FotoPizzaDonna(id: Int, descripcion: String, modifier: Modifier = Modifier) {
    val recursos = LocalResources.current
    val inicial = CacheFotosDonna.obtener(id)
    val foto by produceState(FotoDonna(inicial, inicial != null), id, recursos) {
        val bitmap = CacheFotosDonna.cargar(recursos, id)
        value = FotoDonna(bitmap, true)
    }
    val bitmap = foto.bitmap
    when {
        bitmap != null -> Image(
            bitmap = bitmap,
            contentDescription = descripcion,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        foto.terminada -> Image(
            painter = painterResource(id),
            contentDescription = descripcion,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        else -> Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = descripcion })
    }
}
