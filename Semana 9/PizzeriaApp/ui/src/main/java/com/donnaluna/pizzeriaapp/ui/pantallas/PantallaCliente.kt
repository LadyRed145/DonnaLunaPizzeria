package com.donnaluna.pizzeriaapp.ui.pantallas

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.donnaluna.pizzeriaapp.ui.componentes.MensajeDonna
import com.donnaluna.pizzeriaapp.ui.componentes.ResumenActividad
import com.donnaluna.pizzeriaapp.ui.componentes.TarjetaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.TituloBloque
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio
import com.donnaluna.pizzeriaapp.ui.viewmodel.MainViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.RegistroViewModel

/**
 * Campo controlado: su valor vive en el ViewModel (única fuente de verdad).
 * rememberSaveable solo conserva si el usuario ya lo editó; NO duplica el valor.
 */
@Composable
private fun CampoCliente(
    etiqueta: String,
    valor: String,
    alCambiar: (String) -> Unit,
    error: String?,
    mostrarErrores: Boolean,
    foco: FocusRequester,
    errorActual: () -> String?,
    alAvanzar: () -> Unit,
    accionIme: ImeAction = ImeAction.Next,
    teclado: KeyboardType = KeyboardType.Text
) {
    var editado by rememberSaveable { mutableStateOf(false) }
    var tuvoFoco by remember { mutableStateOf(false) }
    val errorVisible = (editado || mostrarErrores) && error != null
    val intentarAvanzar: () -> Unit = {
        editado = true
        // Consultar el ViewModel al pulsar, no una validación de una composición anterior.
        if (errorActual() == null) alAvanzar()
    }
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevoValor ->
            editado = true
            alCambiar(nuevoValor)
        },
        label = { Text(etiqueta) },
        keyboardOptions = KeyboardOptions(keyboardType = teclado, imeAction = accionIme),
        keyboardActions = KeyboardActions(
            onNext = { intentarAvanzar() },
            onDone = { intentarAvanzar() }
        ),
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(foco)
            .onFocusChanged { estado ->
                if (estado.isFocused) tuvoFoco = true
                else if (tuvoFoco) editado = true
            }
            .onPreviewKeyEvent { evento ->
                if (evento.key == Key.Enter || evento.key == Key.NumPadEnter) {
                    // Consumir ambos eventos, actuar solo al soltar para evitar doble avance.
                    if (evento.type == KeyEventType.KeyUp) intentarAvanzar()
                    true
                } else false
            },
        isError = errorVisible,
        supportingText = if (errorVisible) {
            { Text(error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else null
    )
}

/** Paso 1: los cuatro campos se validan al editar y el avance se valida nuevamente en VM. */
@Composable
internal fun PantallaCliente(vm: RegistroViewModel, main: MainViewModel, resumen: ResumenInicio, navegarA: (Int) -> Unit) {
    val errores = vm.erroresCliente
    val focoNombre = remember { FocusRequester() }
    val focoDireccion = remember { FocusRequester() }
    val focoTelefono = remember { FocusRequester() }
    val focoCorreo = remember { FocusRequester() }
    ResumenActividad(
        resumen = resumen,
        estado = main.estadoResumen,
        idCarga = main.idCargaResumen,
        confirmacionPendiente = main.confirmacionResumenPendiente,
        activa = main.pagina == 0,
        alActualizar = main::actualizarResumen,
        alPresentar = main::marcarResumenPresentado,
        camposRevisados = vm.camposClienteRevisados(errores)
    )
    TituloBloque(
        etiqueta = "PASO 1 DE 3",
        titulo = "Datos del cliente",
        descripcion = "Cuéntanos dónde llevar tu pedido."
    )
    TarjetaDonna(destacada = true) {
        Text(
            "Datos principales",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text("Teléfono y correo son opcionales. Puedes omitirlos con el teclado o Continuar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        CampoCliente(
            etiqueta = "Nombre *", valor = vm.nombre, alCambiar = vm::editarNombre,
            error = errores.nombre, mostrarErrores = vm.mostrarErroresCliente,
            foco = focoNombre, errorActual = { vm.erroresCliente.nombre },
            alAvanzar = { focoDireccion.requestFocus() }
        )
        CampoCliente(
            etiqueta = "Dirección *", valor = vm.direccion, alCambiar = vm::editarDireccion,
            error = errores.direccion, mostrarErrores = vm.mostrarErroresCliente,
            foco = focoDireccion, errorActual = { vm.erroresCliente.direccion },
            alAvanzar = { focoTelefono.requestFocus() }
        )
        CampoCliente(
            etiqueta = "Teléfono (opcional)", valor = vm.telefono, alCambiar = vm::editarTelefonoCliente,
            error = errores.telefono, mostrarErrores = vm.mostrarErroresCliente,
            foco = focoTelefono, errorActual = { vm.erroresCliente.telefono },
            alAvanzar = { vm.aceptarTelefonoCliente(); focoCorreo.requestFocus() },
            teclado = KeyboardType.Phone
        )
        CampoCliente(
            etiqueta = "Correo (opcional)", valor = vm.correo, alCambiar = vm::editarCorreoCliente,
            error = errores.correo, mostrarErrores = vm.mostrarErroresCliente,
            foco = focoCorreo, errorActual = { vm.erroresCliente.correo },
            alAvanzar = {
                // El último campo usa la misma navegación y validación global que el botón.
                vm.aceptarCorreoCliente()
                navegarA(1)
                if (main.pagina == 0) {
                    val actuales = vm.erroresCliente
                    when {
                        actuales.nombre != null -> focoNombre.requestFocus()
                        actuales.direccion != null -> focoDireccion.requestFocus()
                        actuales.telefono != null -> focoTelefono.requestFocus()
                        actuales.correo != null -> focoCorreo.requestFocus()
                        else -> Unit
                    }
                }
            },
            accionIme = ImeAction.Done,
            teclado = KeyboardType.Email
        )
    }
    MensajeDonna(vm.aviso)
    Button(onClick = { navegarA(1) }, modifier = Modifier.fillMaxWidth()) {
        Text("Continuar al menú")
    }
}
