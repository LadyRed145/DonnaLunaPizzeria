package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.donnaluna.pizzeriaapp.ui.componentes.FotoPizzaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.PrecargarFotosDonna
import com.donnaluna.pizzeriaapp.ui.componentes.imagenProductoDonna
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import modelo.CategoriaProducto
import modelo.Producto
import servicios.CatalogoDonna

/** Contenido y paleta de cada diapositiva; el producto procede del catálogo compartido. */
private data class EspecialidadInicio(
    val producto: Producto, val titulo: String, val mensaje: String,
    val claro: Color, val oscuro: Color, val acento: Color
)

private val especialidadesInicio = listOf(
    EspecialidadInicio(CatalogoDonna.menu.first { it.nombre == "Margarita" }, "🍕 Pizza Margarita", "Pizzas artesanales bajo la luz de la luna.", Color(0xFF9956A2), Color(0xFF713C76), Color(0xFFF7D980)),
    EspecialidadInicio(CatalogoDonna.cafes.last(), "☕ Cappuccino", "Un café cálido para acompañar tus momentos.", Color(0xFF9A6954), Color(0xFF684136), Color(0xFFEAC0A0)),
    EspecialidadInicio(CatalogoDonna.gaseosas.last(), "🥤 Sprite", "Un toque burbujeante y refrescante.", Color(0xFF397A65), Color(0xFF235348), Color(0xFFB4E6A3)),
    EspecialidadInicio(CatalogoDonna.batidos.first(), "🍨 Batido de frutilla", "Dulzura cremosa con un toque lunar.", Color(0xFFA04F83), Color(0xFF753954), Color(0xFFF8BCD9)),
    EspecialidadInicio(CatalogoDonna.jugos.first(), "🧃 Jugo de naranja", "Un amanecer de sabor frutal.", Color(0xFFA75B37), Color(0xFF79432D), Color(0xFFFFD18D)),
    EspecialidadInicio(CatalogoDonna.donnas.last(), "🍩 Donna de manjar", "El final más dulce de Donna Luna.", Color(0xFF996348), Color(0xFF6E3D50), Color(0xFFF3C98E))
)

// Una única lista de prioridad, derivada del carrusel real, sin duplicar nombres.
private val productosInicio = especialidadesInicio.map { it.producto }
private const val ESPERA_INICIAL_MS = 3500L
private const val ESPERA_SIGUIENTE_MS = 4500L
private const val DESPLAZAMIENTO_MS = 320

/** Portada de altura completa. Carrusel deslizable y reproducción automática con pausa accesible. */
@Composable
internal fun PantallaInicioDonna(navegarA: (Int) -> Unit) {
    val pager = rememberPagerState(pageCount = { especialidadesInicio.size })
    val scope = rememberCoroutineScope()
    var automatico by rememberSaveable { mutableStateOf(true) }
    var primerAvance by rememberSaveable { mutableStateOf(true) }
    PrecargarFotosDonna(productosInicio)
    // El plazo vuelve a empezar al asentarse una página, también después de un gesto manual.
    LaunchedEffect(automatico, pager, pager.settledPage) {
        while (automatico) {
            delay(if (primerAvance) ESPERA_INICIAL_MS else ESPERA_SIGUIENTE_MS)
            if (!pager.isScrollInProgress) {
                primerAvance = false
                pager.animateScrollToPage(
                    (pager.settledPage + 1) % especialidadesInicio.size,
                    animationSpec = tween(DESPLAZAMIENTO_MS, easing = FastOutSlowInEasing)
                )
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 12.dp)) {
        val alto = maxHeight
        val ancho = maxWidth
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().testTag("inicio-carrusel"),
            verticalAlignment = Alignment.Top) { indice ->
            val especialidad = especialidadesInicio[indice]
            PortadaEspecialidadDonna(especialidad, indice, alto, ancho, automatico,
                activa = indice == pager.settledPage,
                onAutomatico = { automatico = !automatico },
                onAnterior = {
                    primerAvance = false
                    scope.launch {
                        pager.animateScrollToPage((indice - 1 + especialidadesInicio.size) % especialidadesInicio.size,
                            animationSpec = tween(DESPLAZAMIENTO_MS, easing = FastOutSlowInEasing))
                    }
                },
                onSiguiente = {
                    primerAvance = false
                    scope.launch {
                        pager.animateScrollToPage((indice + 1) % especialidadesInicio.size,
                            animationSpec = tween(DESPLAZAMIENTO_MS, easing = FastOutSlowInEasing))
                    }
                },
                onComenzar = { navegarA(0) })
        }
    }
}

