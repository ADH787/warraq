@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.foobnix.ii

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.foobnix.sys.TempHolder
import com.foobnix.ii.core.CustomWebLibrary
import com.foobnix.ii.ui.theme.ThemeEngine
import com.foobnix.ii.ui.theme.ThemeMode
import com.foobnix.ii.data.StudioPrefs
import com.foobnix.ii.ui.theme.IiReaderTheme
import com.foobnix.model.AppProfile
import com.foobnix.pdf.info.model.BookCSS
import com.foobnix.ui2.AppDB
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

/**
 * In-app login browser for a library the user added themselves (e.g. Z-Library). No site address
 * is built in: the user enters the site URL, login page and their own credentials, which stay
 * on this device. The WebView keeps cookies between visits and downloads books into the library.
 */
class WebLoginActivity : ComponentActivity() {
    companion object {
        private const val EXTRA_NAME = "lib_name"
        private const val EXTRA_URL = "lib_url"
        private const val EXTRA_LOGIN = "lib_login"
        private const val EXTRA_USER = "lib_user"
        private const val EXTRA_PASS = "lib_pass"

        @JvmStatic
        fun start(context: Context, lib: CustomWebLibrary) {
            val i = Intent(context, WebLoginActivity::class.java).apply {
                putExtra(EXTRA_NAME, lib.name)
                putExtra(EXTRA_URL, lib.url)
                putExtra(EXTRA_LOGIN, lib.loginUrl)
                putExtra(EXTRA_USER, lib.username)
                putExtra(EXTRA_PASS, lib.password)
            }
            if (context !is ComponentActivity) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StudioPrefs.init(this)
        enableEdgeToEdge()
        val appearance = StudioPrefs.appearance()
        val systemDark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = ThemeEngine.isDark(appearance.mode, systemDark) || (ThemeEngine.isAmoled(appearance) && appearance.mode != ThemeMode.INK)
        try {
            val insets = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            insets.isAppearanceLightStatusBars = !dark
            insets.isAppearanceLightNavigationBars = !dark
        } catch (_: Throwable) {
        }
        val title = intent.getStringExtra(EXTRA_NAME) ?: "Library"
        val url = (intent.getStringExtra(EXTRA_LOGIN)?.takeIf { it.isNotBlank() } ?: intent.getStringExtra(EXTRA_URL)).orEmpty()
        val username = intent.getStringExtra(EXTRA_USER).orEmpty()
        val password = intent.getStringExtra(EXTRA_PASS).orEmpty()

        setContent {
            IiReaderTheme(appearance) {
                LoginBrowserScreen(
                    title = title,
                    startUrl = url,
                    homeUrl = intent.getStringExtra(EXTRA_URL).orEmpty(),
                    username = username,
                    password = password,
                    onClose = { finish() },
                )
            }
        }
    }
}

private val webClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LoginBrowserScreen(
    title: String,
    startUrl: String,
    homeUrl: String,
    username: String,
    password: String,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableIntStateOf(0) }
    var autoFilledOnce by remember { mutableStateOf(false) }

    fun fillLogin() {
        val w = webView ?: return
        if (username.isBlank() && password.isBlank()) return
        val u = JSONObject.quote(username)
        val p = JSONObject.quote(password)
        val js = """
            (function(){
              var u=document.querySelector('input[type=email],input[name*=email i],input[name*=user i],input[name*=login i],input[type=text]');
              var p=document.querySelector('input[type=password]');
              if(!u||!p) return false;
              if(!u.value) u.value=$u;
              if(!p.value) p.value=$p;
              try { u.dispatchEvent(new Event('input',{bubbles:true})); u.dispatchEvent(new Event('change',{bubbles:true})); } catch(e){}
              try { p.dispatchEvent(new Event('input',{bubbles:true})); p.dispatchEvent(new Event('change',{bubbles:true})); } catch(e){}
              return true;
            })();
        """.trimIndent()
        w.evaluateJavascript(js, null)
        status = "Login fields filled from your saved login."
    }

