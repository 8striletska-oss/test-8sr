package info.sr8.app

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDateTime

/** Розділи застосунку 8СР. */
enum class Module { Home, Supply, Missions, Learning, Board, Info }

object Nav {
    var module by mutableStateOf(Module.Home)
}

/** Вийти з облікового запису: сесія на сервері закривається, застосунок повертається до входу. */
fun logoutEverywhere() {
    val s = Session.current ?: return
    Session.clear()
    Nav.module = Module.Home
    CoroutineScope(Dispatchers.IO).launch {
        try { Api.request(if (s.role == "admin") "admin.php" else "client.php", "logout", JSONObject(), s.token) } catch (_: Exception) {}
    }
}

@Composable
fun Shell(session: SessionData) {
    // Посилання з WhatsApp на замовлення відкриває Постачання.
    LaunchedEffect(DeepLink.orderId) { if (DeepLink.orderId != null) Nav.module = Module.Supply }
    BackHandler(enabled = Nav.module != Module.Home) { Nav.module = Module.Home }
    val home = { Nav.module = Module.Home }
    when (Nav.module) {
        Module.Home -> HomeScreen(session)
        Module.Supply -> if (session.role == "admin") AdminApp(session.token, home) else ClientApp(session.token, home)
        Module.Missions -> MissionsScreen(home)
        Module.Learning -> LearningScreen(home)
        Module.Board -> BoardScreen(session, home)
        Module.Info -> InfoScreen(session, home)
    }
}

/** Короткий стан Постачання для картки на головному екрані. */
class HomeVM(app: Application) : BaseVM(app) {
    var loaded by mutableStateOf(false)
    var active by mutableStateOf(0)
    var unread by mutableStateOf(0)
    var recent by mutableStateOf<List<Order>>(emptyList())

    fun load() = call(silent = true) {
        val r = if (Session.current?.role == "admin") Api.admin("orders") else Api.client("my_orders")
        val list = r.optJSONArray("orders").objects().map(::parseOrder)
        active = list.size
        unread = list.sumOf { it.unread }
        recent = list.take(2)
        loaded = true
    }
}

fun initials(name: String): String =
    name.split(' ', '«', '»').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "8" }

fun plural(n: Int, one: String, few: String, many: String): String {
    val a = n % 10; val b = n % 100
    return if (a == 1 && b != 11) one else if (a in 2..4 && (b < 12 || b > 14)) few else many
}

@Composable
fun HomeScreen(session: SessionData) {
    val vm: HomeVM = viewModel(key = "home-${session.token}")
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.load() }
    AutoRefresh { vm.load() }
    val name = session.name.ifBlank { "користувач" }
    val roleText = if (session.role == "admin") "адмін Постачання" else "позиція в Постачанні"
    val days = Duration.between(LocalDateTime.now(), Missions.next.start).toDays()
    val boardNew = BoardStore.newCount()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(C.Accent), contentAlignment = Alignment.Center) {
                Text("8СР", color = C.Bg, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Добрий день,", color = C.Text2, fontSize = 13.sp)
                Text(name, color = C.Text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(C.Surface2).border(1.dp, C.Border, RoundedCornerShape(22.dp))
                    .clickable { Nav.module = Module.Info },
                contentAlignment = Alignment.Center,
            ) { Text(initials(name), color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
        }
        Text(
            listOf(session.posId.ifBlank { null }, roleText, formatPhone(session.phone).ifBlank { null }).filterNotNull().joinToString(" · "),
            color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )

        // Постачання
        HomeCard(Module.Supply, "📦", Color(0xFF2A2010), "Постачання", badge = vm.unread) {
            Text(
                if (!vm.loaded) "Завантаження…" else
                    "${vm.active} ${plural(vm.active, "активне замовлення", "активні замовлення", "активних замовлень")}" +
                        if (vm.unread > 0) " · ${vm.unread} ${plural(vm.unread, "нове повідомлення", "нові повідомлення", "нових повідомлень")}" else "",
                color = C.Text2, fontSize = 13.sp,
            )
            if (vm.recent.isNotEmpty()) StatusChips(vm.recent)
        }
        Spacer(Modifier.height(12.dp))

        // Місії
        Column(
            Modifier.fillMaxWidth().clip(Shape14).background(C.Surface).border(1.dp, C.Border, Shape14).clickable { Nav.module = Module.Missions },
        ) {
            MiniMap()
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBox("🗺", Color(0xFF142A1C))
                Spacer(Modifier.size(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Місії / Мапа", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Наступна: ${Missions.next.group} · ${Missions.next.shortWhen}", color = C.Text2, fontSize = 13.sp)
                }
                if (days >= 0) Pill(if (days == 0L) "сьогодні" else "через $days дн.", C.Accent, Color(0xFF2A2010))
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallCard(Module.Learning, "🎓", Color(0xFF102040), "Навчання", "${Lessons.done} з ${Lessons.all.size} уроків", Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(C.Surface2)) {
                    Box(Modifier.fillMaxWidth(Lessons.done.toFloat() / Lessons.all.size).height(6.dp).background(C.Blue))
                }
            }
            SmallCard(Module.Board, "📋", Color(0xFF3A2410), "Дошка",
                if (boardNew > 0) "$boardNew ${plural(boardNew, "нове оголошення", "нові оголошення", "нових оголошень")}" else "Нового немає",
                Modifier.weight(1f), badge = boardNew) {}
        }
        Spacer(Modifier.height(12.dp))
        HomeCard(Module.Info, "👤", C.Surface2, "Інфо") {
            Text("Профіль, доступи, вихід", color = C.Text2, fontSize = 13.sp)
        }
        Text("8СР · тестова версія ${BuildConfig.VERSION_NAME}", color = C.Text2, fontSize = 12.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp))
    }
}

