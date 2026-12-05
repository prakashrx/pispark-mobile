package io.github.prakashrx.pispark.web

import android.webkit.CookieManager
import android.webkit.WebStorage

/** Forgets what the WebView keeps for [origin]: its cookies (the sign-in) and its stored data. */
fun forgetOrigin(origin: String) {
    val cookies = CookieManager.getInstance()
    cookies.getCookie(origin)?.split(';')?.forEach { pair ->
        val name = pair.substringBefore('=').trim()
        if (name.isNotEmpty()) cookies.setCookie(origin, "$name=; Max-Age=0; Path=/; Secure")
    }
    cookies.flush()
    WebStorage.getInstance().deleteOrigin(origin)
}
