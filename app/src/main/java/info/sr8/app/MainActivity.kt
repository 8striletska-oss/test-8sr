package info.sr8.app

import android.os.Build
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLink(intent)
        setContent { AppTheme { Root() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLink(intent)
    }

    /** Посилання з WhatsApp: https://8sr.info/test/app/?o=<замовлення>. */
    private fun handleLink(intent: Intent?) {
        val uri = intent?.data ?: return
        uri.getQueryParameter("o")?.takeIf { Regex("^ord_[A-Za-z0-9._]{1,40}$").matches(it) }?.let { DeepLink.orderId = it }
    }
}

@Composable
fun Root() {
    val session = Session.current
    Box(Modifier.fillMaxSize().background(C.Bg).safeDrawingPadding()) {
        if (session == null) WhatsAppLogin() else Shell(session)
    }
}

@Composable
fun ToastHost(vm: BaseVM) {
    val context = LocalContext.current
    val msg = vm.toast
    LaunchedEffect(msg) {
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.toast = null
        }
    }
}

/** Відкрити WhatsApp з готовим повідомленням боту. Повертає false, якщо WhatsApp не встановлено. */
fun openWhatsApp(context: Context, bot: String, text: String): Boolean {
    val uri = Uri.parse("https://wa.me/$bot?text=" + Uri.encode(text))
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        } catch (_: ActivityNotFoundException) {}
    }
    return false
}

private class WaRequest(val id: String, val code: String, val text: String, val bot: String, val until: Long)

/** Вхід лише через WhatsApp: номер перевіряє бот за білим списком. */
@Composable
fun WhatsAppLogin() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var req by remember { mutableStateOf<WaRequest?>(null) }
    var error by remember { mutableStateOf(Session.notice) }
    var busy by remember { mutableStateOf(false) }
    var poke by remember { mutableStateOf(0) }

    fun start() {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                val r = Api.request("client.php", "wa_start",
                    JSONObject().put("device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".take(60)), token = null)
                val w = WaRequest(r.getString("requestId"), r.getString("code"), r.getString("text"), r.getString("bot"),
                    System.currentTimeMillis() + r.optLong("expiresIn", 300) * 1000)
                req = w
                if (!openWhatsApp(context, w.bot, w.text)) error = "WhatsApp не знайдено на телефоні. Надішліть боту повідомлення вручну."
            } catch (e: ApiError) {
                error = e.message ?: "Помилка"
            } finally {
                busy = false
            }
        }
    }

    // Повернулись із WhatsApp — одразу перевіряємо, чи бот підтвердив вхід.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { poke++ }

    LaunchedEffect(req, poke) {
        val w = req ?: return@LaunchedEffect
        while (req === w) {
            if (System.currentTimeMillis() > w.until) { req = null; error = "Час вийшов. Спробуйте ще раз."; break }
            try {
                val r = Api.request("client.php", "wa_status", JSONObject().put("requestId", w.id), token = null)
                when (r.optString("status")) {
                    "approved" -> {
                        req = null
                        Session.save(SessionData(r.getString("role"), r.getString("token"), r.optString("posId"), r.optString("phone"), r.optString("name")))
                        return@LaunchedEffect
                    }
                    "expired" -> { req = null; error = "Код застарів. Спробуйте ще раз."; return@LaunchedEffect }
                }
            } catch (_: ApiError) { /* немає зв'язку — спробуємо ще */ }
            delay(2000)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("8СР", color = C.Accent, fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text("Вхід через WhatsApp", color = C.Text2, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(28.dp))
        Column(Modifier.widthIn(max = 340.dp).fillMaxWidth()) {
            if (Session.lastPhone.isNotEmpty()) {
                Text(
                    "Ви входили як " + (if (Session.lastName.isNotEmpty()) Session.lastName + ", " else "") + formatPhone(Session.lastPhone),
                    color = C.Text2, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
            }
            val w = req
            if (w == null) {
                BigButton(if (busy) "Зачекайте…" else "💬 Увійти через WhatsApp", enabled = !busy) { start() }
            } else {
                Text("Надішліть боту повідомлення:", color = C.Text2, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                Text(
                    w.text, color = C.Accent, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(Shape10).background(C.Surface).border(2.dp, C.Border, Shape10).padding(14.dp),
                )
                Spacer(Modifier.height(12.dp))
                BigButton("Відкрити WhatsApp і надіслати") {
                    if (!openWhatsApp(context, w.bot, w.text)) error = "WhatsApp не знайдено на телефоні."
                }
                Text("⏳ Очікуємо підтвердження від бота…", color = C.Text2, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
                BigButton("Скасувати", kind = "secondary") { req = null }
            }
            if (error.isNotEmpty()) {
                Text(error, color = C.Red, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
            }
        }
    }
}
