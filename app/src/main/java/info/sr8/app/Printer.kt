package info.sr8.app

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient

/** Друк HTML через системний діалог Android (принтер або «Зберегти як PDF»). */
object Printer {
    // WebView має жити, доки система готує документ, тому тримаємо посилання.
    private var webView: WebView? = null

    fun print(context: Context, html: String, title: String = "Замовлення до видачі") {
        val wv = WebView(context)
        var done = false
        wv.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (done) return
                done = true
                val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
                pm.print(
                    title,
                    view.createPrintDocumentAdapter(title),
                    PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
                )
            }
        }
        wv.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        webView = wv
    }
}
