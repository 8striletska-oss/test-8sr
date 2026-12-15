package info.sr8.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/* ============================ Вхід у розділ ============================ */

@Composable
fun MissionsScreen(onBack: () -> Unit) {
    val viewer = MissionStore.viewAs
    val list = MissionStore.visibleFor(viewer)
    val m = list.firstOrNull { it.id == MissionStore.selectedId } ?: list.firstOrNull()
    when {
        m == null -> Column(Modifier.fillMaxSize().background(C.Bg).padding(16.dp)) {
            MissionTopBar(list, null, onBack)
            Spacer(Modifier.height(40.dp))
            Empty(if (viewer == "admin") "Місій ще немає. Натисніть «+», щоб поставити нову." else "Для вас зараз місій немає.")
        }
        viewer == "admin" && !m.published -> PlannerScreen(m, list, onBack)
        viewer == "admin" -> AdminMissionScreen(m, list, onBack)
        else -> ParticipantScreen(m, viewer, list, onBack)
    }
}

/** Верхня панель: назад, перемикач місій, «+» (адмін), «Дивитись як». */
@Composable
private fun MissionTopBar(list: List<Mission>, current: Mission?, onBack: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val admin = MissionStore.viewAs == "admin"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SquareButton("←", onClick = onBack)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            list.forEach { x ->
                val on = x.id == current?.id
                Text(
                    x.name + " · " + x.dateRange + if (!x.published) " ✎" else "",
                    color = if (on) C.Bg else C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) C.Accent else C.Surface)
                        .border(1.dp, if (on) C.Accent else C.Border, RoundedCornerShape(18.dp))
                        .clickable { MissionStore.selectedId = x.id }.padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
            if (admin) Text("+", color = C.Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(C.Surface).border(1.dp, C.Border, RoundedCornerShape(19.dp))
                    .clickable { MissionStore.newDraft() }.padding(top = 6.dp))
        }
        Box {
            Text(
                if (admin) "Адмін ▾" else MissionStore.viewAs + " ▾",
                color = C.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2010)).clickable { menu = true }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Text("Тест: дивитись як", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                (listOf("admin") + Roster.all).forEach { v ->
                    DropdownMenuItem(text = { Text(if (v == "admin") "Адмін" else v) }, onClick = { MissionStore.viewAs = v; menu = false })
                }
            }
        }
    }
}

@Composable
private fun SquareButton(text: String, color: Color = C.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface).border(1.dp, C.Border, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = color, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
}

/* ============================ Мапа + панель ============================ */

/** Команда панелі: 0 — згорнути, 1 — середина, 2 — розгорнути. n — щоб повторна команда спрацювала. */
data class SheetCmd(val idx: Int, val n: Int)

@Composable
private fun MapSheetLayout(
    cmd: SheetCmd?,
    map: @Composable (bottomPaddingDp: Int) -> Unit,
    overlay: @Composable BoxScope.() -> Unit,
    sheet: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF15201A))) {
        val density = LocalDensity.current
        val full = maxHeight
        val snaps = remember(full) { with(density) { listOf(150.dp.toPx(), (full * 0.47f).toPx(), (full - 64.dp).toPx()) } }
        val anim = remember(full) { Animatable(snaps[1]) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(cmd) { if (cmd != null) anim.animateTo(snaps[cmd.idx.coerceIn(0, 2)]) }

        map((full.value * 0.47f).toInt())
        overlay()

        val heightDp = with(density) { anim.value.toDp() }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(heightDp)
                .shadow(16.dp, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)).background(C.Surface),
        ) {
            Box(
                Modifier.fillMaxWidth().height(28.dp)
                    .pointerInput(snaps) {
                        detectVerticalDragGestures(
                            onDragEnd = { scope.launch { anim.animateTo(snaps.minBy { kotlin.math.abs(it - anim.value) }) } },
                        ) { _, dy -> scope.launch { anim.snapTo((anim.value - dy).coerceIn(snaps[0] - 40f, snaps[2])) } }
                    }
                    .clickable {
                        val i = snaps.indexOfFirst { kotlin.math.abs(it - anim.value) < 2f }
                        scope.launch { anim.animateTo(snaps[(i + 1) % snaps.size]) }
                    },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(44.dp, 5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF484F58))) }
            sheet()
        }
    }
}

/** Перемикач сітки MGRS на мапі. */
@Composable
private fun GridToggle(on: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    Text(
        "MGRS", color = if (on) C.Bg else C.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.width(56.dp).clip(RoundedCornerShape(10.dp)).background(if (on) C.Accent else C.Surface)
            .border(1.dp, if (on) C.Accent else C.Border, RoundedCornerShape(10.dp)).clickable(onClick = onToggle).padding(vertical = 10.dp),
    )
}

/* ============================ Спільні дрібниці ============================ */

@Composable
private fun Sect(title: String) {
    Text(title, color = C.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
}

@Composable
private fun Chip(text: String, on: Boolean, color: Color = C.Accent, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (on) C.Text else C.Text2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(RoundedCornerShape(17.dp)).background(if (on) color.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.dp, if (on) color else C.Border, RoundedCornerShape(17.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
private fun SolidChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (on) C.Bg else C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(if (on) C.Accent else C.Surface2)
            .border(1.dp, if (on) C.Accent else C.Border, RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    )
}

/** Рядок «ключ — значення» для 5W. */
@Composable
private fun W(key: String, value: String, valueColor: Color = C.Text) {
    if (value.isBlank()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(key, color = C.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(78.dp).padding(top = 1.dp))
        Text(value, color = valueColor, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.weight(1f))
    }
}

fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("MGRS", text))
    Toast.makeText(context, "Скопійовано: $text", Toast.LENGTH_SHORT).show()
}

/** Координата MGRS з кнопкою «копіювати». */
@Composable
private fun MgrsLine(p: MPoint) {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
        Text(p.mgrs, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, modifier = Modifier.weight(1f))
        SmallButton("Копіювати") { copyText(ctx, p.mgrs) }
    }
}

private fun statusStyle(kind: String): Pair<Color, Color> = when (kind) {
    "ok" -> C.Green to C.GreenBg
    "delay" -> C.Accent to Color(0xFF2A2010)
    "problem" -> Color(0xFFFF7B72) to C.RedBg
    "move" -> C.Blue to Color(0xFF102040)
    else -> C.Text2 to C.Surface2
}

