package tube.three06.player.jsc

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal class SolverWebView private constructor(context: Context) {
    private val webView = WebView(context)
    private val ready = CompletableDeferred<Unit>()
    private val pending = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val prepared = HashMap<String, Int?>()

    @Volatile
    var alive = true
        private set

    @JavascriptInterface
    fun onReady() {
        ready.complete(Unit)
    }

    @JavascriptInterface
    fun onResult(requestId: String, json: String) {
        pending.remove(requestId)?.complete(json)
    }

    /** Loads the player script at [url] under [key] and returns its signature timestamp. */
    suspend fun prepare(key: String, url: String): Int? {
        if (key in prepared) return prepared[key]
        val result = JSONObject(call("prepare", JSONObject.quote(key), JSONObject.quote(url)))
        check(result.optString("type") == "result") {
            "solver could not prepare player $key: ${result.optString("error")}"
        }
        val sts = result.optInt("sts", 0).takeIf { it > 0 }
        prepared[key] = sts
        return sts
    }

    suspend fun solve(playerId: String, n: Collection<String>, sig: Collection<String>): JsChallengeSolver.Solution {
        val requests = JSONArray()
        if (n.isNotEmpty()) {
            requests.put(JSONObject().put("type", "n").put("challenges", JSONArray(n.toList())))
        }
        if (sig.isNotEmpty()) {
            requests.put(JSONObject().put("type", "sig").put("challenges", JSONArray(sig.toList())))
        }
        val result = JSONObject(call("solve", JSONObject.quote(playerId), JSONObject.quote(requests.toString())))
        check(result.optString("type") == "result") { "solver failed: ${result.optString("error")}" }

        val responses = result.getJSONArray("responses")
        var index = 0
        fun next(): Map<String, String> {
            val response = responses.getJSONObject(index++)
            check(response.optString("type") == "result") { "solver failed: ${response.optString("error")}" }
            val data = response.getJSONObject("data")
            return data.keys().asSequence().associateWith { data.getString(it) }
        }
        return JsChallengeSolver.Solution(
            n = if (n.isNotEmpty()) next() else emptyMap(),
            sig = if (sig.isNotEmpty()) next() else emptyMap(),
        )
    }

    private suspend fun call(function: String, vararg args: String): String {
        check(alive) { "solver WebView is gone" }
        ready.await()
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<String>()
        pending[id] = deferred
        withContext(Dispatchers.Main) {
            val quotedId = JSONObject.quote(id)
            // Answer even when the page no longer has the function, or the caller waits out its timeout.
            webView.evaluateJavascript(
                "typeof $function === 'function' ? $function($quotedId, ${args.joinToString(", ")}) : " +
                    "$JS_INTERFACE.onResult($quotedId, '{\"type\":\"error\",\"error\":\"$PAGE_LOST\"}')",
                null,
            )
        }
        val result = deferred.await()
        if (PAGE_LOST in result) alive = false
        return result
    }

    fun close() {
        alive = false
        pending.values.forEach { it.completeExceptionally(IllegalStateException("solver closed")) }
        pending.clear()
        webView.destroy()
    }

    private fun setUp(context: Context) {
        webView.settings.javaScriptEnabled = true
        webView.addJavascriptInterface(this, JS_INTERFACE)
        webView.webViewClient = object : WebViewClient() {
            // The player script, once run here, sends the page to m.youtube.com, which would take
            // the solver functions with it and leave every later call waiting.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (url == null || url.trimEnd('/') == BASE_URL) return
                Log.w(TAG, "solver page navigated away; discarding it")
                view.stopLoading()
                lost("solver page navigated away")
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w(TAG, "solver WebView renderer gone")
                lost("solver renderer gone")
                // Returning true keeps the app alive; the next solve builds a fresh WebView.
                return true
            }
        }
        val assets = context.assets
        fun asset(name: String) = assets.open("jsc/$name").bufferedReader().use { it.readText() }
        val html = asset("solver.html")
            .replace("<!--LIB-->", "<script>${asset("yt.solver.lib.min.js")}</script>")
            .replace("<!--CORE-->", "<script>${asset("yt.solver.core.min.js")}</script>")
        // The page fetches base.js itself, so it needs the YouTube origin.
        webView.loadDataWithBaseURL(BASE_URL, html, "text/html", "utf-8", null)
    }

    private fun lost(reason: String) {
        alive = false
        pending.values.forEach { it.completeExceptionally(IllegalStateException(reason)) }
        pending.clear()
        if (!ready.isCompleted) ready.completeExceptionally(IllegalStateException(reason))
    }

    companion object {
        private const val TAG = "SolverWebView"
        private const val JS_INTERFACE = "Solver"
        private const val BASE_URL = "https://www.youtube.com"
        private const val PAGE_LOST = "solver page lost"

        suspend fun create(context: Context): SolverWebView = withContext(Dispatchers.Main) {
            val webView = SolverWebView(context.applicationContext)
            try {
                webView.setUp(context.applicationContext)
                webView
            } catch (t: Throwable) {
                webView.close()
                throw t
            }
        }
    }
}
