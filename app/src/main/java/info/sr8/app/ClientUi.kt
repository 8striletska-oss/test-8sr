package info.sr8.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.lifecycle.viewmodel.compose.viewModel

/** Автооновлення кожні 30 с, поки застосунок на екрані. */
@Composable
fun AutoRefresh(onTick: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(30_000)
                onTick()
            }
        }
    }
}

@Composable
fun ClientApp(token: String, onBack: () -> Unit) {
    val vm: ClientVM = viewModel(key = "client-$token")
    ToastHost(vm)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refresh(silent = true) }
    AutoRefresh { vm.refresh(silent = true) }
    // Посилання з WhatsApp на замовлення: відкрити його чат, щойно завантажились замовлення.
    LaunchedEffect(DeepLink.orderId, vm.loaded) {
        val id = DeepLink.orderId ?: return@LaunchedEffect
        if (!vm.loaded) return@LaunchedEffect
        (vm.orders + vm.archived).firstOrNull { it.id == id }?.let { vm.openOrderChat(it) }
        DeepLink.orderId = null
    }
    LaunchedEffect(vm) { Push.events.collect { vm.refresh(silent = true) } }
    BackHandler(enabled = vm.screen != ClientScreen.Home) { vm.back() }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 20.dp)) {
        when (vm.screen) {
            ClientScreen.Home -> ClientHome(vm, onBack)
            ClientScreen.Products -> ClientProducts(vm)
            ClientScreen.Confirm -> ClientConfirm(vm)
            ClientScreen.Orders -> ClientOrders(vm)
        }
    }
}

@Composable
private fun ClientHome(vm: ClientVM, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        CardBox {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ПОЗИЦІЯ", color = C.Text2, fontSize = 12.sp, letterSpacing = 1.sp)
                    Text(Session.current?.posId ?: "—", color = C.Accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    val s = Session.current
                    if (s != null && s.phone.isNotEmpty()) {
                        Text((if (s.name.isNotEmpty()) s.name + " · " else "") + formatPhone(s.phone), color = C.Text2, fontSize = 12.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        CardBox {
            Text("АКТИВНІ ЗАМОВЛЕННЯ", color = C.Text2, fontSize = 13.sp, letterSpacing = .5.sp, modifier = Modifier.padding(bottom = 4.dp))
            when {
                !vm.loaded -> Empty("Завантаження...")
                vm.orders.isEmpty() -> Empty("Активних замовлень немає")
                else -> vm.orders.take(3).forEachIndexed { i, o ->
                    if (i > 0) Line()
                    Column(Modifier.fillMaxWidth().clickable { vm.openOrderChat(o) }.padding(vertical = 10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(relativeDate(o.date), color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            StatusBadge(o.status)
                            UnreadBadge(o.unread)
                        }
                        if (o.comment.isNotBlank()) CommentBox("Адмін", o.comment)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        BigButton("📋 Створити замовлення", enabled = !vm.busy) { vm.openProducts() }
        Spacer(Modifier.height(10.dp))
        BigButton("📦 Мої замовлення / Архів", kind = "secondary") { vm.openOrders() }
        Spacer(Modifier.height(32.dp))
        BigButton("← На головну", kind = "secondary") { onBack() }
    }
}

@Composable
private fun ColumnScope.ClientProducts(vm: ClientVM) {
    ScreenHeader("Оберіть продукти", onBack = { vm.back() })
    if (vm.products.isEmpty()) Empty(if (vm.busy) "Завантаження..." else "Продукти не знайдено")
    val menus = vm.products.filter { it.isMenu }
    val plain = vm.products.filter { !it.isMenu }
    LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (menus.isNotEmpty()) {
            item { Label("МЕНЮ") }
            items(menus, key = { it.id }) { p -> ProductRow(p, vm.cart[p.id] ?: 0) { d -> vm.change(p.id, d) } }
            if (plain.isNotEmpty()) item { Label("ПРОДУКТИ") }
        }
        items(plain, key = { it.id }) { p -> ProductRow(p, vm.cart[p.id] ?: 0) { d -> vm.change(p.id, d) } }
    }
    Spacer(Modifier.height(16.dp))
    BigButton("Переглянути список →") { vm.openConfirm() }
}

@Composable
private fun ProductRow(p: Product, qty: Int, onChange: (Int) -> Unit) {
    val (bg, stripe) = when (p.color) {
        "green" -> C.GreenBg to C.Green
        "red" -> C.RedBg to C.Red
        else -> C.Surface to null
    }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(Shape10).background(bg).border(1.dp, C.Border, Shape10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (stripe != null) Box(Modifier.width(5.dp).fillMaxHeight().background(stripe))
        Column(Modifier.weight(1f).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                if (p.isMenu) MenuBadge()
            }
            if (p.color == "red") SkoroportBadge()
            if (p.description.isNotBlank()) Text(p.description, color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
            Text(p.unit, color = C.Text2, fontSize = 12.sp)
        }
        Row(
            Modifier.padding(end = 14.dp).clip(Shape8).background(C.Surface2).border(1.dp, C.Border, Shape8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QtyKey("−") { onChange(-1) }
            Text("$qty", color = C.Accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 36.dp))
            QtyKey("+") { onChange(1) }
        }
    }
}

@Composable
private fun QtyKey(label: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = C.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ColumnScope.ClientConfirm(vm: ClientVM) {
    ScreenHeader("Ваш список", onBack = { vm.back() })
    val chosen = vm.products.filter { (vm.cart[it.id] ?: 0) > 0 }
    LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
        items(chosen, key = { it.id }) { p ->
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = C.Text, fontSize = 15.sp)
                        if (p.description.isNotBlank()) Text(p.description, color = C.Text2, fontSize = 12.sp)
                    }
                    Text("${vm.cart[p.id]} ${p.unit}", color = C.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Line()
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigButton("← Назад", Modifier.weight(1f), kind = "secondary") { vm.back() }
        BigButton(if (vm.busy) "Надсилання..." else "✓ Замовити", Modifier.weight(1f), enabled = !vm.busy) { vm.submit() }
    }
}

@Composable
private fun ClientOrders(vm: ClientVM) {
    ScreenHeader("Історія замовлень", onBack = { vm.back() })
    SubTabs(listOf("Активні", "Архів"), if (vm.showArchive) 1 else 0) { vm.showArchive = it == 1 }
    val list = if (vm.showArchive) vm.archived else vm.orders
    if (list.isEmpty()) {
        Empty(if (!vm.loaded) "Завантаження..." else if (vm.showArchive) "Архів порожній" else "Активних замовлень немає")
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(vm.openChat, vm.showArchive) {
        val i = list.indexOfFirst { it.id == vm.openChat }
        if (i >= 0) listState.animateScrollToItem(i)
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { o ->
            CardBox(padding = 14) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(relativeDate(o.date), color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    StatusBadge(o.status)
                }
                Text(
                    o.items.joinToString(", ") { "${it.name} ${it.qty}${it.unit}" },
                    color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
                )
                val open = vm.openChat == o.id
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallButton(
                        "💬 " + when {
                            open -> "Згорнути чат"
                            o.messages.isNotEmpty() -> "Чат (${o.messages.size})"
                            else -> "Написати адміну"
                        }
                    ) { vm.toggleChat(o) }
                    UnreadBadge(o.unread)
                }
                if (open) {
                    Spacer(Modifier.height(10.dp))
                    Line()
                    Spacer(Modifier.height(10.dp))
                    ChatBox(o, "client", vm.sending) { text, done -> vm.sendMessage(o, text, done) }
                }
            }
        }
    }
}
