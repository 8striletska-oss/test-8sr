package info.sr8.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

abstract class BaseVM(app: Application) : AndroidViewModel(app) {
    var busy by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)

    /** Виконати запит: помилки показуються тостом, 401 повертає на екран входу. */
    protected fun call(silent: Boolean = false, block: suspend () -> Unit): Job = viewModelScope.launch {
        if (!silent) busy = true
        try {
            block()
        } catch (e: ApiError) {
            if (e.code == 401) Session.clear(e.message ?: "Увійдіть знову")
            else if (!silent || e.code != 0) toast = e.message
        } finally {
            if (!silent) busy = false
        }
    }

    protected fun logoutOn(endpoint: String) {
        val token = Session.current?.token
        Session.clear()
        CoroutineScope(Dispatchers.IO).launch {
            try { Api.request(endpoint, "logout", JSONObject(), token) } catch (_: Exception) {}
        }
    }
}

// ---------------- позиція ----------------

enum class ClientScreen { Home, Products, Confirm, Orders }

class ClientVM(app: Application) : BaseVM(app) {
    var screen by mutableStateOf(ClientScreen.Home)
    var products by mutableStateOf<List<Product>>(emptyList())
    val cart = mutableStateMapOf<String, Int>()
    var orders by mutableStateOf<List<Order>>(emptyList())
    var archived by mutableStateOf<List<Order>>(emptyList())
    var showArchive by mutableStateOf(false)
    var loaded by mutableStateOf(false)
    var openChat by mutableStateOf<String?>(null)
    var sending by mutableStateOf(false)

    fun loadOrders(silent: Boolean = false, notify: Boolean = false) = call(silent) {
        val r = Api.client("my_orders")
        orders = r.optJSONArray("orders").objects().map(::parseOrder)
        archived = r.optJSONArray("archived").objects().map(::parseOrder)
        loaded = true
        if (notify) toast = "Дані оновлено"
        // Якщо чат відкритий, нові повідомлення в ньому одразу прочитані.
        val open = openChat
        if (open != null && screen == ClientScreen.Orders) (orders + archived).firstOrNull { it.id == open }?.let { markRead(it) }
    }

    private fun replaceOrder(o: Order) {
        orders = orders.map { if (it.id == o.id) o else it }
        archived = archived.map { if (it.id == o.id) o else it }
    }

    fun markRead(o: Order) {
        if (o.unread == 0) return
        replaceOrder(o.copy(unread = 0))
        call(silent = true) { Api.client("mark_read", JSONObject().put("id", o.id)) }
    }

    fun toggleChat(o: Order) {
        openChat = if (openChat == o.id) null else o.id
        if (openChat != null) markRead(o)
    }

    fun openOrderChat(o: Order) {
        showArchive = o.archived
        openChat = o.id
        screen = ClientScreen.Orders
        markRead(o)
    }

    fun sendMessage(o: Order, text: String, done: () -> Unit) {
        if (sending) return
        sending = true
        call(silent = true) {
            try {
                val r = Api.client("send_message", JSONObject().put("id", o.id).put("text", text))
                replaceOrder(parseOrder(r.getJSONObject("order")))
                done()
            } finally {
                sending = false
            }
        }
    }

    fun loadProducts(silent: Boolean = false, notify: Boolean = false, then: () -> Unit = {}) = call(silent) {
        products = Api.client("products").optJSONArray("products").objects().map(::parseProduct).filter { it.active }
        cart.keys.toList().forEach { id -> if (products.none { it.id == id }) cart.remove(id) }
        if (notify) toast = "Дані оновлено"
        then()
    }

    fun refresh(silent: Boolean = false) {
        when (screen) {
            ClientScreen.Products, ClientScreen.Confirm -> loadProducts(silent, notify = !silent)
            else -> loadOrders(silent, notify = !silent)
        }
    }

    fun openProducts() = loadProducts { screen = ClientScreen.Products }

    fun openOrders() {
        showArchive = false
        openChat = null
        screen = ClientScreen.Orders
        loadOrders()
    }

