package info.sr8.app

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Тестові місії (поки вигадані, без сервера). */
data class Mission(val group: String, val from: String, val start: LocalDateTime) {
    val shortWhen: String get() = start.format(DateTimeFormatter.ofPattern("dd.MM 'о' HH:mm"))
    val fullWhen: String get() = start.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
}

object Missions {
    val list = listOf(
        Mission("ЗУБР", "ОЛЬХА", LocalDateTime.of(2026, 12, 22, 12, 35)),
        Mission("ГРАНІТ", "ДНІСТЕР", LocalDateTime.of(2026, 12, 24, 7, 10)),
    )
    val next get() = list.first()
    val crew = listOf("Грім (старший)", "Сокіл", "Тур", "Лис", "Барс", "Кедр")
    val steps = listOf(
        "11:50" to "Збір на позиції ОЛЬХА",
        "12:35" to "Вихід групи",
        "13:40" to "Точка збору «Криниця»",
        "15:10" to "Прибуття на ДНІСТЕР",
        "15:30" to "Заміна групи ГРАНІТ",
        "23.12" to "ГРАНІТ повертається на ОЛЬХА",
    )
    val checks = listOf(
        "Зв'язок: рації заряджені, частоти звірені" to true,
        "Вода на 2 доби" to true,
        "Сухпай на 2 доби" to true,
        "Бензин для генератора на ДНІСТЕР" to false,
    )
    val chat = mutableStateListOf(
        Message("client", "Вихід о 12:35, без змін?", "2026-12-15 09:12:00", "Грім"),
        Message("admin", "Так. Бензин підвеземо 21.12.", "2026-12-15 09:20:00", "Вітер"),
    )
}

@Composable
fun MissionsScreen(onBack: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf(0) }
    val m = Missions.list[selected]
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF15201A))) {
        val density = LocalDensity.current
        val full = maxHeight
        val snaps = remember(full) { with(density) { listOf(150.dp.toPx(), 430.dp.toPx(), (full - 70.dp).toPx()) } }
        val sheet = remember(full) { Animatable(snaps[0]) }
        val scope = rememberCoroutineScope()

        MapCanvas()

        // Верхня панель: назад і перемикач місій.
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SquareButton("←", onClick = onBack)
            Missions.list.forEachIndexed { i, x ->
                val on = i == selected
                Text(
                    "${x.group} · ${x.start.format(DateTimeFormatter.ofPattern("dd.MM"))}",
                    color = if (on) C.Bg else C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) C.Accent else C.Surface)
                        .border(1.dp, if (on) C.Accent else C.Border, RoundedCornerShape(18.dp))
                        .clickable { selected = i }.padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
        // Масштаб (на тесті кнопки нічого не роблять).
        Column(Modifier.align(Alignment.TopEnd).padding(top = 150.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SquareButton("+") {}
            SquareButton("−") {}
        }

        // Нижня панель: тягнути або натискати на ручку.
        val heightDp = with(density) { sheet.value.toDp() }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(heightDp)
                .shadow(16.dp, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(C.Surface),
        ) {
            Box(
                Modifier.fillMaxWidth().height(32.dp)
                    .pointerInput(snaps) {
                        detectVerticalDragGestures(
                            onDragEnd = { scope.launch { sheet.animateTo(snaps.minBy { kotlin.math.abs(it - sheet.value) }) } },
                        ) { _, dy -> scope.launch { sheet.snapTo((sheet.value - dy).coerceIn(snaps[0] - 40f, snaps[2])) } }
                    }
                    .clickable {
                        val i = snaps.indexOfFirst { kotlin.math.abs(it - sheet.value) < 2f }
                        scope.launch { sheet.animateTo(snaps[(i + 1) % snaps.size]) }
                    },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(44.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF484F58))) }
            MissionDetails(m)
        }
    }
}

@Composable
private fun SquareButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface).border(1.dp, C.Border, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MissionDetails(m: Mission) {
    val days = java.time.Duration.between(LocalDateTime.now(), m.start).toDays()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Заплановано", C.Accent, Color(0xFF2A2010))
            if (days >= 0) Text(if (days == 0L) "сьогодні" else "через $days дн.", color = C.Text2, fontSize = 12.sp)
        }
        Text("${m.group} виходить з позиції ${m.from} ${m.fullWhen}", color = C.Text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
            lineHeight = 24.sp, modifier = Modifier.padding(top = 8.dp))

        Section("ГРУПА")
        Text("${m.group} · ${Missions.crew.size} осіб · старший «Грім»", color = C.Text, fontSize = 14.sp)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Missions.crew.forEach { Pill(it, C.Text, C.Surface2) }
        }

        Section("МАРШРУТ")
        Text("${m.from} → т. збору «Криниця» → ДНІСТЕР", color = C.Text, fontSize = 14.sp)
        Text("4,2 км · близько 2 год 35 хв пішки", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))

        Section("ЕТАПИ")
        Missions.steps.forEach { (t, what) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                Text(t, color = C.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 52.dp))
                Text(what, color = C.Text, fontSize = 14.sp)
            }
            Line()
        }

        Section("ЧЕК-ЛИСТ ПЕРЕД ВИХОДОМ")
        Missions.checks.forEach { (what, ok) ->
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(if (ok) Color(0xFF1A3A1A) else Color(0xFF3A1C1C)), contentAlignment = Alignment.Center) {
                    Text(if (ok) "✓" else "!", color = if (ok) C.Green else C.Red, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.size(10.dp))
                Text(what, color = C.Text, fontSize = 14.sp)
            }
        }
        Text("Замовити бензин у Постачанні →", color = C.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 6.dp).clickable { Nav.module = Module.Supply }.padding(vertical = 8.dp))

        Section("УМОВИ (ОРІЄНТОВНО)")
        Text("Схід 07:52 · захід 15:58 · −3°, сніг", color = C.Text, fontSize = 14.sp)

        Section("ЧАТ МІСІЇ")
        val order = Order(id = "mission", posId = m.group, items = emptyList(), status = "", date = "", checks = emptyList(),
            comment = "", archived = false, messages = Missions.chat.toList())
        ChatBox(order, "admin", sending = false) { text, done ->
            val me = Session.current?.name?.ifBlank { null } ?: "Я"
            Missions.chat.add(Message("admin", text, LocalDateTime.now().toString().replace('T', ' ').take(19), me))
            done()
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, color = C.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp))
}

