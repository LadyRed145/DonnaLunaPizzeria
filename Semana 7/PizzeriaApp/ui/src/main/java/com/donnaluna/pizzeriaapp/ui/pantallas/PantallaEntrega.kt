package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import utils.Constantes
import com.donnaluna.pizzeriaapp.ui.componentes.FilaEtiquetaValor
import com.donnaluna.pizzeriaapp.ui.componentes.MensajeDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TituloBloque
import com.donnaluna.pizzeriaapp.ui.viewmodel.RegistroViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.ConsultaViewModel

/** Recoge los datos finales; la confirmación y sus reglas se delegan al ViewModel. */
@Composable
internal fun PantallaEntrega(vm: RegistroViewModel, consulta: ConsultaViewModel, navegarA: (Int) -> Unit, confirmarPedido: () -> Unit) {
    // Solo mientras se muestra Entrega; la confirmación vuelve a leer la fecha real.
    LaunchedEffect(vm) {
        while (true) {
            vm.actualizarPromocion()
            delay(30_000L)
        }
    }
    TituloBloque(
        etiqueta = "PASO 3 DE 3",
        titulo = "Entrega y confirmación",
        descripcion = "Ajusta los últimos detalles antes de enviar tu pedido."
    )
    TarjetaDonna(destacada = true) {
        Text("Zona de entrega", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf("Centro", "Norte", "Costa").forEach { opcion ->
                FilterChip(selected = vm.zona == opcion, onClick = { vm.seleccionarZona(opcion) }, label = { Text(opcion) })
            }
        }
        OutlinedTextField(vm.notas, vm::editarNotas, label = { Text("Notas para el pedido (opcional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        HorizontalDivider()
        Text("Promociones semanales", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val porcentaje = vm.porcentajePromocion
        Text("Fecha de hoy (Chile): ${vm.fechaPromocion}", style = MaterialTheme.typography.bodySmall)
        FilaEtiquetaValor("Lunes a miércoles · ${Constantes.PORCENTAJE_PROMOCION_SEMANA}%", if (porcentaje == Constantes.PORCENTAJE_PROMOCION_SEMANA) "Activa hoy" else "No activa")
        FilaEtiquetaValor("Viernes a domingo · ${Constantes.PORCENTAJE_PROMOCION_FIN_SEMANA}%", if (porcentaje == Constantes.PORCENTAJE_PROMOCION_FIN_SEMANA) "Activa hoy" else "No activa")
        Text(
            if (porcentaje == null) "Hoy no hay promoción semanal. El descuento por volumen sigue disponible."
            else "¡$porcentaje% de descuento hoy! Se aplica automáticamente a las pizzas elegibles.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (porcentaje == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text("Pizzas elegibles: ${vm.pizzasPromocion}. Se combina con el descuento por volumen cuando corresponde.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    TarjetaDonna {
        Text("Resumen antes de confirmar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        FilaEtiquetaValor("Cliente", vm.nombre.ifBlank { "Sin completar" })
        FilaEtiquetaValor("Destino", vm.zona)
        FilaEtiquetaValor("Pizzas", consulta.totalPizzas().toString())
        consulta.cantidades.forEach { (producto, cantidad) ->
            if (cantidad > 0) FilaEtiquetaValor("• ${producto.nombre}", "x$cantidad")
        }
    }
    Button(onClick = confirmarPedido, modifier = Modifier.fillMaxWidth()) {
        Text("Confirmar pedido")
    }
    MensajeDonna(vm.aviso)
    OutlinedButton(onClick = { navegarA(1) }, modifier = Modifier.fillMaxWidth()) {
        Text("Volver al menú de pizzas")
    }
}