    BackHandler {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else onClose()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            runCatching { webView?.stopLoading(); webView?.destroy() }
        }
    }

    Column(Modifier.fillMaxSize().background(cs.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilledTonalIconButton(onClick = { onClose() }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = cs.onSecondaryContainer)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (loading) "Loading…" else currentUrl.substringAfter("//").take(48),
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (username.isNotBlank() || password.isNotBlank()) {
                FilledTonalIconButton(onClick = { fillLogin() }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Fill saved login", tint = cs.primary)
                }
            }
            FilledTonalIconButton(onClick = { webView?.reload() }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = cs.onSecondaryContainer)
            }
            FilledTonalIconButton(onClick = {
                try {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Throwable) {
                }
            }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = "Open in browser", tint = cs.onSecondaryContainer)
            }
        }
        if (loading) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
        if (status.isNotBlank()) {
            Surface(color = cs.secondaryContainer, contentColor = cs.onSecondaryContainer, shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text("Dismiss", style = MaterialTheme.typography.labelLarge, color = cs.primary, modifier = Modifier.padding(start = 10.dp).clickable { status = "" })
                }
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { c ->
                    WebView(c).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        setBackgroundColor(android.graphics.Color.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.userAgentString = settings.userAgentString + " Librera-ii/1.0"
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        setWebViewClient(object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                loading = true
                                if (!url.isNullOrBlank()) currentUrl = url
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                loading = false
                                if (!url.isNullOrBlank()) currentUrl = url
                                if (!autoFilledOnce && (!username.isBlank() || !password.isBlank())) {
                                    autoFilledOnce = true
                                    view?.evaluateJavascript(
                                        """
                                        (function(){
                                          var u=document.querySelector('input[type=email],input[name*=email i],input[name*=user i],input[name*=login i],input[type=text]');
                                          var p=document.querySelector('input[type=password]');
                                          if(!u||!p) return false;
                                          if(!u.value) u.value=${JSONObject.quote(username)};
                                          if(!p.value) p.value=${JSONObject.quote(password)};
                                          try { u.dispatchEvent(new Event('input',{bubbles:true})); p.dispatchEvent(new Event('input',{bubbles:true})); } catch(e){}
                                          return true;
                                        })();
                                        """.trimIndent(),
                                        null,
                                    )
                                }
                            }
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val u = request?.url?.toString() ?: return false
                                if (u.startsWith("http://", true) || u.startsWith("https://", true)) return false
                                try {
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                } catch (_: Throwable) {
                                }
                                return true
                            }
                        })
                        setWebChromeClient(object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        })
                        setDownloadListener { downloadUrl, userAgent, contentDisposition, mimetype, _ ->
                            if (downloadUrl.startsWith("blob:", true) || downloadUrl.startsWith("data:", true)) {
                                status = "This download link is generated inside the page; open it in the browser if it fails."
                                return@setDownloadListener
                            }
                            status = "Downloading book…"
                            Thread({
                                try {
                                    val cookies = CookieManager.getInstance().getCookie(downloadUrl)
                                    val req = Request.Builder()
                                        .url(downloadUrl)
                                        .header("User-Agent", userAgent ?: "Mozilla/5.0")
                                        .header("Referer", currentUrl)
                                        .apply { if (!cookies.isNullOrBlank()) header("Cookie", cookies) }
                                        .build()
                                    webClient.newCall(req).execute().use { resp ->
                                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                                        val body = resp.body ?: error("Empty response")
                                        val dirPath = BookCSS.get().downlodsPath?.takeIf { it.isNotBlank() } ?: (AppProfile.DOWNLOADS_DIR.path + "/Librera")
                                        val dir = File(dirPath).apply { mkdirs() }
                                        var name = parseFileName(contentDisposition, downloadUrl, mimetype)
                                        var target = File(dir, name)
                                        var n = 1
                                        while (target.exists()) {
                                            val base = name.substringBeforeLast('.', name)
                                            val ext = name.substringAfterLast('.', "")
                                            target = File(dir, base + " (${n++})" + if (ext.isNotEmpty()) ".$ext" else "")
                                        }
                                        body.byteStream().use { input -> FileOutputStream(target).use { out -> input.copyTo(out, 128 * 1024) } }
                                        if (!target.path.contains("/Android/data/")) {
                                            try {
                                                val meta = AppDB.get().getOrCreate(target.absolutePath)
                                                meta.setIsSearchBook(true)
                                                AppDB.get().save(meta)
                                                TempHolder.listHash++
                                            } catch (_: Throwable) {
                                            }
                                        }
                                        runOnUiThreadCompat(ctx) { status = "Saved to library: ${target.name}" }
                                    }
                                } catch (t: Throwable) {
                                    runOnUiThreadCompat(ctx) { status = "Download failed: ${t.message}" }
                                }
                            }, "web-login-download").start()
                        }
                        loadUrl(startUrl)
                    }.also { webView = it }
                },
                update = { if (it.url.isNullOrBlank() && startUrl.isNotBlank()) it.loadUrl(startUrl) },
            )
        }
    }
}

private fun runOnUiThreadCompat(ctx: Context, block: () -> Unit) {
    if (ctx is android.app.Activity) ctx.runOnUiThread(block) else block()
}

private fun parseFileName(contentDisposition: String?, url: String, mimetype: String?): String {
    var name = ""
    val cd = contentDisposition ?: ""
    val m = Regex("filename\\*?=(?:UTF-8''|\")?([^\";]+)", RegexOption.IGNORE_CASE).find(cd)
    if (m != null) name = runCatching { URLDecoder.decode(m.groupValues[1].trim('"'), "UTF-8") }.getOrDefault(m.groupValues[1].trim('"'))
    if (name.isBlank()) {
        name = Uri.parse(url).lastPathSegment ?: "book"
        name = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name)
    }
    name = name.substringAfterLast('/').replace(Regex("[\\\\:*?\"<>|]"), "_").trim().ifEmpty { "book" }
    if (!name.contains('.')) {
        val ext = when {
            mimetype?.contains("pdf", true) == true -> "pdf"
            mimetype?.contains("epub", true) == true -> "epub"
            mimetype?.contains("mobi", true) == true -> "mobi"
            mimetype?.contains("text/plain", true) == true -> "txt"
            else -> "pdf"
        }
        name = "$name.$ext"
    }
    return name
}

