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
        if (media.isNotEmpty()) {
            val chip = Modifier.background(Color(0xFF1E61D2), RoundedCornerShape(16.dp)).padding(14.dp)
            val white = TextStyle(color = Color.White)
            Column(Modifier.align(Alignment.BottomEnd).padding(12.dp), horizontalAlignment = Alignment.End) {
                if (open) media.takeLast(5).forEach { link ->
                    BasicText(
                        link.substringBefore('?').substringAfterLast('/').take(40),
                        Modifier.padding(bottom = 6.dp).clickable {
                            open = false
                            webViewHolder.client.requestInterceptor.onDownloadStart(
                                link,
                                webViewHolder.webView?.settings?.userAgentString,
                                webViewHolder.webView?.url,
                                tab,
                            )
                        }.then(chip),
                        style = white,
                    )
                }
                BasicText("⬇ ${media.size}", Modifier.clickable { open = !open }.then(chip), style = white)
            }
        }
        }
    }

}
