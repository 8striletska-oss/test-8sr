package info.sr8.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AdminApp(token: String, onBack: () -> Unit) {
    val vm: AdminVM = viewModel(key = "admin-$token")
    ToastHost(vm)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh(silent = true) }
    AutoRefresh { if (vm.tab == AdminTab.Orders) vm.loadOrders(silent = true) }
    // Посилання з WhatsApp на замовлення: відкрити вкладку і розгорнути його.
    LaunchedEffect(DeepLink.orderId, vm.loaded) {
        val id = DeepLink.orderId ?: return@LaunchedEffect
        if (vm.tab != AdminTab.Orders) vm.openTab(AdminTab.Orders)
        if (!vm.loaded) return@LaunchedEffect
        (vm.orders + vm.archived).firstOrNull { it.id == id }?.let {
            vm.showArchive = it.archived
            if (it.id !in vm.expanded) vm.toggleExpanded(it)
        }
        DeepLink.orderId = null
    }
    LaunchedEffect(vm) { Push.events.collect { if (vm.tab == AdminTab.Orders) vm.loadOrders(silent = true) } }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(C.Surface).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SmallButton("←") { onBack() }
            Spacer(Modifier.width(12.dp))
            Text("Постачання", color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            RoleChip("роль: адмін")
        }
        Line()
        Box(Modifier.weight(1f)) {
            when (vm.tab) {
                AdminTab.Orders -> AdminOrders(vm)
                AdminTab.Products -> AdminProducts(vm)
                AdminTab.Settings -> AdminSettings(vm)
            }
        }
        NavigationBar(containerColor = C.Surface) {
            listOf(
                Triple(AdminTab.Orders, "📦", "Замовлення"),
                Triple(AdminTab.Products, "🥫", "Продукти"),
                Triple(AdminTab.Settings, "⚙️", "Налаштування"),
            ).forEach { (t, icon, label) ->
                NavigationBarItem(
                    selected = vm.tab == t,
                    onClick = { vm.openTab(t) },
                    icon = { Text(icon, fontSize = 20.sp) },
                    label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = C.Accent, unselectedTextColor = C.Text2, indicatorColor = C.Surface2,
                    ),
                )
            }
        }
    }
}

// ---------------- замовлення ----------------

@Composable
private fun AdminOrders(vm: AdminVM) {
    val positions = (vm.orders + vm.archived).map { it.posId }.distinct().sorted()
    val list = (if (vm.showArchive) vm.archived else vm.orders).filter { vm.filterPos.isEmpty() || it.posId == vm.filterPos }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            val context = LocalContext.current
            Row(Modifier.padding(bottom = 8.dp)) {
                SmallButton("🖨 Для друку") { vm.printSheet { html -> Printer.print(context, html) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosFilter(positions, vm.filterPos) { vm.filterPos = it }
                Box(Modifier.padding(top = 14.dp)) {
                    SubTabs(listOf("Активні", "Архів"), if (vm.showArchive) 1 else 0) { vm.showArchive = it == 1 }
                }
            }
        }
        if (list.isEmpty()) {
            item { Empty(if (!vm.loaded) "Завантаження..." else if (vm.showArchive) "Архів порожній" else "Замовлень немає") }
        }
        items(list, key = { it.id }) { o -> AdminOrderCard(vm, o) }
    }
}

