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
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.donnaluna.pizzeriaapp.ui.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import modelo.CategoriaProducto
import modelo.Producto

/** Las imágenes drawable-nodpi son fijas y no dependen del tema. */
private object CacheFotosDonna {
    private val imagenes = object : LruCache<Int, ImageBitmap>(20 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: ImageBitmap): Int = value.width * value.height * 4
    }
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

/** Precarga por prioridad, después del primer dibujo y sin decodificar en el hilo principal. */
@Composable
internal fun PrecargarFotosDonna(productos: List<Producto>) {
    val recursos = LocalResources.current
    val ids = remember(productos) { productos.map(::imagenProductoDonna).distinct() }
    LaunchedEffect(recursos, ids) {
        repeat(2) { withFrameNanos { } }
        ids.forEach { id -> CacheFotosDonna.cargar(recursos, id) }
    }
}

/** Conserva la precarga de pizzas para el flujo de pedido. */
@Composable
internal fun PrecargarFotosPizzaDonna(menu: List<Producto>) {
    val pizzas = remember(menu) { menu.filter { it.categoria == CategoriaProducto.PIZZA } }
    PrecargarFotosDonna(pizzas)
}

private data class FotoDonna(val bitmap: ImageBitmap?, val terminada: Boolean)

@Composable
internal fun FotoPizzaDonna(id: Int, descripcion: String, modifier: Modifier = Modifier,
    escala: ContentScale = ContentScale.Crop) {
    val recursos = LocalResources.current
    val inicial = CacheFotosDonna.obtener(id)
    val foto by produceState(FotoDonna(inicial, inicial != null), id, recursos) {
        value = FotoDonna(inicial, inicial != null)
        val bitmap = CacheFotosDonna.cargar(recursos, id)
        value = FotoDonna(bitmap, true)
    }
    val bitmap = foto.bitmap
    when {
        bitmap != null -> Image(
            bitmap = bitmap,
            contentDescription = descripcion,
            contentScale = escala,
            modifier = modifier
        )
        foto.terminada -> Image(
            painter = painterResource(id),
            contentDescription = descripcion,
            contentScale = escala,
            modifier = modifier
        )
        else -> Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant)
            .semantics { contentDescription = descripcion })
    }
}

/** Cada especialidad tiene su propia imagen local; las pizzas mantienen sus fotos originales. */
internal fun imagenProductoDonna(producto: Producto): Int = when (producto.nombre) {
    "Espresso" -> R.drawable.donna_espresso
    "Cappuccino" -> R.drawable.donna_cappuccino
    "Coca-Cola" -> R.drawable.donna_cola
    "Coca-Cola Zero" -> R.drawable.donna_cola_zero
    "Fanta" -> R.drawable.donna_fanta
    "Sprite" -> R.drawable.donna_sprite
    "Batido de frutilla" -> R.drawable.donna_batido_frutilla
    "Batido de chocolate" -> R.drawable.donna_batido_chocolate
    "Batido de vainilla" -> R.drawable.donna_batido_vainilla
    "Batido de plátano" -> R.drawable.donna_batido_platano
    "Jugo de naranja" -> R.drawable.donna_jugo_naranja
    "Jugo de piña" -> R.drawable.donna_jugo_pina
    "Jugo de mango" -> R.drawable.donna_jugo_mango
    "Jugo de frutilla" -> R.drawable.donna_jugo_frutilla
    "Donna de chocolate" -> R.drawable.donna_donna_chocolate
    "Donna de vainilla glaseada" -> R.drawable.donna_donna_vainilla
    "Donna de frambuesa" -> R.drawable.donna_donna_frambuesa
    "Donna de manjar" -> R.drawable.donna_donna_manjar
    else -> imagenPizza(producto.nombre)
}