/** Умовна мапа (лише для тесту): ліс, річка, дороги, позиції, маршрут. Координати — у сітці 390×844. */
@Composable
private fun MapCanvas() {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxSize()) {
        val sx = size.width / 390f; val sy = size.height / 844f
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
        fun path(block: Path.() -> Unit) = Path().apply(block)
        fun Path.m(x: Float, y: Float) = moveTo(x * sx, y * sy)
        fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x: Float, y: Float) = cubicTo(x1 * sx, y1 * sy, x2 * sx, y2 * sy, x * sx, y * sy)
        fun Path.l(x: Float, y: Float) = lineTo(x * sx, y * sy)
        val forest = Color(0xFF1B2A20)
        drawPath(path { m(-20f, 120f); c(60f, 90f, 120f, 170f, 200f, 140f); c(280f, 110f, 330f, 60f, 420f, 100f); l(420f, 260f); c(330f, 230f, 260f, 300f, 180f, 280f); c(100f, 260f, 40f, 230f, -20f, 260f); close() }, forest)
        drawPath(path { m(-20f, 520f); c(80f, 480f, 150f, 560f, 240f, 530f); c(330f, 500f, 360f, 470f, 420f, 500f); l(420f, 640f); c(330f, 620f, 250f, 690f, 150f, 660f); c(60f, 640f, 20f, 610f, -20f, 640f); close() }, forest)
        drawPath(path { m(-20f, 400f); c(70f, 380f, 120f, 440f, 200f, 420f); c(280f, 400f, 330f, 360f, 420f, 390f) }, Color(0xFF1F3A4A), style = Stroke(16f * sx))
        listOf(64f, 200f, 590f, 720f).forEach { y ->
            drawPath(path { m(-20f, y); c(80f, y - 14f, 150f, y + 16f, 240f, y - 4f); c(330f, y - 20f, 370f, y - 10f, 420f, y - 6f) }, Color(0xFF24382B), style = Stroke(1.5f * sx))
        }
        drawPath(path { m(40f, -10f); l(90f, 300f); l(70f, 520f); l(110f, 860f) }, Color(0xFF3A3F36), style = Stroke(5f * sx))
        drawPath(path { m(-10f, 300f); l(150f, 310f); l(330f, 250f); l(420f, 240f) }, Color(0xFF3A3F36), style = Stroke(3f * sx))
        for (i in 1..5) drawLine(Color(0x0FFFFFFF), p(0f, i * 140f), p(390f, i * 140f))
        for (i in 1..2) drawLine(Color(0x0FFFFFFF), p(i * 130f, 0f), p(i * 130f, 844f))
        drawPath(path { m(96f, 470f); l(150f, 400f); l(215f, 330f); l(280f, 255f) }, C.Accent,
            style = Stroke(3f * sx, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * sx, 6f * sx))))
        marker(p(96f, 470f), C.Accent, 11f * sx)
        rotate(45f, p(215f, 330f)) { drawRect(C.Text, topLeft = p(207f, 322f), size = androidx.compose.ui.geometry.Size(16f * sx, 16f * sx)) }
        marker(p(280f, 255f), C.Blue, 11f * sx)
        drawCircle(C.Text2, 8f * sx, p(300f, 560f))
        drawCircle(C.Text2, 8f * sx, p(190f, 150f))
        label(measurer, "ОЛЬХА", p(112f, 474f), C.Text)
        label(measurer, "т. збору «Криниця»", p(232f, 338f), C.Text)
        label(measurer, "ДНІСТЕР", p(296f, 228f), C.Text)
        label(measurer, "САКУРА", p(314f, 553f), C.Text2)
        label(measurer, "КРОПИВА", p(204f, 143f), C.Text2)
    }
}

private fun DrawScope.marker(c: Offset, color: Color, r: Float) {
    drawCircle(color, r, c)
    drawCircle(C.Bg, r * 0.36f, c)
}

private fun DrawScope.label(m: TextMeasurer, text: String, at: Offset, color: Color) {
    drawText(m, text, at, style = TextStyle(color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold))
}
