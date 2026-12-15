package com.donnaluna.pizzeriaapp.ui.navegacion

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.donnaluna.pizzeriaapp.ui.animaciones.EmblemaLunarDonna
import com.donnaluna.pizzeriaapp.ui.animaciones.TransicionPantallaDonna
import com.donnaluna.pizzeriaapp.ui.componentes.BarraDePaso
import com.donnaluna.pizzeriaapp.ui.componentes.FondoEncantadoDonna
import com.donnaluna.pizzeriaapp.ui.componentes.PrecargarFotosPizzaDonna
import com.donnaluna.pizzeriaapp.ui.estado.ResumenInicio
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaCliente
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaEntrega
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaInicioDonna
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaPanel
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaPizzas
import com.donnaluna.pizzeriaapp.ui.viewmodel.ConsultaViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.MainViewModel
import com.donnaluna.pizzeriaapp.ui.viewmodel.PizzeriaViewModelFactory
import com.donnaluna.pizzeriaapp.ui.viewmodel.RegistroViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withContext
import persistencia.JornadaOperativa
import servicios.SesionPizzeria

/** Navegación global desde el menú superior, con la portada y las cuatro pantallas originales. */
@Composable
fun PantallaDonnaLunaPremium(
    sesion: SesionPizzeria,
    operativa: JornadaOperativa? = null,
    onAbrirPedidos: (() -> Unit)? = null,
    onAbrirReparto: (() -> Unit)? = null
) {
    val fabrica = remember(sesion, operativa) { PizzeriaViewModelFactory(sesion, operativa = operativa) }
    val main: MainViewModel = viewModel(factory = fabrica)
    val registro: RegistroViewModel = viewModel(factory = fabrica)
    val consulta: ConsultaViewModel = viewModel(factory = fabrica)
    val flujo = remember(main, registro, consulta) { FlujoPizzeria(main, registro, consulta) }
    LaunchedEffect(main) { main.cargarResumenInicial() }
    LaunchedEffect(main, sesion) {
        sesion.estado.collect { estado ->
            // LiveData y el estado de presentación se actualizan en el hilo principal.
            withContext(Dispatchers.Main.immediate) {
                consulta.actualizarExistencias(estado.existencias)
                main.sincronizarEstadoCompartido(estado)
                registro.sincronizarPedidoPersistido()
            }
        }
    }
    // Inicio prioriza sus propias seis fotografías; no compite con la precarga del menú.
    if (main.pagina != 6) PrecargarFotosPizzaDonna(consulta.menu)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = Color.Transparent,
                shadowElevation = 4.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().background(Brush.horizontalGradient(
                        if (isSystemInDarkTheme()) listOf(Color(0xFF352047), Color(0xFF61376C))
                        else listOf(Color(0xFF6D4593), Color(0xFF9956A2), Color(0xFF9E5B65))
                    )).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "☾ Donna Luna Pizzeria",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                "Bienvenidos a la mejor pizzería de la ciudad",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            EmblemaLunarDonna()
                            MenuNavegacionDonna(
                                paginaActual = main.pagina,
                                mostrarPedidos = onAbrirPedidos != null,
                                mostrarReparto = onAbrirReparto != null,
                                onNavegar = { destino ->
                                    if (!registro.guardando) {
                                        when (destino) {
                                            4 -> onAbrirPedidos?.invoke()
                                            5 -> onAbrirReparto?.invoke()
                                            else -> flujo.navegarA(destino)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { margenes ->
        FondoEncantadoDonna(Modifier.fillMaxSize().padding(margenes)) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                TransicionPantallaDonna(
                    pagina = main.pagina,
                    modifier = Modifier.widthIn(max = 900.dp).fillMaxSize()
                ) { paginaVisible ->
                    key(
                        paginaVisible,
                        if (paginaVisible == 3) 0 else registro.revision
                    ) {
                        if (paginaVisible == 6) {
                            PantallaInicioDonna(flujo::navegarA)
                        } else if (paginaVisible == 1) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                item(key = "pasos_catalogo") { BarraDePaso(paginaVisible) }
                                PantallaPizzas(consulta, flujo::navegarA)
                                item(key = "fin_catalogo") { Spacer(modifier = Modifier.height(8.dp)) }
                            }
                        } else {
                            val scroll = rememberScrollState()
                            if (paginaVisible == 3) {
                                LaunchedEffect(main.panelVista) { scroll.scrollTo(0) }
                            }
                            Column(
                                modifier = Modifier.fillMaxSize()
                                    .verticalScroll(scroll)
                                    .padding(horizontal = 16.dp, vertical = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                BarraDePaso(paginaVisible)
                                when (paginaVisible) {
                                    0 -> {
                                        val resumen by main.resumen.observeAsState(ResumenInicio(0, 0, null))
                                        PantallaCliente(registro, main, resumen, flujo::navegarA)
                                    }
                                    2 -> PantallaEntrega(registro, consulta, flujo::navegarA, flujo::confirmarPedido)
                                    else -> {
                                        val resumen by main.resumen.observeAsState(ResumenInicio(0, 0, null))
                                        PantallaPanel(main, registro, resumen, flujo::avanzarEstado)
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
