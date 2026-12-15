package info.sr8.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/*
 * Місії: модель, тестові набори даних і логіка (замість бекенда).
 * 5W для кожного переміщення:
 *   Who   — who (позивні), група
 *   What  — event (подія, яку підтверджують)
 *   When  — depart (вихід), arriveBy (прибути не пізніше)
 *   Where — точки з координатами (MGRS) і орієнтиром, запасна точка
 *   Why   — task (задача переміщення; мету місії бачить лише адмін)
 *   + How — how (пішки/техніка), comms (зв'язок), signal (сигнал на зустрічі)
 */

/** Час місії: день (Д1, Д2…) і хвилини від півночі. */
data class MTime(val day: Int, val min: Int) : Comparable<MTime> {
    val abs: Int get() = day * 1440 + min
    val hhmm: String get() = "%02d:%02d".format(min / 60, min % 60)
    val label: String get() = "Д$day $hhmm"
    override fun compareTo(other: MTime) = abs.compareTo(other.abs)
    operator fun plus(minutes: Int): MTime { val a = abs + minutes; return MTime(a / 1440, a % 1440) }

    companion object {
        fun parse(day: Int, hhmm: String): MTime? {
            val m = Regex("^\\s*(\\d{1,2})[:.]?(\\d{2})\\s*$").find(hhmm) ?: return null
            val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
            if (h > 23 || mm > 59) return null
            return MTime(day, h * 60 + mm)
        }
        fun ofAbs(a: Int) = MTime(a / 1440, a % 1440)
    }
}

enum class PType(val label: String) { POS("Позиція"), MID("Проміжна"), MEET("Зустріч") }

data class MPoint(
    val id: String, val name: String, val lat: Double, val lon: Double, val type: PType,
    val landmark: String = "",
    /** Для точки зустрічі: етап і час зустрічі. */
    val meetStage: Int = 0, val meetAt: MTime? = null,
) {
    val mgrs: String get() = Mgrs.format(lat, lon)
}

data class MMove(
    val id: String, val from: String, val to: String, val who: List<String>, val stage: Int,
    val depart: MTime, val arriveBy: MTime?, val event: String,
    val task: String, val how: String, val comms: String, val signal: String,
    val fallback: String?, val fallbackRule: String,
)

data class Confirm(val by: String, val at: MTime)

/** Спільний статус групи: ok, move, wait, delay, problem. */
data class GStatus(val kind: String, val text: String, val by: String, val at: MTime)

data class LogE(val at: MTime, val who: String, val what: String)

data class Mission(
    val id: String, val name: String, val start: LocalDate, val days: Int,
    val goal: String, val checklist: List<String>,
    val points: List<MPoint>, val moves: List<MMove>,
    /** Позивний → ідентифікатор групи. Хто не в списку — окремо. */
    val groups: Map<String, String>,
    val published: Boolean,
    /** «Зараз» тестового набору. */
    val now: MTime,
    val confirms: Map<String, Confirm> = emptyMap(),
    val statuses: Map<String, GStatus> = emptyMap(),
    val log: List<LogE> = emptyList(),
    val chat: List<Message> = emptyList(),
) {
    fun pt(id: String?): MPoint? = points.firstOrNull { it.id == id }
    fun groupOf(cs: String) = groups[cs] ?: "solo:$cs"
    fun members(g: String) = Roster.all.filter { groupOf(it) == g }
    val participants: List<String> get() = Roster.all.filter { cs -> moves.any { cs in it.who } }
    val dateRange: String
        get() = if (days <= 1) start.format(DateTimeFormatter.ofPattern("dd.MM"))
        else start.format(DateTimeFormatter.ofPattern("dd")) + "–" + start.plusDays((days - 1).toLong()).format(DateTimeFormatter.ofPattern("dd.MM"))
    val meetings: List<MPoint> get() = points.filter { it.type == PType.MEET && it.meetStage > 0 }
    val stages: List<Int> get() = (moves.map { it.stage } + meetings.map { it.meetStage }).distinct().sorted()

    fun stageDone(s: Int): Boolean =
        moves.filter { it.stage == s }.all { confirms.containsKey(it.id) } &&
            meetings.filter { it.meetStage == s }.all { confirms.containsKey("meet:" + it.id) }

    /** Поточний етап: перший невиконаний. Якщо все виконано — stages.max + 1. */
    val currentStage: Int get() = stages.firstOrNull { !stageDone(it) } ?: ((stages.maxOrNull() ?: 0) + 1)
    val finished: Boolean get() = stages.isNotEmpty() && stages.all { stageDone(it) }

    fun stageName(s: Int): String {
        val m = meetings.firstOrNull { it.meetStage == s }
        if (m != null && moves.none { it.stage == s }) return "зустріч"
        val ms = moves.filter { it.stage == s }
        val d = ms.minOfOrNull { it.depart.day }
        return if (d != null) "Д$d" else ""
    }
}

