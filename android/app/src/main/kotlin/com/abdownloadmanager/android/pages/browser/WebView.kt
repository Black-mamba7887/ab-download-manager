package com.abdownloadmanager.android.pages.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.abdownloadmanager.android.ui.widget.WebView


@Composable
fun ABDMWebView(
    modifier: Modifier = Modifier,
    webViewHolder: WebViewHolder,
) {
    val tab = webViewHolder.tab
    key(tab.tabId) {
        val wState = tab.tabState
        val navigator = webViewHolder.navigator
        Box(modifier) {
        WebView(
            state = wState,
            modifier = Modifier.fillMaxSize(),
            captureBackPresses = false,
            navigator = navigator,
            client = webViewHolder.client,
            chromeClient = webViewHolder.chromeClient,
            onDispose = {
                webViewHolder.deactivate()
            },
            factory = {
                webViewHolder.activate(it)
            },
        )
        val media = webViewHolder.client.media
        var open by remember { mutableStateOf(false) }
        var pageUrl by remember { mutableStateOf("") }
        LaunchedEffect(tab.tabId) {
            while (true) {
                pageUrl = webViewHolder.webView?.url.orEmpty()
                webViewHolder.webView?.evaluateJavascript(AdBlock.SCAN_SCRIPT) { result ->
                    runCatching {
                        val found = org.json.JSONArray(result)
                        for (i in 0 until found.length()) found.getString(i).let { if (it !in media) media.add(it) }
                    }
                }
                kotlinx.coroutines.delay(2000)
            }
        }
        val context = androidx.compose.ui.platform.LocalContext.current
        var on by remember { mutableStateOf(AdBlock.enabled) }
        BasicText(
            if (on) "🛡 ${webViewHolder.client.blocked}" else "🛡 off",
            Modifier.align(Alignment.BottomStart).padding(12.dp)
                .clickable {
                    val checked = BooleanArray(AdBlock.sources.size) { AdBlock.isOn(context, AdBlock.sources[it]) }
                    android.app.AlertDialog.Builder(context)
                        .setTitle("فیلترهای ادبلاک")
                        .setMultiChoiceItems(AdBlock.sources.map { it.name }.toTypedArray(), checked) { _, index, value -> checked[index] = value }
                        .setPositiveButton("ذخیره") { _, _ -> AdBlock.setSources(context, checked); webViewHolder.webView?.reload() }
                        .setNeutralButton(if (on) "خاموش کردن ادبلاک" else "روشن کردن ادبلاک") { _, _ ->
                            AdBlock.toggle(context); on = AdBlock.enabled; webViewHolder.webView?.reload()
                        }
                        .setNegativeButton("بروزرسانی فیلترها") { _, _ ->
                            AdBlock.update(context)
                            android.widget.Toast.makeText(context, "در حال بروزرسانی…", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        .show()
                }
                .background(Color(0xCC1E2A44), RoundedCornerShape(16.dp)).padding(10.dp),
            style = TextStyle(color = Color.White),
        )
        if ("youtube.com/watch" in pageUrl || "youtube.com/shorts/" in pageUrl || "youtu.be/" in pageUrl) {
            BasicText(
                "⬇ YouTube",
                Modifier.align(Alignment.TopEnd).padding(12.dp)
                    .clickable {
                        context.startActivity(
                            android.content.Intent(context, YoutubeActivity::class.java)
                                .putExtra(android.content.Intent.EXTRA_TEXT, pageUrl)
                        )
                    }
                    .background(Color(0xFFD32F2F), RoundedCornerShape(16.dp)).padding(14.dp),
                style = TextStyle(color = Color.White),
            )
        }
        var hidden by remember(pageUrl) { mutableStateOf(false) }
        var index by remember(pageUrl) { mutableStateOf(0) }
        if (media.isNotEmpty() && !hidden) {
            val link = media[media.lastIndex - index % media.size]
            var size by remember(link) { mutableStateOf("") }
            LaunchedEffect(link) {
                if (".m3u8" in link) { size = "HLS"; return@LaunchedEffect }
                size = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val c = java.net.URL(link).openConnection() as java.net.HttpURLConnection
                        c.requestMethod = "HEAD"
                        c.setRequestProperty("Referer", pageUrl)
                        c.connectTimeout = 8000
                        c.contentLengthLong.takeIf { c.responseCode == 200 && it > 0 }?.let { "${it / 1048576} MB" }.also { c.disconnect() }
                    }.getOrNull().orEmpty()
                }
            }
            val white = TextStyle(color = Color.White)
            Column(
                Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 64.dp).fillMaxWidth()
                    .background(Color(0xFF26272B), RoundedCornerShape(16.dp)).padding(16.dp),
            ) {
                Row {
                    BasicText("ویدیو شناسایی شد", Modifier.weight(1f), style = white)
                    if (media.size > 1) BasicText("بعدی (${media.size})", Modifier.clickable { index++ }.padding(horizontal = 12.dp), style = TextStyle(color = Color(0xFF8AB4FF)))
                    BasicText(
                        "کیفیت‌ها",
                        Modifier.clickable {
                            context.startActivity(
                                android.content.Intent(context, YoutubeActivity::class.java)
                                    .putExtra(android.content.Intent.EXTRA_TEXT, pageUrl)
                            )
                        }.padding(horizontal = 12.dp),
                        style = TextStyle(color = Color(0xFF8AB4FF)),
                    )
                    BasicText("✕", Modifier.clickable { hidden = true }.padding(horizontal = 8.dp), style = white)
                }
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        listOf(link.substringBefore('?').substringAfterLast('/').take(30), size).filter { it.isNotEmpty() }.joinToString(" • "),
                        Modifier.weight(1f), style = white,
                    )
                    BasicText(
                        "دانلود",
                        Modifier.clickable {
                            webViewHolder.client.requestInterceptor.onMediaDownload(
                                link, webViewHolder.webView?.settings?.userAgentString, webViewHolder.webView?.url, tab,
                            )
                        }.background(Color(0xFF57CB5A), RoundedCornerShape(12.dp)).padding(horizontal = 22.dp, vertical = 12.dp),
                        style = TextStyle(color = Color.Black),
                    )
                }
            }
        }
        }
    }

}
