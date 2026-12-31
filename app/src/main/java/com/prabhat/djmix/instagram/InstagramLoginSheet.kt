package com.prabhat.djmix.instagram

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * instagram.com's login page in a WebView, so [IgAudio] can call Instagram's API with the user's session ([get]; the
 * app has one cookie jar, shared with the YouTube picker). Closes itself once a session cookie appears; closing it by hand is
 * fine too, some public posts resolve without a login. [onDone] runs either way.
 */
class InstagramLoginSheet : BottomSheetDialogFragment() {
    var onDone: (() -> Unit)? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog = (super.onCreateDialog(savedInstanceState) as BottomSheetDialog).apply {
        setOnShowListener {
            val sheet = findViewById<View>(com.google.android.material.R.id.design_bottom_sheet) ?: return@setOnShowListener
            val h = (resources.displayMetrics.heightPixels * 0.92).toInt()
            sheet.layoutParams = sheet.layoutParams.apply { height = h }
            BottomSheetBehavior.from(sheet).apply { peekHeight = h; state = BottomSheetBehavior.STATE_EXPANDED; skipCollapsed = true; isDraggable = false }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View = WebView(requireContext()).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.userAgentString = IgAudio.UA
        CookieManager.getInstance().let { it.setAcceptCookie(true); it.setAcceptThirdPartyCookies(this, true) }
        webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) = check()
            // Instagram's login moves on without a page load (history API), which onPageFinished never sees.
            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) = check()
            private fun check() {
                if (isAdded && loggedIn()) { Toast.makeText(context, "Instagram: logged in", Toast.LENGTH_SHORT).show(); dismiss() }
            }
        }
        loadUrl("https://www.instagram.com/accounts/login/")
    }

    override fun onDismiss(dialog: DialogInterface) { super.onDismiss(dialog); onDone?.invoke() }

    companion object {
        private const val ORIGIN = "https://www.instagram.com"
        /** The WebView's instagram.com cookies for an API call, or null when there are none. Any thread. */
        fun cookie(): String? = CookieManager.getInstance().getCookie(ORIGIN)
        fun loggedIn() = cookie()?.contains("sessionid=") == true
        /** Drops the session (Instagram refused it), so the next shared link opens the login page again. */
        fun forget() = CookieManager.getInstance().setCookie(ORIGIN, "sessionid=; Max-Age=0; Path=/; Domain=.instagram.com")

        /**
         * GETs [path] of instagram.com the way its own page does: a fetch from a WebView on that origin, so the request
         * carries the session cookies and the browser's own headers (on 2026-12-31 an OkHttp call with the same cookies
         * was sent a page instead of the JSON). Blocks for up to 30 s: never on the main thread.
         */
        @SuppressLint("SetJavaScriptEnabled")
        fun get(ctx: Context, path: String): IgAudio.Reply {
            val reply = LinkedBlockingQueue<IgAudio.Reply>(1)
            val main = Handler(Looper.getMainLooper())
            var web: WebView? = null
            val js = "fetch('$path',{credentials:'include',headers:{'x-ig-app-id':'${IgAudio.APP_ID}','x-asbd-id':'359341','x-ig-www-claim':'0'," +
                "'x-requested-with':'XMLHttpRequest','x-csrftoken':(document.cookie.match(/csrftoken=([^;]+)/)||[])[1]||''}})" +
                ".then(r=>r.text().then(t=>app.done(r.status,r.url,t))).catch(e=>app.done(0,'',''+e))"
            main.post {
                web = WebView(ctx.applicationContext).apply {
                    settings.javaScriptEnabled = true
                    settings.userAgentString = IgAudio.UA
                    addJavascriptInterface(object {
                        @JavascriptInterface fun done(code: Int, url: String, body: String) { reply.offer(IgAudio.Reply(code, url, body)) }
                    }, "app")
                    loadDataWithBaseURL("$ORIGIN/", "<script>$js</script>", "text/html", "utf-8", null) // an empty page on Instagram's origin
                }
            }
            try { return reply.poll(30, TimeUnit.SECONDS) ?: throw IOException("no answer from Instagram") }
            finally { main.post { web?.destroy() } }
        }
    }
}
