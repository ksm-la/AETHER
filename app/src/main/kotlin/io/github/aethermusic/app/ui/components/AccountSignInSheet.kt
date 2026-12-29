package io.github.aethermusic.app.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.innertube.client.AuthEndpoints
import io.github.aethermusic.innertube.client.AuthHelper
import io.github.aethermusic.innertube.model.InnerTubeAuth

/**
 * Full-screen on-device Account Sign-In modal using WebView (or manual cookie paste)
 * to capture an authenticated session stored encrypted in Android Keystore.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AccountSignInSheet(
    accentColor: Color,
    onSignedIn: (InnerTubeAuth) -> Unit,
    onDismiss: () -> Unit,
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Web Sign-In, 1 = Cookie Paste
    var isLoading by remember { mutableStateOf(true) }
    var manualCookie by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var captured by remember { mutableStateOf(false) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun tryCaptureCookies(
        url: String?,
        requireComplete: Boolean = true,
        view: WebView? = webViewRef,
    ): Boolean {
        if (captured) return true
        val safeUrl = url.orEmpty()
        val isOnTargetOrigin = safeUrl.startsWith(AuthEndpoints.VIDEO_ORIGIN) ||
            safeUrl.startsWith(AuthEndpoints.MUSIC_ORIGIN)
        if (requireComplete && !isOnTargetOrigin) return false

        val cm = CookieManager.getInstance()
        val videoCookie = cm.getCookie(AuthEndpoints.VIDEO_ORIGIN).orEmpty()
        val musicCookie = cm.getCookie(AuthEndpoints.MUSIC_ORIGIN).orEmpty()
        val currentCookie = url?.let { cm.getCookie(it) }.orEmpty()
        val merged = mergeCookies(musicCookie, currentCookie, videoCookie)

        val valid = if (requireComplete) {
            AuthHelper.hasCompleteSessionCookies(merged)
        } else {
            AuthHelper.hasRequiredAuthCookies(merged)
        }
        if (!valid) return false

        captured = true
        cm.flush()

        // Try reading session metadata (visitorData, authUser, delegated pageId) from the signed-in page.
        val js = "(function(){try{var c=window.ytcfg;if(!c)return'';var g=c.get.bind(c);return JSON.stringify({v:g('VISITOR_DATA')||'',u:String(g('SESSION_INDEX')||'0'),d:g('DELEGATED_SESSION_ID')||''});}catch(e){return'';}})()"
        if (view != null && isOnTargetOrigin) {
            view.evaluateJavascript(js) { raw ->
                val cleaned = raw?.trim()?.removePrefix("\"")?.removeSuffix("\"")
                    ?.replace("\\\"", "\"")?.replace("\\\\", "\\")
                    .orEmpty()
                val parsed = runCatching {
                    kotlinx.serialization.json.Json.parseToJsonElement(cleaned) as? kotlinx.serialization.json.JsonObject
                }.getOrNull()
                val visitor = parsed?.get("v")?.toString()?.trim('"')?.ifBlank { null }
                val authUser = parsed?.get("u")?.toString()?.trim('"')?.ifBlank { null } ?: "0"
                val dataSyncId = parsed?.get("d")?.toString()?.trim('"')?.ifBlank { null }
                onSignedIn(
                    InnerTubeAuth(
                        cookie = merged,
                        visitorData = visitor,
                        authUser = authUser,
                        dataSyncId = dataSyncId,
                        accountName = "Connected Account",
                    ),
                )
            }
        } else {
            onSignedIn(
                InnerTubeAuth(
                    cookie = merged,
                    authUser = "0",
                    accountName = "Connected Account",
                ),
            )
        }
        return true
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.stopLoading()
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A12))
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AetherColors.TextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Account Sign-In", style = MaterialTheme.typography.titleLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Encrypted locally on your device",
                        style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            }
        }

        // Mode switcher: Browser | Session Cookie
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                Pair("Web Sign-In", Icons.Rounded.Public),
                Pair("Session Cookie", Icons.Rounded.Key),
            ).forEachIndexed { idx, (label, icon) ->
                val selected = modeTab == idx
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    tint = if (selected) accentColor.copy(alpha = 0.24f) else Color(0xFF141824).copy(alpha = 0.62f),
                    onClick = {
                        modeTab = idx
                        errorMsg = null
                    },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) accentColor else AetherColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) accentColor else AetherColors.TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }

        if (modeTab == 0) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.userAgentString =
                                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean = false

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?,
                                ) {
                                    isLoading = true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    if (url != null) {
                                        tryCaptureCookies(url, requireComplete = true, view = view)
                                    }
                                }
                            }
                            loadUrl(AuthEndpoints.SIGN_IN_URL)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                if (isLoading) {
                    CircularProgressIndicator(
                        color = accentColor,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sign in to sync subscriptions & recommendations",
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(
                    onClick = {
                        if (!tryCaptureCookies(webViewRef?.url, requireComplete = false, view = webViewRef)) {
                            errorMsg = "Finish signing in first, then tap Done."
                        }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentColor.copy(alpha = 0.24f),
                        contentColor = accentColor,
                    ),
                ) {
                    Text("Done")
                }
            }
            errorMsg?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.Danger),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Paste an authenticated Cookie header containing SAPISID or __Secure-3PAPISID.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextSecondary),
                )
                OutlinedTextField(
                    value = manualCookie,
                    onValueChange = {
                        manualCookie = it
                        errorMsg = null
                    },
                    placeholder = { Text("SAPISID=...; SID=...; HSID=...;") },
                    minLines = 5,
                    maxLines = 9,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                errorMsg?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.Danger),
                    )
                }
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = {
                        val trimmed = manualCookie.trim()
                        if (AuthHelper.hasRequiredAuthCookies(trimmed)) {
                            onSignedIn(
                                InnerTubeAuth(
                                    cookie = trimmed,
                                    authUser = "0",
                                    accountName = "Connected Account",
                                ),
                            )
                        } else {
                            errorMsg = "Cookie header is missing SAPISID or __Secure-3PAPISID."
                        }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentColor.copy(alpha = 0.24f),
                        contentColor = accentColor,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Save Session")
                }
            }
        }
    }
}

private fun mergeCookies(vararg cookieStrings: String): String {
    val merged = LinkedHashMap<String, String>()
    cookieStrings.forEach { raw ->
        AuthHelper.parseCookieMap(raw).forEach { (k, v) ->
            merged[k] = v
        }
    }
    return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
}
