package it.paleletribu.mywatch

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.view.Gravity
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val ORIGINE = "https://paleletribu.github.io"
private const val PAGINA = "$ORIGINE/mywatch/"
// Indirizzo fisso: la pagina non può far scaricare altro
private const val ULTIMO_APK = "https://github.com/paleletribu/mywatch/releases/latest/download/MyWatch.apk"

class MainActivity : ComponentActivity() {
    private lateinit var web: WebView
    private lateinit var salute: Salute
    private var risposta: JavaScriptReplyProxy? = null
    private var scarico = false
    private var provaInCorso = false

    private val permessi = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { invia() }

    private val permessoAvvisi = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { inviaSveglie() }

    // Suonerie del telefono
    private val scegliSuoneria = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { r ->
        @Suppress("DEPRECATION")
        val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) {
            val nome = RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "Suoneria scelta"
            Suono.scegliTrova(this, uri, nome)
            inviaSveglie()
        }
    }

    // Un file audio qualsiasi: ne tengo una copia dentro l'app
    private val scegliFile = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) lifecycleScope.launch {
            try {
                val nome = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                    ?: "File audio"
                val copia = File(filesDir, "trova_telefono")
                withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)!!.use { entrata ->
                        copia.outputStream().use { entrata.copyTo(it) }
                    }
                }
                Suono.scegliTrova(this@MainActivity, Uri.fromFile(copia), nome)
            } catch (_: Exception) {
                // Il file non si apre: resta il suono di prima
            }
            inviaSveglie()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(stato: Bundle?) {
        super.onCreate(stato)
        salute = Salute(this)
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#10151C"))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.webViewClient = object : WebViewClient() {
            // Solo le pagine di WatchP possono aprirsi qui dentro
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
                    "versione" -> rispondi.postMessage(JSONObject().put("tipo", "versione")
                        .put("codice", packageManager.getPackageInfo(packageName, 0).longVersionCode)
                        .toString())
                    "aggiorna" -> aggiorna()
                    "permessi" -> if (salute.disponibile()) permessi.launch(salute.richiesti) else invia()
                    else -> comando(messaggio.data ?: return@addWebMessageListener)
                }
            }
        }
        // Lascia libero lo spazio delle barre di sistema (in alto e in basso)
        val cornice = FrameLayout(this)
        cornice.setBackgroundColor(Color.parseColor("#10151C"))
        cornice.addView(web)
        // Il pulsante Strumenti sta ora nell'intestazione della pagina (niente sovrapposizioni)
        ViewCompat.setOnApplyWindowInsetsListener(cornice) { vista, margini ->
            val b = margini.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            vista.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setContentView(cornice)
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
        Bilancia.avvia(this)
        Partite.inviaCoda(this)
        invia()
    }

    // Comandi di sveglie e suoneria
    private fun comando(testo: String) {
        val m = try { JSONObject(testo) } catch (_: Exception) { return }
        // Giocatorio e segnapunti dell'orologio
        when (m.optString("cmd")) {
            "menuSalva" -> {
                MenuOrologio.salva(this, m.optJSONArray("ordine") ?: org.json.JSONArray(), m.optJSONArray("nascosti") ?: org.json.JSONArray()); return
            }
            "menuLeggi" -> {
                try { risposta?.postMessage(MenuOrologio.json(this).put("tipo", "menu").toString()) } catch (_: Throwable) { }
                return
            }
            "gioco" -> { Partite.impostaGioco(this, m.optString("titolo")); return }
            "profilo" -> {
                try {
                    Profilo.salva(this, m.getDouble("altezza"), m.getString("nascita"), m.optString("sesso", "m") == "m")
                } catch (_: Throwable) { }
                invia(); return
            }
            "online" -> { Partite.impostaOnline(this, m.optString("url"), m.optString("chiave")); Partite.inviaCoda(this); return }
            "partiteOk" -> {
                val a = m.optJSONArray("ts") ?: return
                Partite.togli(this, (0 until a.length()).map { a.getLong(it) }.toSet()); return
            }
            "partite" -> {
                try {
                    risposta?.postMessage(JSONObject().put("tipo", "partite")
                        .put("gioco", Partite.gioco(this)).put("attesa", Partite.coda(this).length())
                        .put("url", Partite.url(this)).put("ok", Partite.chiave(this).isNotEmpty()).toString())
                } catch (_: Throwable) { }
                return
            }
        }
        when (m.optString("cmd")) {
            "sveglie" -> Sveglie.programmaTutte(this)
            "salva" -> {
                Sveglie.salva(this, m)
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                        android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    permessoAvvisi.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            "elimina" -> Sveglie.elimina(this, m.getInt("id"))
            "suoneria" -> scegliSuoneria.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Suono.trova(this)))
            "file" -> scegliFile.launch(arrayOf("audio/*"))
            "prova" -> { Suono.parti(this, Suono.trova(this)); provaInCorso = true }
            "ferma" -> { Suono.ferma(); provaInCorso = false }
            "strumenti" -> startActivity(Intent(this, StrumentiActivity::class.java))
            "provaVideo" -> startActivity(Intent(this, TrovaTelefonoActivity::class.java))
            "accessoNotifiche" -> TrovaTelefono.apriImpostazioni(this)
        }
        inviaSveglie()
    }

    private fun inviaSveglie() {
        val avvisi = getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        risposta?.postMessage(JSONObject().put("tipo", "sveglie")
            .put("lista", org.json.JSONArray(Sveglie.lista(this)))
            .put("suono", Suono.nomeTrova(this))
            .put("avvisi", avvisi)
            .put("esatte", Sveglie.esatte(this))
            .put("prossimaSistema", Sveglie.prossimaSistema(this) ?: org.json.JSONObject.NULL)
            .put("orologio", OrologioDati.ultimo(this) ?: org.json.JSONObject.NULL)
            .put("accessoNotifiche", TrovaTelefono.accessoConcesso(this))
            .put("ultimoEventoTrova", TrovaTelefono.ultimoEvento(this))
            .put("registriImportati", Importatori.totaleArchivio(this))
            .toString())
    }

    override fun onPause() {
        // La prova del suono si ferma uscendo dall'app, tranne se sta suonando una sveglia
        if (provaInCorso) { Suono.ferma(); provaInCorso = false }
        super.onPause()
    }

    override fun onDestroy() {
        Aggiorna.avanza = null; Aggiorna.fine = null
        super.onDestroy()
    }

    // Scarica il nuovo APK e apre l'installazione di Android
    private fun aggiorna() {
        if (scarico || Aggiorna.inCorso) {
            scarico = true
            Aggiorna.avanza = { l, t -> avanzamento(l, t) }
            Aggiorna.fine = { e -> runOnUiThread { scarico = false; esito(e) } }
            return
        }
        // Senza il permesso «installa app sconosciute» Android (soprattutto su Xiaomi)
        // non mostra nulla: si apre la pagina giusta delle impostazioni.
        if (!packageManager.canRequestPackageInstalls()) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
            esito("permesso")
            return
        }
        scarico = true
        Aggiorna.avanza = { l, t -> avanzamento(l, t) }
        Aggiorna.fine = { e -> runOnUiThread { scarico = false; esito(e) } }
        // Il download gira in un servizio: continua anche a schermo spento
        androidx.core.content.ContextCompat.startForegroundService(this,
            Intent(this, AggiornaServizio::class.java))
    }

    // Avanzamento del download, per la barra nella pagina
    private fun avanzamento(letti: Long, totale: Long) {
        runOnUiThread {
            try {
                risposta?.postMessage(JSONObject().put("tipo", "scarico")
                    .put("letti", letti).put("totale", totale).toString())
            } catch (_: Exception) { }
        }
    }

    private fun esito(errore: String?) {
        risposta?.postMessage(JSONObject().put("tipo", "aggiorna")
            .put("errore", errore ?: JSONObject.NULL).toString())
    }

    private fun invia() {
        val r = risposta ?: return
        lifecycleScope.launch { r.postMessage(salute.leggi()) }
    }
}
