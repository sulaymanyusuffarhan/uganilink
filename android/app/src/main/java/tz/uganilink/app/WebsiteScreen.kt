package tz.uganilink.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.net.http.SslError
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.net.HttpURLConnection
import java.net.URL

private fun activityFor(context: Context): Activity? {
    var current = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        if (current.baseContext === current) break
        current = current.baseContext
    }
    return current as? Activity
}

private data class DownloadRequest(val url: String, val mime: String, val filename: String)

@Composable
fun WebsiteScreen(origin: String, language: String, destination: String, navigationVersion: Int, modifier: Modifier = Modifier) {
    // LocalView retains the Activity context even when the UI is localized with a configuration context.
    val activity = requireNotNull(activityFor(LocalView.current.context))
    var webView by remember { mutableStateOf<WebView?>(null) }
    var fileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingDownload by remember { mutableStateOf<DownloadRequest?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    val fileError = stringResource(R.string.select_file_failed)
    val downloadError = stringResource(R.string.download_failed)
    val externalError = stringResource(R.string.open_external_failed)
    val paymentHint = stringResource(R.string.external_payment_hint)
    val savedMessage = stringResource(R.string.download_started)
    val languageCode = if (language == "sw") "SW" else "EN"
    val currentLanguage by rememberUpdatedState(languageCode)
    val root = activity.findViewById<ViewGroup>(android.R.id.content)
    fun hideCustomView() {
        customView?.let { root.removeView(it) }
        customView = null
        val callback = customCallback
        customCallback = null
        callback?.onCustomViewHidden()
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        val uris = if (result.resultCode != Activity.RESULT_OK || data == null) null else {
            val clip = data.clipData
            if (clip != null) Array(clip.itemCount.coerceAtMost(10)) { clip.getItemAt(it).uri }
            else data.data?.let { arrayOf(it) }
        }
        fileCallback?.onReceiveValue(uris)
        fileCallback = null
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val download = pendingDownload
        pendingDownload = null
        val target = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && target != null && download != null && WebsiteOrigin.contains(origin, download.url)) {
            val cookie = CookieManager.getInstance().getCookie(download.url)
            val appContext = activity.applicationContext
            Thread {
                var connection: HttpURLConnection? = null
                try {
                    val conn = URL(download.url).openConnection() as HttpURLConnection
                    connection = conn
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 30_000
                    if (!cookie.isNullOrEmpty()) conn.setRequestProperty("Cookie", cookie)
                    if (conn.responseCode != 200) throw IllegalStateException("Download failed")
                    val limit = 250L * 1024 * 1024
                    if (conn.contentLengthLong > limit) throw IllegalStateException("File too large")
                    appContext.contentResolver.openOutputStream(target)?.use { output ->
                        conn.inputStream.use { input ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > limit) throw IllegalStateException("File too large")
                                output.write(buffer, 0, n)
                            }
                        }
                    } ?: throw IllegalStateException("Cannot open destination")
                    Handler(Looper.getMainLooper()).post { Toast.makeText(appContext, savedMessage, Toast.LENGTH_LONG).show() }
                } catch (_: Exception) {
                    try { DocumentsContract.deleteDocument(appContext.contentResolver, target) } catch (_: Exception) { }
                    Handler(Looper.getMainLooper()).post { Toast.makeText(appContext, downloadError, Toast.LENGTH_LONG).show() }
                } finally { connection?.disconnect() }
            }.start()
        }
    }

    fun openExternal(uri: Uri) {
        if (uri.scheme?.lowercase() !in setOf("https", "http", "mailto", "tel")) return
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE))
            if (uri.host.equals("secure.3gdirectpay.com", ignoreCase = true)) Toast.makeText(activity, paymentHint, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) { Toast.makeText(activity, externalError, Toast.LENGTH_LONG).show() }
    }

    BackHandler(enabled = customView != null || canGoBack) {
        if (customView != null) hideCustomView() else webView?.goBack()
    }
    DisposableEffect(Unit) {
        onDispose {
            fileCallback?.onReceiveValue(null)
            fileCallback = null
            hideCustomView()
            webView?.stopLoading()
            webView?.destroy()
            webView = null
            CookieManager.getInstance().flush()
        }
    }
    LaunchedEffect(destination, origin, navigationVersion) {
        val address = origin + destination
        if (webView?.url != address) { failed = false; webView?.loadUrl(address) }
    }
    LaunchedEffect(languageCode) {
        webView?.let { view ->
            if (WebsiteOrigin.contains(origin, view.url.orEmpty())) {
                view.evaluateJavascript("if(localStorage.getItem('uganilink-language')!== '$languageCode'){localStorage.setItem('uganilink-language','$languageCode');location.reload();}", null)
            }
        }
    }
    Box(modifier) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { _ ->
            WebView(activity).apply {
                webView = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = true // Required for user-selected document-provider uploads.
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.mediaPlaybackRequiresUserGesture = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val url = request.url.toString()
                        if (WebsiteOrigin.contains(origin, url)) return false
                        if (request.isForMainFrame && request.hasGesture()) openExternal(request.url)
                        else if (request.isForMainFrame && request.url.host.equals("secure.3gdirectpay.com", true) && request.url.scheme == "https") openExternal(request.url)
                        return true
                    }
                    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) { loading = true; failed = false }
                    override fun onPageFinished(view: WebView, url: String) {
                        loading = false; canGoBack = view.canGoBack()
                        if (WebsiteOrigin.contains(origin, url)) view.evaluateJavascript("if(localStorage.getItem('uganilink-language')!== '$currentLanguage'){localStorage.setItem('uganilink-language','$currentLanguage');location.reload();}", null)
                    }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) { failed = true; loading = false }
                    }
                    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) { handler.cancel(); failed = true; loading = false }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                        if (!WebsiteOrigin.contains(origin, view.url.orEmpty())) { callback.onReceiveValue(null); return true }
                        fileCallback?.onReceiveValue(null); fileCallback = callback
                        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg", "image/png", "application/pdf", "video/mp4", "text/vtt", "text/plain", "application/octet-stream"))
                            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                        try { filePicker.launch(intent) } catch (_: ActivityNotFoundException) {
                            fileCallback?.onReceiveValue(null); fileCallback = null; Toast.makeText(activity, fileError, Toast.LENGTH_LONG).show()
                        }
                        return true
                    }
                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        if (customView != null) { callback.onCustomViewHidden(); return }
                        customView = view; customCallback = callback
                        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                    }
                    override fun onHideCustomView() { hideCustomView() }
                }
                setDownloadListener { url, _, disposition, mime, _ ->
                    if (!WebsiteOrigin.contains(origin, url)) { Toast.makeText(activity, downloadError, Toast.LENGTH_LONG).show() }
                    else {
                        val mimeType = mime?.substringBefore(';')?.takeIf { it.matches(Regex("[a-zA-Z0-9.+-]+/[a-zA-Z0-9.+-]+")) } ?: "application/octet-stream"
                        val name = URLUtil.guessFileName(url, disposition, mimeType).replace(Regex("[/\\\\]"), "_").take(120)
                        pendingDownload = DownloadRequest(url, mimeType, name)
                        try { savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mimeType).putExtra(Intent.EXTRA_TITLE, name)) }
                        catch (_: ActivityNotFoundException) { pendingDownload = null; Toast.makeText(activity, fileError, Toast.LENGTH_LONG).show() }
                    }
                }
                loadUrl(origin + destination)
            }
        })
        if (failed) Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.offline_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(20.dp))
                Button(onClick = { failed = false; webView?.reload() }) { Text(stringResource(R.string.try_again)) }
            }
        }
        if (loading && !failed) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
}