private fun Mission.arrowFor(mv: MMove, opacity: Float, dashed: Boolean, label: Boolean, badge: Boolean, color: Color = moveColor(mv)): MapArrowUi? {
    val a = pt(mv.from) ?: return null; val b = pt(mv.to) ?: return null
    val sameBefore = moves.takeWhile { it.id != mv.id }.count { it.from == mv.from && it.to == mv.to }
    return MapArrowUi(
        mv.id, a.lat, a.lon, b.lat, b.lon, color, opacity, dashed,
        label = if (label) wrapNames(mv.who) else null,
        sub = "${mv.depart.label}${mv.arriveBy?.let { " → до ${it.hhmm}" } ?: ""}",
        badge = if (badge) mv.who.size else null,
        bend = 0.28 + sameBefore * 0.18,
    )
}

private fun wrapNames(names: List<String>, max: Int = 18): List<String> {
    val out = mutableListOf<String>(); var cur = ""
    names.forEach { n -> val s = if (cur.isEmpty()) n else "$cur · $n"; if (s.length > max && cur.isNotEmpty()) { out += cur; cur = n } else cur = s }
    if (cur.isNotEmpty()) out += cur
    return out.ifEmpty { listOf("хто?") }
}

/* ============================ Адмін: перебіг місії ============================ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminMissionScreen(m: Mission, list: List<Mission>, onBack: () -> Unit) {
    val cur = m.currentStage
    var stageView by remember(m.id) { mutableStateOf(if (m.finished) 0 else cur) }
    var grid by remember { mutableStateOf(false) }
    var sel by remember(m.id) { mutableStateOf(setOf<String>()) }

    MapSheetLayout(
        cmd = null,
        map = { pad ->
            val pts = m.points.map { MapPointUi(it.id, it.name, it.lat, it.lon, it.type) }
            val arrows = m.moves.mapNotNull { mv ->
                when {
                    stageView == 0 -> m.arrowFor(mv, 0.9f, false, label = false, badge = true)
                    mv.stage < stageView -> m.arrowFor(mv, 0.3f, false, label = false, badge = false)
                    mv.stage == stageView -> m.arrowFor(mv, 1f, false, label = true, badge = false)
                    else -> m.arrowFor(mv, 0.55f, true, label = false, badge = false)
                }
            }
            val rings = m.meetings.filter { stageView == 0 || it.meetStage == stageView }.map { MapRingUi(it.lat, it.lon, MeetColor) }
            MissionMap(pts, arrows, rings, fitKey = m.id, showGrid = grid, bottomPaddingDp = pad, onMapClick = null, onPointClick = null, modifier = Modifier.fillMaxSize())
        },
        overlay = {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                MissionTopBar(list, m, onBack)
                Spacer(Modifier.height(8.dp))
                GridToggle(grid) { grid = !grid }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m.finished) Pill("Виконано", C.Green, C.GreenBg) else Pill("Йде · етап $cur з ${m.stages.size}", C.Green, C.GreenBg)
                Text("${m.now.label} · ${m.participants.size} осіб", color = C.Text2, fontSize = 12.sp)
            }
            // Етапи
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SolidChip("Всі", stageView == 0) { stageView = 0 }
                m.stages.forEach { s ->
                    val mark = if (m.stageDone(s)) " ✓" else if (s == cur) " ●" else ""
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (stageView == s) C.Accent else C.Surface2)
                            .border(1.dp, if (stageView == s) C.Accent else C.Border, RoundedCornerShape(10.dp)).clickable { stageView = s }.padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("$s$mark", color = if (stageView == s) C.Bg else C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(m.stageName(s), color = if (stageView == s) C.Bg else C.Text2, fontSize = 10.sp)
                    }
                }
            }
            // 5W етапу
            if (stageView == 0) {
                Text("Усі переміщення місії. Цифра на стрілці — кількість людей.", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            } else {
                m.moves.filter { it.stage == stageView }.forEach { mv -> MoveCard(m, mv, admin = true) }
                m.meetings.filter { it.meetStage == stageView }.forEach { p -> MeetCard(m, p) }
            }

            Sect("ШКАЛА ЧАСУ")
            Timeline(m)

            Sect("ЛЮДИ І ГРУПИ")
            Text("Позначте кількох і натисніть «Група» — статус будь-кого стане спільним для всіх у групі.", color = C.Text2, fontSize = 12.sp, lineHeight = 16.sp)
            val order = m.participants.map { m.groupOf(it) }.distinct()
            order.forEach { g ->
                val members = m.members(g).filter { it in m.participants }
                val st = m.statusOf(g)
                val col = m.groupColor(g)
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(4.dp, 16.dp).background(col))
                    Text(if (members.size > 1) "ГРУПА · ${members.size}" else "ОКРЕМО", color = col, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    if (st != null) { val (fg, bg) = statusStyle(st.kind); Pill(st.text, fg, bg) }
                }
                if (st != null) Text("${st.by} · ${st.at.label}", color = C.Text2, fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp, top = 2.dp))
                members.forEach { cs ->
                    val on = cs in sel
                    Row(
                        Modifier.fillMaxWidth().clickable { sel = if (on) sel - cs else sel + cs }.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (on) C.Accent else Color.Transparent).border(1.5.dp, if (on) C.Accent else Color(0xFF484F58), RoundedCornerShape(5.dp)),
                            contentAlignment = Alignment.Center) { if (on) Text("✓", color = C.Bg, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
                        Spacer(Modifier.width(10.dp))
                        Text(cs, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        val next = m.stepsOf(cs).firstOrNull { !m.confirms.containsKey(it.key) }
                        Text(next?.let { s -> s.move?.let { "${m.pt(it.from)?.name} → ${m.pt(it.to)?.name}" } ?: "зустріч ${s.meet?.name}" } ?: "виконав",
                            color = C.Text2, fontSize = 12.sp)
                    }
                }
            }
            if (sel.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Обрано: ${sel.size}", color = C.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    SmallButton("Окремо") { regroup(m.id, sel, split = true); sel = emptySet() }
                    SmallButton("Група", kind = "primary") { regroup(m.id, sel, split = false); sel = emptySet() }
                }
            }

            Sect("МЕТА (БАЧИТЕ ЛИШЕ ВИ)")
            Text(m.goal.ifBlank { "—" }, color = C.Text, fontSize = 14.sp, lineHeight = 19.sp)

            Sect("ПОДІЇ")
            m.log.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(e.at.label, color = C.Text2, fontSize = 12.sp, modifier = Modifier.width(74.dp))
                    Text("${e.who} — ${e.what}", color = C.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
                Line()
            }

            Sect("ЧАТ МІСІЇ")
            MissionChat(m, "admin", "Командир")

            Spacer(Modifier.height(18.dp))
            SmallButton("Скинути тестові дані") { MissionStore.reset() }
        }
    }
}

private fun regroup(missionId: String, sel: Set<String>, split: Boolean) = MissionStore.update(missionId) { m ->
    if (split) m.copy(groups = m.groups - sel)
    else {
        val g = MissionStore.newId("g")
        val st = sel.mapNotNull { m.statusOf(m.groupOf(it)) }.maxByOrNull { it.at }
        m.copy(groups = m.groups + sel.associateWith { g }, statuses = if (st != null) m.statuses + (g to st) else m.statuses)
    }
}

/** Картка переміщення з 5W (+ Як). */
@Composable
private fun MoveCard(m: Mission, mv: MMove, admin: Boolean, onClick: (() -> Unit)? = null) {
    val col = m.moveColor(mv)
    val done = m.confirms[mv.id]
    Column(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface2)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(4.dp, 18.dp).background(col))
            Spacer(Modifier.width(8.dp))
            Text("${m.pt(mv.from)?.name} → ${m.pt(mv.to)?.name}", color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (done != null) Pill("✓ ${done.at.hhmm}", C.Green, C.GreenBg)
        }
        Spacer(Modifier.height(6.dp))
        W("ХТО", mv.who.joinToString(" · "))
        W("ЩО", "подія «${mv.event}»")
        W("КОЛИ", "вихід ${mv.depart.label}" + (mv.arriveBy?.let { ", прибути до ${it.label}" } ?: ""))
        W("ДЕ", m.pt(mv.to)?.let { "${it.mgrs}" + if (it.landmark.isNotBlank()) "\n${it.landmark}" else "" } ?: "")
        W("НАВІЩО", mv.task.ifBlank { if (admin) "— не задано" else "" }, if (mv.task.isBlank()) C.Accent else C.Text)
        W("ЯК", listOf(mv.how, mv.comms, mv.signal.takeIf { it.isNotBlank() }?.let { "сигнал: $it" }).filterNotNull().filter { it.isNotBlank() }.joinToString(" · "))
        val fb = m.pt(mv.fallback)
        if (fb != null || mv.fallbackRule.isNotBlank()) W("ЯКЩО ЗРИВ", mv.fallbackRule + (fb?.let { " (запасна: ${it.name})" } ?: ""))
    }
}

