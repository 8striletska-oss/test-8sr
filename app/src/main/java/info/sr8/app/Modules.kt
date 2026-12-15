package info.sr8.app

import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Заголовок розділу: «назад» і назва. */
@Composable
fun ModuleHeader(title: String, onBack: () -> Unit, right: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        SmallButton("←") { onBack() }
        Spacer(Modifier.size(12.dp))
        Text(title, color = C.Text, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
        right()
    }
}

// ---------------- Навчання ----------------

data class Lesson(val tag: String, val title: String, val minutes: Int, val status: String, val pct: Int = 0)

object Lessons {
    val tags = listOf("Медицина", "Техніка", "Мапи", "Зв'язок", "Тактика")
    val colors = mapOf("Медицина" to C.Red, "Техніка" to C.Accent, "Мапи" to C.Green, "Зв'язок" to C.Blue, "Тактика" to Color(0xFFBC8CFF))
    val all = listOf(
        Lesson("Медицина", "Турнікет: накладання за 30 секунд", 12, "done"),
        Lesson("Медицина", "Алгоритм MARCH", 25, "progress", 60),
        Lesson("Медицина", "Евакуація пораненого", 18, "new"),
        Lesson("Техніка", "Генератор: запуск і обслуговування", 15, "done"),
        Lesson("Техніка", "Термінал супутникового зв'язку: розгортання", 20, "new"),
        Lesson("Техніка", "Дрон-розвідник: передпольотна перевірка", 22, "new"),
        Lesson("Мапи", "Читання топографічної карти", 30, "done"),
        Lesson("Мапи", "Координати MGRS", 20, "new"),
        Lesson("Мапи", "Азимут і рух за компасом", 25, "new"),
        Lesson("Зв'язок", "Рація: базові налаштування", 15, "new"),
        Lesson("Зв'язок", "Правила радіообміну", 20, "new"),
        Lesson("Тактика", "Переміщення групою", 30, "new"),
    )
    val done get() = all.count { it.status == "done" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LearningScreen(onBack: () -> Unit) {
    var tag by rememberSaveable { mutableStateOf("Всі") }
    var open by remember { mutableStateOf<Lesson?>(null) }
    val list = Lessons.all.filter { tag == "Всі" || it.tag == tag }
    Column(Modifier.fillMaxSize()) {
        ModuleHeader("Навчання", onBack)
        CardBox(Modifier.padding(horizontal = 16.dp)) {
            Row { Text("Мій прогрес", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("${Lessons.done} з ${Lessons.all.size} уроків", color = C.Text2, fontSize = 14.sp) }
            Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(C.Surface2)) {
                Box(Modifier.fillMaxWidth(Lessons.done.toFloat() / Lessons.all.size).height(8.dp).background(C.Blue))
            }
        }
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("Всі") + Lessons.tags).forEach { t -> Chip(t, t == tag) { tag = t } }
        }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list) { l ->
                val (mark, bg, fg, label) = when (l.status) {
                    "done" -> listOf("✓", Color(0xFF1A3A1A), C.Green, "Пройдено")
                    "progress" -> listOf("▶", Color(0xFF2A2010), C.Accent, "пройдено ${l.pct}%")
                    else -> listOf("○", C.Surface2, C.Text2, "Не почато")
                }
                Row(
                    Modifier.fillMaxWidth().clip(Shape14).background(C.Surface).border(1.dp, C.Border, Shape14).clickable { open = l }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(bg as Color), contentAlignment = Alignment.Center) {
                        Text(mark as String, color = fg as Color, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.tag.uppercase(), color = Lessons.colors[l.tag] ?: C.Text2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                        Text(l.title, color = C.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
                        Text("${l.minutes} хв · $label", color = C.Text2, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
    open?.let { l ->
        AlertDialog(
            onDismissRequest = { open = null }, containerColor = C.Surface,
            title = { Text(l.title, color = C.Text, fontSize = 18.sp) },
            text = { Text("${l.tag} · ${l.minutes} хв\n\nМатеріали уроку з'являться в наступній версії.", color = C.Text2, fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = { open = null }) { Text("Зрозуміло", color = C.Accent) } },
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text, color = if (selected) C.Bg else C.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (selected) C.Accent else C.Surface)
            .border(1.dp, if (selected) C.Accent else C.Border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

// ---------------- Дошка ----------------

data class Post(val id: Int, val level: String, val pinned: Boolean, val to: String, val title: String, val text: String,
                val author: String, val whenText: String, val reads: Int)

/** Оголошення (поки лише в застосунку, без сервера). */
object BoardStore {
    val posts = mutableStateListOf(
        Post(0, "urgent", true, "Усім", "Зміна графіка доставок 24–26.12",
            "Через погоду вильоти 24.12 переносяться на 25.12. Перевірте запаси води й бензину до 23.12.", "Петро (адмін)", "сьогодні 10:05", 17),
        Post(1, "important", false, "Позиції ОЛЬХА, ДНІСТЕР", "Заняття з тактичної медицини 20.12",
            "О 14:00 на ОЛЬХА. Мати з собою турнікет і аптечку. Після заняття — залік у розділі «Навчання».", "Ігор «Вітер»", "вчора 18:40", 9),
        Post(2, "normal", false, "Усім", "Знайдено рацію біля КПП", "Чорна, з синьою наліпкою. Лежить у черговому на ОЛЬХА.", "Олег", "13.12 21:15", 31),
    )
    val acked = mutableStateListOf(2)
    fun newCount() = posts.count { it.id !in acked }
}

@Composable
fun BoardScreen(session: SessionData, onBack: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        ModuleHeader("Дошка", onBack)
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            AppField(draft, { draft = it.take(500) }, "Написати оголошення…", Modifier.weight(1f), singleLine = false)
            Spacer(Modifier.size(8.dp))
            SmallButton("Опублікувати", kind = "primary") {
                val t = draft.trim()
                if (t.isNotEmpty()) {
                    val id = (BoardStore.posts.maxOfOrNull { it.id } ?: 0) + 1
                    val title = t.lineSequence().first().take(60)
                    BoardStore.posts.add(0, Post(id, "normal", false, "Усім", title, t, session.name.ifBlank { "Я" },
                        LocalDateTime.now().format(DateTimeFormatter.ofPattern("'сьогодні' HH:mm")), 0))
                    BoardStore.acked.add(id)
                    draft = ""
                }
            }
        }
        val sorted = BoardStore.posts.sortedByDescending { it.pinned }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(sorted, key = { it.id }) { p -> PostCard(p) }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PostCard(p: Post) {
    val on = p.id in BoardStore.acked
    val (lvl, fg, bg, border) = when (p.level) {
        "urgent" -> listOf("Терміново", C.Red, Color(0xFF3A1C1C), Color(0xFF5A2020))
        "important" -> listOf("Важливо", C.Accent, Color(0xFF2A2010), C.Border)
        else -> listOf("Звичайне", C.Text2, C.Surface2, C.Border)
    }
    Column(Modifier.fillMaxWidth().clip(Shape14).background(C.Surface).border(1.dp, border as Color, Shape14).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (p.pinned) Pill("Закріплено", C.Text, C.Surface2)
            Pill(lvl as String, fg as Color, bg as Color)
            Text(p.to, color = C.Text2, fontSize = 11.sp)
        }
        Text(p.title, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
        if (p.text != p.title) Text(p.text, color = Color(0xFFC9D1D9), fontSize = 14.sp, lineHeight = 20.sp)
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${p.author} · ${p.whenText}\nОзнайомились: ${p.reads + if (on) 1 else 0} з 40", color = C.Text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
            SmallButton(if (on) "✓ Ознайомився" else "Ознайомився", kind = if (on) "secondary" else "primary") {
                if (on) BoardStore.acked.remove(p.id) else BoardStore.acked.add(p.id)
            }
        }
    }
}

// ---------------- Інфо ----------------

@Composable
fun InfoScreen(session: SessionData, onBack: () -> Unit) {
    val name = session.name.ifBlank { "Користувач" }
    val rows = listOf(
        "Телефон" to formatPhone(session.phone).ifBlank { "—" },
        "Позиція" to session.posId.ifBlank { "—" },
        "Підрозділ" to "2 відділення, 3 взвод",
        "Статус сьогодні" to "На позиції",
    )
    val access = listOf(
        "Постачання" to if (session.role == "admin") "адмін" else "позиція",
        "Місії / Мапа" to "перегляд", "Навчання" to "учень", "Дошка" to "писати", "Інфо" to "",
    )
    Column(Modifier.fillMaxSize()) {
        ModuleHeader("Інфо", onBack) { Pill("тестові дані", C.Text2, C.Surface2) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            CardBox {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(76.dp).clip(RoundedCornerShape(38.dp)).background(Color(0xFF2A2010)), contentAlignment = Alignment.Center) {
                        Text(initials(name), color = C.Accent, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Text(name, color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 12.dp))
                    Text("позивний «Вітер» · молодший сержант", color = C.Text2, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                }
            }
            CardBox(padding = 0) {
                rows.forEachIndexed { i, (k, v) -> InfoRow(k, v, i < rows.size - 1) }
            }
            CardBox {
                Text("МОЇ ДОСТУПИ", color = C.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, modifier = Modifier.padding(bottom = 6.dp))
                access.forEach { (k, v) ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF1A3A1A)), contentAlignment = Alignment.Center) {
                            Text("✓", color = C.Green, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Spacer(Modifier.size(10.dp))
                        Text(k, color = C.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(v, color = C.Text2, fontSize = 13.sp)
                    }
                }
            }
            CardBox(padding = 0) {
                InfoRow("Пристрій", "${Build.MANUFACTURER} ${Build.MODEL}", true)
                InfoRow("Версія", "8СР тест ${BuildConfig.VERSION_NAME}", false)
            }
            BigButton("Вийти", kind = "danger") { logoutEverywhere() }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun InfoRow(k: String, v: String, divider: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(k, color = C.Text2, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(v, color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
    if (divider) Line()
}
