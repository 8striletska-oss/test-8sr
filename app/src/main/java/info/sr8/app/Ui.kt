package info.sr8.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Кольори як на сайті. */
object C {
    val Bg = Color(0xFF0D1117)
    val Surface = Color(0xFF161B22)
    val Surface2 = Color(0xFF21262D)
    val Border = Color(0xFF30363D)
    val Accent = Color(0xFFE6A817)
    val Text = Color(0xFFE6EDF3)
    val Text2 = Color(0xFF8B949E)
    val Green = Color(0xFF3FB950)
    val Red = Color(0xFFF85149)
    val Blue = Color(0xFF58A6FF)
    val GreenBg = Color(0xFF1B3A22)
    val RedBg = Color(0xFF3A1C1C)
    val DangerBg = Color(0xFF2A1010)
    val DangerBorder = Color(0xFF5A2020)
    val CommentBg = Color(0xFF222222)
    val CommentText = Color(0xFFFFCA28)
}

val Shape10 = RoundedCornerShape(10.dp)
val Shape8 = RoundedCornerShape(8.dp)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Accent, onPrimary = Color.Black,
            secondary = C.Accent, onSecondary = Color.Black,
            background = C.Bg, onBackground = C.Text,
            surface = C.Surface, onSurface = C.Text,
            surfaceVariant = C.Surface2, onSurfaceVariant = C.Text2,
            surfaceContainer = C.Surface, surfaceContainerHigh = C.Surface,
            outline = C.Border, error = C.Red,
        ),
        content = content,
    )
}

fun statusColors(s: String): Pair<Color, Color> = when (s) {
    "received" -> Color(0xFF1A3A1A) to C.Green
    "preparing" -> Color(0xFF2A2010) to C.Accent
    "onway" -> Color(0xFF102040) to C.Blue
    "refused" -> Color(0xFF2A1010) to C.Red
    "flight" -> Color(0xFF2A1F40) to Color(0xFFBC8CFF)
    "delayed" -> Color(0xFF3A2410) to Color(0xFFF0883E)
    "destroyed" -> Color(0xFF4A0F0F) to Color(0xFFFF9A9A)
    else -> C.Surface2 to C.Text2
}

@Composable
fun StatusBadge(status: String) {
    val (bg, fg) = statusColors(status)
    Text(
        statusLabel(status),
        color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
fun CommentBox(prefix: String, text: String) {
    Text(
        "💬 $prefix: $text",
        color = C.CommentText, fontSize = 13.sp,
        modifier = Modifier.padding(top = 6.dp).clip(RoundedCornerShape(6.dp)).background(C.CommentBg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
fun CardBox(modifier: Modifier = Modifier, padding: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(Shape10).background(C.Surface).border(1.dp, C.Border, Shape10).padding(padding.dp),
        content = content,
    )
}

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, kind: String = "primary", enabled: Boolean = true, onClick: () -> Unit) {
    val (bg, fg, border) = when (kind) {
        "secondary" -> Triple(C.Surface2, C.Text, C.Border)
        "danger" -> Triple(C.DangerBg, C.Red, C.DangerBorder)
        else -> Triple(C.Accent, Color.Black, C.Accent)
    }
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().border(1.dp, border, Shape10),
        shape = Shape10,
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg, disabledContainerColor = bg.copy(alpha = .5f), disabledContentColor = fg.copy(alpha = .6f)),
        contentPadding = PaddingValues(16.dp),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
fun SmallButton(text: String, modifier: Modifier = Modifier, kind: String = "secondary", onClick: () -> Unit) {
    val (bg, fg, border) = when (kind) {
        "primary" -> Triple(C.Accent, Color.Black, C.Accent)
        "danger" -> Triple(C.DangerBg, C.Red, C.DangerBorder)
        else -> Triple(C.Surface2, C.Text, C.Border)
    }
    Text(
        text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.clip(Shape8).background(bg).border(1.dp, border, Shape8).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}

@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onBack != null) SmallButton("←", onClick = onBack)
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = C.Text, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun SubTabs(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.padding(bottom = 14.dp).clip(Shape8).background(C.Surface2).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            Text(
                label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = if (i == selected) C.Accent else C.Text2,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (i == selected) C.Surface else Color.Transparent)
                    .clickable { onSelect(i) }.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun Empty(text: String) {
    Text(text, color = C.Text2, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp))
}

@Composable
fun Label(text: String) {
    Text(text, color = C.Text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp, top = 4.dp))
}

@Composable
fun SectTitle(text: String) {
    Text(text, color = C.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
}

@Composable
fun AppField(
    value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    password: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = C.Text2, fontSize = 14.sp) },
        singleLine = singleLine, shape = Shape8,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = C.Accent, unfocusedBorderColor = C.Border,
            focusedContainerColor = C.Surface, unfocusedContainerColor = C.Surface,
            focusedTextColor = C.Text, unfocusedTextColor = C.Text, cursorColor = C.Accent,
        ),
    )
}

@Composable
fun checkboxColors() = CheckboxDefaults.colors(checkedColor = C.Accent, checkmarkColor = Color.Black, uncheckedColor = C.Text2)

@Composable
fun SkoroportBadge() {
    Text(
        "СКОРОПОРТ", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(4.dp)).background(C.Red).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun MenuBadge() {
    Text(
        "МЕНЮ", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(4.dp)).background(C.Blue).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun HSpace(w: Int) = Spacer(Modifier.width(w.dp))

@Composable
fun Line() = Box(Modifier.fillMaxWidth().background(C.Border).padding(top = 1.dp))