@Composable
private fun MeetCard(m: Mission, p: MPoint) {
    val who = m.moves.filter { it.to == p.id }.flatMap { it.who }.distinct()
    val done = m.confirms["meet:" + p.id]
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, MeetColor, RoundedCornerShape(12.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Зустріч на ${p.name}", color = MeetColor, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            if (done != null) Pill("✓ ${done.at.hhmm}", C.Green, C.GreenBg)
        }
        W("ХТО", who.joinToString(" · "))
        W("КОЛИ", p.meetAt?.label ?: "")
        W("ДЕ", p.mgrs + if (p.landmark.isNotBlank()) "\n${p.landmark}" else "")
        Text("Після «Зустрілись» — одна група, статуси спільні.", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Шкала часу: рядок на кожен набір людей, смужки переміщень, ромби зустрічей, лінія «зараз». */
@Composable
private fun Timeline(m: Mission) {
    val measurer = rememberTextMeasurer()
    val rows = m.moves.map { it.who }.distinct()
    if (rows.isEmpty()) { Empty("Переміщень немає"); return }
    val starts = m.moves.map { it.depart.abs }
    val ends = m.moves.map { (it.arriveBy ?: (it.depart + 150)).abs }
    val t0 = (starts.min() / 60) * 60 - 30
    val t1 = ((ends.max() + 59) / 60) * 60 + 30
    val rowH = 34.dp
    Canvas(Modifier.fillMaxWidth().height(rowH * rows.size + 22.dp)) {
        val w = size.width; val rh = rowH.toPx()
        fun x(t: Int) = (t - t0).toFloat() / (t1 - t0) * w
        // Межа днів.
        for (d in 1..m.days + 1) {
            val a = d * 1440
            if (a in t0..t1) {
                drawLine(C.Border, Offset(x(a), 0f), Offset(x(a), size.height - 14.dp.toPx()), 2f)
                drawText(measurer, "Д$d", Offset(x(a) + 3, size.height - 14.dp.toPx()), TextStyle(color = C.Text2, fontSize = 10.sp, fontWeight = FontWeight.Bold))
            }
        }
        var h = (t0 / 180 + 1) * 180
        while (h < t1) {
            if (h % 1440 != 0) drawText(measurer, "%02d".format((h % 1440) / 60), Offset(x(h) - 6, size.height - 14.dp.toPx()), TextStyle(color = C.Text2, fontSize = 10.sp))
            h += 180
        }
        rows.forEachIndexed { i, who ->
            val top = i * rh
            drawText(measurer, who.joinToString(" · "), Offset(0f, top), TextStyle(color = Color(0xFFC9D1D9), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold))
            drawLine(Color(0xFF21262D), Offset(0f, top + rh - 2), Offset(w, top + rh - 2), 1f)
            m.moves.filter { it.who == who }.forEach { mv ->
                val col = m.moveColor(mv)
                val a = x(mv.depart.abs); val b = x((mv.arriveBy ?: (mv.depart + 150)).abs)
                val y = top + 17.dp.toPx(); val bh = 11.dp.toPx()
                val done = m.confirms.containsKey(mv.id)
                when {
                    done -> drawRoundRect(col, Offset(a, y), Size(b - a, bh), CornerRadius(4f))
                    mv.stage == m.currentStage -> {
                        drawRoundRect(col.copy(alpha = 0.35f), Offset(a, y), Size(b - a, bh), CornerRadius(4f))
                        val n = x(m.now.abs).coerceIn(a, b)
                        drawRoundRect(col, Offset(a, y), Size(n - a, bh), CornerRadius(4f))
                    }
                    else -> drawRoundRect(col, Offset(a, y), Size(b - a, bh), CornerRadius(4f), style = Stroke(2f))
                }
                // Зустріч на кінцевій точці.
                val to = m.pt(mv.to)
                if (to != null && to.type == PType.MEET && to.meetAt != null) {
                    val mx = x(to.meetAt.abs); val my = y + bh / 2
                    rotate(45f, Offset(mx, my)) { drawRect(MeetColor, Offset(mx - 5, my - 5), Size(10f, 10f)) }
                }
            }
        }
        val nx = x(m.now.abs)
        if (!m.finished && m.now.abs in t0..t1) drawLine(C.Red, Offset(nx, 0f), Offset(nx, size.height - 16.dp.toPx()), 3f)
    }
}

@Composable
private fun MissionChat(m: Mission, me: String, name: String) {
    val order = Order(id = "mission-" + m.id, posId = m.name, items = emptyList(), status = "", date = "", checks = emptyList(),
        comment = "", archived = false, messages = m.chat)
    ChatBox(order, me, sending = false) { text, done ->
        MissionStore.addChat(m.id, me, name, text); done()
    }
}

/* ============================ Учасник ============================ */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ParticipantScreen(m: Mission, cs: String, list: List<Mission>, onBack: () -> Unit) {
    val steps = m.stepsOf(cs)
    val current = steps.firstOrNull { !m.confirms.containsKey(it.key) }
    val curStage = current?.stage ?: Int.MAX_VALUE
    val g = m.groupOf(cs)
    val status = m.statusOf(g)
    var grid by remember { mutableStateOf(false) }
    val myMoves = steps.mapNotNull { it.move }

    MapSheetLayout(
        cmd = null,
        map = { pad ->
            val ids = (myMoves.flatMap { listOf(it.from, it.to) } + myMoves.mapNotNull { it.fallback }).toSet()
            val curMove = current?.move
            val pts = m.points.filter { it.id in ids }.map {
                val fallbackOnly = myMoves.none { mv -> mv.from == it.id || mv.to == it.id }
                MapPointUi(it.id, if (fallbackOnly) it.name + " (запасна)" else it.name, it.lat, it.lon, it.type,
                    highlight = curMove?.to == it.id || current?.meet?.id == it.id, opacity = if (fallbackOnly) 0.6f else 1f)
            }
            val arrows = myMoves.mapNotNull { mv ->
                when {
                    mv.stage < curStage -> m.arrowFor(mv, 0.3f, false, false, false)
                    mv.id == current?.key -> m.arrowFor(mv, 1f, false, true, false, C.Accent)
                    else -> m.arrowFor(mv, 0.6f, true, false, false)
                }
            }
            val rings = listOfNotNull(current?.meet?.let { MapRingUi(it.lat, it.lon, MeetColor) })
            MissionMap(pts, arrows, rings, fitKey = m.id + cs, showGrid = grid, bottomPaddingDp = pad, onMapClick = null, onPointClick = null, modifier = Modifier.fillMaxSize())
        },
        overlay = {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                MissionTopBar(list, m, onBack)
                Spacer(Modifier.height(8.dp))
                GridToggle(grid) { grid = !grid }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
            val flag = status?.takeIf { it.kind == "delay" || it.kind == "problem" }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    current == null -> Pill("Місію виконано", C.Green, C.GreenBg)
                    flag != null -> { val (fg, bg) = statusStyle(flag.kind); Pill(flag.text, fg, bg) }
                    else -> Pill("Етап ${current.stage} з ${m.stages.size} · зараз", C.Accent, Color(0xFF2A2010))
                }
                Text("ви: $cs", color = C.Text2, fontSize = 12.sp)
            }
            if (current == null) {
                Text("Ви на місці", color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
                Text("Командування бачить відмітку.", color = C.Text2, fontSize = 14.sp)
            } else {
                val mv = current.move
                val title = if (mv != null) "${m.pt(mv.from)?.name} → ${m.pt(mv.to)?.name}" else "Зустріч на ${current.meet?.name}"
                Text(title, color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
                Text(
                    if (mv != null) "Вихід ${mv.depart.label}" + (mv.arriveBy?.let { " · прибути до ${it.label}" } ?: "")
                    else "Час зустрічі: ${current.meet?.meetAt?.label ?: "—"}",
                    color = Color(0xFFC9D1D9), fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(14.dp))
                val btn = if (mv != null) "${mv.event} · ${m.pt(mv.to)?.name}" else "Зустрілись"
                BigButton(btn) { MissionStore.confirm(m.id, cs, current) }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlagButton("Затримка", C.Accent, Color(0xFF2A2010), Modifier.weight(1f)) { MissionStore.setFlag(m.id, cs, "delay", "Затримка") }
                    FlagButton("Проблема", Color(0xFFFF7B72), C.RedBg, Modifier.weight(1f)) { MissionStore.setFlag(m.id, cs, "problem", "Проблема") }
                }
                if (flag != null) {
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(10.dp)).background(C.Surface2).padding(12.dp)) {
                        Text("${flag.text} — відмітив ${flag.by} о ${flag.at.hhmm}. Статус спільний для всієї групи, командування його бачить. Напишіть у чат подробиці.",
                            color = C.Text, fontSize = 13.sp, lineHeight = 18.sp)
                        Spacer(Modifier.height(8.dp))
                        SmallButton("Все гаразд, рухаємось") { MissionStore.setFlag(m.id, cs, "move", "Рухаємось далі") }
                    }
                }

                // 5W поточного кроку.
                if (mv != null) {
                    Sect("НАВІЩО")
                    Text(mv.task.ifBlank { "—" }, color = C.Text, fontSize = 15.sp, lineHeight = 20.sp)
                    Sect("ДЕ")
                    m.pt(mv.to)?.let { p ->
                        Text(p.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        MgrsLine(p)
                        if (p.landmark.isNotBlank()) Text("Орієнтир: ${p.landmark}", color = Color(0xFFC9D1D9), fontSize = 13.sp)
                    }
                    Sect("ЯК")
                    W("РУХ", mv.how)
                    W("ЗВ'ЯЗОК", mv.comms)
                    W("СИГНАЛ", mv.signal)
                    if (mv.fallbackRule.isNotBlank() || mv.fallback != null) {
                        Sect("ЯКЩО ЗРИВ")
                        Text(mv.fallbackRule.ifBlank { "Відходите на запасну точку." }, color = C.Text, fontSize = 14.sp, lineHeight = 19.sp)
                        m.pt(mv.fallback)?.let { p ->
                            Text("Запасна: ${p.name}", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                            MgrsLine(p)
                        }
                    }
                } else current.meet?.let { p ->
                    Sect("ДЕ")
                    Text(p.name, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    MgrsLine(p)
                    if (p.landmark.isNotBlank()) Text("Орієнтир: ${p.landmark}", color = Color(0xFFC9D1D9), fontSize = 13.sp)
                }
            }

            Sect("МОЯ ГРУПА · ${m.members(g).size}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                m.members(g).forEach { n -> if (n == cs) Pill("$n (ви)", C.Accent, Color(0xFF2A2010)) else Pill(n, C.Text, C.Surface2) }
            }
            Text("Статус спільний: відмітка будь-кого з групи зараховується всім.", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))

            // Наступна зустріч.
            steps.firstOrNull { it.meet != null && !m.confirms.containsKey(it.key) }?.meet?.let { p ->
                val others = m.moves.filter { it.to == p.id }.flatMap { it.who }.distinct().filter { m.groupOf(it) != g }
                if (others.isNotEmpty()) {
                    Sect("ЗУСТРІЧ НА ${p.name}")
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, MeetColor, RoundedCornerShape(12.dp)).padding(12.dp)) {
                        Text("${p.meetAt?.label ?: ""} вас зустрічають: ${others.joinToString(" · ")}", color = C.Text, fontSize = 14.sp, lineHeight = 19.sp)
                        Text("Після «Зустрілись» ви — одна група.", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }

            Sect("МОЇ ЕТАПИ")
            steps.forEach { s ->
                val done = m.confirms[s.key]
                val isCur = s.key == current?.key
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(if (done != null) C.GreenBg else if (isCur) C.Accent else C.Surface2),
                        contentAlignment = Alignment.Center,
                    ) { Text(if (done != null) "✓" else "${s.stage}", color = if (done != null) C.Green else if (isCur) C.Bg else C.Text2, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        val what = s.move?.let { "${m.pt(it.from)?.name} → ${m.pt(it.to)?.name}" } ?: "Зустріч на ${s.meet?.name}"
                        Text(what, color = C.Text, fontSize = 14.sp, fontWeight = if (isCur) FontWeight.ExtraBold else FontWeight.Medium)
                        val sub = when {
                            done != null -> "Виконано · ${done.at.label} (${done.by})"
                            s.move != null -> "Вихід ${s.move.depart.label}" + (s.move.arriveBy?.let { ", до ${it.hhmm}" } ?: "")
                            else -> s.meet?.meetAt?.label ?: ""
                        }
                        Text(sub, color = C.Text2, fontSize = 12.sp)
                    }
                }
                Line()
            }

            if (m.checklist.isNotEmpty()) {
                Sect("ЧЕК-ЛИСТ")
                m.checklist.forEach { Text("✓  $it", color = C.Text, fontSize = 14.sp, modifier = Modifier.padding(vertical = 3.dp)) }
            }

            Sect("ЧАТ З КОМАНДУВАННЯМ")
            MissionChat(m, "client", cs)
        }
    }
}

@Composable
private fun FlagButton(text: String, fg: Color, bg: Color, modifier: Modifier, onClick: () -> Unit) {
    Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(12.dp)).background(bg).border(1.dp, fg.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp))
}