@Composable
private fun PortadaEspecialidadDonna(
    especialidad: EspecialidadInicio, indice: Int, alto: androidx.compose.ui.unit.Dp,
    ancho: androidx.compose.ui.unit.Dp, automatico: Boolean, activa: Boolean, onAutomatico: () -> Unit,
    onAnterior: () -> Unit, onSiguiente: () -> Unit, onComenzar: () -> Unit
) {
    val oscuro = isSystemInDarkTheme()
    val forma = RoundedCornerShape(28.dp)
    val oro = Color(0xFFFFE4B5)
    val acento = especialidad.acento
    val producto = especialidad.producto
    val medida = minOf(ancho * .78f, (alto * .46f).coerceAtLeast(180.dp), 360.dp)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = alto)
            .shadow(6.dp, forma).clip(forma)
            .background(Brush.linearGradient(if (oscuro)
                listOf(Color(0xFF241630), especialidad.oscuro, Color(0xFF352136))
                else listOf(Color(0xFF6D4593), especialidad.claro, Color(0xFF67415D))))
            .border(BorderStroke(1.dp, Brush.linearGradient(listOf(oro, Color(0xFFD7B2F4), acento, oro))), forma)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("✦  DONNA LUNA · ENCHANTED EDITION  ✦", color = oro,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Una luna. Mil sabores.", color = Color.White,
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(especialidad.mensaje, color = Color(0xFFFFF5EB),
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        Box(Modifier.fillMaxWidth().heightIn(min = medida + 30.dp).padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(medida + 24.dp)) {
                drawCircle(Brush.radialGradient(listOf(acento.copy(alpha = .55f), acento.copy(alpha = .12f), Color.Transparent), center, size.minDimension / 2f), radius = size.minDimension / 2f)
                drawOval(acento.copy(alpha = .75f), topLeft = Offset(size.width*.04f,size.height*.28f),
                    size = Size(size.width*.92f,size.height*.44f), style = Stroke(1.dp.toPx()))
                drawOval(acento.copy(alpha = .25f), topLeft = Offset(size.width*.11f,size.height*.15f),
                    size = Size(size.width*.78f,size.height*.70f), style = Stroke(.8.dp.toPx()))
            }
            val flotacion = rememberInfiniteTransition(label = "FlotacionEspecialidad")
            val fase = flotacion.animateFloat(initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "MovimientoEspecialidad")
            val flotante = Modifier.size(medida).graphicsLayer {
                translationY = -8.dp.toPx() * fase.value
                rotationZ = -3f + 6f * fase.value
            }.testTag("inicio-producto-${producto.nombre}")
            val pizza = producto.categoria == CategoriaProducto.PIZZA
            FotoPizzaDonna(imagenProductoDonna(producto),
                if (pizza) "Pizza Margarita de Donna Luna" else "Imagen de ${producto.nombre}",
                if (pizza) flotante.shadow(12.dp, CircleShape).clip(CircleShape).border(2.dp, oro, CircleShape) else flotante,
                escala = if (pizza) ContentScale.Crop else ContentScale.Fit)
            Text("☾", color = oro, style = MaterialTheme.typography.displayMedium, modifier = Modifier.align(Alignment.TopEnd))
            Text("✦", color = acento, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.CenterStart))
            Text("✧", color = oro, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.BottomEnd))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(especialidad.titulo, color = Color.White, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = if (activa) Modifier.testTag("inicio-pagina-$indice") else Modifier)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics { contentDescription = "Especialidad ${indice + 1} de ${especialidadesInicio.size}" }) {
                repeat(especialidadesInicio.size) { punto ->
                    Box(Modifier.size(if (punto == indice) 11.dp else 7.dp).clip(CircleShape)
                        .background(if (punto == indice) oro else Color.White.copy(alpha = .42f)))
                }
            }
            // Solo la página asentada posee controles interactivos. Las demás conservan su espacio.
            if (activa) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onAnterior, modifier = Modifier.testTag("inicio-anterior").semantics { contentDescription = "Especialidad anterior" }) { Text("‹", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
                    TextButton(onClick = onAutomatico, modifier = Modifier.testTag("inicio-auto")) { Text(if (automatico) "Pausar" else "Reproducir", color = Color.White) }
                    TextButton(onClick = onSiguiente, modifier = Modifier.testTag("inicio-siguiente").semantics { contentDescription = "Especialidad siguiente" }) { Text("›", color = Color.White, style = MaterialTheme.typography.headlineSmall) }
                }
                Button(onClick = onComenzar, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("inicio-nuevo-pedido")) {
                    Text("🍕 Comenzar pedido")
                }
            } else {
                Spacer(Modifier.height(48.dp))
                Spacer(Modifier.height(48.dp))
            }
        }
    }
}