object Roster {
    val all = listOf("Вітер", "Грім", "Яструб", "Туман", "Шторм", "Боцман", "Дніпро", "Лиман", "Кобра", "Сапсан", "Ворон", "Кедр")
}

/** Кольори груп: стабільні за порядком появи. */
val groupPalette = listOf(
    Color(0xFFE6A817), Color(0xFF58A6FF), Color(0xFFBC8CFF), Color(0xFF3FB950),
    Color(0xFF39C5CF), Color(0xFFFF7B72), Color(0xFFF0883E), Color(0xFFD2A8FF), Color(0xFF7EE787),
)
val MeetColor = Color(0xFFF0883E)

fun Mission.groupColor(g: String): Color {
    val order = Roster.all.map { groupOf(it) }.distinct()
    val i = order.indexOf(g)
    return if (g.startsWith("solo:") && moves.none { mv -> mv.who.any { groupOf(it) == g } }) Color(0xFF8B949E)
    else groupPalette[(if (i < 0) 0 else i) % groupPalette.size]
}

fun Mission.moveColor(m: MMove): Color = if (m.who.isEmpty()) Color(0xFF8B949E) else groupColor(groupOf(m.who.first()))

/** Крок учасника: переміщення або зустріч. */
data class Step(val key: String, val stage: Int, val move: MMove?, val meet: MPoint?)

fun Mission.stepsOf(cs: String): List<Step> {
    val out = mutableListOf<Step>()
    moves.filter { cs in it.who }.sortedBy { it.stage }.forEach { m ->
        out += Step(m.id, m.stage, m, null)
        val to = pt(m.to)
        if (to != null && to.type == PType.MEET && to.meetStage > m.stage && out.none { it.meet?.id == to.id }) {
            out += Step("meet:" + to.id, to.meetStage, null, to)
        }
    }
    return out.sortedBy { it.stage }
}

/** Підсумок статусу групи для показу. */
fun Mission.statusOf(g: String): GStatus? = statuses[g]

object MissionStore {
    val missions = mutableStateListOf<Mission>()
    /** "admin" або позивний (тест: дивитися очима учасника). */
    var viewAs by mutableStateOf("admin")
    var selectedId by mutableStateOf("")
    private var seq = 100

    init { reset() }

    fun reset() {
        missions.clear(); missions.addAll(TestData.all())
        selectedId = missions.first().id
    }

    fun newId(prefix: String) = prefix + (seq++)
    fun get(id: String) = missions.firstOrNull { it.id == id }
    fun update(id: String, f: (Mission) -> Mission) {
        val i = missions.indexOfFirst { it.id == id }
        if (i >= 0) missions[i] = f(missions[i])
    }

    fun visibleFor(viewer: String): List<Mission> =
        if (viewer == "admin") missions.toList() else missions.filter { it.published && viewer in it.participants }

    /** Для картки на головному екрані. */
    val headline: String
        get() {
            val m = visibleFor(viewAs).firstOrNull { !it.finished && it.published } ?: return "Активних місій немає"
            return "${m.name} · ${m.dateRange} · етап ${m.currentStage.coerceAtMost(m.stages.maxOrNull() ?: 1)} з ${m.stages.size}"
        }

    private fun clockAt(m: Mission): MTime {
        val t = LocalTime.now()
        val cand = MTime(m.now.day, t.hour * 60 + t.minute)
        return if (cand < m.now) m.now else cand
    }

