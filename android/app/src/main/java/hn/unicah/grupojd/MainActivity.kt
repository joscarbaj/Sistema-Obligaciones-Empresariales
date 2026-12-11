package hn.unicah.grupojd

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.math.BigDecimal

private val Navy = Color(0xFF172D40)
private val Blue = Color(0xFF197BA8)
private val Canvas = Color(0xFFF1F5F9)
private val Letters = Regex("[^A-Za-zÁÉÍÓÚáéíóúÑñÜü ]")
private val Digits = Regex("[^0-9]")
private val States = listOf("TODOS", "PENDIENTE", "PROXIMA", "VENCIDA", "ATENDIDA", "CERRADA", "CANCELADA")
private val Priorities = listOf("BAJA", "MEDIA", "ALTA", "CRITICA")
private fun dateText(value: String?) = value.orEmpty().take(10)
private fun dateOrNull(value: String) = runCatching { LocalDate.parse(value) }.getOrNull()
private fun statusColor(value: String) = when (value) {
    "VENCIDA", "CRITICA" -> Color(0xFFAB343B)
    "PROXIMA", "ALTA" -> Color(0xFF99620B)
    "ATENDIDA", "CERRADA" -> Color(0xFF227A56)
    else -> Blue
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Blue, secondary = Navy, background = Canvas, surface = Color.White, error = Color(0xFFAB343B))) { JdApp() }
        }
    }
}
class JdModel : ViewModel() {
    var page by mutableStateOf("login"); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf(""); private set
    var info by mutableStateOf(""); private set
    var session by mutableStateOf<User?>(null); private set
    var dashboard by mutableStateOf<Dashboard?>(null); private set
    var companies by mutableStateOf<List<Company>>(emptyList()); private set
    var obligations by mutableStateOf<List<Obligation>>(emptyList()); private set
    var catalogs by mutableStateOf<Catalogs?>(null); private set
    var selected by mutableStateOf<Obligation?>(null); private set
    var edit by mutableStateOf<Obligation?>(null); private set
    var url by mutableStateOf("http://10.0.2.2:3000/")
    private var client: ApiClient? = null
    private fun api() = checkNotNull(client).api
    private fun clearSession() {
        client?.token = null; client = null; session = null; page = "login"
        dashboard = null; companies = emptyList(); obligations = emptyList(); catalogs = null; selected = null; edit = null
    }
    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""; info = ""
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) {
                error = readableError(e)
                if (e is retrofit2.HttpException && e.code() == 401 && session != null) clearSession()
            } finally { busy = false }
        }
    }
    fun check() = work { ApiClient(url).api.health().value(); info = "API y SQL Server conectados." }
    fun login(name: String, password: String) = work {
        require(name.isNotBlank() && password.isNotEmpty()) { "Ingrese usuario y contraseña." }
        val connection = ApiClient(url)
        val result = connection.api.login(LoginRequest(name.trim(), password)).value()
        connection.token = result.token; client = connection; session = result.usuario; page = "dashboard"
        dashboard = api().dashboard().value()
    }
    fun navigate(target: String) = work {
        page = target
        when (target) {
            "dashboard" -> dashboard = api().dashboard().value()
            "empresas" -> companies = api().companies().value()
            "obligaciones" -> obligations = api().obligations().value()
        }
    }
    fun form(item: Obligation? = null) = work {
        catalogs = api().catalogs().value(); edit = item; page = "form"
    }
    fun detail(item: Obligation) { if (!busy) { selected = item; page = "detalle"; error = ""; info = "" } }
    fun save(data: ObligationInput) = work {
        val item = edit
        if (item == null) api().create(data).value() else api().update(item.id_obligacion, data).value()
        edit = null; page = "obligaciones"; info = "Obligación guardada correctamente."
        obligations = api().obligations().value()
    }
    fun changeState(item: Obligation, state: String) = work {
        api().state(item.id_obligacion, StateInput(state)).value(); page = "obligaciones"; info = "Estado actualizado."
        obligations = api().obligations().value()
    }
    fun logout() = work { try { api().logout() } finally { clearSession() } }
}
@Composable
private fun JdApp(vm: JdModel = viewModel()) {
    Surface(color = Canvas, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (vm.page != "login") {
                Row(Modifier.fillMaxWidth().background(Navy).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("JD  •  Grupo Empresarial", color = Color.White, fontWeight = FontWeight.Bold)
                        Text(vm.session?.nombre_completo.orEmpty(), color = Color(0xFFD0E0EA), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = vm::logout, enabled = !vm.busy) { Text("Salir", color = Color.White) }
                }
                NavigationBar(containerColor = Color.White) {
                    listOf("dashboard" to "Inicio", "empresas" to "Empresas", "obligaciones" to "Obligaciones").forEach { (key, label) ->
                        NavigationBarItem(selected = vm.page == key || (key == "obligaciones" && vm.page in listOf("detalle","form")), onClick = { vm.navigate(key) }, enabled = !vm.busy,
                            icon = { Text(when (key) { "dashboard" -> "▦"; "empresas" -> "▤"; else -> "✓" }, fontWeight = FontWeight.Bold) }, label = { Text(label) })
                    }
                }
            }
            if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (vm.error.isNotBlank()) Text(vm.error, color = MaterialTheme.colorScheme.error, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            if (vm.info.isNotBlank()) Text(vm.info, color = Color(0xFF227A56), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (vm.page) {
                    "login" -> Login(vm)
                    "dashboard" -> DashboardPage(vm)
                    "empresas" -> CompaniesPage(vm)
                    "obligaciones" -> ObligationsPage(vm)
                    "detalle" -> vm.selected?.let { DetailPage(vm, it) }
                    "form" -> vm.catalogs?.let { catalog -> key(vm.edit?.id_obligacion) { FormPage(vm, catalog, vm.edit) } }
                }
            }
        }
    }
}
@Composable
private fun PageTitle(title: String, subtitle: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, color = Navy, fontWeight = FontWeight.Bold)
    Text(subtitle, color = Color(0xFF536779), style = MaterialTheme.typography.bodyMedium)
}
@Composable
private fun Login(vm: JdModel) {
    var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(24.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Navy), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("JD", color = Color(0xFF77D2F2), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Control de obligaciones empresariales", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Grupo Empresarial JD • UNICAH", color = Color(0xFFD0E0EA))
            }
        }
        PageTitle("Bienvenido", "Ingrese las mismas credenciales del sistema de escritorio.")
        Field(vm.url, { vm.url = it }, "Dirección de la API", enabled = !vm.busy)
        OutlinedButton(onClick = vm::check, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Probar conexión") }
        Field(name, { name = it }, "Usuario", enabled = !vm.busy)
        OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Contraseña") }, singleLine = true, enabled = !vm.busy, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        Button(onClick = { vm.login(name,password) }, enabled = !vm.busy && name.isNotBlank() && password.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("Iniciar sesión") }
        Text("Modo local de desarrollo. No utilice datos sensibles en redes públicas.", style = MaterialTheme.typography.bodySmall)
    }
}
@Composable
private fun DashboardPage(vm: JdModel) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 16.dp)) {
        item { PageTitle("Dashboard", "Seguimiento de obligaciones y vencimientos") }
        item { Button(onClick = { vm.form() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("+ Nueva obligación") } }
        vm.dashboard?.let { d ->
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Empresas", d.resumen.empresas, Blue, Modifier.weight(1f)); Metric("Activas", d.resumen.activas, Navy, Modifier.weight(1f)) } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Metric("Próximas", d.resumen.proximas, statusColor("PROXIMA"), Modifier.weight(1f)); Metric("Vencidas", d.resumen.vencidas, statusColor("VENCIDA"), Modifier.weight(1f)) } }
            item { Metric("Atendidas / cerradas", d.resumen.atendidas, statusColor("ATENDIDA"), Modifier.fillMaxWidth()) }
            item { Text("Próximos vencimientos", fontWeight = FontWeight.Bold, color = Navy) }
            if (d.proximas.isEmpty()) item { Text("No hay obligaciones próximas o vencidas.") }
            items(d.proximas, key = { it.id_obligacion }) { item -> ObligationCard(item) { vm.navigate("obligaciones") } }
        }
        item { OutlinedButton(onClick = { vm.navigate("dashboard") }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Actualizar") } }
    }
}
@Composable
private fun Metric(label: String, value: Int, color: Color, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) { Text(value.toString(), color = color, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); Text(label, color = Navy) }
    }
}
@Composable
private fun CompaniesPage(vm: JdModel) {
    var search by remember { mutableStateOf("") }
    val visible = vm.companies.filter { listOf(it.nombre, it.codigo, it.rtn.orEmpty()).any { s -> s.contains(search, true) } }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle("Empresas", "Empresas activas en SQL Server") }
        item { Field(search, { search = it }, "Buscar por nombre, código o RTN") }
        item { OutlinedButton(onClick = { vm.navigate("empresas") }, enabled = !vm.busy) { Text("Actualizar") } }
        if (visible.isEmpty()) item { Text("No se encontraron empresas.") }
        items(visible, key = { it.id_empresa }) { c ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(c.nombre, fontWeight = FontWeight.Bold, color = Navy)
                    Text("Código: ${c.codigo}")
                    c.rtn?.takeIf { it.isNotBlank() }?.let { Text("RTN: $it") }
                    c.rubro?.takeIf { it.isNotBlank() }?.let { Text("Rubro: $it") }
                    c.telefono?.takeIf { it.isNotBlank() }?.let { Text("Teléfono: $it") }
                    c.correo?.takeIf { it.isNotBlank() }?.let { Text(it) }
                }
            }
        }
    }
}
@Composable
private fun ObligationsPage(vm: JdModel) {
    var search by remember { mutableStateOf("") }; var filter by remember { mutableStateOf("TODOS") }
    val visible = vm.obligations.filter { (filter == "TODOS" || it.estado == filter) && listOf(it.titulo, it.codigo, it.empresa.orEmpty()).any { s -> s.contains(search, true) } }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle("Obligaciones", "Consulta, registro y seguimiento") }
        item { Button(onClick = { vm.form() }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("+ Nueva obligación") } }
        item { Field(search, { search = it }, "Buscar obligación") }
        item { Choice("Estado", filter, States.map { it to it }) { filter = it } }
        item { OutlinedButton(onClick = { vm.navigate("obligaciones") }, enabled = !vm.busy) { Text("Actualizar") } }
        if (visible.isEmpty()) item { Text("No hay obligaciones para mostrar.") }
        items(visible, key = { it.id_obligacion }) { item -> ObligationCard(item) { vm.detail(item) } }
    }
}
@Composable
private fun ObligationCard(item: Obligation, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(item.titulo, fontWeight = FontWeight.Bold, color = Navy)
            Text("${item.empresa.orEmpty()} • ${item.codigo}", style = MaterialTheme.typography.bodySmall)
            Text("Vence: ${dateText(item.fecha_vencimiento)}")
            Text("${item.estado}  •  Prioridad ${item.prioridad}", color = statusColor(item.estado), fontWeight = FontWeight.Medium)
        }
    }
}
@Composable
private fun DetailPage(vm: JdModel, item: Obligation) {
    var confirm by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(item.titulo, "Detalle de obligación")
        Text("${item.estado} • ${item.prioridad}", color = statusColor(item.estado), fontWeight = FontWeight.Bold)
        Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Código: ${item.codigo}"); Text("Empresa: ${item.empresa.orEmpty()}"); Text("Tipo: ${item.tipo_obligacion.orEmpty()}")
                Text("Inicio: ${dateText(item.fecha_inicio).ifEmpty { "Sin fecha" }}"); Text("Vencimiento: ${dateText(item.fecha_vencimiento)}")
                Text("Días de anticipación: ${item.dias_alerta}"); Text("Responsable: ${item.responsable ?: "Sin asignar"}")
                Text("Monto: ${item.monto_referencia?.toString() ?: "Sin monto"}"); Text("Renovación: ${if (item.requiere_renovacion) "Sí" else "No"}")
                Text("Descripción: ${item.descripcion.orEmpty()}")
            }
        }
        Button(onClick = { vm.form(item) }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Editar obligación") }
        if (item.estado !in listOf("ATENDIDA", "CERRADA", "CANCELADA")) {
            listOf("ATENDIDA" to "Marcar atendida", "CERRADA" to "Cerrar obligación", "CANCELADA" to "Cancelar obligación").forEach { (state,label) -> OutlinedButton(onClick = { confirm = state }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text(label) } }
        }
        TextButton(onClick = { vm.navigate("obligaciones") }, enabled = !vm.busy) { Text("Volver") }
    }
    confirm?.let { state -> AlertDialog(onDismissRequest = { confirm = null }, title = { Text("Confirmar cambio") }, text = { Text("Cambiar el estado a $state en SQL Server.") }, confirmButton = { TextButton(onClick = { confirm = null; vm.changeState(item,state) }) { Text("Confirmar") } }, dismissButton = { TextButton(onClick = { confirm = null }) { Text("Volver") } }) }
}
@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardType = KeyboardType.Text, enabled: Boolean = true, singleLine: Boolean = true) {
    OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = keyboard), enabled = enabled, singleLine = singleLine)
}
@Composable
private fun <T> Choice(label: String, selected: T, options: List<Pair<T,String>>, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text(options.firstOrNull { it.first == selected }?.second ?: "Seleccione...", modifier = Modifier.weight(1f)); Text("▾")
            }
            DropdownMenu(expanded, { expanded = false }) {
                options.forEach { (value,text) -> DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(value); expanded = false }) }
            }
        }
    }
}
@Composable
private fun FormPage(vm: JdModel, catalog: Catalogs, item: Obligation?) {
    var company by remember { mutableIntStateOf(item?.id_empresa ?: 0) }
    var kind by remember { mutableIntStateOf(item?.id_tipo_obligacion ?: 0) }
    var code by remember { mutableStateOf(item?.codigo.orEmpty()) }
    var title by remember { mutableStateOf(item?.titulo.orEmpty()) }
    var description by remember { mutableStateOf(item?.descripcion.orEmpty()) }
    var start by remember { mutableStateOf(dateText(item?.fecha_inicio)) }
    var due by remember { mutableStateOf(dateText(item?.fecha_vencimiento)) }
    var days by remember { mutableStateOf((item?.dias_alerta ?: 5).toString()) }
    var priority by remember { mutableStateOf(item?.prioridad ?: "MEDIA") }
    var owner by remember { mutableIntStateOf(item?.responsable_usuario ?: 0) }
    var amount by remember { mutableStateOf(item?.monto_referencia?.let { BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }.orEmpty()) }
    var renewal by remember { mutableStateOf(item?.requiere_renovacion ?: false) }
    var error by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PageTitle(if (item == null) "Nueva obligación" else "Editar obligación", "Los campos con * son obligatorios.")
        Choice("Empresa *", company, listOf(0 to "Seleccione...") + catalog.empresas.map { it.id_empresa to it.nombre }) { company = it }
        Choice("Tipo de obligación *", kind, listOf(0 to "Seleccione...") + catalog.tipos.map { it.id_tipo_obligacion to it.nombre }) { kind = it; if (item == null) catalog.tipos.firstOrNull { t -> t.id_tipo_obligacion == it }?.let { t -> days = t.dias_alerta_default.toString() } }
        Field(code, { code = it.replace(Digits, "").take(40) }, "Código * (solo números)", KeyboardType.Number)
        Field(title, { title = it.replace(Letters, "").take(200) }, "Título * (solo letras)")
        Field(description, { description = it.take(1000) }, "Descripción", singleLine = false)
        Field(start, { start = it.take(10) }, "Fecha de inicio (AAAA-MM-DD)")
        Field(due, { due = it.take(10) }, "Fecha de vencimiento * (AAAA-MM-DD)")
        Field(days, { days = it.replace(Digits, "").take(5) }, "Días de anticipación *", KeyboardType.Number)
        Choice("Prioridad", priority, Priorities.map { it to it }) { priority = it }
        Choice("Responsable", owner, listOf(0 to "Sin asignar") + catalog.usuarios.map { it.id_usuario to it.nombre_completo }) { owner = it }
        Field(amount, { v -> val normalized = v.replace(',', '.'); if (normalized.matches(Regex("[0-9]{0,12}(\\.[0-9]{0,2})?"))) amount = normalized }, "Monto de referencia", KeyboardType.Decimal)
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(renewal, { renewal = it }); Text("Requiere renovación") }
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(enabled = !vm.busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val end = dateOrNull(due); val begin = dateOrNull(start); val alert = days.toIntOrNull()
            error = when {
                catalog.empresas.none { it.id_empresa == company } || catalog.tipos.none { it.id_tipo_obligacion == kind } -> "Seleccione empresa y tipo de obligación activos."
                code.isBlank() || !code.matches(Regex("[0-9]+")) -> "Ingrese un código numérico."
                title.isBlank() || Letters.containsMatchIn(title) -> "Ingrese un título con letras."
                end == null || (start.isNotBlank() && begin == null) -> "Use fechas válidas AAAA-MM-DD."
                begin != null && end.isBefore(begin) -> "El vencimiento no puede ser anterior al inicio."
                alert == null || alert !in 0..36500 -> "Ingrese días de anticipación válidos."
                amount.isNotBlank() && !amount.matches(Regex("[0-9]{1,12}(\\.[0-9]{1,2})?")) -> "Ingrese un monto válido."
                owner != 0 && catalog.usuarios.none { it.id_usuario == owner } -> "Seleccione un responsable activo o Sin asignar."
                else -> ""
            }
            if (error.isEmpty() && alert != null) vm.save(ObligationInput(company,kind,code,title.trim(),description,start,due,alert,amount.ifBlank { null },owner.takeIf { it != 0 },priority,renewal))
        }) { Text("Guardar obligación") }
        OutlinedButton(onClick = { vm.navigate("obligaciones") }, enabled = !vm.busy, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
        Spacer(Modifier.height(16.dp))
    }
}
