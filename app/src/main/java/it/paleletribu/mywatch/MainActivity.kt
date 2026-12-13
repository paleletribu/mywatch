package it.paleletribu.mywatch

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.launch

private const val ORIGINE = "https://paleletribu.github.io"
private const val PAGINA = "$ORIGINE/mywatch/"

class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var salute: Salute
    private var risposta: JavaScriptReplyProxy? = null

    private val permessi = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { invia() }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        salute = Salute(this)
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#10151C"))
        web.fitsSystemWindows = true
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            // Solo le pagine di MyWatch possono aprirsi qui dentro
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                !request.url.toString().startsWith(PAGINA)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(web, "MyWatchNative", setOf(ORIGINE)) {
                    _, messaggio, _: Uri, principale, rispondi ->
                if (!principale) return@addWebMessageListener
                risposta = rispondi
                when (messaggio.data) {
                    "leggi" -> invia()
                    "permessi" -> if (salute.disponibile()) permessi.launch(salute.richiesti) else invia()
                }
            }
        }
        setContentView(web)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })
        web.loadUrl(PAGINA)
    }

    // Ogni volta che l'app torna davanti, rilegge i dati
    override fun onResume() {
        super.onResume()
        invia()
    }

    private fun invia() {
        val r = risposta ?: return
        lifecycleScope.launch { r.postMessage(salute.leggi()) }
    }
}