    /** Учасник підтверджує подію кроку — статус стає спільним для всієї групи. */
    fun confirm(missionId: String, cs: String, step: Step) = update(missionId) { m ->
        val at = clockAt(m)
        val g = m.groupOf(cs)
        var groups = m.groups
        val what: String
        val status: GStatus
        if (step.meet != null) {
            // Зустріч: усі, хто прибуває на цю точку, стають однією групою.
            val arriving = m.moves.filter { it.to == step.meet.id }.flatMap { it.who }.distinct()
            val ng = "meet:" + step.meet.id
            groups = groups + arriving.associateWith { ng }
            what = "Зустрілись на ${step.meet.name} (${arriving.size} людей — тепер одна група)"
            status = GStatus("ok", "Зустрілись на ${step.meet.name}", cs, at)
            val oldGroups = arriving.map { m.groupOf(it) }.toSet()
            m.copy(groups = groups, confirms = m.confirms + (step.key to Confirm(cs, at)), now = at,
                statuses = m.statuses - oldGroups + (ng to status), log = listOf(LogE(at, cs, what)) + m.log)
        } else {
            val mv = step.move!!
            val to = m.pt(mv.to)?.name ?: "?"
            what = "${mv.event}: ${to}"
            status = GStatus("ok", "${mv.event} · $to", cs, at)
            m.copy(confirms = m.confirms + (step.key to Confirm(cs, at)), now = at,
                statuses = m.statuses + (g to status), log = listOf(LogE(at, cs, "$what (група ${m.members(g).size})")) + m.log)
        }
    }

    fun setFlag(missionId: String, cs: String, kind: String, text: String) = update(missionId) { m ->
        val at = clockAt(m); val g = m.groupOf(cs)
        m.copy(statuses = m.statuses + (g to GStatus(kind, text, cs, at)), log = listOf(LogE(at, cs, text)) + m.log)
    }

    fun addChat(missionId: String, from: String, name: String, text: String) = update(missionId) { m ->
        m.copy(chat = m.chat + Message(from, text, java.time.LocalDateTime.now().toString().replace('T', ' ').take(19), name))
    }

    fun newDraft(): Mission {
        val m = Mission(
            id = newId("m"), name = "НОВА", start = LocalDate.now().plusDays(7), days = 1, goal = "", checklist = emptyList(),
            points = emptyList(), moves = emptyList(), groups = emptyMap(), published = false, now = MTime(1, 0),
        )
        missions.add(m); selectedId = m.id
        return m
    }
}

/** Перевірка постановки: конфлікти, пропуски 5W, попередження. */
data class Issue(val level: String, val text: String)

fun Mission.check(): List<Issue> {
    val out = mutableListOf<Issue>()
    val byPerson = mutableMapOf<String, MutableList<MMove>>()
    moves.forEach { m -> m.who.forEach { byPerson.getOrPut(it) { mutableListOf() }.add(m) } }
    byPerson.forEach { (cs, list) ->
        val ms = list.sortedBy { it.stage }
        for (i in 1 until ms.size) {
            if (ms[i].stage == ms[i - 1].stage) out += Issue("err", "$cs — у двох переміщеннях на етапі ${ms[i].stage}.")
            else if (ms[i].from != ms[i - 1].to) out += Issue("err", "$cs виходить з ${pt(ms[i].from)?.name}, але після етапу ${ms[i - 1].stage} він на ${pt(ms[i - 1].to)?.name}.")
            if (ms[i].depart < ms[i - 1].depart) out += Issue("err", "$cs: етап ${ms[i].stage} починається раніше за етап ${ms[i - 1].stage}.")
        }
    }
    moves.forEach { m ->
        val r = "${pt(m.from)?.name} → ${pt(m.to)?.name}"
        if (m.who.isEmpty()) out += Issue("err", "$r: ніхто не їде.")
        if (m.arriveBy != null && m.arriveBy <= m.depart) out += Issue("err", "$r: «прибути не пізніше» раніше за вихід.")
        if (m.task.isBlank()) out += Issue("warn", "$r: не задано задачу (Навіщо). Учасник не знатиме, що робити, якщо план зламається.")
        if (m.how.isBlank()) out += Issue("warn", "$r: не задано, як рухаються (Як).")
        if (m.arriveBy == null) out += Issue("warn", "$r: не задано «прибути не пізніше».")
        if (m.fallback == null) out += Issue("info", "$r: немає запасної точки.")
        if (m.depart.day > days) out += Issue("err", "$r: Д${m.depart.day}, а місія на $days дн.")
    }
    meetings.forEach { p ->
        val arriving = moves.filter { it.to == p.id }
        if (arriving.isEmpty()) out += Issue("warn", "Зустріч на ${p.name}: ніхто не прибуває.")
        if (p.meetAt == null) out += Issue("warn", "Зустріч на ${p.name}: не задано час.")
        val after = moves.filter { it.from == p.id && it.stage > p.meetStage }.flatMap { it.who }.toSet()
        val stuck = arriving.flatMap { it.who }.distinct().filter { it !in after }
        if (stuck.isNotEmpty()) out += Issue("warn", "Після зустрічі на ${p.name} немає переміщення: ${stuck.joinToString(", ")}.")
    }
    points.forEach { p -> if (moves.none { it.from == p.id || it.to == p.id || it.fallback == p.id }) out += Issue("warn", "Точка ${p.name} не використана.") }
    if (moves.isEmpty()) out += Issue("err", "Немає жодного переміщення.")
    val idle = Roster.all.filter { cs -> moves.none { cs in it.who } }
    if (idle.isNotEmpty()) out += Issue("info", "Не задіяні: ${idle.joinToString(", ")}. Вони не отримають місію.")
    return out.sortedBy { listOf("err", "warn", "info").indexOf(it.level) }
}

