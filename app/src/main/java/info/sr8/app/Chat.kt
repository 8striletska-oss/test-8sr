package info.sr8.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MineBg = Color(0xFF3A2E0E)
private val MineText = Color(0xFFFFE7A3)

/** Кружечок із кількістю непрочитаних повідомлень. */
@Composable
fun UnreadBadge(n: Int, modifier: Modifier = Modifier) {
    if (n <= 0) return
    Text(
        if (n > 99) "99+" else "$n", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier.padding(start = 6.dp).clip(RoundedCornerShape(10.dp)).background(C.Red)
            .widthIn(min = 18.dp).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** Чат замовлення. me: "admin" або "client". */
@Composable
fun ChatBox(order: Order, me: String, sending: Boolean, onSend: (String, () -> Unit) -> Unit) {
    var draft by rememberSaveable(order.id) { mutableStateOf("") }
    val scroll = rememberScrollState()
    LaunchedEffect(order.messages.size) { scroll.scrollTo(Int.MAX_VALUE) }

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (order.messages.isEmpty()) {
                Text("Повідомлень ще немає", color = C.Text2, fontSize = 13.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            }
            order.messages.forEach { m ->
                val mine = m.from == me
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Column(
                        Modifier.widthIn(max = 280.dp)
                            .clip(RoundedCornerShape(10.dp, 10.dp, if (mine) 3.dp else 10.dp, if (mine) 10.dp else 3.dp))
                            .background(if (mine) MineBg else C.Surface2)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(m.text, color = if (mine) MineText else C.Text, fontSize = 14.sp, lineHeight = 19.sp)
                        Text(
                            m.name.ifBlank { if (m.from == "admin") "Адмін" else order.posId } + " · " + shortDateTime(m.at),
                            color = C.Text2, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AppField(draft, { draft = it.take(500) }, "Повідомлення...", Modifier.weight(1f), singleLine = false)
            SmallButton(if (sending) "…" else "➤", kind = "primary") {
                val t = draft.trim()
                if (t.isNotEmpty() && !sending) onSend(t) { draft = "" }
            }
        }
    }
}