/* ============================ Постановка (адмін, чернетка) ============================ */

/** Чернетка переміщення у формі. */
data class MoveDraft(
    val id: String?, val from: String, val to: String, val who: List<String>, val stage: Int,
    val day: Int, val time: String, val arriveDay: Int, val arriveTime: String, val event: String,
    val task: String, val how: String, val comms: String, val signal: String, val fallback: String?, val fallbackRule: String,
)

private fun MMove.toDraft() = MoveDraft(id, from, to, who, stage, depart.day, depart.hhmm, arriveBy?.day ?: depart.day, arriveBy?.hhmm ?: "",
    event, task, how, comms, signal, fallback, fallbackRule)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannerScreen(m: Mission, list: List<Mission>, onBack: () -> Unit) {
    var mode by remember(m.id) { mutableStateOf("view") }       // view / point / move
    var pick by remember(m.id) { mutableStateOf<String?>(null) }
    var draft by remember(m.id) { mutableStateOf<MoveDraft?>(null) }
    var tab by remember(m.id) { mutableStateOf(3) }
    var stageView by remember(m.id) { mutableStateOf(0) }
    var grid by remember { mutableStateOf(false) }
    var cmd by remember { mutableStateOf<SheetCmd?>(null) }
    var n by remember { mutableStateOf(0) }
    fun sheet(i: Int) { n++; cmd = SheetCmd(i, n) }
    val issues = m.check()
    val errs = issues.count { it.level == "err" }

    MapSheetLayout(
        cmd = cmd,
        map = { pad ->
            val pts = m.points.map { MapPointUi(it.id, it.name, it.lat, it.lon, it.type, highlight = it.id == pick || it.id == draft?.from || it.id == draft?.to) }
            val arrows = m.moves.mapNotNull { mv ->
                if (mv.id == draft?.id) null
                else when {
                    stageView == 0 -> m.arrowFor(mv, 0.9f, false, false, true)
                    mv.stage == stageView -> m.arrowFor(mv, 1f, false, true, false)
                    else -> m.arrowFor(mv, 0.3f, false, false, false)
                }
            } + listOfNotNull(draft?.let { d ->
                val a = m.pt(d.from); val b = m.pt(d.to)
                if (a == null || b == null) null else MapArrowUi("draft", a.lat, a.lon, b.lat, b.lon, C.Accent, 1f, true,
                    wrapNames(d.who), "Д${d.day} ${d.time} · етап ${d.stage}")
            })
            val rings = m.meetings.map { MapRingUi(it.lat, it.lon, MeetColor) }
            MissionMap(
                pts, arrows, rings, fitKey = m.id + m.points.size, showGrid = grid, bottomPaddingDp = pad,
                onMapClick = if (mode == "point") { lat, lon ->
                    val id = MissionStore.newId("p")
                    MissionStore.update(m.id) { it.copy(points = it.points + MPoint(id, "ТОЧКА ${it.points.size + 1}", lat, lon, PType.MID)) }
                    mode = "view"; tab = 1; sheet(1)
                } else null,
                onPointClick = if (mode == "move") { id ->
                    val from = pick
                    if (from == null) pick = id
                    else if (from == id) pick = null
                    else {
                        val maxSt = m.stages.maxOrNull() ?: 0
                        draft = MoveDraft(null, from, id, emptyList(), maxSt + 1, m.days, "09:00", m.days, "", "Прибули", "", "Пішки", "", "", null, "")
                        pick = null; mode = "view"; tab = 3; sheet(2)
                    }
                    Unit
                } else null,
                modifier = Modifier.fillMaxSize(),
            )
        },
        overlay = {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                MissionTopBar(list, m, onBack)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SolidChip("Огляд", mode == "view", Modifier.weight(1f)) { mode = "view"; pick = null }
                    SolidChip("+ Точка", mode == "point", Modifier.weight(1f)) { mode = "point"; pick = null; sheet(0) }
                    SolidChip("+ Рух", mode == "move", Modifier.weight(1f)) { mode = "move"; pick = null; draft = null; sheet(0) }
                    GridToggle(grid) { grid = !grid }
                }
                val hint = when (mode) {
                    "point" -> "Торкніться мапи, де поставити точку"
                    "move" -> if (pick == null) "Оберіть точку ЗВІДКИ" else "Звідки: ${m.pt(pick)?.name} · тепер КУДИ"
                    else -> null
                }
                if (hint != null) Text(hint, color = C.Bg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally).clip(RoundedCornerShape(16.dp)).background(C.Accent).padding(horizontal = 12.dp, vertical = 6.dp))
            }
        },
    ) {
        // Вкладки.
        val tabs = listOf("Основне", "Точки", "Люди", "Рух", "Перевірка")
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            tabs.forEachIndexed { i, t ->
                val on = i == tab
                val label = if (i == 4 && issues.any { it.level != "info" }) "$t·${issues.count { it.level != "info" }}" else t
                Text(label, color = if (on) C.Text else if (i == 4 && errs > 0) C.Red else C.Text2, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(if (on) C.Surface2 else Color.Transparent).clickable { tab = i }.padding(vertical = 10.dp))
            }
        }
        Line()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 28.dp)) {
            Text("Чернетка · учасники не бачать", color = C.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            when (tab) {
                0 -> PlanMain(m)
                1 -> PlanPoints(m) { mode = "point"; sheet(0) }
                2 -> PlanPeople(m)
                3 -> {
                    val d = draft
                    if (d != null) MoveForm(m, d, onChange = { draft = it }, onCancel = { draft = null; sheet(1) }, onSave = { saved ->
                        MissionStore.update(m.id) { mm ->
                            val mv = MMove(
                                saved.id ?: MissionStore.newId("mv"), saved.from, saved.to, saved.who, saved.stage,
                                MTime.parse(saved.day, saved.time) ?: MTime(saved.day, 0),
                                MTime.parse(saved.arriveDay, saved.arriveTime), saved.event, saved.task.trim(), saved.how, saved.comms.trim(), saved.signal.trim(),
                                saved.fallback, saved.fallbackRule.trim(),
                            )
                            mm.copy(moves = if (saved.id == null) mm.moves + mv else mm.moves.map { if (it.id == saved.id) mv else it })
                        }
                        stageView = saved.stage; draft = null; sheet(1)
                    })
                    else {
                        BigButton("+ Переміщення: точка → точка на мапі", kind = "secondary") { mode = "move"; pick = null; sheet(0) }
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SolidChip("Всі", stageView == 0) { stageView = 0 }
                            m.stages.forEach { s -> SolidChip("$s", stageView == s) { stageView = s } }
                        }
                        m.stages.filter { stageView == 0 || it == stageView }.forEach { s ->
                            Sect("ЕТАП $s")
                            m.moves.filter { it.stage == s }.sortedBy { it.depart }.forEach { mv ->
                                MoveCard(m, mv, admin = true) { draft = mv.toDraft(); sheet(2) }
                                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                                    SmallButton("Видалити", kind = "danger") { MissionStore.update(m.id) { it.copy(moves = it.moves.filter { x -> x.id != mv.id }) } }
                                }
                            }
                            m.meetings.filter { it.meetStage == s }.forEach { MeetCard(m, it) }
                        }
                        if (m.moves.isEmpty()) Empty("Переміщень ще немає. Натисніть «+ Рух», потім дві точки на мапі.")
                    }
                }
                4 -> PlanCheck(m, issues) {
                    MissionStore.update(m.id) { mm ->
                        val first = mm.stages.firstOrNull() ?: 1
                        mm.copy(published = true, now = mm.moves.minOfOrNull { it.depart }?.let { it + (-30) } ?: MTime(1, 0),
                            statuses = mm.participants.map { mm.groupOf(it) }.distinct().associateWith { GStatus("wait", "Чекає етапу $first", "адмін", MTime(1, 0)) },
                            log = listOf(LogE(MTime(1, 0), "адмін", "Місію опубліковано, учасникам надіслано push")))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanMain(m: Mission) {
    Sect("НАЗВА")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AppField(m.name, { v -> MissionStore.update(m.id) { it.copy(name = v.uppercase().take(24)) } }, "Назва", Modifier.weight(1f))
        SmallButton("Кодова") {
            val codes = listOf("ГРАНІТ", "ПІВНІЧ", "ЖУРАВЕЛЬ", "КОМПАС", "ОБРІЙ", "КРЕМІНЬ", "ЯВІР", "СТЕП")
            MissionStore.update(m.id) { it.copy(name = codes.random()) }
        }
    }
    Sect("Д1 — ДАТА І ТРИВАЛІСТЬ")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        var dateText by remember(m.id) { mutableStateOf(m.start.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))) }
        AppField(dateText, { v ->
            dateText = v
            runCatching { LocalDate.parse(v.trim(), DateTimeFormatter.ofPattern("dd.MM.yyyy")) }.getOrNull()?.let { d -> MissionStore.update(m.id) { it.copy(start = d) } }
        }, "дд.мм.рррр", Modifier.weight(1f))
        SmallButton("−") { MissionStore.update(m.id) { it.copy(days = (it.days - 1).coerceAtLeast(1)) } }
        Text("${m.days} дн.", color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        SmallButton("+") { MissionStore.update(m.id) { it.copy(days = (it.days + 1).coerceAtMost(7)) } }
    }
    Sect("МЕТА · БАЧИТЕ ЛИШЕ ВИ")
    AppField(m.goal, { v -> MissionStore.update(m.id) { it.copy(goal = v) } }, "Навіщо ця місія", singleLine = false)
    Sect("ЧЕК-ЛИСТ МІСІЇ · БАЧАТЬ УСІ УЧАСНИКИ")
    m.checklist.forEachIndexed { i, t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✓", color = C.Green, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(10.dp))
            Text(t, color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("×", color = C.Text2, fontSize = 20.sp, modifier = Modifier.clickable { MissionStore.update(m.id) { it.copy(checklist = it.checklist.filterIndexed { j, _ -> j != i }) } }.padding(8.dp))
        }
    }
    var item by remember(m.id) { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
        AppField(item, { item = it }, "Новий пункт…", Modifier.weight(1f))
        SmallButton("Додати", kind = "primary") { val t = item.trim(); if (t.isNotEmpty()) { MissionStore.update(m.id) { it.copy(checklist = it.checklist + t) }; item = "" } }
    }
    Spacer(Modifier.height(20.dp))
    SmallButton("Видалити чернетку", kind = "danger") { MissionStore.missions.removeAll { it.id == m.id } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanPoints(m: Mission, onAddOnMap: () -> Unit) {
    Spacer(Modifier.height(10.dp))
    BigButton("+ Поставити точку на мапі", kind = "secondary", onClick = onAddOnMap)
    var mgrsNew by remember(m.id) { mutableStateOf("") }
    var err by remember(m.id) { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        AppField(mgrsNew, { mgrsNew = it; err = false }, "або MGRS: 35U NR 12345 67890", Modifier.weight(1f))
        SmallButton("Додати", kind = "primary") {
            val ll = Mgrs.parse(mgrsNew)
            if (ll == null) err = true else {
                MissionStore.update(m.id) { it.copy(points = it.points + MPoint(MissionStore.newId("p"), "ТОЧКА ${it.points.size + 1}", ll.first, ll.second, PType.MID)) }
                mgrsNew = ""
            }
        }
    }
    if (err) Text("Не схоже на MGRS", color = C.Red, fontSize = 12.sp)
    m.points.forEach { p ->
        Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp)).background(C.Surface2).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppField(p.name, { v -> upPoint(m.id, p.id) { it.copy(name = v.uppercase().take(20)) } }, "Назва", Modifier.weight(1f))
                SmallButton("×", kind = "danger") {
                    MissionStore.update(m.id) { mm -> mm.copy(points = mm.points.filter { it.id != p.id }, moves = mm.moves.filter { it.from != p.id && it.to != p.id }) }
                }
            }
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PType.values().forEach { t ->
                    Chip(t.label, p.type == t, if (t == PType.MEET) MeetColor else C.Text2) {
                        upPoint(m.id, p.id) { it.copy(type = t, meetStage = if (t == PType.MEET && it.meetStage == 0) (m.stages.maxOrNull() ?: 0) + 1 else it.meetStage) }
                    }
                }
            }
            Text("MGRS", color = C.Text2, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            var mg by remember(p.id, p.lat, p.lon) { mutableStateOf(p.mgrs) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppField(mg, { mg = it }, "MGRS", Modifier.weight(1f))
                if (mg != p.mgrs) SmallButton("Перенести", kind = "primary") { Mgrs.parse(mg)?.let { ll -> upPoint(m.id, p.id) { it.copy(lat = ll.first, lon = ll.second) } } }
                else { val ctx = LocalContext.current; SmallButton("Копіювати") { copyText(ctx, p.mgrs) } }
            }
            Text("ОРІЄНТИР", color = C.Text2, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
            AppField(p.landmark, { v -> upPoint(m.id, p.id) { it.copy(landmark = v) } }, "Наприклад: розвилка біля вежі", singleLine = false)
            if (p.type == PType.MEET) {
                Text("ЗУСТРІЧ: ЕТАП І ЧАС", color = MeetColor, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallButton("−") { upPoint(m.id, p.id) { it.copy(meetStage = (it.meetStage - 1).coerceAtLeast(1)) } }
                    Text("етап ${p.meetStage}", color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    SmallButton("+") { upPoint(m.id, p.id) { it.copy(meetStage = it.meetStage + 1) } }
                    var day by remember(p.id) { mutableStateOf(p.meetAt?.day ?: m.days) }
                    var tt by remember(p.id) { mutableStateOf(p.meetAt?.hhmm ?: "") }
                    SmallButton("Д$day") { day = day % m.days + 1; MTime.parse(day, tt)?.let { t -> upPoint(m.id, p.id) { it.copy(meetAt = t) } } }
                    AppField(tt, { v -> tt = v; MTime.parse(day, v)?.let { t -> upPoint(m.id, p.id) { it.copy(meetAt = t) } } }, "09:00", Modifier.weight(1f))
                }
            }
        }
    }
}