val Shape14 = RoundedCornerShape(14.dp)

@Composable
fun IconBox(icon: String, bg: Color) {
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        Text(icon, fontSize = 22.sp)
    }
}

@Composable
fun Pill(text: String, fg: Color, bg: Color) {
    Text(text, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp))
}

@Composable
fun RoleChip(text: String) = Pill(text, C.Accent, Color(0xFF2A2010))

@Composable
private fun HomeCard(target: Module, icon: String, iconBg: Color, title: String, badge: Int = 0, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(Shape14).background(C.Surface).border(1.dp, C.Border, Shape14).clickable { Nav.module = target }.padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        IconBox(icon, iconBg)
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                UnreadBadge(badge)
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
    }
}

@Composable
private fun SmallCard(target: Module, icon: String, iconBg: Color, title: String, sub: String, modifier: Modifier, badge: Int = 0, extra: @Composable () -> Unit) {
    Column(
        modifier.clip(Shape14).background(C.Surface).border(1.dp, C.Border, Shape14).clickable { Nav.module = target }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) { IconBox(icon, iconBg); Spacer(Modifier.weight(1f)); UnreadBadge(badge) }
        Text(title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = C.Text2, fontSize = 13.sp)
        extra()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusChips(orders: List<Order>) {
    FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        orders.forEach { o ->
            val (bg, fg) = statusColors(o.status)
            Pill("${o.posId} · ${statusLabel(o.status)}", fg, bg)
        }
    }
}

/** Смужка мапи на картці «Місії». */
@Composable
private fun MiniMap() {
    Canvas(Modifier.fillMaxWidth().height(64.dp).background(Color(0xFF1A2A20))) {
        val w = size.width; val h = size.height
        val band = Path().apply { moveTo(0f, h * 0.62f); cubicTo(w * 0.2f, h * 0.3f, w * 0.35f, h * 0.8f, w * 0.5f, h * 0.53f); cubicTo(w * 0.7f, h * 0.2f, w * 0.85f, h * 0.15f, w, h * 0.44f) }
        drawPath(band, Color(0xFF2F4A38), style = Stroke(width = 10.dp.toPx()))
        val route = Path().apply { moveTo(w * 0.2f, h * 0.69f); lineTo(w * 0.43f, h * 0.47f); lineTo(w * 0.66f, h * 0.34f); lineTo(w * 0.83f, h * 0.4f) }
        drawPath(route, C.Accent, style = Stroke(width = 2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))))
        drawCircle(C.Accent, 6.dp.toPx(), Offset(w * 0.2f, h * 0.69f))
        drawCircle(C.Blue, 6.dp.toPx(), Offset(w * 0.83f, h * 0.4f))
    }
}
