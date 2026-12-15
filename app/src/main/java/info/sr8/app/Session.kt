package info.sr8.app

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** role: "client" (позиція) або "admin". phone — номер, з якого увійшли через WhatsApp. */
data class SessionData(val role: String, val token: String, val posId: String, val phone: String = "", val name: String = "")

/** Поточний вхід. Зберігається у приватному сховищі застосунку. */
object Session {
    private lateinit var prefs: SharedPreferences
    private lateinit var remembered: SharedPreferences

    var current by mutableStateOf<SessionData?>(null)
        private set

    /** Повідомлення для екрана входу (наприклад, «сесія завершилась»). */
    var notice by mutableStateOf("")

    /** Номер і ім'я останнього входу — лишаються й після виходу, щоб показати «Ви входили як…». */
    var lastPhone by mutableStateOf("")
        private set
    var lastName by mutableStateOf("")
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
        remembered = context.getSharedPreferences("remembered", Context.MODE_PRIVATE)
        lastPhone = remembered.getString("phone", "") ?: ""
        lastName = remembered.getString("name", "") ?: ""
        val role = prefs.getString("role", null)
        val token = prefs.getString("token", null)
        if (role != null && token != null) {
            current = SessionData(
                role, token, prefs.getString("posId", "") ?: "",
                prefs.getString("phone", "") ?: "", prefs.getString("name", "") ?: "",
            )
        }
    }

    fun save(data: SessionData) {
        prefs.edit()
            .putString("role", data.role)
            .putString("token", data.token)
            .putString("posId", data.posId)
            .putString("phone", data.phone)
            .putString("name", data.name)
            .apply()
        if (data.phone.isNotEmpty()) {
            remembered.edit().putString("phone", data.phone).putString("name", data.name).apply()
            lastPhone = data.phone
            lastName = data.name
        }
        notice = ""
        current = data
    }

    fun clear(message: String = "") {
        prefs.edit().clear().apply()
        notice = message
        current = null
    }
}

fun formatPhone(p: String): String = if (p.isEmpty()) "" else "+$p"
