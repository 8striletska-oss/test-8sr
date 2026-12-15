package info.sr8.app

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

data class Product(
    val id: String,
    val name: String,
    val unit: String,
    val color: String,
    val active: Boolean,
    val kind: String = "product", // "product" або "menu"
    val description: String = "",
) {
    val isMenu get() = kind == "menu"
}
data class OrderItem(val productId: String, val qty: Int, val name: String, val unit: String, val desc: String = "")
data class Message(val from: String, val text: String, val at: String, val name: String = "")
data class Order(
    val id: String,
    val posId: String,
    val items: List<OrderItem>,
    val status: String,
    val date: String,
    val checks: List<String>,
    val comment: String,
    val archived: Boolean,
    val messages: List<Message> = emptyList(),
    val unread: Int = 0,
    val byName: String = "",
)
data class Pin(val pin: String, val id: String)

fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

fun parseProduct(o: JSONObject) = Product(
    id = o.optString("id"),
    name = o.optString("name"),
    unit = o.optString("unit"),
    color = o.optString("color", "none"),
    active = o.optBoolean("active", true),
    kind = o.optString("kind", "product"),
    description = o.optString("description"),
)

fun parseOrder(o: JSONObject) = Order(
    id = o.optString("id"),
    posId = o.optString("posId"),
    items = o.optJSONArray("items").objects().map {
        OrderItem(it.optString("productId"), it.optInt("qty"), it.optString("name"), it.optString("unit"), it.optString("desc"))
    },
    status = o.optString("status"),
    date = o.optString("date"),
    checks = o.optJSONArray("checks").strings(),
    comment = o.optString("comment"),
    archived = o.optBoolean("archived", false),
    messages = o.optJSONArray("messages").objects().map { Message(it.optString("from"), it.optString("text"), it.optString("at"), it.optString("name")) },
    unread = o.optInt("unread", 0),
    byName = o.optJSONObject("by")?.optString("name").orEmpty(),
)

fun parsePin(o: JSONObject) = Pin(o.optString("pin"), o.optString("id"))

/** Статуси, які адмін може обрати. */
val STATUSES = listOf(
    "preparing" to "Готується", "flight" to "Замовлено виліт", "onway" to "На шляху",
    "delayed" to "Затримка", "destroyed" to "Знищено", "refused" to "Відмова",
)
private val LEGACY_STATUSES = listOf("received" to "Отримано")
fun statusLabel(s: String) = (STATUSES + LEGACY_STATUSES).firstOrNull { it.first == s }?.second ?: s

private fun parseDate(s: String): LocalDateTime? =
    try { LocalDateTime.parse(s.replace(' ', 'T')) } catch (e: Exception) { null }

/** «Сьогодні 14:05», «Вчора», «Позавчора» або дата — як на сайті. */
fun relativeDate(s: String): String {
    val d = parseDate(s) ?: return s
    return when (ChronoUnit.DAYS.between(d.toLocalDate(), LocalDate.now())) {
        0L -> "Сьогодні " + d.format(DateTimeFormatter.ofPattern("HH:mm"))
        1L -> "Вчора"
        2L -> "Позавчора"
        else -> d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    }
}

fun shortDateTime(s: String): String = parseDate(s)?.format(DateTimeFormatter.ofPattern("dd.MM HH:mm")) ?: s

fun fullDate(s: String): String = parseDate(s)?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) ?: s