    fun change(id: String, delta: Int) {
        val n = maxOf(0, (cart[id] ?: 0) + delta)
        if (n == 0) cart.remove(id) else cart[id] = n
    }

    fun openConfirm() {
        if (cart.isEmpty()) toast = "Оберіть хоча б один продукт" else screen = ClientScreen.Confirm
    }

    fun submit() = call {
        val items = JSONArray()
        cart.forEach { (id, qty) -> items.put(JSONObject().put("productId", id).put("qty", qty)) }
        Api.client("order", JSONObject().put("items", items))
        cart.clear()
        toast = "✓ Замовлення відправлено!"
        screen = ClientScreen.Home
        loadOrders(silent = true)
    }

    fun back() {
        screen = when (screen) {
            ClientScreen.Confirm -> ClientScreen.Products
            else -> ClientScreen.Home
        }
    }

    fun logout() = logoutOn("client.php")
}

// ---------------- адмін ----------------

enum class AdminTab { Orders, Products, Settings }

class AdminVM(app: Application) : BaseVM(app) {
    var tab by mutableStateOf(AdminTab.Orders)
    var orders by mutableStateOf<List<Order>>(emptyList())
    var archived by mutableStateOf<List<Order>>(emptyList())
    var showArchive by mutableStateOf(false)
    var filterPos by mutableStateOf("")
    val expanded = mutableStateListOf<String>()
    var sending by mutableStateOf(false)
    var products by mutableStateOf<List<Product>>(emptyList())
    var pins by mutableStateOf<List<Pin>>(emptyList())
    var diag by mutableStateOf("")
    var loaded by mutableStateOf(false)

    fun refresh(silent: Boolean = false) {
        when (tab) {
            AdminTab.Orders -> loadOrders(silent)
            AdminTab.Products -> loadProducts(silent)
            AdminTab.Settings -> { loadPins(silent); loadDiag(silent) }
        }
    }

    fun openTab(t: AdminTab) {
        tab = t
        refresh()
    }

    fun loadOrders(silent: Boolean = false) = call(silent) {
        val r = Api.admin("orders")
        orders = r.optJSONArray("orders").objects().map(::parseOrder)
        archived = r.optJSONArray("archived").objects().map(::parseOrder)
        loaded = true
        (orders + archived).filter { it.id in expanded && it.unread > 0 }.forEach { markRead(it) }
    }

    fun toggleExpanded(o: Order) {
        if (o.id in expanded) expanded.remove(o.id) else { expanded.add(o.id); markRead(o) }
    }

    fun markRead(o: Order) {
        if (o.unread == 0) return
        updateLocal(o.id) { it.copy(unread = 0) }
        call(silent = true) { Api.admin("mark_read", JSONObject().put("id", o.id)) }
    }

    fun sendMessage(o: Order, text: String, done: () -> Unit) {
        if (sending) return
        sending = true
        call(silent = true) {
            try {
                val r = parseOrder(Api.admin("send_message", JSONObject().put("id", o.id).put("text", text)).getJSONObject("order"))
                updateLocal(o.id) { r }
                done()
            } finally {
                sending = false
            }
        }
    }

    fun printSheet(onHtml: (String) -> Unit) = call {
        onHtml(Api.admin("print_sheet").getString("html"))
    }

    private fun updateLocal(id: String, f: (Order) -> Order) {
        orders = orders.map { if (it.id == id) f(it) else it }
        archived = archived.map { if (it.id == id) f(it) else it }
    }

    fun setStatus(o: Order, status: String) = call {
        Api.admin("order_status", JSONObject().put("id", o.id).put("status", status))
        updateLocal(o.id) { it.copy(status = status) }
        toast = "Статус оновлено"
    }

    fun toggleCheck(o: Order, productId: String, checked: Boolean) = call(silent = true) {
        val current = (orders + archived).firstOrNull { it.id == o.id } ?: return@call
        val next = if (checked) (current.checks + productId).distinct() else current.checks - productId
        updateLocal(o.id) { it.copy(checks = next) }
        Api.admin("order_checks", JSONObject().put("id", o.id).put("checks", JSONArray(next)))
    }

