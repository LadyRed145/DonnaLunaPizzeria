package com.donnaluna.pizzeriaapp.ui.remoto

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.donnaluna.pizzeriaapp.ui.pantallas.PantallaInicioDonna
import remoto.*
import java.util.UUID

@Composable
fun PortalDonnaPantalla(auth: AutenticacionDonna, portal: PortalDonna, onSesion: (PerfilDonna?) -> Unit = {}, onActivarAvisos: () -> Unit = {}, codigoRecuperacion: String? = null, onConsumirEnlace: () -> Unit = {}, portalVisible: Boolean = true) {
    val fabrica = remember(auth,portal) { object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PortalDonnaViewModel(auth,portal) as T
    } }
    val vm: PortalDonnaViewModel = viewModel(factory=fabrica)
    val perfil=vm.perfil
    LaunchedEffect(codigoRecuperacion,vm.ocupado) {
        if(codigoRecuperacion!=null && !vm.ocupado) {
            vm.recibirEnlace(codigoRecuperacion)
            onConsumirEnlace()
        }
    }
    LaunchedEffect(perfil,vm.ocupado) { if(!vm.ocupado) onSesion(perfil) }
    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color=MaterialTheme.colorScheme.background) {
        if (perfil == null) Acceso(vm) else key(perfil.id) { Portal(vm,perfil,onActivarAvisos,portalVisible) }
    }
}
@Composable
private fun CabeceraDonna(subtitulo: String) {
    Column(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(Color(0xFF352047),Color(0xFF815093))))
        .padding(18.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text("☾ Donna Luna Pizzería",style=MaterialTheme.typography.titleLarge,color=Color.White,fontWeight=FontWeight.Bold)
        Text(subtitulo,color=Color(0xFFFFE8B5),style=MaterialTheme.typography.bodyMedium)
    }
}
@Composable
private fun Acceso(vm: PortalDonnaViewModel) {
    val contexto = LocalContext.current
    val cuentasDemo = remember(contexto) { CuentasDemoDonna.leer(contexto) }
    var mostrarDemo by remember { mutableStateOf(false) }
    var correo by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var repetir by remember { mutableStateOf("") }
    LaunchedEffect(vm.fase) { clave=""; repetir="" }
    Column(Modifier.fillMaxSize()) {
        CabeceraDonna("✦ Enchanted Edition · Acceso seguro")
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement=Arrangement.spacedBy(16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            Text("☾",style=MaterialTheme.typography.displayLarge,color=MaterialTheme.colorScheme.primary)
            Text(when(vm.fase) { FaseAcceso.LOGIN->"Bienvenida a Donna Luna"; FaseAcceso.RECUPERAR->"Recupera tu contraseña";
                FaseAcceso.ESPERAR_ENLACE->"Revisa tu correo"; FaseAcceso.NUEVA->"Crea tu nueva contraseña" },
                style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
            Card(Modifier.fillMaxWidth().widthIn(max=520.dp)) {
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if (vm.fase == FaseAcceso.LOGIN || vm.fase == FaseAcceso.RECUPERAR) OutlinedTextField(correo,{correo=it},Modifier.fillMaxWidth().testTag("donna-correo"),
                        label={Text("Correo electrónico")},singleLine=true,enabled=!vm.ocupado,
                        isError=correo.isNotEmpty()&&!ValidacionAccesoDonna.correo(correo),
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Email))
                    if (vm.fase==FaseAcceso.LOGIN || vm.fase==FaseAcceso.NUEVA) {
                        OutlinedTextField(clave,{clave=it},Modifier.fillMaxWidth().testTag("donna-clave"),
                            label={Text(if(vm.fase==FaseAcceso.NUEVA) "Nueva contraseña" else "Contraseña")},
                            singleLine=true,enabled=!vm.ocupado,visualTransformation=PasswordVisualTransformation(),
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
                    }
                    if(vm.fase==FaseAcceso.NUEVA) {
                        OutlinedTextField(repetir,{repetir=it},Modifier.fillMaxWidth(),label={Text("Confirma la contraseña")},
                            singleLine=true,enabled=!vm.ocupado,visualTransformation=PasswordVisualTransformation(),
                            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password))
                        Text("8 a 72 caracteres, con letras y números.",style=MaterialTheme.typography.bodySmall)
                    }
                    if(vm.fase==FaseAcceso.ESPERAR_ENLACE) {
                        Text("Abre el enlace del correo en este mismo emulador o teléfono. No lo compartas.")
                        Text("La aplicación se abrirá automáticamente para cambiar la contraseña.")
                    }
                    if (vm.fase == FaseAcceso.LOGIN && cuentasDemo.isNotEmpty()) {
                        TextButton(onClick = { mostrarDemo = !mostrarDemo }, modifier = Modifier.testTag("demo-expandir")) {
                            Text(if (mostrarDemo) "Ocultar cuentas de demostración" else "Accesos de demostración EFT")
                        }
                        if (mostrarDemo) {
                            Text("Cuentas ficticias para evaluación. No utilizar en producción.", style = MaterialTheme.typography.bodySmall)
                            cuentasDemo.forEach { demo ->
                                OutlinedButton(onClick = { correo = demo.correo; clave = demo.clave; vm.ingresar(demo.correo, demo.clave) },
                                    enabled = !vm.ocupado,
                                    modifier = Modifier.fillMaxWidth().testTag("demo-${demo.rol.name}")) {
                                    Column(Modifier.fillMaxWidth()) {
                                        Text("Ingresar como ${demo.rol.nombre}", fontWeight = FontWeight.Bold)
                                        Text(demo.correo, style = MaterialTheme.typography.bodySmall)
                                        Text("Clave: ${demo.clave}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    val habilitado=!vm.ocupado && when(vm.fase) {
                        FaseAcceso.LOGIN->ValidacionAccesoDonna.correo(correo)&&clave.isNotEmpty()
                        FaseAcceso.RECUPERAR->ValidacionAccesoDonna.correo(correo)
                        FaseAcceso.ESPERAR_ENLACE->false
                        FaseAcceso.NUEVA->ValidacionAccesoDonna.claveNueva(clave)&&clave==repetir
                    }
                    if(vm.fase!=FaseAcceso.ESPERAR_ENLACE) Button(onClick={ when(vm.fase) {
                        FaseAcceso.LOGIN->vm.ingresar(correo,clave)
                        FaseAcceso.RECUPERAR->vm.enviarEnlace(correo)
                        FaseAcceso.ESPERAR_ENLACE->Unit
                        FaseAcceso.NUEVA->vm.nuevaClave(clave)
                    }; clave=""; repetir="" },enabled=habilitado,modifier=Modifier.fillMaxWidth().testTag("donna-acceso-accion")) {
                        Text(when(vm.fase) { FaseAcceso.LOGIN->"Iniciar sesión"; FaseAcceso.RECUPERAR->"Enviar enlace";
                            FaseAcceso.ESPERAR_ENLACE->"Esperando enlace"; FaseAcceso.NUEVA->"Cambiar contraseña" })
                    }
                    if(vm.fase==FaseAcceso.LOGIN) {
                        TextButton(onClick={vm.cambiarFase(FaseAcceso.RECUPERAR)},enabled=!vm.ocupado){Text("Olvidé mi contraseña")}
                        TextButton(onClick=vm::restaurar,enabled=!vm.ocupado){Text("Recuperar sesión guardada")}
                    } else TextButton(onClick={vm.cambiarFase(FaseAcceso.LOGIN)},enabled=!vm.ocupado){Text("Volver al inicio de sesión")}
                    if(vm.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
                    AnimatedVisibility(vm.mensaje.isNotBlank(),enter=fadeIn(tween(160)),exit=fadeOut(tween(120))) { Text(vm.mensaje,Modifier.testTag("donna-mensaje")) }
                }
            }
        }
    }
}
@Composable
private fun Portal(vm: PortalDonnaViewModel, perfil: PerfilDonna, onActivarAvisos: () -> Unit, portalVisible: Boolean) {
    val datos=vm.datos
    var pagina by remember { mutableStateOf(if(perfil.rol.personal) "Inicio" else "Pedidos") }
    var editCliente by remember { mutableStateOf<ClientePortal?>(null) }
    var clienteAbierto by remember { mutableStateOf(false) }
    var editPedido by remember { mutableStateOf<PedidoPortal?>(null) }
    var pedidoAbierto by remember { mutableStateOf(false) }
    var confirmacion by remember { mutableStateOf<Pair<String,()->Unit>?>(null) }
    var buscarCliente by remember { mutableStateOf("") }
    var clientesAsc by remember { mutableStateOf(true) }
    var buscarPedido by remember { mutableStateOf("") }
    var estadoFiltro by remember { mutableStateOf<String?>(null) }
    var zonaFiltro by remember { mutableStateOf<String?>(null) }
    var pedidosAsc by remember { mutableStateOf(false) }
    val clientesPorId=remember(datos.clientes) { datos.clientes.associateBy { it.id } }
    val clientesFiltrados=remember(datos.clientes,buscarCliente,clientesAsc) {
        FiltrosPortalDonna.clientes(datos.clientes,buscarCliente,clientesAsc)
    }
    val pedidosFiltrados=remember(datos.pedidos,datos.clientes,buscarPedido,estadoFiltro,zonaFiltro,pedidosAsc) {
        FiltrosPortalDonna.pedidos(datos.pedidos,clientesPorId.mapValues { it.value.nombre },
            buscarPedido,estadoFiltro,zonaFiltro,pedidosAsc)
    }
    LaunchedEffect(pagina,portalVisible,perfil.id,clienteAbierto,pedidoAbierto,confirmacion!=null) {
        if(portalVisible && pagina in listOf("Pedidos","Avisos") && !clienteAbierto && !pedidoAbierto && confirmacion==null) {
            vm.seguir(pagina)
        }
    }
    val tabs=buildList {
        if(perfil.rol.personal) add("Inicio")
        if(perfil.rol!=RolDonna.REPARTIDOR) add(if(perfil.rol.personal) "Clientes" else "Mi perfil")
        add("Pedidos"); add("Avisos")
    }
    val escribir=!vm.ocupado&&datos.pendientes.isEmpty()
    Column(Modifier.fillMaxSize()) {
        CabeceraDonna("✦ "+perfil.rol.nombre+" · Conexión remota")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            tabs.forEach { t -> FilterChip(modifier=Modifier.testTag("tab-$t"), selected=pagina==t,onClick={if(pagina!=t) vm.cerrarDetalle();pagina=t},label={Text(t)}) }
            TextButton(onClick=vm::actualizar,enabled=!vm.ocupado){Text("Actualizar")}
            TextButton(onClick=vm::salir,enabled=!vm.ocupado,modifier=Modifier.testTag("portal-salir")){Text("Salir")}
        }
        if(vm.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
        AnimatedVisibility(vm.mensaje.isNotBlank(),enter=fadeIn(tween(160)),exit=fadeOut(tween(120))) { Text(vm.mensaje,Modifier.padding(horizontal=16.dp,vertical=6.dp).testTag("donna-mensaje")) }
        if(datos.pendientes.isNotEmpty()) Card(Modifier.fillMaxWidth().padding(12.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Operaciones pendientes: ${datos.pendientes.size}. No vuelvas a crear la misma solicitud.")
                Button(onClick={vm.reintentar(datos.pendientes.first())},enabled=!vm.ocupado){Text("Reintentar de forma segura")}
            }
        }
        when(pagina) {
            "Inicio" -> Box(Modifier.weight(1f)){PantallaInicioDonna { pagina="Pedidos" }}
            "Clientes","Mi perfil" -> LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(14.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(perfil.rol.personal || datos.clientes.isEmpty()) item {
                    Button(onClick={editCliente=null;clienteAbierto=true},enabled=escribir,modifier=Modifier.fillMaxWidth()){
                        Text(if(perfil.rol.personal) "Registrar cliente" else "Completar mis datos")
                    }
                }
                if(perfil.rol.personal) item {
                    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Campo(buscarCliente,{buscarCliente=it},"Buscar nombre, teléfono o preferencia",100)
                        Selector("Orden",if(clientesAsc)"A–Z" else "Z–A",listOf(true to "A–Z",false to "Z–A")){clientesAsc=it}
                    }
                }
                if(clientesFiltrados.isEmpty()) item { Text(if(datos.clientes.isEmpty())"Sin clientes registrados." else "No hay coincidencias.") }
                items(clientesFiltrados,key={it.id.toString()}) { c ->
                    Card(Modifier.fillMaxWidth().testTag("cliente-${c.id}")){ Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text(c.nombre,style=MaterialTheme.typography.titleMedium); Text(c.direccion)
                        if(c.telefono.isNotBlank()) Text(c.telefono); if(c.correo.isNotBlank())Text(c.correo)
                        if(c.preferencias.isNotBlank())Text(c.preferencias)
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            TextButton(onClick={editCliente=c;clienteAbierto=true},enabled=escribir){Text("Editar")}
                            if(perfil.rol.personal) TextButton(onClick={confirmacion="¿Archivar a ${c.nombre}?" to {vm.archivarCliente(c)}},enabled=escribir){Text("Archivar")}
                        }
                    }}
                }
            }
            "Pedidos" -> LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(14.dp),
                verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(perfil.rol.personal) item { Button(onClick={editPedido=null;pedidoAbierto=true},enabled=escribir&&datos.clientes.isNotEmpty()&&datos.variantes.isNotEmpty(),modifier=Modifier.fillMaxWidth()){Text("Nuevo pedido")} }
                item {
                    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        Text(PoliticaSeguimientoDonna.mensaje(vm.enTiempoReal,vm.seguimientoConError,false),style=MaterialTheme.typography.bodySmall)
                        Campo(buscarPedido,{buscarPedido=it},"Buscar número, cliente o dirección",100)
                        Selector("Estado",estadoFiltro?.replace("_"," ") ?: "Todos",
                            listOf(null to "Todos")+listOf("EN_PREPARACION","LISTO","EN_CAMINO","ENTREGADO","RECHAZADO").map { it to it.replace("_"," ") }){estadoFiltro=it}
                        Selector("Zona",zonaFiltro ?: "Todas",listOf(null to "Todas")+listOf("Centro","Norte","Costa").map { it to it }){zonaFiltro=it}
                        Selector("Orden",if(pedidosAsc)"Número ascendente" else "Número descendente",
                            listOf(true to "Número ascendente",false to "Número descendente")){pedidosAsc=it}
                    }
                }
                if(pedidosFiltrados.isEmpty()) item { Text(if(datos.pedidos.isEmpty())"No hay pedidos disponibles." else "No hay coincidencias.") }
                items(pedidosFiltrados,key={it.id.toString()}) { p ->
                    Card(Modifier.fillMaxWidth().testTag("pedido-${p.id}")){ Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Text("Pedido #${p.numero} · "+p.estado.replace("_"," "),style=MaterialTheme.typography.titleMedium)
                        Text(clientesPorId[p.cliente]?.nombre ?: "Pedido asignado")
                        Text(p.direccion+" · "+p.zona); Text("Total: CLP "+p.total)
                        if(p.preparacion.isNotBlank()) Text("Listo estimado: "+FechasPortalDonna.mostrar(p.preparacion))
                        if(p.entrega.isNotBlank()) Text("Entrega estimada: "+FechasPortalDonna.mostrar(p.entrega))
                        if(perfil.rol.personal && p.notas.isNotBlank()) Text("Preferencias: "+p.notas)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick={vm.verDetalle(p.id)},enabled=!vm.ocupado){Text("Detalle e historial")}
                            if(perfil.rol.personal && p.estado !in listOf("LISTO","EN_CAMINO")) TextButton(onClick={confirmacion="¿Archivar pedido #${p.numero}?" to {vm.archivarPedido(p)}},enabled=escribir){Text("Archivar")}
                        }
                        ValidacionPortal.estados(perfil.rol,p.estado).forEach { nuevo ->
                            OutlinedButton(onClick={confirmacion="¿Cambiar estado a "+nuevo.replace("_"," ")+"?" to {vm.estado(p,nuevo)}},enabled=escribir){Text(nuevo.replace("_"," "))}
                        }
                        if(perfil.rol.personal && p.estado in listOf("EN_PREPARACION","LISTO")) {
                            Selector("Repartidor",p.repartidor?.let{r->datos.repartidores.firstOrNull{it.id==r}?.nombre} ?: "Sin asignar",
                                listOf(null to "Sin asignar")+datos.repartidores.map{it.id to (it.nombre+" · "+it.zona)},escribir){id->confirmacion="¿Cambiar repartidor?" to {vm.asignar(p,id)}}
                        }
                    }}
                }
            }
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                item { Column {
                    Text(PoliticaSeguimientoDonna.mensaje(vm.enTiempoReal,vm.seguimientoConError,true),style=MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick=onActivarAvisos){Text("Activar avisos del dispositivo")}
                } }
                if(datos.avisos.isEmpty()) item {Text("No tienes avisos todavía.")}
                items(datos.avisos,key={it.id.toString()}){a-> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)){
                    Text(a.titulo,style=MaterialTheme.typography.titleMedium);Text(a.mensaje);Text(FechasPortalDonna.mostrar(a.fecha),style=MaterialTheme.typography.bodySmall)
                    if(!a.leido) TextButton(onClick={vm.leer(a)},enabled=escribir){Text("Marcar leído")} else Text("Leído")
                }} }
            }
        }
    }
    if(clienteAbierto) FormCliente(editCliente, {clienteAbierto=false}){c->vm.guardarCliente(c,editCliente);clienteAbierto=false}
    if(pedidoAbierto) FormPedido(datos,editPedido,vm.detalle,{pedidoAbierto=false;vm.cerrarDetalle()}){p->
        vm.guardarPedido(p,editPedido);pedidoAbierto=false;vm.cerrarDetalle()
    }
    val detalle=vm.detalle
    val pedido=datos.pedidos.firstOrNull{it.id==vm.pedidoDetalle}
    if(detalle!=null && pedido!=null && !pedidoAbierto) AlertDialog(onDismissRequest=vm::cerrarDetalle,
        title={Text("Pedido #${pedido.numero}")},text={Column(Modifier.verticalScroll(rememberScrollState())){
            Text("Productos",fontWeight=FontWeight.Bold); detalle.lineas.forEach{
                Text("${it.cantidad} × ${it.nombre}")
                if(it.ingredientes.isNotEmpty()) Text("Receta: "+it.ingredientes.joinToString(", "),style=MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(Modifier.padding(vertical=12.dp));Text("Historial",fontWeight=FontWeight.Bold)
            var tipo by remember(pedido.id) { mutableStateOf<String?>(null) }
            var recientes by remember(pedido.id) { mutableStateOf(true) }
            Selector("Evento",tipo?.replace("_"," ") ?: "Todos", listOf(null to "Todos")+detalle.eventos.map{it.tipo}.distinct().sorted().map{it to it.replace("_"," ")}){tipo=it}
            Selector("Orden",if(recientes)"Recientes primero" else "Antiguos primero",listOf(true to "Recientes primero",false to "Antiguos primero")){recientes=it}
            FiltrosPortalDonna.eventos(detalle.eventos,tipo,recientes).forEach{Text("${FechasPortalDonna.mostrar(it.fecha)} · ${it.tipo.replace("_"," ")} ${it.estado.replace("_"," ")}")}
        }},confirmButton={TextButton(onClick=vm::cerrarDetalle){Text("Cerrar")}},dismissButton={
            if(perfil.rol.personal&&pedido.estado=="EN_PREPARACION"&&escribir) TextButton(onClick={editPedido=pedido;pedidoAbierto=true}){Text("Editar pedido")}
        })
    confirmacion?.let{c->AlertDialog(onDismissRequest={confirmacion=null},title={Text(c.first)},
        confirmButton={Button(onClick={confirmacion=null;c.second()}){Text("Confirmar")}},
        dismissButton={TextButton(onClick={confirmacion=null}){Text("Cancelar")}})}
}
@Composable
private fun <T> Selector(etiqueta: String, actual: String, opciones: List<Pair<T,String>>, habilitado: Boolean=true, cambiar: (T)->Unit) {
    var abre by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={abre=true},enabled=habilitado,modifier=Modifier.fillMaxWidth().testTag("selector-$etiqueta")){Text(etiqueta+": "+actual)}
        DropdownMenu(expanded=abre,onDismissRequest={abre=false}) {
            opciones.forEach{(valor,nombre)->DropdownMenuItem(text={Text(nombre)},onClick={abre=false;cambiar(valor)})}
        }
    }
}
@Composable
private fun Campo(valor: String, cambiar: (String)->Unit, etiqueta: String, max: Int, teclado: KeyboardType=KeyboardType.Text, error: String? = null) {
    val apoyo: (@Composable () -> Unit)? = if (error == null) null else { { Text(error) } }
    OutlinedTextField(valor,{if(it.length<=max)cambiar(it)},Modifier.fillMaxWidth().testTag("campo-$etiqueta"),label={Text(etiqueta)},singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=teclado), isError=error!=null,
        supportingText=apoyo)
}
@Composable
private fun FormCliente(actual: ClientePortal?, cerrar: ()->Unit, guardar: (BorradorCliente)->Unit) {
    var nombre by remember { mutableStateOf(actual?.nombre.orEmpty()) }
    var telefono by remember { mutableStateOf(actual?.telefono.orEmpty()) }
    var correo by remember { mutableStateOf(actual?.correo.orEmpty()) }
    var direccion by remember { mutableStateOf(actual?.direccion.orEmpty()) }
    var pref by remember { mutableStateOf(actual?.preferencias.orEmpty()) }
    val borrador=BorradorCliente(nombre,telefono,correo,direccion,pref)
    val errores=ValidacionPortal.erroresCliente(borrador)
    val errorPref=ValidacionPortal.errorPreferencias(borrador)
    val valido=errores.esValido && errorPref==null
    AlertDialog(onDismissRequest=cerrar,title={Text(if(actual==null)"Nuevo cliente" else "Editar cliente")},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Campo(nombre,{nombre=it},"Nombre*",80,error=errores.nombre?.takeIf { nombre.isNotEmpty() })
            Campo(telefono,{telefono=it},"Teléfono",25,KeyboardType.Phone,errores.telefono)
            Campo(correo,{correo=it},"Correo",254,KeyboardType.Email,errores.correo)
            Campo(direccion,{direccion=it},"Dirección*",160,error=errores.direccion?.takeIf { direccion.isNotEmpty() })
            Campo(pref,{pref=it},"Preferencias",300,error=errorPref)
            if(!valido) Text("Completa nombre y dirección; revisa correo y teléfono si los ingresaste.",style=MaterialTheme.typography.bodySmall)
        }},confirmButton={Button(onClick={guardar(borrador)},enabled=valido){Text("Guardar")}},
        dismissButton={TextButton(onClick=cerrar){Text("Cancelar")}})
}
@Composable
private fun FormPedido(datos: DatosPortal, actual: PedidoPortal?, detalle: DetallePortal?, cerrar: ()->Unit, guardar: (BorradorPedido)->Unit) {
    var cliente by remember { mutableStateOf(actual?.cliente ?: datos.clientes.firstOrNull()?.id) }
    var zona by remember { mutableStateOf(actual?.zona ?: "Costa") }
    var direccion by remember { mutableStateOf(actual?.direccion ?: datos.clientes.firstOrNull()?.direccion.orEmpty()) }
    var notas by remember { mutableStateOf(actual?.notas.orEmpty()) }
    var minutosPreparacion by remember { mutableStateOf(if (actual == null) "20" else "") }
    var minutosEntrega by remember { mutableStateOf(if (actual == null) "30" else "") }
    var variante by remember { mutableStateOf(datos.variantes.firstOrNull()?.id) }
    var categoria by remember { mutableStateOf(datos.variantes.firstOrNull()?.categoria.orEmpty()) }
    val opcionesCategoria = datos.variantes.filter { it.categoria == categoria }
    val erroresEntrega = utils.revisarEntrega(zona, notas)
    var cantidad by remember { mutableStateOf("1") }
    var lineas: Map<UUID, Int> by remember { mutableStateOf<Map<UUID, Int>>(detalle?.lineas?.associate { it.variante to it.cantidad } ?: emptyMap()) }
    fun estimaciones() = FechasPortalDonna.estimar(minutosPreparacion, minutosEntrega,
        actual?.preparacion.orEmpty(), actual?.entrega.orEmpty())
    val tiempos=estimaciones()
    val borrador=cliente?.let { BorradorPedido(it,zona,direccion,notas,lineas,tiempos.entrega,tiempos.preparacion) }
    val errorTiempos= !FechasPortalDonna.tiemposValidos(tiempos.preparacion, tiempos.entrega)
    val minutosValidos= (actual != null || (minutosPreparacion.isNotBlank() && minutosEntrega.isNotBlank())) && !errorTiempos
    AlertDialog(onDismissRequest=cerrar,title={Text(if(actual==null)"Nuevo pedido" else "Editar pedido")},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Tiempos estimados", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Campo(minutosPreparacion,{minutosPreparacion=it},"Listo en (minutos)",4,KeyboardType.Number,
                if (minutosPreparacion.isNotBlank() && minutosPreparacion.toIntOrNull()?.let { it in 1..1440 } != true) "Ingresa de 1 a 1440 minutos." else null)
            Campo(minutosEntrega,{minutosEntrega=it},"Entrega en (minutos)",4,KeyboardType.Number,
                if (minutosEntrega.isNotBlank() && minutosEntrega.toIntOrNull()?.let { it in 1..1440 } != true) "Ingresa de 1 a 1440 minutos." else null)
            if (actual?.preparacion?.isNotBlank()==true && minutosPreparacion.isBlank()) Text("Listo estimado actual: "+FechasPortalDonna.mostrar(actual.preparacion),style=MaterialTheme.typography.bodySmall)
            if (actual?.entrega?.isNotBlank()==true && minutosEntrega.isBlank()) Text("Entrega estimada actual: "+FechasPortalDonna.mostrar(actual.entrega),style=MaterialTheme.typography.bodySmall)
            if (errorTiempos) Text("La entrega no puede ser anterior a la preparación. Revisa los minutos.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            Selector("Cliente",datos.clientes.firstOrNull{it.id==cliente}?.nombre ?: "Seleccionar",datos.clientes.map{it.id to it.nombre},actual==null){id->
                cliente=id; direccion=datos.clientes.firstOrNull{it.id==id}?.direccion.orEmpty()
            }
            Selector("Zona",zona,utils.ReglasEntrega.zonas.map{it to it}){zona=it}
            Campo(direccion,{direccion=it},"Dirección*",160,error=ValidacionPortal.errorDireccionPedido(direccion)?.takeIf { direccion.isNotEmpty() })
            Campo(notas,{notas=it},"Notas",300,error=erroresEntrega.notas)
            Selector("Categoría", categoria, datos.variantes.map { it.categoria }.distinct().sorted().map { it to it }) { nueva ->
                categoria=nueva
                variante=datos.variantes.firstOrNull { it.categoria==nueva }?.id
            }
            Selector("Producto",datos.variantes.firstOrNull{it.id==variante}?.nombre ?: "Seleccionar",opcionesCategoria.map{it.id to (it.nombre+" · CLP "+it.precio)}){variante=it}
            Campo(cantidad,{cantidad=it},"Cantidad",3,KeyboardType.Number)
            val n=cantidad.toIntOrNull()
            OutlinedButton(onClick={val id=variante; if(id!=null&&n!=null)lineas=lineas+(id to n)},
                enabled=variante?.let { id -> n != null && utils.esCantidadTotalValida((lineas+(id to n)).values) } == true){Text("Agregar / actualizar producto")}
            lineas.forEach{(id,n)->Row(verticalAlignment=Alignment.CenterVertically){
                Text((datos.variantes.firstOrNull{it.id==id}?.nombre ?: "Producto anterior")+" × "+n,Modifier.weight(1f))
                TextButton(onClick={lineas=lineas-id}){Text("Quitar")}
            }}
            Text("El servidor calcula precios, promociones y existencias.",style=MaterialTheme.typography.bodySmall)
        }},confirmButton={Button(onClick={val t=estimaciones(); borrador?.copy(entrega=t.entrega,preparacion=t.preparacion)?.let(guardar)},enabled=borrador!=null&&minutosValidos&&ValidacionPortal.pedido(borrador)){Text("Confirmar pedido")}},
        dismissButton={TextButton(onClick=cerrar){Text("Cancelar")}})
}
