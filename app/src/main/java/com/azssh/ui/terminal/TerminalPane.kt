package com.azssh.ui.terminal

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.azssh.ssh.TerminalSession
import com.azssh.ui.theme.Az
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 终端控制器：供外层工具栏调用复制、粘贴、清屏等能力。
 */
class TerminalController(
    val sessionId: String,
    private val writeBytes: (ByteArray) -> Unit,
) {
    internal var webView: WebView? = null
    var selection: String = ""

    fun evaluate(script: String) {
        webView?.evaluateJavascript(
            "(function(){try{if(!window.AzTerm){return;}$script}catch(e){console.error(e);}})()",
            null,
        )
    }

    fun focus() = evaluate("AzTerm.focus()")

    fun clear() = evaluate("AzTerm.clear()")

    fun fit() = evaluate("AzTerm.fit()")

    fun setFontSize(size: Int) = evaluate("AzTerm.setFontSize($size)")

    fun setTheme(theme: String) = evaluate("AzTerm.setTheme('${theme.filter { it.isLetterOrDigit() }}')")

    fun copySelection(context: Context): Boolean {
        if (selection.isEmpty()) return false
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("终端内容", selection))
        return true
    }

    fun pasteFromClipboard(context: Context): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        if (text.isNullOrEmpty()) return false
        writeBytes(text.toByteArray())
        return true
    }

    fun selectAll() = evaluate("AzTerm.selectAll()")

    fun hideKeyboard(context: Context) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(webView?.windowToken ?: return, 0)
    }
}

private class TerminalBridge(
    private val session: TerminalSession,
    private val readyCallback: () -> Unit,
    private val selectionCallback: (String) -> Unit,
    private val linkCallback: (String) -> Unit,
) {
    @JavascriptInterface
    fun onInput(base64: String) {
        val bytes = runCatching { Base64.decode(base64, Base64.NO_WRAP) }.getOrNull() ?: return
        session.write(bytes)
    }

    @JavascriptInterface
    fun onResize(cols: Int, rows: Int) {
        session.resize(cols, rows)
    }

    @JavascriptInterface
    fun onReady() {
        readyCallback()
    }

    @JavascriptInterface
    fun onSelection(text: String) {
        selectionCallback(text)
    }

    @JavascriptInterface
    fun onLink(uri: String) {
        linkCallback(uri)
    }
}

/**
 * xterm.js 终端视图：通过 WebView 渲染，输入输出走 Base64 桥接。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TerminalPane(
    session: TerminalSession,
    fontSize: Int,
    theme: String,
    onController: (TerminalController) -> Unit,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val controller = remember(session.id) { TerminalController(session.id) { bytes -> session.write(bytes) } }
    val webViewHolder = remember(session.id) { arrayOfNulls<WebView>(1) }
    val ready = remember(session.id) { AtomicBoolean(false) }
    val pending = remember(session.id) { ConcurrentLinkedQueue<String>() }

    DisposableEffect(session.id) {
        onController(controller)
        session.attachSink { bytes ->
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + 32 * 1024, bytes.size)
                val b64 = Base64.encodeToString(bytes.copyOfRange(offset, end), Base64.NO_WRAP)
                mainHandler.post {
                    val view = webViewHolder[0]
                    if (ready.get() && view != null) {
                        view.evaluateJavascript("AzTerm.writeB64('$b64')", null)
                    } else {
                        pending.add(b64)
                    }
                }
                offset = end
            }
        }
        onDispose {
            session.detachSink()
            ready.set(false)
            webViewHolder[0]?.let { view ->
                runCatching {
                    view.evaluateJavascript("AzTerm.blur()", null)
                    view.removeJavascriptInterface("AzBridge")
                    view.destroy()
                }
            }
            webViewHolder[0] = null
            controller.webView = null
        }
    }

    LaunchedEffect(fontSize) {
        controller.setFontSize(fontSize)
    }
    LaunchedEffect(theme) {
        controller.setTheme(theme)
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Az.TerminalBg.toArgb())
                overScrollMode = View.OVER_SCROLL_NEVER
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = true
                    allowContentAccess = false
                    textZoom = 100
                    setSupportZoom(false)
                    builtInZoomControls = false
                    displayZoomControls = false
                    mediaPlaybackRequiresUserGesture = false
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                }
                addJavascriptInterface(
                    TerminalBridge(
                        session = session,
                        readyCallback = {
                            mainHandler.post {
                                ready.set(true)
                                while (true) {
                                    val item = pending.poll() ?: break
                                    evaluateJavascript("AzTerm.writeB64('$item')", null)
                                }
                                evaluateJavascript("AzTerm.fit()", null)
                            }
                        },
                        selectionCallback = { text ->
                            mainHandler.post { controller.selection = text }
                        },
                        linkCallback = { uri ->
                            mainHandler.post { onOpenLink(uri) }
                        },
                    ),
                    "AzBridge",
                )
                loadUrl("file:///android_asset/terminal/index.html?fontSize=$fontSize&theme=$theme")
                addOnLayoutChangeListener { view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
                    val widthChanged = (right - left) != (oldRight - oldLeft)
                    val heightChanged = (bottom - top) != (oldBottom - oldTop)
                    if (widthChanged || heightChanged) {
                        view.postDelayed({
                            if (ready.get()) (view as WebView).evaluateJavascript("AzTerm.fit()", null)
                        }, 32)
                    }
                }
                webViewHolder[0] = this
                controller.webView = this
            }
        },
        update = { view ->
            controller.webView = view
        },
    )
}