private fun upPoint(mid: String, pid: String, f: (MPoint) -> MPoint) =
    MissionStore.update(mid) { mm -> mm.copy(points = mm.points.map { if (it.id == pid) f(it) else it }) }

@Composable
private fun PlanPeople(m: Mission) {
    var sel by remember(m.id) { mutableStateOf(setOf<String>()) }
    Text("Позначте кількох і натисніть «Група». Групу можна обрати однією кнопкою в переміщенні.", color = C.Text2, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
    Roster.all.map { m.groupOf(it) }.distinct().forEach { g ->
        val members = m.members(g); val col = m.groupColor(g)
        Text(if (members.size > 1) "ГРУПА · ${members.size}" else "ОКРЕМО", color = col, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
        members.forEach { cs ->
            val on = cs in sel
            val load = m.moves.count { cs in it.who }
            Row(Modifier.fillMaxWidth().clickable { sel = if (on) sel - cs else sel + cs }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(4.dp, 20.dp).background(col))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (on) C.Accent else Color.Transparent).border(1.5.dp, if (on) C.Accent else Color(0xFF484F58), RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center) { if (on) Text("✓", color = C.Bg, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }
                Spacer(Modifier.width(10.dp))
                Text(cs, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(if (load > 0) "$load перем." else "не задіяний", color = C.Text2, fontSize = 12.sp)
            }
        }
    }
    if (sel.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Обрано: ${sel.size}", color = C.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        SmallButton("Окремо") { regroup(m.id, sel, true); sel = emptySet() }
        SmallButton("Група", kind = "primary") { regroup(m.id, sel, false); sel = emptySet() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoveForm(m: Mission, d: MoveDraft, onChange: (MoveDraft) -> Unit, onCancel: () -> Unit, onSave: (MoveDraft) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, C.Accent, RoundedCornerShape(12.dp)).padding(12.dp)) {
        Text("${m.pt(d.from)?.name} → ${m.pt(d.to)?.name}", color = C.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)

        Sect("ХТО")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Roster.all.map { m.groupOf(it) }.distinct().forEach { g ->
                val names = m.members(g); val on = names.all { it in d.who }
                Chip(names.joinToString(" · "), on, m.groupColor(g)) {
                    onChange(d.copy(who = if (on) d.who - names.toSet() else d.who + names.filter { it !in d.who }))
                }
            }
        }

        Sect("ЩО — ПОДІЯ, ЯКУ ПІДТВЕРДЖУЮТЬ")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Прибули", "Передав", "Заступили", "Забрали").forEach { e -> Chip(e, d.event == e) { onChange(d.copy(event = e)) } }
        }

        Sect("КОЛИ")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Вихід", color = C.Text2, fontSize = 13.sp, modifier = Modifier.width(64.dp))
            (1..m.days).forEach { day -> SolidChip("Д$day", d.day == day) { onChange(d.copy(day = day, arriveDay = maxOf(day, d.arriveDay))) } }
            AppField(d.time, { onChange(d.copy(time = it)) }, "05:00", Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            Text("Прибути до", color = C.Text2, fontSize = 13.sp, modifier = Modifier.width(64.dp))
            (1..m.days).forEach { day -> SolidChip("Д$day", d.arriveDay == day) { onChange(d.copy(arriveDay = day)) } }
            AppField(d.arriveTime, { onChange(d.copy(arriveTime = it)) }, "09:30", Modifier.weight(1f))
        }
        if (MTime.parse(d.day, d.time) == null) Text("Час виходу у форматі 05:00", color = C.Red, fontSize = 12.sp)
        Text("Етап", color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        val maxSt = m.stages.maxOrNull() ?: 0
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..maxSt + 1).forEach { s -> SolidChip(if (s > maxSt) "+ $s" else "$s", d.stage == s) { onChange(d.copy(stage = s)) } }
        }

        Sect("НАВІЩО — ЗАДАЧА (БАЧАТЬ ТІ, ХТО ЇДЕ)")
        AppField(d.task, { onChange(d.copy(task = it)) }, "Напр.: забрати трійку Вітра і привезти на ДУБ", singleLine = false)

        Sect("ЯК")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Пішки", "Техніка", "Пішки + техніка").forEach { h -> Chip(h, d.how.startsWith(h) && (h != "Пішки" || !d.how.startsWith("Пішки +"))) { onChange(d.copy(how = h)) } }
        }
        Spacer(Modifier.height(6.dp))
        AppField(d.how, { onChange(d.copy(how = it)) }, "Уточнення: яка техніка")
        Spacer(Modifier.height(6.dp))
        AppField(d.comms, { onChange(d.copy(comms = it)) }, "Зв'язок: рація, канал")
        Spacer(Modifier.height(6.dp))
        AppField(d.signal, { onChange(d.copy(signal = it)) }, "Сигнал на зустрічі (необов'язково)")

        Sect("ЯКЩО ЗРИВ — ЗАПАСНА ТОЧКА")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Немає", d.fallback == null) { onChange(d.copy(fallback = null)) }
            m.points.filter { it.id != d.to }.forEach { p -> Chip(p.name, d.fallback == p.id) { onChange(d.copy(fallback = p.id)) } }
        }
        Spacer(Modifier.height(6.dp))
        AppField(d.fallbackRule, { onChange(d.copy(fallbackRule = it)) }, "Правило: якщо до 09:30 зустрічі немає — відходите на…", singleLine = false)

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Скасувати", Modifier.weight(1f), kind = "secondary", onClick = onCancel)
            BigButton(if (d.id == null) "Додати" else "Зберегти", Modifier.weight(1f), enabled = d.who.isNotEmpty() && MTime.parse(d.day, d.time) != null) { onSave(d) }
        }
    }
}