/** Тестові набори даних. Координати вигадані, район тестовий. */
object TestData {
    private fun t(d: Int, hhmm: String) = MTime.parse(d, hhmm)!!

    fun all(): List<Mission> = listOf(krug(), bereh())

    /** Місія в процесі: етап 2 з 4. */
    fun krug(): Mission {
        val pts = listOf(
            MPoint("p1", "ОЛЬХА", 49.5205, 24.3610, PType.POS, "Позиція, бліндаж біля посадки"),
            MPoint("p2", "ВЕРБА", 49.5612, 24.3742, PType.MID, "Хутір, другий будинок від ставка"),
            MPoint("p3", "КРУГ", 49.5868, 24.4305, PType.MEET, "Розвилка біля водонапірної вежі", meetStage = 3, meetAt = t(2, "09:00")),
            MPoint("p4", "ДУБ", 49.5601, 24.4812, PType.POS, "Позиція на узліссі"),
            MPoint("p5", "ЯСЕН", 49.5352, 24.4198, PType.POS, "Склад у підвалі ферми"),
            MPoint("p6", "КЛЕН", 49.5148, 24.4702, PType.POS, "Позиція біля мосту"),
        )
        val trio = listOf("Вітер", "Грім", "Яструб")
        val four = listOf("Шторм", "Боцман", "Дніпро", "Лиман")
        val moves = listOf(
            MMove("k1", "p1", "p2", trio, 1, t(1, "06:00"), t(1, "09:30"), "Прибули",
                "Вийти з ОЛЬХИ й заночувати на ВЕРБІ, щоб уранці вийти на КРУГ.", "Пішки", "Рація, канал 2", "", "p1", "Якщо до 09:30 не дійшли — повертаєтесь на ОЛЬХУ."),
            MMove("k2", "p6", "p5", listOf("Туман"), 1, t(1, "07:30"), t(1, "10:30"), "Передав",
                "Доставити воду й батареї на склад ЯСЕН.", "Техніка (пікап)", "Рація, канал 4", "", null, ""),
            MMove("k3", "p2", "p3", trio, 2, t(2, "05:00"), t(2, "09:00"), "Прибули",
                "Вийти на КРУГ, дочекатися групи Шторма і разом відійти на ДУБ.", "Пішки", "Рація, канал 2", "Два короткі світлом", "p2",
                "Якщо до 09:30 зустрічі немає — відходите на ВЕРБУ і доповідаєте."),
            MMove("k4", "p4", "p3", four, 2, t(2, "05:30"), t(2, "09:00"), "Прибули",
                "Забрати трійку Вітра на КРУЗІ й привезти на ДУБ.", "Техніка (бронеавтомобіль)", "Рація, канал 2", "Два короткі світлом", "p4",
                "Якщо до 09:30 трійки немає — чекаєте до 10:00, далі повертаєтесь на ДУБ."),
            MMove("k5", "p3", "p4", trio + four, 4, t(2, "09:30"), t(2, "11:30"), "Прибули",
                "Відійти разом на ДУБ. Трійка Вітра — на відпочинок.", "Техніка (бронеавтомобіль)", "Рація, канал 2", "", "p2", "Якщо дорогу перекрито — відходите на ВЕРБУ."),
            MMove("k6", "p5", "p1", listOf("Кобра", "Сапсан"), 4, t(2, "10:00"), t(2, "12:30"), "Заступили",
                "Заступити на ОЛЬХУ замість трійки Вітра.", "Пішки", "Рація, канал 3", "", "p5", "Якщо не дійшли до 12:30 — повертаєтесь на ЯСЕН."),
        )
        val groups = trio.associateWith { "A" } + mapOf("Туман" to "B") + four.associateWith { "C" } + mapOf("Кобра" to "D", "Сапсан" to "D")
        val conf = mapOf(
            "k1" to Confirm("Грім", t(1, "08:52")),
            "k2" to Confirm("Туман", t(1, "09:47")),
        )
        val st = mapOf(
            "A" to GStatus("move", "В дорозі → КРУГ", "Яструб", t(2, "05:02")),
            "B" to GStatus("ok", "Передав · ЯСЕН", "Туман", t(1, "09:47")),
            "C" to GStatus("move", "В дорозі → КРУГ", "Лиман", t(2, "05:34")),
            "D" to GStatus("wait", "Чекає етапу 4", "Кобра", t(1, "20:00")),
        )
        val log = listOf(
            LogE(t(2, "05:34"), "Лиман", "Вийшли з ДУБА (група 4)"),
            LogE(t(2, "05:02"), "Яструб", "Вийшли з ВЕРБИ (група 3)"),
            LogE(t(1, "09:47"), "Туман", "Передав: ЯСЕН"),
            LogE(t(1, "08:52"), "Грім", "Прибули: ВЕРБА (група 3)"),
            LogE(t(1, "06:03"), "Вітер", "Вийшли з ОЛЬХИ (група 3)"),
        )
        return Mission(
            id = "krug", name = "КРУГ", start = LocalDate.of(2026, 12, 22), days = 2,
            goal = "Ротація ОЛЬХА: трійку Вітра і четвірку Шторма звести на КРУЗІ й вивезти на ДУБ. Кобра і Сапсан заступають на ОЛЬХУ.",
            checklist = listOf("Рації заряджені, частоти звірені", "Вода і сухпай на 2 доби", "Аптечка, турнікет у кожного"),
            points = pts, moves = moves, groups = groups, published = true, now = t(2, "06:10"),
            confirms = conf, statuses = st, log = log,
            chat = listOf(Message("admin", "На КРУЗІ без змін, чекайте до 09:30.", "2026-12-23 05:40:00", "Командир")),
        )
    }

    /** Чернетка для постановки: частину вже задано, решту треба доробити. */
    fun bereh(): Mission {
        val pts = listOf(
            MPoint("b1", "ДУБ", 49.5601, 24.4812, PType.POS, "Позиція на узліссі"),
            MPoint("b2", "БЕРЕГ", 49.5980, 24.5150, PType.MID, "Човнова станція"),
            MPoint("b3", "КЛЕН", 49.5148, 24.4702, PType.POS, "Позиція біля мосту"),
        )
        val moves = listOf(
            MMove("r1", "b1", "b2", listOf("Ворон", "Кедр"), 1, t(1, "06:30"), t(1, "08:00"), "Прибули",
                "", "Пішки", "Рація, канал 5", "", null, ""),
        )
        return Mission(
            id = "bereh", name = "БЕРЕГ", start = LocalDate.of(2026, 12, 27), days = 1,
            goal = "Розвідка підходів до БЕРЕГА.", checklist = listOf("Тепловізор заряджений"),
            points = pts, moves = moves, groups = mapOf("Ворон" to "E", "Кедр" to "E"), published = false, now = MTime(1, 0),
        )
    }
}
