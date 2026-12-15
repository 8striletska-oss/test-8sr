package info.sr8.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * На тесті сповіщення приходять у WhatsApp від бота, а не push-ом.
 * Тут лишився тільки сигнал відкритим екранам «дані змінились, онови».
 */
object Push {
    val events = MutableSharedFlow<String>(extraBufferCapacity = 8)
}

/** Посилання з WhatsApp, яке треба відкрити (наприклад, замовлення). Обробляється після входу. */
object DeepLink {
    var orderId by mutableStateOf<String?>(null)
}