@Composable
private fun PosFilter(positions: List<String>, selected: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        SmallButton((selected.ifEmpty { "Всі позиції" }) + " ▾") { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(C.Surface2)) {
            (listOf("") + positions).forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.ifEmpty { "Всі позиції" }, color = if (p == selected) C.Accent else C.Text) },
                    onClick = { onSelect(p); open = false },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminOrderCard(vm: AdminVM, o: Order) {
    val isOpen = o.id in vm.expanded
    CardBox {
        Row(
            Modifier.fillMaxWidth().clickable { vm.toggleExpanded(o) },
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(o.posId + (if (o.byName.isNotEmpty()) " · " + o.byName else ""), color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(fullDate(o.date), color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            StatusBadge(o.status)
            UnreadBadge(o.unread)
        }
        if (!isOpen) return@CardBox
        Spacer(Modifier.height(14.dp))
        Line()
        Spacer(Modifier.height(14.dp))

        Label("СТАТУС")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            STATUSES.forEach { (key, label) ->
                val active = o.status == key
                Text(
                    label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    color = if (active) C.Accent else C.Text2,
                    modifier = Modifier.clip(Shape8).background(C.Surface2)
                        .border(2.dp, if (active) C.Accent else C.Border, Shape8)
                        .clickable { if (!active) vm.setStatus(o, key) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Label("ЧАТ З ПОЗИЦІЄЮ")
        ChatBox(o, "admin", vm.sending) { text, done -> vm.sendMessage(o, text, done) }
        Spacer(Modifier.height(14.dp))

        Label("ПОЗИЦІЇ")
        o.items.forEachIndexed { i, item ->
            if (i > 0) Line()
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = item.productId in o.checks,
                    onCheckedChange = { vm.toggleCheck(o, item.productId, it) },
                    colors = checkboxColors(),
                )
                Column(Modifier.weight(1f)) {
                    Text(item.name, color = C.Text, fontSize = 14.sp)
                    if (item.desc.isNotBlank()) Text(item.desc, color = C.Text2, fontSize = 12.sp)
                }
                Text("${item.qty} ${item.unit}", color = C.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (o.archived) BigButton("↩️ Повернути з архіву", kind = "secondary") { vm.setArchived(o, false) }
        else BigButton("📁 В архів", kind = "secondary") { vm.setArchived(o, true) }
    }
}

// ---------------- продукти ----------------

private data class ProductDraft(
    val id: String?, val name: String, val unit: String, val color: String, val active: Boolean,
    val kind: String = "product", val description: String = "",
)

@Composable
private fun AdminProducts(vm: AdminVM) {
    var editing by remember { mutableStateOf<ProductDraft?>(null) }
    var deleting by remember { mutableStateOf<Product?>(null) }
    LaunchedEffect(Unit) { if (vm.products.isEmpty()) vm.loadProducts() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Продукти", color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                SmallButton("+ Додати новий", kind = "primary") { editing = ProductDraft(null, "", "", "none", true) }
            }
        }
        if (vm.products.isEmpty()) item { Empty(if (vm.busy) "Завантаження..." else "Продуктів немає") }
        items(vm.products, key = { it.id }) { p ->
            AdminProductRow(
                p,
                onToggle = { vm.toggleProduct(p) },
                onEdit = { editing = ProductDraft(p.id, p.name, p.unit, p.color, p.active, p.kind, p.description) },
                onDelete = { deleting = p },
            )
        }
    }

    editing?.let { d ->
        ProductDialog(d, onDismiss = { editing = null }) { r ->
            if (r.name.isBlank() || r.unit.isBlank()) vm.toast = "Заповніть всі поля"
            else vm.saveProduct(r.id, r.name.trim(), r.unit.trim(), r.color, r.active, r.kind, r.description.trim()) { editing = null }
        }
    }
    deleting?.let { p ->
        ConfirmDialog("Видалити продукт «${p.name}»?", onDismiss = { deleting = null }) { vm.deleteProduct(p); deleting = null }
    }
}

@Composable
private fun AdminProductRow(p: Product, onToggle: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val (bg, stripe) = when {
        !p.active -> Color(0xFF10141A) to Color(0xFF555555)
        p.color == "green" -> C.GreenBg to C.Green
        p.color == "red" -> C.RedBg to C.Red
        else -> C.Surface to null
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCorner6).background(bg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (stripe != null) Box(Modifier.width(4.dp).fillMaxHeight().background(stripe))
        Checkbox(checked = p.active, onCheckedChange = { onToggle() }, colors = checkboxColors())
        Column(Modifier.weight(1f).padding(vertical = 10.dp).alpha(if (p.active) 1f else .5f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (p.isMenu) MenuBadge()
            }
            if (p.description.isNotBlank()) Text(p.description, color = C.Text2, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("(${p.unit})", color = C.Text2, fontSize = 12.sp)
                if (p.active && p.color == "red") { Spacer(Modifier.width(6.dp)); SkoroportBadge() }
                if (!p.active) {
                    Spacer(Modifier.width(6.dp))
                    Text("ВИМКНЕНО", color = Color.White, fontSize = 10.sp,
                        modifier = Modifier.clip(RoundedCorner6).background(Color(0xFF444444)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        SmallButton("✏️", Modifier.padding(start = 6.dp)) { onEdit() }
        SmallButton("✕", Modifier.padding(horizontal = 8.dp), kind = "danger") { onDelete() }
    }
}

private val RoundedCorner6 = androidx.compose.foundation.shape.RoundedCornerShape(6.dp)

@Composable
private fun ProductDialog(initial: ProductDraft, onDismiss: () -> Unit, onSave: (ProductDraft) -> Unit) {
    var d by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Surface,
        title = { Text(if (initial.id == null) "Додати продукт" else "Редагувати продукт", color = C.Text, fontSize = 18.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("product" to "Продукт", "menu" to "Меню (набір)").forEach { (key, label) ->
                        val sel = d.kind == key
                        Text(
                            label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (sel) C.Accent else C.Text2,
                            modifier = Modifier.clip(Shape8).background(C.Surface2)
                                .border(2.dp, if (sel) C.Accent else C.Border, Shape8)
                                .clickable { d = d.copy(kind = key) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
                AppField(d.name, { d = d.copy(name = it.take(100)) }, if (d.kind == "menu") "Назва, напр. «Меню 2»" else "Назва продукту")
                AppField(d.unit, { d = d.copy(unit = it.take(20)) }, "Одиниця виміру (кг, шт, компл....)")
                AppField(
                    d.description, { d = d.copy(description = it.take(300)) },
                    if (d.kind == "menu") "Склад: Вода 6 бут, сухпай 3 шт, бенз 3 бут." else "Опис (необов'язково)",
                    singleLine = false,
                )
                Label("ВІДМІТКА")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("none" to "Без відмітки", "green" to "Зелений", "red" to "Скоропорт").forEach { (key, label) ->
                        val sel = d.color == key
                        Text(
                            label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = if (sel) C.Accent else C.Text2,
                            modifier = Modifier.clip(Shape8).background(C.Surface2)
                                .border(2.dp, if (sel) C.Accent else C.Border, Shape8)
                                .clickable { d = d.copy(color = key) }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
                Row(Modifier.clickable { d = d.copy(active = !d.active) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = d.active, onCheckedChange = { d = d.copy(active = it) }, colors = checkboxColors())
                    Text("Активний (видно позиціям)", color = C.Text, fontSize = 14.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(d) }) { Text("✓ Зберегти", color = C.Accent, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Відмінити", color = C.Text2) } },
    )
}

@Composable
private fun ConfirmDialog(text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Surface,
        text = { Text(text, color = C.Text, fontSize = 15.sp) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Видалити", color = C.Red, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Скасувати", color = C.Text2) } },
    )
}

// ---------------- налаштування ----------------

@Composable
private fun AdminSettings(vm: AdminVM) {
    var newPin by remember { mutableStateOf("") }
    var newPos by remember { mutableStateOf("") }
    var curPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Pin?>(null) }
    LaunchedEffect(Unit) { if (vm.pins.isEmpty()) { vm.loadPins(); vm.loadDiag() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        SectTitle("Пін-коди позицій (6 цифр)")
        CardBox {
            Text("Додати новий пін-код", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
            AppField(newPin, { s -> newPin = s.filter { it.isDigit() }.take(6) }, "Пін-код (6 цифр)", keyboard = KeyboardType.NumberPassword)
            Spacer(Modifier.height(8.dp))
            AppField(newPos, { newPos = it.take(40) }, "Назва позиції (напр. АЛЬФА-1)")
            Spacer(Modifier.height(10.dp))
            SmallButton("+ Додати", kind = "primary") { vm.addPin(newPin, newPos) { newPin = ""; newPos = "" } }
        }
        Spacer(Modifier.height(12.dp))
        CardBox {
            if (vm.pins.isEmpty()) Empty(if (vm.busy) "Завантаження..." else "Пін-кодів немає")
            vm.pins.forEachIndexed { i, p ->
                if (i > 0) Line()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.pin, color = C.Accent, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text("  →  ${p.id}", color = C.Text, modifier = Modifier.weight(1f))
                    SmallButton("Видалити", kind = "danger") { deleting = p }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        SectTitle("Пароль адміна")
        CardBox {
            AppField(curPass, { curPass = it }, "Поточний пароль", password = true)
            Spacer(Modifier.height(8.dp))
            AppField(newPass, { newPass = it }, "Новий пароль (від 8 символів)", password = true)
            Spacer(Modifier.height(10.dp))
            SmallButton("Змінити пароль", kind = "primary") { vm.changePassword(curPass, newPass) { curPass = ""; newPass = "" } }
            Text("Після зміни інші пристрої адміна вийдуть із системи.", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }

        Spacer(Modifier.height(16.dp))
        SectTitle("Стан сервера і сповіщень")
        CardBox {
            Text(vm.diag.ifEmpty { "Завантаження..." }, color = C.Text, fontSize = 13.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(12.dp))
            SmallButton("🔔 Тестове сповіщення на мої пристрої") { vm.pushTest() }
        }
        Spacer(Modifier.height(24.dp))
        Text("Версія ${BuildConfig.VERSION_NAME}", color = C.Text2, fontSize = 12.sp)
    }

    deleting?.let { p ->
        ConfirmDialog("Видалити пін-код ${p.pin} (${p.id})? Позиція, що ним користується, вийде із системи.", onDismiss = { deleting = null }) {
            vm.deletePin(p); deleting = null
        }
    }
}