    fun setArchived(o: Order, archive: Boolean) = call {
        Api.admin("order_archive", JSONObject().put("id", o.id).put("archive", archive))
        toast = if (archive) "Переміщено в архів" else "Повернуто з архіву"
        loadOrders(silent = true)
    }

    fun loadProducts(silent: Boolean = false) = call(silent) {
        products = Api.admin("products").optJSONArray("products").objects().map(::parseProduct)
    }

    fun saveProduct(
        id: String?, name: String, unit: String, color: String, active: Boolean,
        kind: String, description: String, done: () -> Unit,
    ) = call {
        val body = JSONObject().put("name", name).put("unit", unit).put("color", color).put("active", active)
            .put("kind", kind).put("description", description)
        if (id == null) {
            val p = parseProduct(Api.admin("products", body).getJSONObject("product"))
            products = products + p
            toast = "Продукт додано"
        } else {
            val p = parseProduct(Api.admin("edit_product", body.put("id", id)).getJSONObject("product"))
            products = products.map { if (it.id == id) p else it }
            toast = "Продукт змінено"
        }
        done()
    }

    fun toggleProduct(p: Product) = call {
        val active = Api.admin("toggle_product_status", JSONObject().put("id", p.id)).optBoolean("active", !p.active)
        products = products.map { if (it.id == p.id) it.copy(active = active) else it }
        toast = if (active) "Продукт активовано" else "Продукт деактивовано"
    }

    fun deleteProduct(p: Product) = call {
        Api.admin("delete_product", JSONObject().put("id", p.id))
        products = products.filter { it.id != p.id }
        toast = "Видалено"
    }

    fun loadPins(silent: Boolean = false) = call(silent) {
        pins = Api.admin("pins").optJSONArray("pins").objects().map(::parsePin)
    }

    fun addPin(pin: String, posId: String, done: () -> Unit) {
        if (!Regex("^\\d{6}$").matches(pin)) { toast = "Пін-код повинен містити 6 цифр"; return }
        if (posId.isBlank()) { toast = "Заповніть обидва поля"; return }
        call {
            Api.admin("pins", JSONObject().put("pin", pin).put("id", posId.trim()))
            pins = pins + Pin(pin, posId.trim())
            toast = "Пін-код додано"
            done()
        }
    }

    fun deletePin(p: Pin) = call {
        Api.admin("delete_pin", JSONObject().put("pin", p.pin))
        pins = pins.filter { it.pin != p.pin }
        toast = "Видалено"
    }

    fun changePassword(current: String, new: String, done: () -> Unit) {
        if (new.length < 8) { toast = "Новий пароль має бути від 8 символів"; return }
        call {
            Api.admin("change_password", JSONObject().put("current", current).put("new", new))
            toast = "Пароль змінено"
            done()
        }
    }

    fun loadDiag(silent: Boolean = false) = call(silent) {
        val d = Api.admin("diagnostics")
        val ok = { b: Boolean -> if (b) "✅" else "❌" }
        val devices = d.optJSONObject("devices")
        val push = d.optString("push")
        diag = listOf(
            "PHP ${d.optString("php")}",
            "${ok(d.optBoolean("dataWritable"))} Запис у папку з даними",
            "${ok(d.optString("https") != "немає")} Вихідні HTTPS-запити (${d.optString("https")})",
            "${ok(d.optBoolean("openssl"))} OpenSSL",
            "${ok(d.optBoolean("botOk"))} WhatsApp-бот: " + (if (d.isNull("bot")) "ще не підключався" else "був на зв'язку ${d.optString("bot")}") +
                (if (d.optInt("waQueue") > 0) " · у черзі: ${d.optInt("waQueue")}" else ""),
        ).joinToString("\n")
    }

    fun pushTest() = call {
        val r = Api.admin("push_test", JSONObject())
        val sent = r.optInt("sent")
        toast = if (sent > 0) "Надіслано на $sent пристр." else "Не надіслано: " + r.optString("error", "невідома причина")
    }

    fun logout() = logoutOn("admin.php")
}
