package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.donnaluna.pizzeriaapp.ui.animaciones.EntradaTarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.FilaEtiquetaValor
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaPizza
import com.donnaluna.pizzeriaapp.ui.componentes.TituloBloque
import com.donnaluna.pizzeriaapp.ui.componentes.emojiCategoriaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.nombreCategoriaDonna
import com.donnaluna.pizzeriaapp.ui.viewmodel.ConsultaViewModel
import utils.Constantes

/** Catálogo perezoso con claves estables y límites compartidos con el dominio. */
internal fun LazyListScope.PantallaPizzas(vm: ConsultaViewModel, navegarA: (Int) -> Unit) {
    item(key = "titulo_catalogo") {
        TituloBloque(
            etiqueta = "PASO 2 DE 3",
            titulo = "Menú Donna Luna",
            descripcion = "Pizzas, bebidas y nuestras deliciosas Donnas."
        )
    }
    item(key = "cabecera_catalogo") {
        TarjetaDonna(destacada = true) {
            Text(
                "✦ Especialidades de Donna Luna",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                "Precios con IVA incluido. Más de ${Constantes.UMBRAL_DESCUENTO_VOLUMEN} pizzas = ${Constantes.PORCENTAJE_DESCUENTO_VOLUMEN} % de descuento.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    val categorias = vm.menu.map { it.categoria }.distinct()
    val visible = vm.categoriaVisible
    item(key = "categorias_catalogo") {
        TarjetaDonna {
            Text("Especialidades", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            categorias.chunked(2).forEach { fila ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { categoria ->
                        FilterChip(selected = visible == categoria, onClick = { vm.mostrarCategoria(categoria) },
                            modifier = Modifier.weight(1f).testTag("categoria-${categoria.name}"),
                            label = { Text("${emojiCategoriaDonna(categoria)} ${nombreCategoriaDonna(categoria)}") })
                    }
                    if (fila.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            FilaEtiquetaValor("Productos seleccionados", "${vm.totalProductos()} / ${Constantes.CANTIDAD_MAXIMA}", animar = true)
            FilaEtiquetaValor("Pizzas seleccionadas", vm.totalPizzas().toString())
        }
    }
    itemsIndexed(vm.menu.filter { it.categoria == visible }, key = { _, producto -> "${producto.categoria.name}_${producto.nombre}" }) { indice, pizza ->
        val cantidad by remember(vm, pizza) {
            derivedStateOf(structuralEqualityPolicy()) { vm.cantidadDe(pizza) }
        }
        val puedeSumar by remember(vm, pizza) {
            derivedStateOf(structuralEqualityPolicy()) { vm.puedeAgregar(pizza) }
        }
        EntradaTarjetaDonna(indice) {
            TarjetaPizza(pizza = pizza, cantidad = cantidad,
                onMenos = { vm.quitar(pizza) },
                onMas = { vm.agregar(pizza) },
                puedeSumar = puedeSumar,
                faltantes = vm.faltantesAlAgregar(pizza).keys.toList()
            )
        }
    }
    item(key = "resumen_catalogo") {
        val total = vm.totalProductos()
        TarjetaDonna(destacada = true) {
            FilaEtiquetaValor("Total de unidades", "${total} / ${Constantes.CANTIDAD_MAXIMA}", animar = true)
            if (vm.errorSeleccionVisible || vm.faltantesSeleccion.isNotEmpty()) {
                Text(vm.errorSeleccion, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                if (vm.descuentoVolumenDisponible) "Descuento por volumen aplicado al confirmar."
                else "Suma más de ${Constantes.UMBRAL_DESCUENTO_VOLUMEN} pizzas para activar el descuento.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
    item(key = "continuar_catalogo") {
        Button(onClick = { navegarA(2) }, modifier = Modifier.fillMaxWidth()) {
            Text("Continuar a entrega y confirmación")
        }
    }
    item(key = "volver_cliente") {
        OutlinedButton(onClick = { navegarA(0) }, modifier = Modifier.fillMaxWidth()) {
            Text("Volver a datos del cliente")
        }
    }
}
