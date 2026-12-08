package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import utils.Constantes
import com.donnaluna.pizzeriaapp.ui.animaciones.EntradaTarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.FilaEtiquetaValor
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaPizza
import com.donnaluna.pizzeriaapp.ui.componentes.TituloBloque
import com.donnaluna.pizzeriaapp.ui.viewmodel.ConsultaViewModel

/** Catálogo perezoso con claves estables y límites compartidos con el dominio. */
internal fun LazyListScope.PantallaPizzas(vm: ConsultaViewModel, navegarA: (Int) -> Unit) {
    item(key = "titulo_catalogo") {
        TituloBloque(
            etiqueta = "PASO 2 DE 3",
            titulo = "Elige tus pizzas",
            descripcion = "Elige entre nuestras cinco especialidades."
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
    itemsIndexed(vm.menu, key = { _, pizza -> "pizza_${pizza.nombre}" }) { indice, pizza ->
        val cantidad by remember(vm, pizza) {
            derivedStateOf(structuralEqualityPolicy()) { vm.cantidadDe(pizza) }
        }
        val puedeSumar by remember(vm) {
            derivedStateOf(structuralEqualityPolicy()) { vm.puedeAgregar() }
        }
        EntradaTarjetaDonna(indice) {
            TarjetaPizza(pizza = pizza, cantidad = cantidad,
                onMenos = { vm.quitar(pizza) },
                onMas = { vm.agregar(pizza) },
                puedeSumar = puedeSumar
            )
        }
    }
    item(key = "resumen_catalogo") {
        val total = vm.totalPizzas()
        TarjetaDonna(destacada = true) {
            FilaEtiquetaValor("Pizzas seleccionadas", "${total} / ${Constantes.CANTIDAD_MAXIMA}", animar = true)
            if (vm.errorSeleccionVisible) {
                Text(Constantes.MENSAJE_CANTIDAD_TOTAL, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