@Composable
private fun PlanCheck(m: Mission, issues: List<Issue>, onPublish: () -> Unit) {
    Spacer(Modifier.height(8.dp))
    if (issues.isEmpty()) IssueBox("Все гаразд", "Конфліктів і пропусків не знайдено.", C.Green, C.GreenBg)
    issues.forEach { i ->
        when (i.level) {
            "err" -> IssueBox("Конфлікт", i.text, Color(0xFFFF7B72), C.RedBg)
            "warn" -> IssueBox("Увага", i.text, C.Accent, Color(0xFF2A2010))
            else -> IssueBox("Інфо", i.text, C.Text2, C.Surface2)
        }
    }
    val errs = issues.count { it.level == "err" }
    Text("${m.points.size} точок · ${m.moves.size} переміщень · ${m.stages.size} етапів · ${m.participants.size} учасників",
        color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp))
    BigButton(if (errs > 0) "Спершу виправте конфлікти" else "Опублікувати місію", enabled = errs == 0, onClick = onPublish)
    Text("Кожен учасник побачить лише свої переміщення. Мету місії бачите лише ви.", color = C.Text2, fontSize = 12.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
}

@Composable
private fun IssueBox(kind: String, text: String, fg: Color, bg: Color) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(bg).border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(12.dp)) {
        Text(kind, color = fg, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
        Text(text, color = C.Text, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}
